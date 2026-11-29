package com.medbhasha.android.domain

object BanglaClinicalStrings {

    const val PHARMACIST_REQUIRED_WARNING_BN =
        "এই ওষুধের নামটি অস্পষ্ট, দয়া করে ফার্মাসিস্টকে দেখিয়ে নিশ্চিত হন"

    const val PHARMACIST_REQUIRED_WARNING_EN =
        "Medicine name is unclear or look-alike. Please verify with a licensed pharmacist before taking."

    const val DISCLAIMER_BN =
        "মেডভাষা (MedBhasha) শুধুমাত্র প্রেসক্রিপশন পড়া, ওষুধের স্ট্রিপ মিলিয়ে দেখা এবং বাংলায় খাওয়ার নিয়ম বোঝানোর একটি সহায়ক টুল। এটি কোনো রোগ নির্ণয় করে না, বিকল্প ওষুধ প্রস্তাব করে না, বা ডাক্তারের দেওয়া ওষুধ বন্ধ করার পরামর্শ দেয় না। যেকোনো সন্দেহে অবশ্যই রেজিস্টার্ড চিকিৎসক বা ফার্মাসিস্টের পরামর্শ নিন।"

    const val DISCLAIMER_EN =
        "MedBhasha is strictly a read-only prescription literacy, pharmacy strip reconciliation, and offline adherence assistant under the Bangladesh Drug & Cosmetics Act 2023. It never diagnoses illness, recommends alternative drugs, or advises stopping prescribed therapy. Always consult a registered physician or pharmacist."

    private val enToBnDigits = mapOf(
        '0' to '০',
        '1' to '১',
        '2' to '২',
        '3' to '৩',
        '4' to '৪',
        '5' to '৫',
        '6' to '৬',
        '7' to '৭',
        '8' to '৮',
        '9' to '৯',
    )

    private val bnToEnDigits = enToBnDigits.entries.associate { (k, v) -> v to k }

    fun toBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(enToBnDigits[ch] ?: ch)
        }
        return sb.toString()
    }

    fun fromBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(bnToEnDigits[ch] ?: ch)
        }
        return sb.toString()
    }

    fun mealLabelBangla(meal: MealInstruction): String = when (meal) {
        MealInstruction.BEFORE_MEAL -> "খাবার ৩০ মিনিট আগে"
        MealInstruction.AFTER_MEAL -> "খাবার পরে"
        MealInstruction.WITH_MEAL -> "খাবারের সাথে"
        MealInstruction.ANYTIME -> "খাবার আগে বা পরে যেকোনো সময়"
    }

    fun mealLabelEnglish(meal: MealInstruction): String = when (meal) {
        MealInstruction.BEFORE_MEAL -> "30 mins before meal"
        MealInstruction.AFTER_MEAL -> "After meal"
        MealInstruction.WITH_MEAL -> "With meal"
        MealInstruction.ANYTIME -> "Anytime"
    }

    /**
     * Deterministically parses Bangladeshi clinical prescription shorthand:
     * Examples: "1+0+1", "১+০+১", "0+0+1", "1+1+1", "BD", "TDS", "OD", "HS",
     * "খাবার আগে", "খাবার পরে", "৭ দিন", "14 days", "চলবে" (continuous).
     */
    fun parseBangladeshiDosage(
        dosePatternRaw: String,
        mealRaw: String,
        durationRaw: String,
    ): ParsedDosage {
        val normalizedDose = fromBanglaDigits(dosePatternRaw)
            .trim()
            .replace("–", "+")
            .replace("-", "+")
            .replace(" ", "")

        val plusRegex = Regex("""(\d+)\+(\d+)\+(\d+)""")
        val plusMatch = plusRegex.find(normalizedDose)
        val (morning, noon, night) = when {
            plusMatch != null -> {
                val m = plusMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 6) ?: 0
                val n = plusMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 6) ?: 0
                val nt = plusMatch.groupValues[3].toIntOrNull()?.coerceIn(0, 6) ?: 0
                Triple(m, n, nt)
            }
            normalizedDose.contains("TDS", ignoreCase = true) ||
                normalizedDose.contains("TID", ignoreCase = true) -> Triple(1, 1, 1)
            normalizedDose.contains("BD", ignoreCase = true) ||
                normalizedDose.contains("BID", ignoreCase = true) -> Triple(1, 0, 1)
            normalizedDose.contains("HS", ignoreCase = true) ||
                normalizedDose.contains("রাত", ignoreCase = true) -> Triple(0, 0, 1)
            normalizedDose.contains("OD", ignoreCase = true) ||
                normalizedDose.contains("সকাল", ignoreCase = true) -> Triple(1, 0, 0)
            normalizedDose.contains("SOS", ignoreCase = true) ||
                normalizedDose.contains("প্রয়োজনে", ignoreCase = true) -> Triple(1, 0, 0)
            else -> Triple(1, 0, 1)
        }

        val combinedMeal = "$mealRaw $dosePatternRaw".lowercase()
        val meal = when {
            combinedMeal.contains("আগে") ||
                combinedMeal.contains("before") ||
                combinedMeal.contains("empty stomach") ||
                combinedMeal.contains("খালি পেটে") ||
                combinedMeal.contains("ac") -> MealInstruction.BEFORE_MEAL

            combinedMeal.contains("সাথে") ||
                combinedMeal.contains("with meal") ||
                combinedMeal.contains("with food") -> MealInstruction.WITH_MEAL

            combinedMeal.contains("পরে") ||
                combinedMeal.contains("after") ||
                combinedMeal.contains("ভরা পেটে") ||
                combinedMeal.contains("pc") -> MealInstruction.AFTER_MEAL

            else -> MealInstruction.AFTER_MEAL
        }

        val durNorm = fromBanglaDigits(durationRaw).lowercase()
        val isContinuous = durNorm.contains("চলবে") ||
            durNorm.contains("continue") ||
            durNorm.contains("ongoing") ||
            durNorm.contains("lifelong") ||
            durNorm.contains("নিয়মিত")

        val durationDays: Int? = if (isContinuous) {
            null
        } else {
            val numMatch = Regex("""(\d+)""").find(durNorm)
            val value = numMatch?.groupValues?.get(1)?.toIntOrNull()
            when {
                value == null -> null
                durNorm.contains("মাস") || durNorm.contains("month") -> value * 30
                durNorm.contains("সপ্তাহ") || durNorm.contains("week") -> value * 7
                else -> value
            }
        }

        return ParsedDosage(
            morning = morning,
            noon = noon,
            night = night,
            mealInstruction = meal,
            durationDays = durationDays,
            isContinuous = isContinuous,
            normalizedPattern = "$morning+$noon+$night",
        )
    }

    fun normalizeBrandQuery(raw: String): String =
        fromBanglaDigits(raw)
            .lowercase()
            .replace(Regex("""\b(tab|tablet|cap|capsule|syp|syrup|susp|inj|drop|gel|cream|xr|sr|er|ds|plus|max)\b"""), " ")
            .replace(Regex("""\d+(\.\d+)?\s*(mg|mcg|gm|g|ml|iu|%)"""), " ")
            .replace(Regex("""[^a-z0-9]"""), "")
            .trim()

    fun normalizeFullName(raw: String): String =
        fromBanglaDigits(raw)
            .lowercase()
            .replace(Regex("""[^a-z0-9]"""), "")
            .trim()

    fun normalizeStrength(raw: String): String {
        val cleaned = fromBanglaDigits(raw)
            .lowercase()
            .replace(" ", "")
            .replace("milligram", "mg")
            .replace("microgram", "mcg")
            .replace("gram", "g")
            .replace("gm", "g")
        val match = Regex("""(\d+(?:\.\d+)?(?:\+\d+(?:\.\d+)?)?)(mg|mcg|g|ml|iu|%)""").find(cleaned)
        return match?.value ?: Regex("""\d+(?:\.\d+)?""").find(cleaned)?.value.orEmpty()
    }
}
