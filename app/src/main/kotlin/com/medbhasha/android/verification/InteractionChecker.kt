package com.medbhasha.android.verification

import com.medbhasha.android.data.MedBhashaRepository
import com.medbhasha.android.domain.AlertType
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.InteractionSeverity

/**
 * 100% Deterministic Clinical Safety Engine:
 * 1. Duplicate Active Salt Detection (including hidden combination salts e.g. Napa Extra + Ace -> Paracetamol)
 * 2. DDInter Drug-Drug Interaction Lookup (via local SQLite drug_interaction table)
 * 3. Same Therapeutic Class Overlap (e.g. two PPIs or two NSAIDs)
 * Never invokes any LLM.
 */
class InteractionChecker(
    private val repository: MedBhashaRepository,
) {
    fun analyzeBrands(brands: List<BdBrandRecord>): List<ClinicalSafetyAlert> {
        if (brands.size < 2) return emptyList()

        val alerts = mutableListOf<ClinicalSafetyAlert>()
        val seenKeys = mutableSetOf<String>()

        for (i in brands.indices) {
            for (j in i + 1 until brands.size) {
                val a = brands[i]
                val b = brands[j]

                // 1. Duplicate active salt component check (catches Napa + Ace, Napa Extra + Ace, Bizoran + Amdocal)
                val saltsA = a.generic.saltComponents.map { it.lowercase() }.toSet()
                val saltsB = b.generic.saltComponents.map { it.lowercase() }.toSet()
                val sharedSalts = saltsA.intersect(saltsB)

                if (sharedSalts.isNotEmpty()) {
                    val saltDisplay = sharedSalts.joinToString(", ") {
                        it.replaceFirstChar { ch -> ch.uppercase() }
                    }
                    val pairKey = listOf(a.brandName.lowercase(), b.brandName.lowercase(), "DUP", saltDisplay).sorted().joinToString("|")
                    if (seenKeys.add(pairKey)) {
                        alerts += ClinicalSafetyAlert(
                            alertType = AlertType.DUPLICATE_ACTIVE_INGREDIENT,
                            severity = InteractionSeverity.MAJOR,
                            drugAName = "${a.brandName} ${a.strength}",
                            drugBName = "${b.brandName} ${b.strength}",
                            sharedSaltOrClass = saltDisplay,
                            banglaMessage = "সতর্কতা (একই উপাদান দুইবার): ${a.brandName} এবং ${b.brandName}—দুটি ওষুধেই $saltDisplay রয়েছে! একসাথে খেলে অতিরিক্ত মাত্রা (Overdose) হতে পারে। ডাক্তার বা ফার্মাসিস্টের সাথে যাচাই করুন।",
                            englishMessage = "DUPLICATE ACTIVE INGREDIENT: Both ${a.brandName} and ${b.brandName} contain $saltDisplay. Taking both together risks overdose. Verify with your physician or pharmacist.",
                        )
                    }
                }

                // 2. DDInter pairwise lookup (check both genericIds and component salts)
                val idPairs = buildSet {
                    add(a.genericId to b.genericId)
                    for (sa in saltsA) {
                        for (sb in saltsB) {
                            add(sa to sb)
                        }
                    }
                }
                for ((gA, gB) in idPairs) {
                    if (gA == gB) continue
                    val dbInteractions = repository.findInteractionsBetween(gA, gB)
                    for (inter in dbInteractions) {
                        val key = listOf(a.brandName.lowercase(), b.brandName.lowercase(), "DDI", inter.interactionId.toString()).sorted().joinToString("|")
                        if (seenKeys.add(key)) {
                            alerts += ClinicalSafetyAlert(
                                alertType = AlertType.DRUG_DRUG_INTERACTION,
                                severity = inter.severity,
                                drugAName = "${a.brandName} (${a.generic.genericName})",
                                drugBName = "${b.brandName} (${b.generic.genericName})",
                                sharedSaltOrClass = inter.mechanism,
                                banglaMessage = inter.banglaWarning,
                                englishMessage = inter.englishWarning,
                            )
                        }
                    }
                }

                // 3. Same high-risk therapeutic class overlap (PPI + PPI, NSAID + NSAID, Statin + Statin)
                if (sharedSalts.isEmpty() && isOverlapCheckedClass(a.generic.drugClass) && a.generic.drugClass == b.generic.drugClass) {
                    val key = listOf(a.brandName.lowercase(), b.brandName.lowercase(), "CLASS").sorted().joinToString("|")
                    if (seenKeys.add(key)) {
                        val isNsaid = a.generic.drugClass.contains("NSAID", ignoreCase = true)
                        alerts += ClinicalSafetyAlert(
                            alertType = AlertType.SAME_THERAPEUTIC_CLASS,
                            severity = if (isNsaid) InteractionSeverity.MAJOR else InteractionSeverity.MODERATE,
                            drugAName = "${a.brandName} (${a.generic.genericName})",
                            drugBName = "${b.brandName} (${b.generic.genericName})",
                            sharedSaltOrClass = a.generic.drugClass,
                            banglaMessage = "একই শ্রেণির দুটি ওষুধ (${a.generic.drugClass}): ${a.brandName} ও ${b.brandName} একসাথে নির্ধারিত আছে—খাওয়ার আগে চিকিৎসকের সাথে নিশ্চিত হয়ে নিন।",
                            englishMessage = "SAME THERAPEUTIC CLASS (${a.generic.drugClass}): ${a.brandName} and ${b.brandName} belong to the same drug class. Confirm necessity with your doctor.",
                        )
                    }
                }
            }
        }

        return alerts.sortedByDescending { it.severity.rank }
    }

    /**
     * Deterministically sums total daily milligram exposure per active generic salt
     * across prescription lines + active pillbox schedules and flags any daily maximum overdose.
     */
    fun analyzeDailyMaxDoses(exposures: List<DailyDoseExposure>): List<ClinicalSafetyAlert> {
        if (exposures.isEmpty()) return emptyList()

        val byGeneric = exposures.groupBy { it.brand.genericId }
        val alerts = mutableListOf<ClinicalSafetyAlert>()

        for ((_, group) in byGeneric) {
            val generic = group.first().brand.generic
            if (generic.maxDailyMg <= 0) continue

            var totalDailyMg = 0.0
            val contributors = mutableListOf<String>()
            for (item in group) {
                val unitMg = com.medbhasha.android.domain.BanglaClinicalStrings
                    .extractPrimaryStrengthMg(item.brand.strength) ?: continue
                val dosesPerDay = (item.morningQty + item.noonQty + item.nightQty).coerceAtLeast(0)
                if (dosesPerDay == 0) continue
                totalDailyMg += unitMg * dosesPerDay
                contributors += "${item.brand.brandName} ${item.brand.strength} ($dosesPerDay/day)"
            }

            if (totalDailyMg > generic.maxDailyMg.toDouble()) {
                val totalRounded = totalDailyMg.toInt()
                val totalBn = com.medbhasha.android.domain.BanglaClinicalStrings.toBanglaDigits(totalRounded.toString())
                val maxBn = com.medbhasha.android.domain.BanglaClinicalStrings.toBanglaDigits(generic.maxDailyMg.toString())
                alerts += ClinicalSafetyAlert(
                    alertType = AlertType.DAILY_MAX_DOSE_EXCEEDED,
                    severity = InteractionSeverity.CONTRAINDICATED,
                    drugAName = generic.genericName,
                    drugBName = contributors.joinToString(" + "),
                    sharedSaltOrClass = "Max $maxBn mg/day (Calculated $totalBn mg/day)",
                    banglaMessage = "অতিরিক্ত মাত্রার সতর্কতা (OVERDOSE RISK): ${generic.genericName}-এর দৈনিক মোট মাত্রা $totalBn মিলিগ্রাম হচ্ছে, যা সর্বোচ্চ নিরাপদ সীমা $maxBn মিলিগ্রামের চেয়ে বেশি! খাওয়ার আগে অবশ্যই ডাক্তার বা ফার্মাসিস্টকে দেখান।",
                    englishMessage = "DAILY MAX DOSE EXCEEDED: Combined ${generic.genericName} totals $totalRounded mg/day, exceeding the safe daily limit of ${generic.maxDailyMg} mg/day (${contributors.joinToString(" + ")}). Verify with your doctor immediately.",
                )
            }
        }
        return alerts
    }

    private fun isOverlapCheckedClass(drugClass: String): Boolean {
        val lower = drugClass.lowercase()
        return lower.contains("ppi") ||
            lower.contains("nsaid") ||
            lower.contains("statin") ||
            lower.contains("antihistamine") ||
            lower.contains("arb") ||
            lower.contains("ace inhibitor") ||
            lower.contains("beta-blocker") ||
            lower.contains("benzodiazepine") ||
            lower.contains("sglt2") ||
            lower.contains("dpp-4")
    }
}

data class DailyDoseExposure(
    val brand: BdBrandRecord,
    val morningQty: Int,
    val noonQty: Int,
    val nightQty: Int,
)
