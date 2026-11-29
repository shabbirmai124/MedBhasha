package com.medbhasha.android

import com.medbhasha.android.data.BanglaPharmacologySeed
import com.medbhasha.android.data.InMemoryMedBhashaRepository
import com.medbhasha.android.domain.AlertType
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.ExtractedMedicineLine
import com.medbhasha.android.domain.InteractionSeverity
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.domain.ResolutionOutcome
import com.medbhasha.android.domain.StripCheckResult
import com.medbhasha.android.verification.DailyDoseExposure
import com.medbhasha.android.verification.FuzzyDrugResolver
import com.medbhasha.android.verification.InteractionChecker
import com.medbhasha.android.voice.BanglaVoiceCommandRouter
import com.medbhasha.android.voice.BanglaVoiceScriptBuilder
import com.medbhasha.android.voice.VoiceIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(
            "Confidence < 0.85 MUST require pharmacist confirmation",
            outcome is ResolutionOutcome.PharmacistConfirmationRequired,
        )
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

    @Test
    fun datasetIntegrity_expandedDgdaCatalogAndDdInterRulesHaveNoBrokenReferences() {
        val generics = BanglaPharmacologySeed.generics
        val brands = BanglaPharmacologySeed.brands
        val interactions = BanglaPharmacologySeed.interactions

        // Verify expanded clinical scale
        assertTrue("Expected >= 85 generics, got ${generics.size}", generics.size >= 85)
        assertTrue("Expected >= 220 Bangladeshi brands, got ${brands.size}", brands.size >= 220)
        assertTrue("Expected >= 50 DDInter rules, got ${interactions.size}", interactions.size >= 50)

        // Verify unique generic IDs
        val genericIds = generics.map { it.genericId }
        assertEquals("Duplicate genericId found in seed", genericIds.size, genericIds.toSet().size)
        val validGenericSet = genericIds.toSet()

        // Verify unique interaction IDs
        val interactionIds = interactions.map { it.interactionId }
        assertEquals("Duplicate interactionId found in seed", interactionIds.size, interactionIds.toSet().size)

        // Verify every brand maps to a valid generic
        for (brand in brands) {
            assertTrue(
                "Brand ${brand.brandName} references unknown genericId '${brand.genericId}'",
                brand.genericId in validGenericSet,
            )
        }

        // Verify every DDInter rule references valid generics
        for (rule in interactions) {
            assertTrue(
                "Interaction #${rule.interactionId} has unknown genericAId '${rule.genericAId}'",
                rule.genericAId in validGenericSet,
            )
            assertTrue(
                "Interaction #${rule.interactionId} has unknown genericBId '${rule.genericBId}'",
                rule.genericBId in validGenericSet,
            )
        }
    }

    @Test
    fun dosageParser_wordBoundaryAcPcFix_andFourSlotParsing() {
        // Must NOT falsely treat "Ace" or "Paracetamol" as "ac" (before meal); defaults safely to AFTER_MEAL
        val aceParsed = BanglaClinicalStrings.parseBangladeshiDosage(
            dosePatternRaw = "Ace 500mg 1+0+1",
            mealRaw = "",
            durationRaw = "5 days",
        )
        assertEquals(MealInstruction.AFTER_MEAL, aceParsed.mealInstruction)

        // Explicit standalone "ac" / "a.c." MUST parse as BEFORE_MEAL
        val acParsed = BanglaClinicalStrings.parseBangladeshiDosage(
            dosePatternRaw = "1+0+1 a.c.",
            mealRaw = "",
            durationRaw = "14d",
        )
        assertEquals(MealInstruction.BEFORE_MEAL, acParsed.mealInstruction)
        assertEquals(14, acParsed.durationDays)

        // Explicit standalone "pc" MUST parse as AFTER_MEAL
        val pcParsed = BanglaClinicalStrings.parseBangladeshiDosage(
            dosePatternRaw = "1+0+1",
            mealRaw = "p.c.",
            durationRaw = "7d",
        )
        assertEquals(MealInstruction.AFTER_MEAL, pcParsed.mealInstruction)

        // 4-slot QID schedule (1+1+1+1) folds cleanly into morning/noon/night totaling 4 doses/day
        val qidParsed = BanglaClinicalStrings.parseBangladeshiDosage(
            dosePatternRaw = "1+1+1+1",
            mealRaw = "after meal",
            durationRaw = "5d",
        )
        assertEquals(4, qidParsed.morning + qidParsed.noon + qidParsed.night)
    }

    @Test
    fun naproxPlusDualSalt_flagsBothDuplicateEsomeprazoleAndClopidogrelInteraction() {
        val naproxPlus = repository.searchBrands("Naprox Plus", 5).first { it.brandName == "Naprox Plus" }
        val sergel = repository.searchBrands("Sergel", 5).first { it.brandName == "Sergel" }
        val clopid = repository.searchBrands("Clopid", 5).first { it.brandName == "Clopid" }

        assertEquals("naproxen_esomeprazole", naproxPlus.genericId)

        val alerts = interactionChecker.analyzeBrands(listOf(naproxPlus, sergel, clopid))
        assertTrue(
            "Naprox Plus + Sergel must flag duplicate Esomeprazole active salt",
            alerts.any {
                it.alertType == AlertType.DUPLICATE_ACTIVE_INGREDIENT &&
                    it.sharedSaltOrClass.contains("Esomeprazole", ignoreCase = true)
            },
        )
        assertTrue(
            "Naprox Plus + Clopid must trigger major DDInter interaction",
            alerts.any {
                it.alertType == AlertType.DRUG_DRUG_INTERACTION &&
                    it.severity == InteractionSeverity.MAJOR
            },
        )
    }

    @Test
    fun expandedDdInterRules_detectsContraindicatedCiprofloxacinTizanidineAndThyroidSpacing() {
        val cipro = repository.searchBrands("Ciprocin", 5).first { it.genericId == "ciprofloxacin" }
        val tizanidine = repository.searchBrands("Tizan", 5).first { it.genericId == "tizanidine" }
        val ciproAlerts = interactionChecker.analyzeBrands(listOf(cipro, tizanidine))

        assertTrue(
            "Expected CONTRAINDICATED alert for Ciprofloxacin + Tizanidine",
            ciproAlerts.any {
                it.alertType == AlertType.DRUG_DRUG_INTERACTION &&
                    it.severity == InteractionSeverity.CONTRAINDICATED
            },
        )

        val thyrox = repository.searchBrands("Thyrox", 5).first { it.genericId == "levothyroxine" }
        val coralcal = repository.searchBrands("Coralcal", 5).first { it.genericId == "calcium_vitd" }
        val thyroidAlerts = interactionChecker.analyzeBrands(listOf(thyrox, coralcal))

        assertTrue(
            "Expected DDInter spacing alert for Levothyroxine + Calcium",
            thyroidAlerts.any { it.alertType == AlertType.DRUG_DRUG_INTERACTION },
        )
    }

    @Test
    fun dailyMaxDoseGuard_flagsParacetamolOverdoseAbove4000mgAndAllowsSafeRegimen() {
        val napaExtend = repository.searchBrands("Napa Extend", 5).first { it.strength == "665mg" }
        val ace = repository.searchBrands("Ace", 5).first { it.brandName == "Ace" && it.strength == "500mg" }

        // Unsafe combined regimen: 665 * 6 (3990mg) + 500 * 2 (1000mg) = 4990mg > 4000mg
        val overdoseAlerts = interactionChecker.analyzeDailyMaxDoses(
            listOf(
                DailyDoseExposure(napaExtend, morningQty = 2, noonQty = 2, nightQty = 2),
                DailyDoseExposure(ace, morningQty = 1, noonQty = 0, nightQty = 1),
            ),
        )
        assertTrue(
            "Expected CONTRAINDICATED DAILY_MAX_DOSE_EXCEEDED alert above 4000mg Paracetamol/day",
            overdoseAlerts.any {
                it.alertType == AlertType.DAILY_MAX_DOSE_EXCEEDED &&
                    it.severity == InteractionSeverity.CONTRAINDICATED
            },
        )

        // Safe regimen: 665 * 2 = 1330mg <= 4000mg
        val safeAlerts = interactionChecker.analyzeDailyMaxDoses(
            listOf(DailyDoseExposure(napaExtend, morningQty = 1, noonQty = 0, nightQty = 1)),
        )
        assertFalse("Safe daily Paracetamol regimen should not trigger overdose alert", safeAlerts.isNotEmpty())
    }

    @Test
    fun printedGenericFallback_verifiesUnlistedRegionalBrandUsingPrintedGenericSalt() {
        val unlistedLocalBrand = ExtractedMedicineLine(
            rawHandwrittenText = "LocalCure-P 500mg (Paracetamol BP)",
            dosageForm = "Tablet",
            suspectedBrandName = "LocalCure-P",
            suspectedGenericName = "Paracetamol",
            strength = "500mg",
            visionConfidence = 0.96,
        )
        val outcome = resolver.resolve(unlistedLocalBrand)
        assertTrue("Expected Verified via printed generic salt fallback, got $outcome", outcome is ResolutionOutcome.Verified)
        val verified = outcome as ResolutionOutcome.Verified
        assertTrue("Expected resolvedViaGenericFallback = true", verified.resolvedViaGenericFallback)
        assertEquals("paracetamol", verified.brand.genericId)
    }

    @Test
    fun guidedBanglaVoiceRouter_enforcesHardSafetyRefusalAndDeterministicIntents() {
        // Hard clinical safety refusal on stopping medicine or adverse symptoms
        val stopRefusal = BanglaVoiceCommandRouter.routeSpokenBangla("আমার মাথা ঘুরছে, ওষুধ বন্ধ করবো?")
        assertTrue("Medical stop/symptom query MUST trigger SafetyRefusal", stopRefusal is VoiceIntent.SafetyRefusal)

        val doubleDoseRefusal = BanglaVoiceCommandRouter.routeSpokenBangla("ব্যথা বেশি, ডাবল খাবো?")
        assertTrue("Double-dose query MUST trigger SafetyRefusal", doubleDoseRefusal is VoiceIntent.SafetyRefusal)

        // Deterministic offline navigation & schedule queries
        assertEquals(
            VoiceIntent.ReadMorningSchedule,
            BanglaVoiceCommandRouter.routeSpokenBangla("সকালে কী ওষুধ খাবো"),
        )
        assertEquals(
            VoiceIntent.ReadNightSchedule,
            BanglaVoiceCommandRouter.routeSpokenBangla("রাতের ওষুধগুলো বলুন"),
        )
        assertEquals(
            VoiceIntent.OpenStripScanner,
            BanglaVoiceCommandRouter.routeSpokenBangla("ওষুধের পাতা মেলান"),
        )
        assertEquals(
            VoiceIntent.OpenPrescriptionScanner,
            BanglaVoiceCommandRouter.routeSpokenBangla("প্রেসক্রিপশন স্ক্যান করুন"),
        )
        assertEquals(
            VoiceIntent.MarkDoseTaken,
            BanglaVoiceCommandRouter.routeSpokenBangla("ওষুধ খাইয়েছি"),
        )
        assertEquals(
            VoiceIntent.ExplainCurrentMedicine,
            BanglaVoiceCommandRouter.routeSpokenBangla("এটা কিসের ওষুধ"),
        )
    }
}
