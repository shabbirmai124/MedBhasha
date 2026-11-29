package com.medbhasha.android.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ParsedDosage
import com.medbhasha.android.domain.ResolutionOutcome
import java.util.Locale

private const val TAG = "BanglaVoiceEngine"

interface BanglaVoiceSpeaker {
    fun speakBangla(text: String)
    fun speakEnglish(text: String)
    fun stop()
    fun shutdown()
}

object BanglaVoiceScriptBuilder {

    fun buildScheduleScriptBangla(
        brand: BdBrandRecord,
        dosage: ParsedDosage,
    ): String {
        val parts = mutableListOf<String>()
        if (dosage.morning > 0) parts += "সকালে ${BanglaClinicalStrings.toBanglaDigits(dosage.morning.toString())}টি"
        if (dosage.noon > 0) parts += "দুপুরে ${BanglaClinicalStrings.toBanglaDigits(dosage.noon.toString())}টি"
        if (dosage.night > 0) parts += "রাতে ${BanglaClinicalStrings.toBanglaDigits(dosage.night.toString())}টি"

        val timing = if (parts.isEmpty()) "ডাক্তারের নির্দেশনা অনুযায়ী" else parts.joinToString(", ")
        val meal = BanglaClinicalStrings.mealLabelBangla(dosage.mealInstruction)
        val duration = when {
            dosage.isContinuous -> "ডাক্তারের পরামর্শ অনুযায়ী নিয়মিত চালিয়ে যাবেন।"
            dosage.durationDays != null -> "মোট ${BanglaClinicalStrings.toBanglaDigits(dosage.durationDays.toString())} দিন খাবেন।"
            else -> ""
        }
        return "${brand.brandName} ${brand.strength} (${brand.generic.genericName})। এটি ${brand.generic.banglaPurpose} খাওয়ার নিয়ম: $timing, $meal। $duration".trim()
    }

    fun buildScheduleScriptEnglish(
        brand: BdBrandRecord,
        dosage: ParsedDosage,
    ): String {
        val parts = mutableListOf<String>()
        if (dosage.morning > 0) parts += "${dosage.morning} in the morning"
        if (dosage.noon > 0) parts += "${dosage.noon} at noon"
        if (dosage.night > 0) parts += "${dosage.night} at night"

        val timing = if (parts.isEmpty()) "as directed by your doctor" else parts.joinToString(", ")
        val meal = BanglaClinicalStrings.mealLabelEnglish(dosage.mealInstruction)
        val duration = when {
            dosage.isContinuous -> "Continue regularly as prescribed."
            dosage.durationDays != null -> "Continue for ${dosage.durationDays} days."
            else -> ""
        }
        return "${brand.brandName} ${brand.strength} (${brand.generic.genericName}). ${brand.generic.englishPurpose} Take $timing, $meal. $duration".trim()
    }

    fun buildOutcomeScriptBangla(
        outcome: ResolutionOutcome,
        dosage: ParsedDosage,
    ): String = when (outcome) {
        is ResolutionOutcome.Verified -> buildScheduleScriptBangla(outcome.brand, dosage)
        is ResolutionOutcome.PharmacistConfirmationRequired -> outcome.reasonBangla
    }

    fun buildOutcomeScriptEnglish(
        outcome: ResolutionOutcome,
        dosage: ParsedDosage,
    ): String = when (outcome) {
        is ResolutionOutcome.Verified -> buildScheduleScriptEnglish(outcome.brand, dosage)
        is ResolutionOutcome.PharmacistConfirmationRequired -> outcome.reasonEnglish
    }
}

class AndroidBanglaVoiceSpeaker(
    context: Context,
) : BanglaVoiceSpeaker, TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)

    @Volatile
    private var ready: Boolean = false
    private var pendingText: String? = null
    private var pendingEnglish: Boolean = false

    private val banglaLocales = listOf(
        Locale.forLanguageTag("bn-BD"),
        Locale.forLanguageTag("bn-IN"),
        Locale.forLanguageTag("bn"),
    )
    private val englishLocale = Locale.US

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            tts?.setSpeechRate(0.90f)
            tts?.setPitch(1.0f)
            pendingText?.let { queued ->
                val useEn = pendingEnglish
                pendingText = null
                if (useEn) speakEnglish(queued) else speakBangla(queued)
            }
        } else {
            Log.e(TAG, "TextToSpeech initialization failed with status=$status")
        }
    }

    override fun speakBangla(text: String) {
        if (text.isBlank()) return
        if (!ready) {
            pendingText = text
            pendingEnglish = false
            return
        }
        val engine = tts ?: return
        var matchedLocale = false
        for (locale in banglaLocales) {
            val res = engine.setLanguage(locale)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                matchedLocale = true
                break
            }
        }
        if (!matchedLocale) {
            // Fall back to device default so speech never fails silently on devices without bn-BD pack
            runCatching { engine.setLanguage(Locale.getDefault()) }
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medbhasha_bn_${System.currentTimeMillis()}")
    }

    override fun speakEnglish(text: String) {
        if (text.isBlank()) return
        if (!ready) {
            pendingText = text
            pendingEnglish = true
            return
        }
        val engine = tts ?: return
        val res = engine.setLanguage(englishLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.getDefault()) }
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medbhasha_en_${System.currentTimeMillis()}")
    }

    override fun stop() {
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
