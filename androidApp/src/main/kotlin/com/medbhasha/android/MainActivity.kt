package com.medbhasha.android

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.medbhasha.data.DatabaseDriverFactory
import com.medbhasha.data.MedDatabaseRepository
import com.medbhasha.domain.MedicationScheduleItem
import com.medbhasha.presentation.MedBhashaApp
import com.medbhasha.presentation.PickedImagePayload
import com.medbhasha.presentation.PlatformCapabilities
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var voiceSpeaker: AndroidBanglaVoiceSpeaker
    private lateinit var alarmScheduler: PillAlarmScheduler
    private lateinit var repository: MedDatabaseRepository

    private var pendingImageCallback: ((PickedImagePayload) -> Unit)? = null
    private var showCameraDialogTitle by mutableStateOf<String?>(null)

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            if (grants[Manifest.permission.CAMERA] == true && pendingImageCallback != null) {
                showCameraDialogTitle = pendingCaptureModeTitle
            } else if (pendingImageCallback != null) {
                galleryLauncher.launch("image/*")
            }
        }

    private var pendingCaptureModeTitle: String = "প্রেসক্রিপশন স্ক্যান"

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            val cb = pendingImageCallback ?: return@registerForActivityResult
            pendingImageCallback = null
            if (uri == null) return@registerForActivityResult
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@registerForActivityResult
            val payload = compressAndAnalyzeBitmap(bytes, "gallery_${System.currentTimeMillis()}.jpg") ?: return@registerForActivityResult
            cb(payload)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val driver = DatabaseDriverFactory(applicationContext).createDriver()
        repository = MedDatabaseRepository(driver)
        voiceSpeaker = AndroidBanglaVoiceSpeaker(applicationContext)
        alarmScheduler = PillAlarmScheduler(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }

        val platformCapabilities = object : PlatformCapabilities {
            override val platformLabelBangla: String = "অ্যান্ড্রয়েড (Android)"

            override fun pickOrCapturePrescription(onImageReady: (PickedImagePayload) -> Unit) {
                startImageAcquisition("প্রেসক্রিপশনের ছবি তুলুন", onImageReady)
            }

            override fun pickOrCaptureStrip(onImageReady: (PickedImagePayload) -> Unit) {
                startImageAcquisition("ওষুধের স্ট্রিপের ছবি তুলুন", onImageReady)
            }

            override fun scheduleOfflineAlarms(items: List<MedicationScheduleItem>): String {
                return alarmScheduler.scheduleDailySlotAlarms(items)
            }

            override fun nowEpochMs(): Long = System.currentTimeMillis()
        }

        setContent {
            MedBhashaApp(
                repository = repository,
                voiceSpeaker = voiceSpeaker,
                platformCapabilities = platformCapabilities,
            )

            val dialogTitle = showCameraDialogTitle
            if (dialogTitle != null) {
                CameraCaptureDialog(
                    title = dialogTitle,
                    onImageCaptured = { capturedFile ->
                        showCameraDialogTitle = null
                        val cb = pendingImageCallback
                        pendingImageCallback = null
                        if (cb != null) {
                            val payload = compressFilePayload(capturedFile)
                            if (payload != null) cb(payload)
                        }
                    },
                    onPickFromGallery = {
                        showCameraDialogTitle = null
                        galleryLauncher.launch("image/*")
                    },
                    onDismiss = {
                        showCameraDialogTitle = null
                        pendingImageCallback = null
                    },
                )
            }
        }
    }

    private fun startImageAcquisition(title: String, onImageReady: (PickedImagePayload) -> Unit) {
        pendingImageCallback = onImageReady
        pendingCaptureModeTitle = title
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            showCameraDialogTitle = title
        } else {
            requestPermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }
    }

    private fun compressFilePayload(file: File): PickedImagePayload? {
        val raw = runCatching { file.readBytes() }.getOrNull() ?: return null
        return compressAndAnalyzeBitmap(raw, file.name, file.absolutePath)
    }

    private fun compressAndAnalyzeBitmap(
        rawBytes: ByteArray,
        displayName: String,
        localPath: String? = null,
    ): PickedImagePayload? {
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        val maxDim = 1280
        val scale = minOf(1.0, maxDim.toDouble() / maxOf(original.width, original.height).toDouble())
        val targetW = (original.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (original.height * scale).roundToInt().coerceAtLeast(1)

        val scaled = if (scale < 1.0) {
            Bitmap.createScaledBitmap(original, targetW, targetH, true)
        } else {
            original
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)

        val sampleW = minOf(128, scaled.width)
        val sampleH = minOf(128, scaled.height)
        val luma = IntArray(sampleW * sampleH)
        for (y in 0 until sampleH) {
            val sy = (y * scaled.height) / sampleH
            for (x in 0 until sampleW) {
                val sx = (x * scaled.width) / sampleW
                val px = scaled.getPixel(sx, sy)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                luma[y * sampleW + x] = (r * 299 + g * 587 + b * 114) / 1000
            }
        }

        if (scaled !== original) scaled.recycle()
        original.recycle()

        return PickedImagePayload(
            displayName = displayName,
            bytes = out.toByteArray(),
            mimeType = "image/jpeg",
            lumaGrid = luma,
            width = sampleW,
            height = sampleH,
            localPath = localPath,
        )
    }

    override fun onDestroy() {
        voiceSpeaker.shutdown()
        super.onDestroy()
    }
}
