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
                description = "Optional clinic header, date, or general non-diagnostic transcription note",
            ),
            "lines" to Schema.array(
                description = "Every distinct medicine line visually transcribed from the image",
                items = Schema.obj(
                    properties = mapOf(
                        "rawHandwrittenText" to Schema.string(
                            description = "Exact raw characters seen on the prescription or foil strip line",
                        ),
                        "dosageForm" to Schema.string(
                            description = "Dosage form such as Tab, Cap, Syp, Susp, Inj, Inhaler, Drop, Cream, Powder if printed or written",
                        ),
                        "suspectedBrandName" to Schema.string(
                            description = "Exact transcribed Bangladeshi medicine brand name (or generic name if written without brand)",
                        ),
                        "suspectedGenericName" to Schema.string(
                            description = "Printed active generic salt name if explicitly visible on the foil strip, box, or prescription (e.g., Paracetamol, Esomeprazole, Montelukast). Leave empty string if not visible.",
                        ),
                        "strength" to Schema.string(
                            description = "Exact printed or written strength such as 500mg, 665mg, 20mg, 500mg+20mg, 5mg+20mg, 50mcg, 20000IU",
                        ),
                        "dosePattern" to Schema.string(
                            description = "Bangladeshi dosage shorthand exactly as written e.g. 1+0+1, ১+০+১, 0+0+1, 1+1+1, OD, BD, TDS, QID, HS, SOS. Leave empty on foil strips.",
                        ),
                        "mealInstructionRaw" to Schema.string(
                            description = "Meal timing exactly as written e.g. খাবার আগে, খাবার পরে, খালি পেটে, ভরা পেটে, before meal, after meal, a.c., p.c.",
                        ),
                        "durationRaw" to Schema.string(
                            description = "Duration exactly as written e.g. ৫ দিন, ৭ দিন, 14 days, ১ মাস, চলবে, continue",
                        ),
                        "visionConfidence" to Schema.double(
                            description = "Honest optical legibility confidence from 0.0 to 1.0. Score < 0.85 if handwriting is smudged, cursive/ambiguous, cut off, or foil glare obscures letters.",
                        ),
                    ),
                    optionalProperties = listOf("suspectedGenericName"),
                ),
            ),
        ),
        optionalProperties = listOf("doctorOrClinicNote"),
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
                temperature = 0.0f
            },
            systemInstruction = content {
                text(
                    """
                    You are a high-precision optical transcription engine for Bangladeshi medical prescriptions, pharmacy foil blister strips, and medicine packs.
                    STRICT CLINICAL SAFETY RULES:
                    1. ONLY transcribe visible text faithfully: brand name, printed generic salt (if visible), dosage form (Tab/Cap/Syp/Inj/Inhaler), strength (mg/mcg/IU), Bangladeshi dosage shorthand (1+0+1, ১+০+১, 0+0+1, 1+1+1, OD, BD, TDS, HS, SOS), meal timing (খাবার আগে, খাবার পরে, খালি পেটে, ac, pc), and duration (৭ দিন, ১ মাস, চলবে).
                    2. NEVER diagnose disease, NEVER check drug interactions, NEVER invent missing letters, NEVER recommend or substitute medicines.
                    3. On Bangladeshi prescriptions: read each numbered or bulleted Rx line under "Rx" carefully; convert Bengali or English dosage markings accurately without mixing lines.
                    4. On aluminum foil blister strips or medicine cartons: text is often rotated, diagonal, or repeated across the foil—read BOTH the commercial brand name into suspectedBrandName AND the printed USP/BP/INN generic salt name into suspectedGenericName, plus exact strength.
                    5. Be conservatively calibrated on visionConfidence (0.0 to 1.0): if printed text is crisp and unambiguous, score 0.90–0.98; if cursive handwriting is messy, smudged, partially obscured by glare, or could be read as two different drugs (e.g., Losec vs Lasix), score strictly below 0.80 so the clinical safety gatekeeper routes it to a pharmacist.
                    6. If no medicine text is visible, return an empty lines array.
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
            "Carefully read this pharmacy blister foil strip or medicine pack (even if text is diagonal or repeated). Transcribe the exact brand name (suspectedBrandName), printed generic active ingredient (suspectedGenericName), dosage form, and exact mg/mcg/IU strength. Set documentType to FOIL_STRIP."
        } else {
            "Carefully read every prescribed medicine line in this Bangladeshi prescription from top to bottom. For each medicine return exact rawHandwrittenText, dosageForm, suspectedBrandName, suspectedGenericName (only if written), strength, Bangladeshi dosePattern (e.g. 1+0+1, ১+০+১, 0+0+1, OD, BD, TDS, HS), mealInstructionRaw (খাবার আগে/পরে/খালি পেটে), durationRaw (৭ দিন, ১ মাস, চলবে), and calibrated visionConfidence (0.0 to 1.0)."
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
            val decoded = jsonParser.decodeFromString(PrescriptionExtractionResult.serializer(), rawJson)
            decoded.copy(
                lines = decoded.lines
                    .filter { it.suspectedBrandName.isNotBlank() || it.suspectedGenericName.isNotBlank() || it.rawHandwrittenText.isNotBlank() }
                    .map { line ->
                        line.copy(
                            rawHandwrittenText = line.rawHandwrittenText.trim(),
                            dosageForm = line.dosageForm.trim(),
                            suspectedBrandName = line.suspectedBrandName.trim(),
                            suspectedGenericName = line.suspectedGenericName.trim(),
                            strength = line.strength.trim(),
                            dosePattern = line.dosePattern.trim(),
                            mealInstructionRaw = line.mealInstructionRaw.trim(),
                            durationRaw = line.durationRaw.trim(),
                            visionConfidence = line.visionConfidence.coerceIn(0.0, 1.0),
                        )
                    },
            )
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
