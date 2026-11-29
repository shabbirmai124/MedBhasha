package com.medbhasha.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.medbhasha.android.ai.GeminiVisionExtractor
import com.medbhasha.android.ai.configureAppCheck
import com.medbhasha.android.alarm.PillAlarmScheduler
import com.medbhasha.android.data.SqliteMedBhashaRepository
import com.medbhasha.android.ui.MedBhashaAppRoot
import com.medbhasha.android.ui.theme.MedBhashaTheme
import com.medbhasha.android.viewmodel.MedBhashaViewModel
import com.medbhasha.android.voice.AndroidBanglaVoiceSpeaker

class MainActivity : ComponentActivity() {

    private lateinit var voiceSpeaker: AndroidBanglaVoiceSpeaker
    private lateinit var viewModel: MedBhashaViewModel

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent BEFORE Compose, ViewModels, or Firebase AI
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val prefs = getSharedPreferences("medbhasha_prefs", Context.MODE_PRIVATE)
        val consentAccepted = prefs.getBoolean("clinical_consent_accepted", false)

        val repository = SqliteMedBhashaRepository(applicationContext)
        val visionExtractor = GeminiVisionExtractor()
        voiceSpeaker = AndroidBanglaVoiceSpeaker(applicationContext)
        val alarmScheduler = PillAlarmScheduler(applicationContext)

        viewModel = ViewModelProvider(
            this,
            MedBhashaViewModel.Factory(
                repository = repository,
                visionExtractor = visionExtractor,
                voiceSpeaker = voiceSpeaker,
                alarmScheduler = alarmScheduler,
                initiallyConsentAccepted = consentAccepted,
                onPersistConsentAccepted = {
                    prefs.edit().putBoolean("clinical_consent_accepted", true).apply()
                },
            ),
        )[MedBhashaViewModel::class.java]

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            MedBhashaTheme {
                MedBhashaAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onDestroy() {
        voiceSpeaker.shutdown()
        super.onDestroy()
    }
}
