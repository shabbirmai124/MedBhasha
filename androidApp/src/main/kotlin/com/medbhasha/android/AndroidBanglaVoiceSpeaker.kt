package com.medbhasha.android

import android.content.Context
import android.speech.tts.TextToSpeech
import com.medbhasha.voice.BanglaVoiceSpeaker
import java.util.Locale

/**
 * Offline Android TextToSpeech voice engine supporting both Bangla (bn-BD) and English (en-US).
 */
class AndroidBanglaVoiceSpeaker(
    context: Context,
) : BanglaVoiceSpeaker, TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    @Volatile
    private var ready: Boolean = false
    private var pendingText: String? = null
    private var pendingEnglish: Boolean = false

    private val banglaLocale = Locale.forLanguageTag("bn-BD")
    private val banglaFallbackLocale = Locale.forLanguageTag("bn-IN")
    private val englishLocale = Locale.US

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            tts?.setSpeechRate(0.95f)
            pendingText?.let { queued ->
                val useEn = pendingEnglish
                pendingText = null
                if (useEn) speakEnglish(queued) else speakBangla(queued)
            }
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
        val res = engine.setLanguage(banglaLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(banglaFallbackLocale)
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
        engine.setLanguage(englishLocale)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medbhasha_en_${System.currentTimeMillis()}")
    }

    override fun stop() {
        tts?.stop()
    }

    override fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
