package com.medbhasha.android.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

private const val TAG = "BanglaSpeechRecognizer"

/**
 * Crash-safe Android SpeechRecognizer wrapper configured for Bangladeshi Bangla (bn-BD).
 * Supports both Android's native RecognizerIntent activity dialog (most reliable on MIUI/Samsung/Vivo)
 * and direct inline SpeechRecognizer fallback, returning ALL recognition alternatives for high hit rate.
 */
class BanglaSpeechRecognizer(
    private val context: Context,
) {
    private var speechRecognizer: SpeechRecognizer? = null

    val isAvailable: Boolean
        get() = runCatching {
            SpeechRecognizer.isRecognitionAvailable(context) || canResolveSpeechActivity(context)
        }.getOrDefault(false)

    fun startListening(
        onListeningChanged: (Boolean) -> Unit,
        onPartialResult: (String) -> Unit,
        onFinalCandidates: (List<String>) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (!runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            onError("এই ফোনে সরাসরি ভয়েস সার্ভিস পাওয়া যায়নি। নিচের দ্রুত বাটনগুলো ব্যবহার করুন।")
            return
        }

        stopAndRelease()

        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (recognizer == null) {
            onError("ভয়েস ইনপুট চালু করা যায়নি।")
            return
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onListeningChanged(true)
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    onListeningChanged(false)
                }

                override fun onError(error: Int) {
                    onListeningChanged(false)
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "কোনো কথা শোনা যায়নি। মাইকের কাছে স্পষ্ট করে আবার বলুন।"
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "মাইক্রোফোন অনুমতি প্রয়োজন।"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "ইন্টারনেট বা অফলাইন বাংলা ভয়েস প্যাক পাওয়া যায়নি—নিচের বাটনগুলো ট্যাপ করেও ব্যবহার করতে পারবেন।"
                        else -> "ভয়েস শুনতে সমস্যা হয়েছে—আবার চেষ্টা করুন বা নিচের বাটন ট্যাপ করুন।"
                    }
                    Log.w(TAG, "SpeechRecognizer error code=$error")
                    onError(message)
                }

                override fun onResults(results: Bundle?) {
                    onListeningChanged(false)
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    if (matches.isNotEmpty()) {
                        onFinalCandidates(matches)
                    } else {
                        onError("কোনো কথা শনাক্ত করা যায়নি। আবার চেষ্টা করুন।")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        onPartialResult(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )

        val intent = buildSpeechRecognitionIntent(context)
        runCatching {
            recognizer.startListening(intent)
        }.onFailure { err ->
            onListeningChanged(false)
            Log.e(TAG, "startListening failed", err)
            onError("মাইক্রোফোন চালু করা যায়নি। নিচের দ্রুত বাটন ব্যবহার করুন।")
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
    }

    fun stopAndRelease() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    companion object {
        fun canResolveSpeechActivity(context: Context): Boolean {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            return runCatching {
                intent.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)
        }

        fun buildSpeechRecognitionIntent(context: Context): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "বাংলায় বলুন: সকালের ওষুধ, স্ট্রিপ মেলান, প্রেসক্রিপশন স্ক্যান, বা ওষুধের নাম",
                )
            }
    }
}
