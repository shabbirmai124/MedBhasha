package com.medbhasha.android.verification

import android.graphics.Bitmap
import kotlin.math.abs

sealed interface ImageQualityOutcome {
    data class Acceptable(
        val sharpnessScore: Double,
        val glareRatio: Double,
        val summaryBangla: String,
        val summaryEnglish: String,
    ) : ImageQualityOutcome

    data class Rejected(
        val isBlurry: Boolean,
        val hasGlare: Boolean,
        val sharpnessScore: Double,
        val glareRatio: Double,
        val warningBangla: String,
        val warningEnglish: String,
    ) : ImageQualityOutcome
}

object ImageQualityAnalyzer {

    private const val MIN_LAPLACIAN_VARIANCE = 22.0
    private const val MAX_SPECULAR_GLARE_RATIO = 0.24

    fun evaluateBitmap(bitmap: Bitmap, isStripMode: Boolean = false): ImageQualityOutcome {
        val sampleW = minOf(128, bitmap.width).coerceAtLeast(8)
        val sampleH = minOf(128, bitmap.height).coerceAtLeast(8)
        val luma = IntArray(sampleW * sampleH)
        for (y in 0 until sampleH) {
            val sy = (y * bitmap.height) / sampleH
            for (x in 0 until sampleW) {
                val sx = (x * bitmap.width) / sampleW
                val px = bitmap.getPixel(sx, sy)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                luma[y * sampleW + x] = (r * 299 + g * 587 + b * 114) / 1000
            }
        }
        return evaluateLumaGrid(luma, sampleW, sampleH, isStripMode)
    }

    fun evaluateLumaGrid(
        luma: IntArray,
        width: Int,
        height: Int,
        isStripMode: Boolean = false,
    ): ImageQualityOutcome {
        if (width < 4 || height < 4 || luma.size < width * height) {
            return ImageQualityOutcome.Acceptable(
                sharpnessScore = 100.0,
                glareRatio = 0.0,
                summaryBangla = "ছবির মান স্বাভাবিক।",
                summaryEnglish = "Image quality acceptable.",
            )
        }

        var sumLap = 0.0
        var sumLapSq = 0.0
        var lapCount = 0
        var brightPixels = 0

        for (i in 0 until width * height) {
            if (luma[i] >= 248) brightPixels++
        }

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val c = luma[row + x]
                val lap = (
                    -4 * c +
                        luma[row + x - 1] +
                        luma[row + x + 1] +
                        luma[row - width + x] +
                        luma[row + width + x]
                    ).toDouble()
                sumLap += lap
                sumLapSq += lap * lap
                lapCount++
            }
        }

        val mean = if (lapCount > 0) sumLap / lapCount else 0.0
        val variance = if (lapCount > 0) (sumLapSq / lapCount) - (mean * mean) else 0.0
        val glareRatio = brightPixels.toDouble() / (width * height).toDouble()

        val blurThreshold = if (isStripMode) MIN_LAPLACIAN_VARIANCE * 0.85 else MIN_LAPLACIAN_VARIANCE
        val glareThreshold = if (isStripMode) MAX_SPECULAR_GLARE_RATIO else 0.45

        val isBlurry = abs(variance) < blurThreshold
        val hasGlare = glareRatio > glareThreshold

        return if (isBlurry || hasGlare) {
            val warningBn = when {
                isBlurry && hasGlare ->
                    "ছবিটি ঝাপসা এবং আলো প্রতিফলিত হচ্ছে। স্ট্রিপ বা কাগজটি একটু কাত করে স্পষ্ট আলোয় আবার ছবি তুলুন।"
                hasGlare ->
                    "ওষুধের স্ট্রিপে ফ্ল্যাশ/আলোর ঝলক পড়েছে। ফ্ল্যাশ বন্ধ করে হালকা কাত করে ছবি তুলুন।"
                else ->
                    "ছবিটি স্পষ্ট নয় (ঝাপসা)। হাত স্থির রেখে কাছ থেকে পরিষ্কার ছবি তুলুন।"
            }
            val warningEn = when {
                isBlurry && hasGlare ->
                    "Image appears blurry with glare. Tilt slightly under even lighting and retake."
                hasGlare ->
                    "Foil glare detected. Turn off flash, tilt slightly, and retake."
                else ->
                    "Image appears blurry. Hold steady and capture closer in good light."
            }
            ImageQualityOutcome.Rejected(
                isBlurry = isBlurry,
                hasGlare = hasGlare,
                sharpnessScore = variance,
                glareRatio = glareRatio,
                warningBangla = warningBn,
                warningEnglish = warningEn,
            )
        } else {
            ImageQualityOutcome.Acceptable(
                sharpnessScore = variance,
                glareRatio = glareRatio,
                summaryBangla = "ছবির মান পরিষ্কার — নিরাপদ যাচাইয়ের জন্য প্রস্তুত।",
                summaryEnglish = "Clear capture — ready for verification.",
            )
        }
    }
}
