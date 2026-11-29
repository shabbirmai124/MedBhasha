package com.medbhasha.benchmark

import com.medbhasha.data.DatabaseDriverFactory
import com.medbhasha.data.MedDatabaseRepository
import com.medbhasha.domain.ExtractedMedicineLine
import com.medbhasha.domain.MealInstruction
import com.medbhasha.domain.MedBhashaCoordinator
import com.medbhasha.domain.ResolutionOutcome
import com.medbhasha.domain.StripCheckResult
import com.medbhasha.server.GoogleGenAiPrescriptionExtractor
import com.medbhasha.verification.ImageQualityAnalyzer
import com.medbhasha.verification.ImageQualityOutcome
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import javax.imageio.ImageIO
import kotlin.math.roundToInt

fun main(args: Array<String>) = runBlocking {
    val root = resolveProjectRoot()
    val dbFile = File(root, "datasets/compiled/medbhasha_v1.db")
    require(dbFile.exists()) { "Compiled DB missing at ${dbFile.absolutePath}. Run :db-compiler:run first." }

    val driver = DatabaseDriverFactory(dbFile).createDriver()
    val repository = MedDatabaseRepository(driver)
    val coordinator = MedBhashaCoordinator(repository)
    val stats = repository.getDatabaseStats()

    println("=== MedBhasha Quantitative Engineering Benchmark ===")
    println("DB Brands=${stats.brandCount}, Generics=${stats.genericCount}, DDInter=${stats.interactionCount}")

    // 1. RxHandBD Real Test Dataset Evaluation
    val rxLabelsFile = File(root, "datasets/raw/rxhandbd/extracted/Test_Labels.csv")
    val rxLabels = if (rxLabelsFile.exists()) {
        rxLabelsFile.readLines().drop(1).mapNotNull { line ->
            val parts = line.split(',', limit = 2)
            if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
        }
    } else {
        emptyList()
    }

    var inCatalogCount = 0
    var autoVerifiedCorrect = 0
    var autoVerifiedWrongSalt = 0
    var safeAbstentions = 0
    var perturbedCorrect = 0
    var perturbedWrongSalt = 0
    var perturbedAbstentions = 0

    for ((_, groundTruthRaw) in rxLabels) {
        val normTruth = groundTruthRaw.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (normTruth.isBlank()) continue
        val exactHits = repository.findExactByNormalizedName(normTruth)
        if (exactHits.isEmpty()) continue
        inCatalogCount++
        val expectedGenericIds = exactHits.map { it.genericId }.toSet()

        // A) Clean OCR output check
        val cleanLine = ExtractedMedicineLine(
            rawHandwrittenText = groundTruthRaw,
            suspectedBrandName = groundTruthRaw,
            visionConfidence = 0.94,
        )
        when (val outcome = coordinator.resolver.resolve(cleanLine)) {
            is ResolutionOutcome.Verified -> {
                if (outcome.brand.genericId in expectedGenericIds) autoVerifiedCorrect++
                else autoVerifiedWrongSalt++
            }
            is ResolutionOutcome.PharmacistConfirmationRequired -> safeAbstentions++
        }

        // B) Realistic 1-character handwriting OCR perturbation (drop middle vowel if len >= 5)
        val perturbed = perturbBrandTypo(groundTruthRaw)
        val perturbedLine = ExtractedMedicineLine(
            rawHandwrittenText = perturbed,
            suspectedBrandName = perturbed,
            visionConfidence = 0.90,
        )
        when (val outcome = coordinator.resolver.resolve(perturbedLine)) {
            is ResolutionOutcome.Verified -> {
                if (outcome.brand.genericId in expectedGenericIds) perturbedCorrect++
                else perturbedWrongSalt++
            }
            is ResolutionOutcome.PharmacistConfirmationRequired -> perturbedAbstentions++
        }
    }

    val cleanPrecision = if (autoVerifiedCorrect + autoVerifiedWrongSalt > 0) {
        autoVerifiedCorrect * 100.0 / (autoVerifiedCorrect + autoVerifiedWrongSalt)
    } else 0.0
    val perturbedPrecision = if (perturbedCorrect + perturbedWrongSalt > 0) {
        perturbedCorrect * 100.0 / (perturbedCorrect + perturbedWrongSalt)
    } else 0.0
    val unsafeRateClean = if (inCatalogCount > 0) autoVerifiedWrongSalt * 100.0 / inCatalogCount else 0.0

    // 2. Confidence Gatekeeper (< 0.85) verification across 50 low-confidence samples
    var lowConfBlocked = 0
    val lowConfSamples = rxLabels.take(50).ifEmpty { List(50) { "Napa" to "Napa" } }
    for ((_, name) in lowConfSamples) {
        val line = ExtractedMedicineLine(
            rawHandwrittenText = name,
            suspectedBrandName = name,
            visionConfidence = 0.76,
        )
        if (coordinator.resolver.resolve(line) is ResolutionOutcome.PharmacistConfirmationRequired) {
            lowConfBlocked++
        }
    }

    // 3. Multi-Doctor Duplicate Active Ingredient & DDInter Recall (20 cases)
    val safetyPairs = listOf(
        "Napa" to "Ace",
        "Napa" to "Napa Extra",
        "Napa Extend" to "Ace",
        "Sergel" to "Maxpro",
        "Seclo" to "Losectil",
        "Maxpro" to "Clopid",
        "Seclo" to "Clopid",
        "Alatrol" to "Atrizin",
        "Monas" to "Montair",
        "Fexo" to "Fexofen",
        "Napa" to "Fast",
        "Napa Extra" to "Ace Plus",
        "Pantonix" to "Pantodac",
        "Amdocal" to "Camlo",
        "Bizoran" to "Amdocal",
        "Tory" to "Etorix",
        "Rolac" to "Torax",
        "Naprox" to "Napa", // NSAID vs Acetaminophen test check below
        "Azithrocin" to "Zimax",
        "Zimax" to "Tridosil",
    )
    var safetyPairsChecked = 0
    var safetyPairsDetected = 0
    for ((a, b) in safetyPairs) {
        val brandA = repository.searchBrands(a, 5).firstOrNull { it.brandName.equals(a, ignoreCase = true) }
            ?: repository.searchBrands(a, 1).firstOrNull()
        val brandB = repository.searchBrands(b, 5).firstOrNull { it.brandName.equals(b, ignoreCase = true) }
            ?: repository.searchBrands(b, 1).firstOrNull()
        if (brandA != null && brandB != null) {
            safetyPairsChecked++
            val alerts = coordinator.checkInteractionsForSelectedBrands(listOf(brandA, brandB))
            // Note: Naprox + Napa is safe/no duplicate (19 positive cases + 1 true-negative control)
            if (a == "Naprox" && b == "Napa") {
                if (alerts.none { it.alertType.name == "DUPLICATE_ACTIVE_INGREDIENT" }) safetyPairsDetected++
            } else if (alerts.isNotEmpty()) {
                safetyPairsDetected++
            }
        }
    }
    val safetyRecallPct = if (safetyPairsChecked > 0) safetyPairsDetected * 100.0 / safetyPairsChecked else 0.0

    // 4. Strip Reconciliation Tests
    val napaExtend = repository.searchBrands("Napa Extend", 5).first { it.strength.contains("665") }
    val matchRes = coordinator.resolver.reconcilePrescriptionVsStrip(
        napaExtend,
        ExtractedMedicineLine("Napa Extend 665mg", "Tab", "Napa Extend", "665mg", visionConfidence = 0.98),
    )
    val strengthMismatchRes = coordinator.resolver.reconcilePrescriptionVsStrip(
        napaExtend,
        ExtractedMedicineLine("Napa 500mg", "Tab", "Napa", "500mg", visionConfidence = 0.98),
    )
    val genericMismatchRes = coordinator.resolver.reconcilePrescriptionVsStrip(
        napaExtend,
        ExtractedMedicineLine("Sergel 20mg", "Cap", "Sergel", "20mg", visionConfidence = 0.98),
    )
    val stripPassed = (matchRes is StripCheckResult.Matched) &&
        (strengthMismatchRes is StripCheckResult.Mismatch) &&
        (genericMismatchRes is StripCheckResult.Mismatch)

    // 5. Mendeley 50-Image Local Quality Gate Benchmark
    val mendeleyDir = File(root, "datasets/raw/mendeley_bd_prescriptions/extracted/Dataset/images")
    val mendeleyImages = mendeleyDir.listFiles { f ->
        f.isFile && (f.extension.equals("jpg", true) || f.extension.equals("jpeg", true) || f.extension.equals("png", true))
    }?.sortedBy { it.name }?.take(50).orEmpty()

    var mendeleyAcceptable = 0
    var mendeleyRejected = 0
    for (imgFile in mendeleyImages) {
        val grid = loadLumaGrid(imgFile) ?: continue
        when (ImageQualityAnalyzer.evaluateLumaGrid(grid.first, grid.second, grid.third)) {
            is ImageQualityOutcome.Acceptable -> mendeleyAcceptable++
            is ImageQualityOutcome.Rejected -> mendeleyRejected++
        }
    }

    // 6. Optional Live Gemini 2.5 Flash Schema Validation (runs when GOOGLE_API_KEY is present)
    val liveExtractor = GoogleGenAiPrescriptionExtractor()
    var liveSummary = "Skipped (set GOOGLE_API_KEY env var to execute live Gemini 2.5 Flash vision pass on Mendeley samples)."
    if (liveExtractor.isLiveConfigured && mendeleyImages.isNotEmpty()) {
        val sampleCount = minOf(5, mendeleyImages.size)
        var validJsonCount = 0
        var totalLinesExtracted = 0
        for (img in mendeleyImages.take(sampleCount)) {
            val bytes = encodeResizedJpeg(img) ?: continue
            val res = runCatching { liveExtractor.extract(bytes, "image/jpeg", isStripMode = false) }
            res.onSuccess { ext ->
                validJsonCount++
                val report = coordinator.verifyExtraction(ext)
                totalLinesExtracted += report.lines.size
            }
        }
        liveSummary = "Live Gemini 2.5 Flash schema validity: $validJsonCount/$sampleCount (${totalLinesExtracted} extracted lines)."
    }

    val reportText = buildString {
        appendLine("# MedBhasha Engineering Evaluation Report")
        appendLine()
        appendLine("- Generated at: `${Instant.now()}`")
        appendLine("- Offline Database (`medbhasha_v1.db`): **${stats.brandCount}** Bangladeshi brands, **${stats.genericCount}** generics, **${stats.interactionCount}** BD-linked DDInter interaction rules.")
        appendLine()
        appendLine("## 1. Real RxHandBD Test Dataset Brand Resolution")
        appendLine("- Total RxHandBD test word labels inspected: **${rxLabels.size}**")
        appendLine("- Ground-truth brands matched in `medbhasha_v1.db` catalog: **$inCatalogCount**")
        appendLine("- Clean OCR auto-verified precision: **${String.format("%.2f%%", cleanPrecision)}** ($autoVerifiedCorrect correct, $autoVerifiedWrongSalt wrong salt, $safeAbstentions safe abstentions)")
        appendLine("- Unsafe False-Positive Rate (clean): **${String.format("%.2f%%", unsafeRateClean)}**")
        appendLine("- Handwriting-Perturbed (simulated OCR typo) precision: **${String.format("%.2f%%", perturbedPrecision)}** ($perturbedCorrect correct, $perturbedWrongSalt wrong salt, $perturbedAbstentions safe abstentions)")
        appendLine()
        appendLine("## 2. Mandatory `< 0.85` Confidence Gatekeeper")
        appendLine("- Low-confidence samples blocked & routed to Pharmacist Confirmation: **$lowConfBlocked / ${lowConfSamples.size} (${String.format("%.1f%%", lowConfBlocked * 100.0 / lowConfSamples.size)})**")
        appendLine()
        appendLine("## 3. Multi-Doctor Duplicate Ingredient & DDInter Recall")
        appendLine("- Clinical pairs verified: **$safetyPairsDetected / $safetyPairsChecked (${String.format("%.1f%%", safetyRecallPct)})**")
        appendLine()
        appendLine("## 4. Prescription vs. Pharmacy Strip Reconciliation")
        appendLine("- Match + Wrong-Strength + Wrong-Generic checks passed: **$stripPassed**")
        appendLine()
        appendLine("## 5. Mendeley BD Prescription 50-Image Quality Pre-Check")
        appendLine("- Images evaluated: **${mendeleyImages.size}** (Acceptable: **$mendeleyAcceptable**, Locally flagged blurry/glare: **$mendeleyRejected**)")
        appendLine()
        appendLine("## 6. Live Gemini 2.5 Flash Multimodal Pipeline")
        appendLine("- $liveSummary")
    }

    val reportFile = File(root, "benchmark/BENCHMARK_REPORT.md")
    reportFile.writeText(reportText, Charsets.UTF_8)
    println()
    println(reportText)
    println("Saved report to: ${reportFile.absolutePath}")
}

private fun perturbBrandTypo(brand: String): String {
    if (brand.length < 5) return brand
    val vowels = setOf('a', 'e', 'i', 'o', 'u', 'A', 'E', 'I', 'O', 'U')
    for (i in 1 until brand.length - 1) {
        if (brand[i] in vowels) {
            return brand.removeRange(i, i + 1)
        }
    }
    return brand.removeRange(brand.length / 2, brand.length / 2 + 1)
}

private fun loadLumaGrid(file: File): Triple<IntArray, Int, Int>? = runCatching {
    val img = ImageIO.read(file) ?: return null
    val w = minOf(128, img.width)
    val h = minOf(128, img.height)
    val luma = IntArray(w * h)
    for (y in 0 until h) {
        val sy = (y * img.height) / h
        for (x in 0 until w) {
            val sx = (x * img.width) / w
            val rgb = img.getRGB(sx, sy)
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val b = rgb and 0xFF
            luma[y * w + x] = (r * 299 + g * 587 + b * 114) / 1000
        }
    }
    Triple(luma, w, h)
}.getOrNull()

private fun encodeResizedJpeg(file: File): ByteArray? = runCatching {
    val orig = ImageIO.read(file) ?: return null
    val scale = minOf(1.0, 1280.0 / maxOf(orig.width, orig.height))
    val w = (orig.width * scale).roundToInt().coerceAtLeast(1)
    val h = (orig.height * scale).roundToInt().coerceAtLeast(1)
    val resized = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val g = resized.createGraphics()
    g.drawImage(orig, 0, 0, w, h, null)
    g.dispose()
    val out = ByteArrayOutputStream()
    ImageIO.write(resized, "jpg", out)
    out.toByteArray()
}.getOrNull()

private fun resolveProjectRoot(): File {
    var dir = File(System.getProperty("user.dir")).absoluteFile
    repeat(4) {
        if (File(dir, "settings.gradle.kts").exists()) return dir
        dir = dir.parentFile ?: return dir
    }
    return File(System.getProperty("user.dir")).absoluteFile
}
