package com.medbhasha.android

import com.medbhasha.android.data.InMemoryMedBhashaRepository
import com.medbhasha.android.domain.AlertType
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.ExtractedMedicineLine
import com.medbhasha.android.domain.InteractionSeverity
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.domain.ResolutionOutcome
import com.medbhasha.android.domain.StripCheckResult
import com.medbhasha.android.verification.FuzzyDrugResolver
import com.medbhasha.android.verification.InteractionChecker
import com.medbhasha.android.voice.BanglaVoiceScriptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyEngineTest {

    private val repository = InMemoryMedBhashaRepository()
    private val resolver = FuzzyDrugResolver(repository)
    private val interactionChecker = InteractionChecker(repository)

    @Test
    fun typoRecovery_resolvesNpaExt665ToNapaExtend() {
        val line = ExtractedMedicineLine(
            rawHandwrittenText = "Tab. Npa Ext 665mg 1+0+1",
            dosageForm = "Tab",
            suspectedBrandName = "Npa Ext",
            strength = "665mg",
            visionConfidence = 0.93,
        )
        val outcome = resolver.resolve(line)
        assertTrue("Expected Verified outcome, got $outcome", outcome is ResolutionOutcome.Verified)
        val verified = outcome as ResolutionOutcome.Verified
        assertEquals("Napa Extend", verified.brand.brandName)
        assertEquals("665mg", verified.brand.strength)
        assertEquals("paracetamol", verified.brand.genericId)
    }

    @Test
    fun confidenceGatekeeper_blocksBelow085() {
        val line = ExtractedMedicineLine(
            rawHandwrittenText = "Napa 500mg",
            suspectedBrandName = "Napa",
            strength = "500mg",
            visionConfidence = 0.84,
        )
        val outcome = resolver.resolve(line)
        assertTrue("Confidence < 0.85 MUST require pharmacist confirmation", outcome is ResolutionOutcome.PharmacistConfirmationRequired)
        val gate = outcome as ResolutionOutcome.PharmacistConfirmationRequired
        assertTrue(gate.isLowConfidence)
        assertTrue(gate.reasonBangla.contains(BanglaClinicalStrings.PHARMACIST_REQUIRED_WARNING_BN))
    }

    @Test
    fun lasaCollisionGuard_blocksLosekBetweenLosecAndLasix() {
        val line = ExtractedMedicineLine(
            rawHandwrittenText = "Losek",
            suspectedBrandName = "Losek",
            strength = "",
            visionConfidence = 0.94,
        )
        val outcome = resolver.resolve(line)
        assertTrue(
            "LASA ambiguity between Losec (Omeprazole) and Lasix (Furosemide) must trigger PharmacistConfirmationRequired, got $outcome",
            outcome is ResolutionOutcome.PharmacistConfirmationRequired,
        )
    }

    @Test
    fun duplicateSaltCheck_flagsNapaAndAceAsMajorParacetamolDuplicate() {
        val napa = repository.searchBrands("Napa", 5).first { it.brandName == "Napa" }
        val ace = repository.searchBrands("Ace", 5).first { it.brandName == "Ace" }
        val alerts = interactionChecker.analyzeBrands(listOf(napa, ace))

        assertTrue(
            "Expected MAJOR DUPLICATE_ACTIVE_INGREDIENT alert for Napa + Ace",
            alerts.any {
                it.alertType == AlertType.DUPLICATE_ACTIVE_INGREDIENT &&
                    it.severity == InteractionSeverity.MAJOR
            },
        )
    }

    @Test
    fun combinationSaltCheck_flagsNapaExtraAndAceAsDuplicateParacetamol() {
        val napaExtra = repository.searchBrands("Napa Extra", 5).first { it.brandName == "Napa Extra" }
        val ace = repository.searchBrands("Ace", 5).first { it.brandName == "Ace" }
        val alerts = interactionChecker.analyzeBrands(listOf(napaExtra, ace))

        assertTrue(
            "Expected Paracetamol duplicate alert across combination Napa Extra + Ace",
            alerts.any { it.alertType == AlertType.DUPLICATE_ACTIVE_INGREDIENT },
        )
    }

    @Test
    fun ddInterCheck_flagsMaxproAndClopidAsMajorInteraction() {
        val maxpro = repository.searchBrands("Maxpro", 5).first { it.brandName == "Maxpro" }
        val clopid = repository.searchBrands("Clopid", 5).first { it.brandName == "Clopid" }
        val alerts = interactionChecker.analyzeBrands(listOf(maxpro, clopid))

        assertTrue(
            "Expected MAJOR DDInter interaction for Maxpro + Clopid",
            alerts.any {
                it.alertType == AlertType.DRUG_DRUG_INTERACTION &&
                    it.severity == InteractionSeverity.MAJOR
            },
        )
    }

    @Test
    fun stripReconciliation_detectsStrengthMismatchAndEquivalentGenericMatch() {
        val sergel20 = repository.searchBrands("Sergel", 5).first { it.strength == "20mg" }

        // 1. Equivalent generic brand & same strength -> Matched
        val equivMatch = resolver.reconcilePrescriptionVsStrip(
            sergel20,
            ExtractedMedicineLine(
                rawHandwrittenText = "Maxpro 20mg",
                dosageForm = "Tablet",
                suspectedBrandName = "Maxpro",
                strength = "20mg",
                visionConfidence = 0.97,
            ),
        )
        assertTrue("Expected equivalent generic match, got $equivMatch", equivMatch is StripCheckResult.Matched)
        assertTrue((equivMatch as StripCheckResult.Matched).isGenericEquivalentBrand)

        // 2. Wrong strength (Sergel 20mg vs Maxpro 40mg) -> Mismatch
        val wrongStrength = resolver.reconcilePrescriptionVsStrip(
            sergel20,
            ExtractedMedicineLine(
                rawHandwrittenText = "Maxpro 40mg",
                dosageForm = "Tablet",
                suspectedBrandName = "Maxpro",
                strength = "40mg",
                visionConfidence = 0.97,
            ),
        )
        assertTrue("Expected strength Mismatch, got $wrongStrength", wrongStrength is StripCheckResult.Mismatch)
        assertTrue((wrongStrength as StripCheckResult.Mismatch).isStrengthMismatch)

        // 3. Wrong generic (Sergel 20mg vs Napa 500mg) -> Mismatch
        val wrongGeneric = resolver.reconcilePrescriptionVsStrip(
            sergel20,
            ExtractedMedicineLine(
                rawHandwrittenText = "Napa 500mg",
                dosageForm = "Tablet",
                suspectedBrandName = "Napa",
                strength = "500mg",
                visionConfidence = 0.98,
            ),
        )
        assertTrue("Expected generic Mismatch, got $wrongGeneric", wrongGeneric is StripCheckResult.Mismatch)
        assertTrue((wrongGeneric as StripCheckResult.Mismatch).isGenericMismatch)
    }

    @Test
    fun bangladeshiDosageParser_andBanglaVoiceScriptWorkDeterministically() {
        val parsed = BanglaClinicalStrings.parseBangladeshiDosage(
            dosePatternRaw = "১+০+১",
            mealRaw = "খাবার আগে",
            durationRaw = "৭ দিন",
        )
        assertEquals(1, parsed.morning)
        assertEquals(0, parsed.noon)
        assertEquals(1, parsed.night)
        assertEquals(MealInstruction.BEFORE_MEAL, parsed.mealInstruction)
        assertEquals(7, parsed.durationDays)

        val sergel = repository.searchBrands("Sergel", 5).first { it.strength == "20mg" }
        val script = BanglaVoiceScriptBuilder.buildScheduleScriptBangla(sergel, parsed)
        assertTrue(script.contains("সকালে ১টি"))
        assertTrue(script.contains("রাতে ১টি"))
        assertTrue(script.contains("খাবার ৩০ মিনিট আগে"))
        assertTrue(script.contains("৭ দিন"))
    }
}
