package com.medbhasha.android.verification

import com.medbhasha.android.data.MedBhashaRepository
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.ExtractedMedicineLine
import com.medbhasha.android.domain.MedicationScheduleItem
import com.medbhasha.android.domain.PrescriptionExtractionResult
import com.medbhasha.android.domain.ResolutionOutcome
import com.medbhasha.android.domain.StripCheckResult
import com.medbhasha.android.domain.VerificationReport
import com.medbhasha.android.domain.VerifiedLineItem
import com.medbhasha.android.voice.BanglaVoiceScriptBuilder
import java.util.UUID

/**
 * Deterministic coordinator combining FuzzyDrugResolver, InteractionChecker,
 * BanglaVoiceScriptBuilder, and MedBhashaRepository.
 */
class MedBhashaCoordinator(
    private val repository: MedBhashaRepository,
) {
    val resolver = FuzzyDrugResolver(repository)
    val interactionChecker = InteractionChecker(repository)

    fun verifyExtraction(
        extraction: PrescriptionExtractionResult,
        sourceLabel: String,
        existingPillboxSchedules: List<MedicationScheduleItem> = repository.getActiveSchedules(),
    ): VerificationReport {
        val verifiedItems = extraction.lines.mapIndexed { idx, line ->
            val dosage = BanglaClinicalStrings.parseBangladeshiDosage(
                dosePatternRaw = line.dosePattern,
                mealRaw = line.mealInstructionRaw,
                durationRaw = line.durationRaw,
            )
            val outcome = resolver.resolve(line)
            val bnScript = BanglaVoiceScriptBuilder.buildOutcomeScriptBangla(outcome, dosage)
            val enScript = BanglaVoiceScriptBuilder.buildOutcomeScriptEnglish(outcome, dosage)

            VerifiedLineItem(
                id = "${idx}_${UUID.randomUUID().toString().take(8)}",
                extractedLine = line,
                parsedDosage = dosage,
                outcome = outcome,
                banglaVoiceScript = bnScript,
                englishVoiceScript = enScript,
            )
        }

        val alerts = computeSafetyAlerts(verifiedItems, existingPillboxSchedules)
        val verifiedCount = verifiedItems.count { it.canAutoSchedule }
        val pharmacistCount = verifiedItems.size - verifiedCount

        return VerificationReport(
            sourceLabel = sourceLabel,
            doctorNote = extraction.doctorOrClinicNote,
            items = verifiedItems,
            safetyAlerts = alerts,
            verifiedCount = verifiedCount,
            pharmacistRequiredCount = pharmacistCount,
        )
    }

    fun computeSafetyAlerts(
        scannedItems: List<VerifiedLineItem>,
        existingPillboxSchedules: List<MedicationScheduleItem> = repository.getActiveSchedules(),
    ): List<ClinicalSafetyAlert> {
        val scannedBrands = scannedItems.mapNotNull { it.activeBrand }
        val pillboxBrands = existingPillboxSchedules.mapNotNull { schedule ->
            val generic = repository.findGenericById(schedule.genericId) ?: return@mapNotNull null
            BdBrandRecord(
                brandId = -schedule.id,
                brandName = schedule.brandName,
                normalizedName = BanglaClinicalStrings.normalizeFullName(schedule.brandName),
                dosageForm = schedule.dosageForm,
                strength = schedule.strength,
                manufacturer = "Active Pillbox",
                genericId = schedule.genericId,
                unitPriceBdt = 0.0,
                generic = generic,
            )
        }

        val exposures = buildList {
            for (item in scannedItems) {
                val brand = item.activeBrand ?: continue
                add(
                    DailyDoseExposure(
                        brand = brand,
                        morningQty = item.parsedDosage.morning,
                        noonQty = item.parsedDosage.noon,
                        nightQty = item.parsedDosage.night,
                    ),
                )
            }
            for (schedule in existingPillboxSchedules) {
                val generic = repository.findGenericById(schedule.genericId) ?: continue
                add(
                    DailyDoseExposure(
                        brand = BdBrandRecord(
                            brandId = -schedule.id,
                            brandName = schedule.brandName,
                            normalizedName = BanglaClinicalStrings.normalizeFullName(schedule.brandName),
                            dosageForm = schedule.dosageForm,
                            strength = schedule.strength,
                            manufacturer = "Active Pillbox",
                            genericId = schedule.genericId,
                            unitPriceBdt = 0.0,
                            generic = generic,
                        ),
                        morningQty = schedule.morningQty,
                        noonQty = schedule.noonQty,
                        nightQty = schedule.nightQty,
                    ),
                )
            }
        }

        val pairAlerts = interactionChecker.analyzeBrands(scannedBrands + pillboxBrands)
        val overdoseAlerts = interactionChecker.analyzeDailyMaxDoses(exposures)
        return (overdoseAlerts + pairAlerts).sortedByDescending { it.severity.rank }
    }

    fun checkInteractionsForSelectedBrands(brands: List<BdBrandRecord>): List<ClinicalSafetyAlert> =
        interactionChecker.analyzeBrands(brands)

    fun checkPillboxSafety(schedules: List<MedicationScheduleItem>): List<ClinicalSafetyAlert> {
        val brands = schedules.mapNotNull { schedule ->
            val generic = repository.findGenericById(schedule.genericId) ?: return@mapNotNull null
            BdBrandRecord(
                brandId = schedule.id,
                brandName = schedule.brandName,
                normalizedName = BanglaClinicalStrings.normalizeFullName(schedule.brandName),
                dosageForm = schedule.dosageForm,
                strength = schedule.strength,
                manufacturer = "Pillbox",
                genericId = schedule.genericId,
                unitPriceBdt = 0.0,
                generic = generic,
            )
        }
        val exposures = schedules.mapNotNull { schedule ->
            val generic = repository.findGenericById(schedule.genericId) ?: return@mapNotNull null
            DailyDoseExposure(
                brand = BdBrandRecord(
                    brandId = schedule.id,
                    brandName = schedule.brandName,
                    normalizedName = BanglaClinicalStrings.normalizeFullName(schedule.brandName),
                    dosageForm = schedule.dosageForm,
                    strength = schedule.strength,
                    manufacturer = "Pillbox",
                    genericId = schedule.genericId,
                    unitPriceBdt = 0.0,
                    generic = generic,
                ),
                morningQty = schedule.morningQty,
                noonQty = schedule.noonQty,
                nightQty = schedule.nightQty,
            )
        }
        val pairAlerts = interactionChecker.analyzeBrands(brands)
        val overdoseAlerts = interactionChecker.analyzeDailyMaxDoses(exposures)
        return (overdoseAlerts + pairAlerts).sortedByDescending { it.severity.rank }
    }

    fun reconcileStrip(
        prescribed: BdBrandRecord,
        stripLine: ExtractedMedicineLine,
    ): StripCheckResult = resolver.reconcilePrescriptionVsStrip(prescribed, stripLine)

    /**
     * Parses a manual prescription text input (multi-line supported) into structured lines
     * with high confidence (0.95) for deterministic local verification.
     */
    fun parseManualPrescriptionText(rawInput: String): PrescriptionExtractionResult {
        val rawLines = rawInput.lines().map { it.trim() }.filter { it.isNotBlank() }
        val parsed = rawLines.map { lineText ->
            val normalizedDigits = BanglaClinicalStrings.fromBanglaDigits(lineText)
            val doseMatch = Regex("""(\d+\+\d+\+\d+|\b(?:OD|BD|TDS|TID|HS|SOS)\b)""", RegexOption.IGNORE_CASE)
                .find(normalizedDigits)
            val strengthMatch = Regex("""(\d+(?:\.\d+)?(?:\+\d+(?:\.\d+)?)?\s*(?:mg|mcg|gm|g|ml|iu|%))""", RegexOption.IGNORE_CASE)
                .find(normalizedDigits)
            val durationMatch = Regex("""(\d+\s*(?:days?|weeks?|months?|দিন|সপ্তাহ|মাস)|চলবে|continue)""", RegexOption.IGNORE_CASE)
                .find(normalizedDigits)
            val mealRaw = when {
                lineText.contains("আগে") || lineText.contains("before", ignoreCase = true) || lineText.contains("খালি পেটে") -> "খাবার আগে"
                lineText.contains("সাথে") || lineText.contains("with meal", ignoreCase = true) -> "খাবারের সাথে"
                lineText.contains("পরে") || lineText.contains("after", ignoreCase = true) -> "খাবার পরে"
                else -> ""
            }

            var brandCandidate = normalizedDigits
            doseMatch?.let { brandCandidate = brandCandidate.replace(it.value, " ") }
            strengthMatch?.let { brandCandidate = brandCandidate.replace(it.value, " ") }
            durationMatch?.let { brandCandidate = brandCandidate.replace(it.value, " ") }
            brandCandidate = brandCandidate
                .replace(Regex("""(খাবার আগে|খাবার পরে|খাবারের সাথে|খালি পেটে|before meal|after meal|with meal|চলবে)""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""^\s*(tab\.?|cap\.?|syp\.?|inj\.?|rx\.?)\s*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""[,\-–—]+"""), " ")
                .trim()

            ExtractedMedicineLine(
                rawHandwrittenText = lineText,
                suspectedBrandName = brandCandidate.ifBlank { lineText },
                strength = strengthMatch?.value?.replace(" ", "").orEmpty(),
                dosePattern = doseMatch?.value ?: "1+0+1",
                mealInstructionRaw = mealRaw,
                durationRaw = durationMatch?.value.orEmpty(),
                visionConfidence = 0.95,
            )
        }
        return PrescriptionExtractionResult(
            documentType = "PRESCRIPTION",
            doctorOrClinicNote = "Manual / Offline Verification",
            lines = parsed,
        )
    }
}
