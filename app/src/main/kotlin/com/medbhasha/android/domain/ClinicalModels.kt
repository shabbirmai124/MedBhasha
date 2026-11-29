package com.medbhasha.android.domain

import kotlinx.serialization.Serializable

enum class AppLanguage {
    BILINGUAL,
    BANGLA,
    ENGLISH,
}

enum class MealInstruction {
    BEFORE_MEAL,
    AFTER_MEAL,
    WITH_MEAL,
    ANYTIME,
}

enum class DoseSlot(
    val titleBangla: String,
    val titleEnglish: String,
    val timeBangla: String,
    val timeEnglish: String,
    val defaultHour: Int,
    val defaultMinute: Int,
) {
    MORNING("সকাল", "Morning", "সকাল ৮:০০", "08:00 AM", 8, 0),
    NOON("দুপুর", "Noon", "দুপুর ১:৩০", "01:30 PM", 13, 30),
    NIGHT("রাত", "Night", "রাত ৯:০০", "09:00 PM", 21, 0),
}

enum class InteractionSeverity(val rank: Int) {
    CONTRAINDICATED(3),
    MAJOR(2),
    MODERATE(1),
}

enum class AlertType {
    DUPLICATE_ACTIVE_INGREDIENT,
    DRUG_DRUG_INTERACTION,
    SAME_THERAPEUTIC_CLASS,
    DAILY_MAX_DOSE_EXCEEDED,
}

@Serializable
data class ExtractedMedicineLine(
    val rawHandwrittenText: String,
    val dosageForm: String = "",
    val suspectedBrandName: String,
    val suspectedGenericName: String = "",
    val strength: String = "",
    val dosePattern: String = "1+0+1",
    val mealInstructionRaw: String = "",
    val durationRaw: String = "",
    val visionConfidence: Double = 0.0,
)

@Serializable
data class PrescriptionExtractionResult(
    val documentType: String = "PRESCRIPTION",
    val doctorOrClinicNote: String = "",
    val lines: List<ExtractedMedicineLine> = emptyList(),
)

data class ParsedDosage(
    val morning: Int,
    val noon: Int,
    val night: Int,
    val mealInstruction: MealInstruction,
    val durationDays: Int?,
    val isContinuous: Boolean,
    val normalizedPattern: String,
)

data class GenericSaltRecord(
    val genericId: String,
    val genericName: String,
    val saltComponents: List<String>,
    val drugClass: String,
    val banglaPurpose: String,
    val banglaWarning: String,
    val englishPurpose: String,
    val maxDailyMg: Int = 0,
)

data class BdBrandRecord(
    val brandId: Long,
    val brandName: String,
    val normalizedName: String,
    val dosageForm: String,
    val strength: String,
    val manufacturer: String,
    val genericId: String,
    val unitPriceBdt: Double,
    val generic: GenericSaltRecord,
)

data class DrugInteractionRecord(
    val interactionId: Long,
    val genericAId: String,
    val genericBId: String,
    val severity: InteractionSeverity,
    val banglaWarning: String,
    val englishWarning: String,
    val mechanism: String,
)

data class LasaCandidate(
    val brand: BdBrandRecord,
    val score: Double,
)

sealed interface ResolutionOutcome {
    data class Verified(
        val brand: BdBrandRecord,
        val matchScore: Double,
        val visionConfidence: Double,
        val resolvedViaGenericFallback: Boolean = false,
    ) : ResolutionOutcome

    data class PharmacistConfirmationRequired(
        val reasonBangla: String,
        val reasonEnglish: String,
        val isLasaCollision: Boolean,
        val isLowConfidence: Boolean,
        val visionConfidence: Double,
        val candidates: List<LasaCandidate>,
    ) : ResolutionOutcome
}

data class ClinicalSafetyAlert(
    val alertType: AlertType,
    val severity: InteractionSeverity,
    val drugAName: String,
    val drugBName: String,
    val sharedSaltOrClass: String,
    val banglaMessage: String,
    val englishMessage: String,
)

sealed interface StripCheckResult {
    data class Matched(
        val prescribedBrand: BdBrandRecord,
        val scannedBrand: BdBrandRecord,
        val isGenericEquivalentBrand: Boolean,
        val banglaMessage: String,
        val englishMessage: String,
    ) : StripCheckResult

    data class Mismatch(
        val prescribedBrand: BdBrandRecord,
        val scannedBrand: BdBrandRecord?,
        val scannedRawText: String,
        val isStrengthMismatch: Boolean,
        val isGenericMismatch: Boolean,
        val banglaMessage: String,
        val englishMessage: String,
    ) : StripCheckResult

    data class UncertainRequirePharmacist(
        val prescribedBrand: BdBrandRecord,
        val rawStripText: String,
        val reasonBangla: String,
        val reasonEnglish: String,
        val candidates: List<LasaCandidate>,
    ) : StripCheckResult
}

data class VerifiedLineItem(
    val id: String,
    val extractedLine: ExtractedMedicineLine,
    val parsedDosage: ParsedDosage,
    val outcome: ResolutionOutcome,
    val banglaVoiceScript: String,
    val englishVoiceScript: String,
    val confirmedBrandOverride: BdBrandRecord? = null,
    val addedToPillbox: Boolean = false,
) {
    val activeBrand: BdBrandRecord?
        get() = confirmedBrandOverride ?: (outcome as? ResolutionOutcome.Verified)?.brand

    val canAutoSchedule: Boolean
        get() = outcome is ResolutionOutcome.Verified || confirmedBrandOverride != null
}

data class VerificationReport(
    val sourceLabel: String,
    val doctorNote: String,
    val items: List<VerifiedLineItem>,
    val safetyAlerts: List<ClinicalSafetyAlert>,
    val verifiedCount: Int,
    val pharmacistRequiredCount: Int,
)

data class MedicationScheduleItem(
    val id: Long,
    val brandName: String,
    val genericId: String,
    val genericName: String,
    val strength: String,
    val dosageForm: String,
    val morningQty: Int,
    val noonQty: Int,
    val nightQty: Int,
    val mealInstruction: MealInstruction,
    val durationDays: Int?,
    val isContinuous: Boolean,
    val banglaTtsScript: String,
    val englishScript: String,
    val isPharmacistVerified: Boolean,
    val createdAtEpochMs: Long,
    val isActive: Boolean = true,
)

data class DatabaseStats(
    val brandCount: Int,
    val genericCount: Int,
    val interactionCount: Int,
    val activeScheduleCount: Int,
)
