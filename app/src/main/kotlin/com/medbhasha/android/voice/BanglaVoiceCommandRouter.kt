package com.medbhasha.android.voice

/**
 * Deterministic Guided Bangla Voice Assistant Intent Router.
 * Zero LLM involvement — 100% offline, instant, and clinically safe.
 * Any open medical question (stopping drugs, changing dosage, dizziness, vomiting, side effects)
 * triggers a hard SafetyRefusal directing the patient to their doctor.
 */
sealed class VoiceIntent {
    data object ReadMorningSchedule : VoiceIntent()
    data object ReadNoonSchedule : VoiceIntent()
    data object ReadNightSchedule : VoiceIntent()
    data object ReadAllSchedule : VoiceIntent()
    data object OpenPrescriptionScanner : VoiceIntent()
    data object OpenStripScanner : VoiceIntent()
    data object OpenCatalog : VoiceIntent()
    data object MarkDoseTaken : VoiceIntent()
    data object ExplainCurrentMedicine : VoiceIntent()
    data class SafetyRefusal(val fixedBanglaReply: String, val fixedEnglishReply: String) : VoiceIntent()
    data class Unrecognized(val helpBanglaReply: String, val helpEnglishReply: String) : VoiceIntent()
}

object BanglaVoiceCommandRouter {

    private val dangerKeywords = listOf(
        "বন্ধ",
        "ছেড়ে দিব",
        "ছেড়ে দিব",
        "ছেড়ে দেব",
        "ছেড়ে দেব",
        "বাদ দিব",
        "বাদ দেব",
        "বদলাবো",
        "পরিবর্তন",
        "বেশি খাবো",
        "বেশি খাব",
        "ডাবল খাবো",
        "ডাবল খাব",
        "দুইটা খাবো",
        "পার্শ্বপ্রতিক্রিয়া",
        "পার্শ্বপ্রতিক্রিয়া",
        "মাথা ঘুর",
        "বমি",
        "বুক ব্যথা",
        "শ্বাসকষ্ট",
        "রক্তপাত",
        "অ্যালার্জি হচ্ছে",
        "stop",
        "quit",
        "change dose",
        "double dose",
        "side effect",
        "dizzy",
        "vomit",
        "chest pain",
        "bleeding",
    )

    /**
     * Evaluates all speech-recognition alternatives returned by Android SpeechRecognizer.
     * Safety guardrail ALWAYS runs first across all candidates so a dangerous medical query
     * can never bypass SafetyRefusal.
     */
    fun routeSpokenCandidates(candidates: List<String>): Pair<String, VoiceIntent> {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) {
            return "" to routeSpokenBangla("")
        }

        // Priority 1: Hard SafetyRefusal across ANY alternative
        for (text in cleaned) {
            val intent = routeSpokenBangla(text)
            if (intent is VoiceIntent.SafetyRefusal) {
                return text to intent
            }
        }

        // Priority 2: First recognized actionable intent across alternatives
        for (text in cleaned) {
            val intent = routeSpokenBangla(text)
            if (intent !is VoiceIntent.Unrecognized) {
                return text to intent
            }
        }

        // Fallback to first candidate (ViewModel may also match a medicine name in local DB)
        val first = cleaned.first()
        return first to routeSpokenBangla(first)
    }

    fun routeSpokenBangla(transcript: String): VoiceIntent {
        val text = transcript.trim().lowercase()
        if (text.isBlank()) {
            return VoiceIntent.Unrecognized(
                helpBanglaReply = "কোনো কথা শোনা যায়নি। আবার চাপ দিয়ে বলুন: 'সকালে কী ওষুধ খাবো', 'প্রেসক্রিপশন স্ক্যান', 'ওষুধের পাতা মেলান', অথবা 'খাইয়েছি'।",
                helpEnglishReply = "No speech heard. Tap and say 'Morning medicines', 'Scan prescription', 'Check strip', or 'Taken'.",
            )
        }

        // 1. Hard Clinical Safety Guardrail (Never allow app/AI to advise stopping or changing drugs)
        if (dangerKeywords.any { text.contains(it) }) {
            return VoiceIntent.SafetyRefusal(
                fixedBanglaReply = "গুরুত্বপূর্ণ সতর্কতা: ওষুধ বন্ধ বা মাত্রা পরিবর্তন করার বিষয়ে আমি পরামর্শ দিতে পারি না। অনুগ্রহ করে দ্রুত আপনার ডাক্তারের সাথে কথা বলুন।",
                fixedEnglishReply = "Important Safety Notice: I cannot advise stopping or changing medication doses. Please contact your doctor promptly.",
            )
        }

        // 2. Deterministic Navigation & Offline Pillbox Queries (Bangla + Banglish + English)
        return when {
            text.contains("সকাল") || text.contains("sokal") || text.contains("shokal") || text.contains("morning") ->
                VoiceIntent.ReadMorningSchedule

            text.contains("দুপুর") || text.contains("dupur") || text.contains("noon") || text.contains("afternoon") || text.contains("lunch") ->
                VoiceIntent.ReadNoonSchedule

            text.contains("রাত") || text.contains("raat") || text.contains("rate") || text.contains("night") || text.contains("bedtime") || text.contains("dinner") ->
                VoiceIntent.ReadNightSchedule

            text.contains("পাতা") || text.contains("স্ট্রিপ") || text.contains("মেলান") || text.contains("মেলাও") ||
                text.contains("মিলিয়ে") || text.contains("মিলিয়ে") || text.contains("pata") || text.contains("strip") || text.contains("foil") || text.contains("match") ->
                VoiceIntent.OpenStripScanner

            text.contains("প্রেসক্রিপশন") || text.contains("ছবি") || text.contains("স্ক্যান") || text.contains("ক্যামেরা") ||
                text.contains("ফটো") || text.contains("scan") || text.contains("camera") || text.contains("photo") || text.contains("prescription") ->
                VoiceIntent.OpenPrescriptionScanner

            text.contains("খাইয়েছি") || text.contains("খাইয়েছি") || text.contains("খেয়েছি") || text.contains("খেয়েছি") ||
                text.contains("খাইসি") || text.contains("খেয়ে নি") || text.contains("খেয়ে নি") || text.contains("শেষ") ||
                text.contains("kheyesi") || text.contains("khaisi") || text.contains("taken") || text.contains("done") ->
                VoiceIntent.MarkDoseTaken

            text.contains("তালিকা") || text.contains("খোঁজ") || text.contains("খুঁজ") || text.contains("catalog") || text.contains("search") || text.contains("list") ->
                VoiceIntent.OpenCatalog

            text.contains("সব ওষুধ") || text.contains("আজকের") || text.contains("পিলবক্স") || text.contains("রুটিন") ||
                text.contains("কী ওষুধ") || text.contains("কি ওষুধ") || text.contains("কী খাব") || text.contains("কি খাব") ||
                text.contains("pillbox") || text.contains("schedule") || text.contains("today") || text.contains("oshudh") ->
                VoiceIntent.ReadAllSchedule

            text.contains("কিসের") || text.contains("কাজ কি") || text.contains("কাজ কী") || text.contains("কেন খাবো") ||
                text.contains("কেন খাব") || text.contains("নিয়ম") || text.contains("নিয়ম") || text.contains("বিস্তারিত") ||
                text.contains("শোনাও") || text.contains("বলো") || text.contains("what is") || text.contains("explain") || text.contains("info") ->
                VoiceIntent.ExplainCurrentMedicine

            else -> VoiceIntent.Unrecognized(
                helpBanglaReply = "বলুন: 'সকালের ওষুধ', 'রাতের ওষুধ', 'প্রেসক্রিপশন স্ক্যান', 'স্ট্রিপ মেলান', 'খাইয়েছি', অথবা যেকোনো ওষুধের নাম (যেমন Napa, Sergel)।",
                helpEnglishReply = "Try saying: 'Morning medicines', 'Scan prescription', 'Check strip', 'Taken', or a medicine name like Napa or Sergel.",
            )
        }
    }
}
