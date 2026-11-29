package com.medbhasha.android.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.medbhasha.android.domain.PrescriptionExtractionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

private const val TAG = "GeminiVisionExtractor"

/**
 * Strictly Optical Transcription Gateway via Firebase AI Logic (zero client API keys).
 * Enforces MedBhasha Rule #1: Gemini ONLY performs structured optical transcription
 * (responseMimeType = "application/json", responseSchema = Schema.obj(...)).
 * It NEVER checks drug interactions, diagnoses illness, or suggests alternatives.
 */
class GeminiVisionExtractor {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "documentType" to Schema.enumeration(
                values = listOf("PRESCRIPTION", "FOIL_STRIP", "MEDICINE_BOX"),
                description = "Whether the image is a doctor prescription, foil strip, or medicine box",
            ),
            "doctorOrClinicNote" to Schema.string(
                description = "Optional clinic header or general non-diagnostic transcription note",
            ),
            "lines" to Schema.array(
                description = "Every medicine line visually transcribed from the image",
                items = Schema.obj(
                    properties = mapOf(
                        "rawHandwrittenText" to Schema.string(
                            description = "Exact raw characters seen on the prescription or foil strip",
                        ),
                        "dosageForm" to Schema.string(
                            description = "Form such as Tab, Cap, Syp, Inj, Inhaler if printed/written",
                        ),
                        "suspectedBrandName" to Schema.string(
                            description = "Transcribed Bangladeshi medicine brand or generic printed name",
                        ),
                        "strength" to Schema.string(
                            description = "Strength such as 500mg, 665mg, 20mg, 5mg+20mg",
                        ),
                        "dosePattern" to Schema.string(
                            description = "Bangladeshi dosage shorthand e.g. 1+0+1, ১+০+১, 0+0+1, OD, BD, TDS",
                        ),
                        "mealInstructionRaw" to Schema.string(
                            description = "Meal timing e.g. খাবার আগে, খাবার পরে, before meal, after meal",
                        ),
                        "durationRaw" to Schema.string(
                            description = "Duration e.g. ৭ দিন, 7 days, 1 month, চলবে",
                        ),
                        "visionConfidence" to Schema.double(
                            description = "Strict optical legibility confidence from 0.0 to 1.0. Score < 0.85 if handwriting is smudged, ambiguous, cut off, or glare-obscured.",
                        ),
                    ),
                ),
            ),
        ),
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
                temperature = 0.1f
            },
            systemInstruction = content {
                text(
                    """
                    You are an optical transcription engine for Bangladeshi medical prescriptions and pharmacy foil strips.
                    STRICT CLINICAL SAFETY RULES:
                    1. ONLY transcribe visible text (brand name, dosage form, strength, Bangladeshi shorthand like 1+0+1, ১+০+১, খাবার আগে, খাবার পরে, চলবে).
                    2. NEVER diagnose disease, NEVER check drug interactions, NEVER recommend or substitute medicines.
                    3. Be conservatively calibrated on visionConfidence (0.0 to 1.0): if handwriting is cursive/ambiguous, cropped, blurry, or foil glare obscures letters, set visionConfidence strictly below 0.80 so the safety gatekeeper routes it to a pharmacist.
                    4. If no medicine text is visible, return an empty lines array.
                    """.trimIndent(),
                )
            },
        )
    }

    suspend fun extractFromBitmap(
        bitmap: Bitmap,
        isStripMode: Boolean,
    ): PrescriptionExtractionResult {
        val promptText = if (isStripMode) {
            "Transcribe the medicine brand name, generic name if visible, dosage form, and exact mg/mcg strength printed on this pharmacy foil strip or medicine pack. Set documentType to FOIL_STRIP."
        } else {
            "Transcribe every prescribed medicine line from this Bangladeshi prescription including raw text, dosage form, brand name, strength, Bangladeshi dosage pattern (e.g. 1+0+1, ১+০+১), meal timing (খাবার আগে/পরে), duration (e.g. ৭ দিন, চলবে), and honest visionConfidence (0.0 to 1.0)."
        }

        return try {
            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(bitmap)
                        text(promptText)
                    },
                )
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Vision transcription returned an empty response.")
            jsonParser.decodeFromString(PrescriptionExtractionResult.serializer(), rawJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini vision extraction timed out", e)
            throw IllegalStateException("Transcription timed out after 60 seconds. Please try again with a clearer image.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini vision extraction failed", e)
            throw e
        }
    }
}
