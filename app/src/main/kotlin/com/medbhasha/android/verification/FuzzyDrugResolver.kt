package com.medbhasha.android.verification

import com.medbhasha.android.data.MedBhashaRepository
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ExtractedMedicineLine
import com.medbhasha.android.domain.LasaCandidate
import com.medbhasha.android.domain.ResolutionOutcome
import com.medbhasha.android.domain.StripCheckResult
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic Fuzzy Brand Resolver & Pharmacy Strip Reconciler.
 * Strictly enforces:
 * - Confidence Gatekeeper (< 0.85 -> PharmacistConfirmationRequired)
 * - LASA Collision Guard (margin < 0.10 between distinct generic salts -> PharmacistConfirmationRequired)
 * - Zero LLM guessing: executes 100% locally against medbhasha_v1.db
 */
class FuzzyDrugResolver(
    private val repository: MedBhashaRepository,
) {
    companion object {
        const val MIN_VISION_CONFIDENCE = 0.85
        const val MIN_LASA_MARGIN = 0.10
        const val MIN_VERIFIED_MATCH_SCORE = 0.78
    }

    fun resolve(line: ExtractedMedicineLine): ResolutionOutcome {
        val allBrands = repository.getAllBrands()
        val queryRaw = line.suspectedBrandName.ifBlank { line.rawHandwrittenText }.trim()
        val scored = rankCandidates(
            queryRaw = queryRaw,
            strengthHint = line.strength.ifBlank { line.rawHandwrittenText },
            formHint = line.dosageForm.ifBlank { line.rawHandwrittenText },
            catalog = allBrands,
        )

        val topCandidates = scored.take(4)

        // RULE 2A: Strict Confidence Gatekeeper (< 0.85 NEVER auto-schedules)
        if (line.visionConfidence < MIN_VISION_CONFIDENCE) {
            val pctBn = BanglaClinicalStrings.toBanglaDigits("${(line.visionConfidence * 100).toInt()}%")
            return ResolutionOutcome.PharmacistConfirmationRequired(
                reasonBangla = "${BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_BN} (নিশ্চয়তা $pctBn — ৮৫%-এর কম)।",
                reasonEnglish = "${BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_EN} (Confidence ${(line.visionConfidence * 100).toInt()}% < 85%).",
                isLasaCollision = false,
                isLowConfidence = true,
                visionConfidence = line.visionConfidence,
                candidates = topCandidates,
            )
        }

        if (scored.isEmpty() || scored.first().score < MIN_VERIFIED_MATCH_SCORE) {
            return ResolutionOutcome.PharmacistConfirmationRequired(
                reasonBangla = "${BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_BN} (ডাটাবেজে নিশ্চিত মিল পাওয়া যায়নি)।",
                reasonEnglish = "${BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_EN} (No confident brand match in local BD catalog).",
                isLasaCollision = false,
                isLowConfidence = true,
                visionConfidence = line.visionConfidence,
                candidates = topCandidates,
            )
        }

        val best = scored.first()

        // Exact normalized brand name match with clear strength resolution bypasses LASA only if no other generic has exact same normalized name
        val runnerUpDistinctGeneric = scored.firstOrNull { it.brand.genericId != best.brand.genericId }
        if (runnerUpDistinctGeneric != null) {
            val margin = best.score - runnerUpDistinctGeneric.score
            val exactNormQuery = BanglaClinicalStrings.normalizeFullName(queryRaw)
            val isExactBrandHit = best.brand.normalizedName == exactNormQuery &&
                runnerUpDistinctGeneric.brand.normalizedName != exactNormQuery

            // RULE 2B: LASA Ambiguity Guard across distinct generic salts (margin < 0.10 or phonetic sound-alike >= 0.82)
            val qStrength = BanglaClinicalStrings.normalizeStrength(line.strength.ifBlank { line.rawHandwrittenText })
            val bestStrength = BanglaClinicalStrings.normalizeStrength(best.brand.strength)
            val runnerStrength = BanglaClinicalStrings.normalizeStrength(runnerUpDistinctGeneric.brand.strength)
            val disambiguatedByStrength = qStrength.isNotEmpty() &&
                bestStrength == qStrength &&
                runnerStrength != qStrength

            val queryPhonetic = phoneticSkeleton(exactNormQuery)
            val runnerUpPhonetic = phoneticSkeleton(runnerUpDistinctGeneric.brand.normalizedName)
            val phoneticCollision = !disambiguatedByStrength &&
                queryPhonetic.length >= 3 &&
                runnerUpPhonetic.length >= 3 &&
                combinedStringSimilarity(queryPhonetic, runnerUpPhonetic) >= 0.82

            if (!isExactBrandHit && (margin < MIN_LASA_MARGIN || phoneticCollision)) {
                return ResolutionOutcome.PharmacistConfirmationRequired(
                    reasonBangla = "${BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_BN} — কাছাকাছি নামের দুটি ভিন্ন ওষুধ পাওয়া গেছে: ${best.brand.brandName} (${best.brand.generic.genericName}) বনাম ${runnerUpDistinctGeneric.brand.brandName} (${runnerUpDistinctGeneric.brand.generic.genericName})।",
                    reasonEnglish = "LASA (Look-Alike/Sound-Alike) collision detected between ${best.brand.brandName} (${best.brand.generic.genericName}) and ${runnerUpDistinctGeneric.brand.brandName} (${runnerUpDistinctGeneric.brand.generic.genericName}). Pharmacist confirmation required.",
                    isLasaCollision = true,
                    isLowConfidence = false,
                    visionConfidence = line.visionConfidence,
                    candidates = listOf(best, runnerUpDistinctGeneric) +
                        topCandidates.filter { it.brand.brandId != best.brand.brandId && it.brand.brandId != runnerUpDistinctGeneric.brand.brandId }.take(2),
                )
            }
        }

        return ResolutionOutcome.Verified(
            brand = best.brand,
            matchScore = best.score,
            visionConfidence = line.visionConfidence,
        )
    }

    /**
     * Reconciles a prescribed medicine against a scanned pharmacy foil strip.
     * - Same generic salt & same strength -> Matched (notes if valid generic brand equivalent)
     * - Different generic salt OR different strength -> Mismatch (RED ALERT)
     * - Low confidence or LASA collision -> UncertainRequirePharmacist
     */
    fun reconcilePrescriptionVsStrip(
        prescribed: BdBrandRecord,
        stripLine: ExtractedMedicineLine,
    ): StripCheckResult {
        val stripResolution = resolve(stripLine)
        return when (stripResolution) {
            is ResolutionOutcome.PharmacistConfirmationRequired -> {
                StripCheckResult.UncertainRequirePharmacist(
                    prescribedBrand = prescribed,
                    rawStripText = stripLine.rawHandwrittenText.ifBlank { stripLine.suspectedBrandName },
                    reasonBangla = stripResolution.reasonBangla,
                    reasonEnglish = stripResolution.reasonEnglish,
                    candidates = stripResolution.candidates,
                )
            }
            is ResolutionOutcome.Verified -> {
                val scanned = stripResolution.brand
                val sameGeneric = prescribed.genericId == scanned.genericId ||
                    prescribed.generic.saltComponents.toSet() == scanned.generic.saltComponents.toSet()

                val prescribedStrengthNorm = BanglaClinicalStrings.normalizeStrength(prescribed.strength)
                val scannedStrengthFromLine = BanglaClinicalStrings.normalizeStrength(
                    stripLine.strength.ifBlank { stripLine.rawHandwrittenText },
                )
                val effectiveScannedStrength = scannedStrengthFromLine.ifBlank {
                    BanglaClinicalStrings.normalizeStrength(scanned.strength)
                }
                val sameStrength = prescribedStrengthNorm.isEmpty() ||
                    effectiveScannedStrength.isEmpty() ||
                    prescribedStrengthNorm == effectiveScannedStrength

                when {
                    !sameGeneric -> {
                        StripCheckResult.Mismatch(
                            prescribedBrand = prescribed,
                            scannedBrand = scanned,
                            scannedRawText = stripLine.rawHandwrittenText,
                            isStrengthMismatch = false,
                            isGenericMismatch = true,
                            banglaMessage = "সতর্কতা! ভুল ওষুধ দেওয়া হয়েছে! প্রেসক্রিপশনে আছে ${prescribed.brandName} (${prescribed.generic.genericName} ${prescribed.strength}), কিন্তু স্ট্রিপে আছে ${scanned.brandName} (${scanned.generic.genericName} ${scanned.strength})। এই ওষুধটি খাবেন না—ফার্মেসিতে ফেরত নিয়ে যাচাই করুন।",
                            englishMessage = "MISMATCH — WRONG MEDICINE! Prescribed ${prescribed.brandName} (${prescribed.generic.genericName} ${prescribed.strength}), but foil strip is ${scanned.brandName} (${scanned.generic.genericName} ${scanned.strength}). Do NOT take; verify with pharmacy.",
                        )
                    }
                    !sameStrength -> {
                        val shownScannedStrength = stripLine.strength.ifBlank { scanned.strength }
                        StripCheckResult.Mismatch(
                            prescribedBrand = prescribed,
                            scannedBrand = scanned,
                            scannedRawText = stripLine.rawHandwrittenText,
                            isStrengthMismatch = true,
                            isGenericMismatch = false,
                            banglaMessage = "সতর্কতা! ওষুধের মাত্রা (Strength) মিলছে না! প্রেসক্রিপশনে আছে ${prescribed.brandName} ${prescribed.strength}, কিন্তু স্ট্রিপে আছে ${scanned.brandName} $shownScannedStrength। খাওয়ার আগে অবশ্যই ফার্মাসিস্টকে দেখান।",
                            englishMessage = "STRENGTH MISMATCH! Prescribed ${prescribed.brandName} ${prescribed.strength}, but foil strip reads ${scanned.brandName} $shownScannedStrength. Do NOT take until verified by a pharmacist.",
                        )
                    }
                    else -> {
                        val isEquivalentOtherBrand = !prescribed.brandName.equals(scanned.brandName, ignoreCase = true)
                        val msgBn = if (isEquivalentOtherBrand) {
                            "মিল পাওয়া গেছে (সমতুল্য জেনেরিক ব্র্যান্ড)! প্রেসক্রিপশনের ${prescribed.brandName} ${prescribed.strength} এবং আপনার স্ট্রিপের ${scanned.brandName} ${scanned.strength}—দুটির মূল উপাদান একই (${prescribed.generic.genericName} ${prescribed.strength})।"
                        } else {
                            "সঠিক ওষুধ মিলেছে! প্রেসক্রিপশন ও স্ট্রিপ দুটিই ${prescribed.brandName} ${prescribed.strength} (${prescribed.generic.genericName})।"
                        }
                        val msgEn = if (isEquivalentOtherBrand) {
                            "MATCHED (Equivalent Generic Brand): ${scanned.brandName} ${scanned.strength} contains the exact same active salt and strength as prescribed ${prescribed.brandName} (${prescribed.generic.genericName} ${prescribed.strength})."
                        } else {
                            "EXACT MATCH: Foil strip matches prescribed ${prescribed.brandName} ${prescribed.strength} (${prescribed.generic.genericName})."
                        }
                        StripCheckResult.Matched(
                            prescribedBrand = prescribed,
                            scannedBrand = scanned,
                            isGenericEquivalentBrand = isEquivalentOtherBrand,
                            banglaMessage = msgBn,
                            englishMessage = msgEn,
                        )
                    }
                }
            }
        }
    }

    private fun rankCandidates(
        queryRaw: String,
        strengthHint: String,
        formHint: String,
        catalog: List<BdBrandRecord>,
    ): List<LasaCandidate> {
        val qFull = BanglaClinicalStrings.normalizeFullName(queryRaw)
        val qClean = BanglaClinicalStrings.normalizeBrandQuery(queryRaw).ifBlank { qFull }
        if (qFull.isBlank() && qClean.isBlank()) return emptyList()

        val qStrength = BanglaClinicalStrings.normalizeStrength(
            strengthHint.ifBlank { queryRaw },
        )
        val qFormLower = formHint.lowercase()

        return catalog.map { brand ->
            val brandNorm = brand.normalizedName
            val brandClean = BanglaClinicalStrings.normalizeBrandQuery(brand.brandName).ifBlank { brandNorm }

            // Compute full normalized similarity, stripped similarity, and phonetic sound-alike similarity
            val simFull = combinedStringSimilarity(qFull, brandNorm)
            val simClean = combinedStringSimilarity(qClean, brandClean)
            val simPhonetic = combinedStringSimilarity(phoneticSkeleton(qFull), phoneticSkeleton(brandNorm))
            var score = max(max(simFull, simClean), (simFull * 0.45) + (simPhonetic * 0.55))

            // Token-level boost for multi-word brands like "Npa Ext" -> "Napa Extend"
            val qTokens = extractWordTokens(queryRaw)
            val bTokens = extractWordTokens(brand.brandName)
            if (qTokens.size >= 2 && bTokens.size >= 2) {
                val tokenPairSim = bTokens.indices.map { i ->
                    if (i < qTokens.size) {
                        val qt = qTokens[i]
                        val bt = bTokens[i]
                        if (bt.startsWith(qt) && qt.length >= 3) {
                            0.94
                        } else {
                            combinedStringSimilarity(qt, bt)
                        }
                    } else 0.5
                }.average()
                score = max(score, tokenPairSim)
            } else if (bTokens.size == 2 && qTokens.size == 1 && bTokens[0].startsWith(qTokens[0]) && qTokens[0].length >= 4) {
                score = max(score, 0.72)
            }

            // Strength match bonus / mismatch penalty
            val brandStrengthNorm = BanglaClinicalStrings.normalizeStrength(brand.strength)
            if (qStrength.isNotEmpty() && brandStrengthNorm.isNotEmpty()) {
                if (qStrength == brandStrengthNorm || brandStrengthNorm.startsWith(qStrength)) {
                    score += 0.08
                } else {
                    score -= 0.06
                }
            }

            // Dosage form hint bonus
            if (qFormLower.isNotBlank()) {
                val bForm = brand.dosageForm.lowercase()
                val formMatches = (qFormLower.contains("tab") && bForm.contains("tab")) ||
                    (qFormLower.contains("cap") && bForm.contains("cap")) ||
                    (qFormLower.contains("inhal") && bForm.contains("inhal")) ||
                    (qFormLower.contains("syp") && bForm.contains("syp"))
                if (formMatches) score += 0.02
            }

            LasaCandidate(brand = brand, score = score.coerceIn(0.0, 1.0))
        }
            .filter { it.score >= 0.45 }
            .sortedWith(
                compareByDescending<LasaCandidate> { it.score }
                    .thenBy { it.brand.brandName.length },
            )
    }

    /**
     * Phonetic sound-alike skeleton tailored for pharmaceutical LASA detection
     * (e.g. Losek / Losec / Lasix -> lsk / lsk / lsks; Celebrex / Celexa).
     */
    private fun phoneticSkeleton(norm: String): String {
        if (norm.isEmpty()) return ""
        val mapped = norm
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("ce", "se")
            .replace("ci", "si")
            .replace("cy", "si")
            .replace("x", "ks")
            .replace("c", "k")
            .replace("q", "k")
            .replace("z", "s")
            .replace("v", "f")
            .replace("w", "v")
        val sb = StringBuilder()
        var prev = '\u0000'
        for ((idx, ch) in mapped.withIndex()) {
            val isVowel = ch in "aeiouy"
            if (idx == 0 || !isVowel) {
                if (ch != prev) {
                    sb.append(ch)
                    prev = ch
                }
            }
        }
        return sb.toString()
    }

    private fun extractWordTokens(text: String): List<String> =
        BanglaClinicalStrings.fromBanglaDigits(text)
            .lowercase()
            .replace(Regex("""\d+(\.\d+)?\s*(mg|mcg|gm|g|ml|iu|%)"""), " ")
            .replace(Regex("""\b(tab|tablet|cap|capsule|syp|syrup|inj)\b"""), " ")
            .split(Regex("""[^a-z]+"""))
            .filter { it.length >= 2 }

    private fun combinedStringSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val jw = jaroWinkler(a, b)
        val lev = normalizedLevenshtein(a, b)
        return (jw * 0.55) + (lev * 0.45)
    }

    private fun normalizedLevenshtein(a: String, b: String): Double {
        val m = a.length
        val n = b.length
        if (m == 0 && n == 0) return 1.0
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prevDiag = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(
                    min(dp[j] + 1, dp[j - 1] + 1),
                    prevDiag + cost,
                )
                prevDiag = temp
            }
        }
        val dist = dp[n]
        return 1.0 - (dist.toDouble() / max(m, n).toDouble())
    }

    private fun jaroWinkler(s1: String, s2: String): Double {
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0 || len2 == 0) return 0.0
        if (s1 == s2) return 1.0

        val matchDist = max(0, max(len1, len2) / 2 - 1)
        val s1Matches = BooleanArray(len1)
        val s2Matches = BooleanArray(len2)

        var matches = 0
        for (i in 0 until len1) {
            val start = max(0, i - matchDist)
            val end = min(i + matchDist + 1, len2)
            for (j in start until end) {
                if (s2Matches[j] || s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0

        var t = 0.0
        var k = 0
        for (i in 0 until len1) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) t += 1.0
            k++
        }
        t /= 2.0

        val m = matches.toDouble()
        val jaro = ((m / len1) + (m / len2) + ((m - t) / m)) / 3.0

        var prefix = 0
        val maxPrefix = min(4, min(len1, len2))
        for (i in 0 until maxPrefix) {
            if (s1[i] == s2[i]) prefix++ else break
        }
        return jaro + (prefix * 0.1 * (1.0 - jaro))
    }
}
