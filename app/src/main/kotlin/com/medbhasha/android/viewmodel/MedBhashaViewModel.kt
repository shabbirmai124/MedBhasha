package com.medbhasha.android.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.medbhasha.android.ai.GeminiVisionExtractor
import com.medbhasha.android.alarm.PillAlarmScheduler
import com.medbhasha.android.data.MedBhashaRepository
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.DatabaseStats
import com.medbhasha.android.domain.DoseSlot
import com.medbhasha.android.domain.ExtractedMedicineLine
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.domain.MedicationScheduleItem
import com.medbhasha.android.domain.ParsedDosage
import com.medbhasha.android.domain.PrescriptionExtractionResult
import com.medbhasha.android.domain.StripCheckResult
import com.medbhasha.android.domain.VerificationReport
import com.medbhasha.android.verification.ImageQualityAnalyzer
import com.medbhasha.android.verification.ImageQualityOutcome
import com.medbhasha.android.verification.MedBhashaCoordinator
import com.medbhasha.android.voice.BanglaVoiceCommandRouter
import com.medbhasha.android.voice.BanglaVoiceScriptBuilder
import com.medbhasha.android.voice.BanglaVoiceSpeaker
import com.medbhasha.android.voice.VoiceIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "MedBhashaViewModel"

enum class CatalogCategory(
    val labelBangla: String,
    val labelEnglish: String,
) {
    ALL("সব ওষুধ", "All"),
    PAIN("জ্বর ও ব্যথা", "Fever & Pain"),
    GASTRIC("গ্যাস্ট্রিক", "Gastric / PPI"),
    HEART("হার্ট ও প্রেসার", "Heart & BP"),
    DIABETES("ডায়াবেটিস", "Diabetes"),
    ANTIBIOTIC("অ্যান্টিবায়োটিক", "Antibiotics"),
    ALLERGY("অ্যালার্জি ও শ্বাস", "Allergy & Asthma"),
    NEURO("স্নায়ু ও ঘুম", "Neuro & Sleep"),
    SUPPLEMENTS("থাইরয়েড ও ভিটামিন", "Thyroid & Vitamins"),
}

enum class VoiceNavigationAction {
    OPEN_PRESCRIPTION_CAMERA,
    OPEN_STRIP_CAMERA,
    OPEN_CATALOG,
    OPEN_PILLBOX,
}

data class VoiceAssistantUiState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val lastTranscript: String = "",
    val lastReplyBangla: String = "",
    val isSafetyRefusal: Boolean = false,
)

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val messageBangla: String, val messageEnglish: String) : ScanUiState
    data class QualityWarning(val outcome: ImageQualityOutcome.Rejected, val pendingBitmap: Bitmap) : ScanUiState
    data class Result(
        val report: VerificationReport,
        val qualityInfo: ImageQualityOutcome.Acceptable? = null,
        val scanPreviewBitmap: Bitmap? = null,
    ) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface StripUiState {
    data object Idle : StripUiState
    data object Scanning : StripUiState
    data class QualityWarning(val outcome: ImageQualityOutcome.Rejected, val pendingBitmap: Bitmap) : StripUiState
    data class Checked(val result: StripCheckResult) : StripUiState
    data class Error(val message: String) : StripUiState
}

data class MedBhashaUiState(
    val language: AppLanguage = AppLanguage.BILINGUAL,
    val showDisclaimerDialog: Boolean = true,
    val dbStats: DatabaseStats = DatabaseStats(0, 0, 0, 0),
    val scanState: ScanUiState = ScanUiState.Idle,
    val stripState: StripUiState = StripUiState.Idle,
    val selectedPrescribedBrand: BdBrandRecord? = null,
    val activeSchedules: List<MedicationScheduleItem> = emptyList(),
    val pillboxAlerts: List<ClinicalSafetyAlert> = emptyList(),
    val takenDoseKeysToday: Set<String> = emptySet(),
    val todayDateKey: String = "",
    val catalogQuery: String = "",
    val selectedCategory: CatalogCategory = CatalogCategory.ALL,
    val allCatalogBrands: List<BdBrandRecord> = emptyList(),
    val catalogResults: List<BdBrandRecord> = emptyList(),
    val interactionCheckBrands: List<BdBrandRecord> = emptyList(),
    val interactionCheckAlerts: List<ClinicalSafetyAlert> = emptyList(),
    val voiceAssistant: VoiceAssistantUiState = VoiceAssistantUiState(),
    val pendingVoiceAction: VoiceNavigationAction? = null,
    val bannerMessage: String? = null,
)

class MedBhashaViewModel(
    private val repository: MedBhashaRepository,
    private val visionExtractor: GeminiVisionExtractor,
    private val voiceSpeaker: BanglaVoiceSpeaker,
    private val alarmScheduler: PillAlarmScheduler,
    initiallyConsentAccepted: Boolean,
    private val onPersistConsentAccepted: () -> Unit,
) : ViewModel() {

    private val coordinator = MedBhashaCoordinator(repository)
    private val _uiState = MutableStateFlow(
        MedBhashaUiState(
            showDisclaimerDialog = !initiallyConsentAccepted,
            todayDateKey = currentDateKey(),
        ),
    )
    val uiState: StateFlow<MedBhashaUiState> = _uiState.asStateFlow()

    init {
        refreshLocalData()
    }

    fun refreshLocalData() {
        viewModelScope.launch(Dispatchers.IO) {
            val stats = repository.getDatabaseStats()
            val schedules = repository.getActiveSchedules()
            val alerts = coordinator.checkPillboxSafety(schedules)
            val dateKey = currentDateKey()
            val taken = repository.getTakenDoseKeys(dateKey)
            val allBrands = repository.getAllBrands()
            val filteredCatalog = filterCatalog(
                allBrands = allBrands,
                query = _uiState.value.catalogQuery,
                category = _uiState.value.selectedCategory,
            )
            val defaultBrand = _uiState.value.selectedPrescribedBrand
                ?: allBrands.firstOrNull { it.brandName.equals("Sergel", ignoreCase = true) && it.strength == "20mg" }
                ?: allBrands.firstOrNull()

            _uiState.update { state ->
                state.copy(
                    dbStats = stats,
                    activeSchedules = schedules,
                    pillboxAlerts = alerts,
                    takenDoseKeysToday = taken,
                    todayDateKey = dateKey,
                    allCatalogBrands = allBrands,
                    catalogResults = filteredCatalog,
                    selectedPrescribedBrand = defaultBrand,
                )
            }
        }
    }

    fun acceptDisclaimer() {
        onPersistConsentAccepted()
        _uiState.update { it.copy(showDisclaimerDialog = false) }
    }

    fun openDisclaimer() {
        _uiState.update { it.copy(showDisclaimerDialog = true) }
    }

    fun cycleLanguage() {
        _uiState.update { state ->
            val next = when (state.language) {
                AppLanguage.BILINGUAL -> AppLanguage.BANGLA
                AppLanguage.BANGLA -> AppLanguage.ENGLISH
                AppLanguage.ENGLISH -> AppLanguage.BILINGUAL
            }
            state.copy(language = next)
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun speak(banglaText: String, englishText: String = banglaText) {
        when (_uiState.value.language) {
            AppLanguage.ENGLISH -> voiceSpeaker.speakEnglish(englishText)
            AppLanguage.BANGLA, AppLanguage.BILINGUAL -> voiceSpeaker.speakBangla(banglaText)
        }
    }

    fun stopSpeaking() {
        voiceSpeaker.stop()
    }

    // ==================== PRESCRIPTION SCANNING ====================

    fun processPrescriptionImage(bitmap: Bitmap, bypassQualityCheck: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    scanState = ScanUiState.Scanning(
                        messageBangla = "ছবির মান ও প্রেসক্রিপশন বিশ্লেষণ চলছে...",
                        messageEnglish = "Checking image quality & transcribing prescription...",
                    ),
                )
            }

            try {
                val quality = withContext(Dispatchers.Default) {
                    ImageQualityAnalyzer.evaluateBitmap(bitmap, isStripMode = false)
                }

                if (!bypassQualityCheck && quality is ImageQualityOutcome.Rejected) {
                    speak(quality.warningBangla, quality.warningEnglish)
                    _uiState.update { it.copy(scanState = ScanUiState.QualityWarning(quality, bitmap)) }
                    return@launch
                }

                val extraction = withContext(Dispatchers.IO) {
                    visionExtractor.extractFromBitmap(bitmap, isStripMode = false)
                }

                if (extraction.lines.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            scanState = ScanUiState.Error(
                                "কোনো ওষুধের লাইন পড়া যায়নি। স্পষ্ট আলোয় প্রেসক্রিপশনের কাছে ধরে আবার ছবি তুলুন। / No medicine lines detected in image.",
                            ),
                        )
                    }
                    return@launch
                }

                val report = withContext(Dispatchers.IO) {
                    coordinator.verifyExtraction(
                        extraction = extraction,
                        sourceLabel = "Gemini Vision Optical Transcription",
                    )
                }

                val qualityAccepted = quality as? ImageQualityOutcome.Acceptable
                val firstVerifiedBrand = report.items.firstOrNull { it.activeBrand != null }?.activeBrand
                _uiState.update { state ->
                    state.copy(
                        scanState = ScanUiState.Result(
                            report = report,
                            qualityInfo = qualityAccepted,
                            scanPreviewBitmap = bitmap,
                        ),
                        selectedPrescribedBrand = firstVerifiedBrand ?: state.selectedPrescribedBrand,
                    )
                }

                val summaryBn = if (report.pharmacistRequiredCount > 0) {
                    "মোট ${BanglaClinicalStrings.toBanglaDigits(report.items.size.toString())}টি ওষুধ পাওয়া গেছে। ${BanglaClinicalStrings.toBanglaDigits(report.pharmacistRequiredCount.toString())}টি ওষুধের নাম অস্পষ্ট—ফার্মাসিস্টকে দেখিয়ে নিশ্চিত হন।"
                } else {
                    "সফলভাবে ${BanglaClinicalStrings.toBanglaDigits(report.verifiedCount.toString())}টি ওষুধ যাচাই সম্পন্ন হয়েছে।"
                }
                speak(summaryBn, "Verified ${report.verifiedCount} medicines. ${report.pharmacistRequiredCount} require pharmacist confirmation.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prescription scan failed", e)
                _uiState.update {
                    it.copy(
                        scanState = ScanUiState.Error(
                            e.localizedMessage ?: "Prescription transcription failed. Please verify internet connection and try again.",
                        ),
                    )
                }
            }
        }
    }

    fun verifyManualPrescriptionText(rawText: String) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                val parsed = coordinator.parseManualPrescriptionText(rawText)
                coordinator.verifyExtraction(parsed, sourceLabel = "Manual Prescription Entry")
            }
            val firstBrand = report.items.firstOrNull { it.activeBrand != null }?.activeBrand
            _uiState.update { state ->
                state.copy(
                    scanState = ScanUiState.Result(report),
                    selectedPrescribedBrand = firstBrand ?: state.selectedPrescribedBrand,
                )
            }
        }
    }

    /**
     * Runs an authentic deterministic verification check of the 4 clinical safety scenarios
     * (typo recovery, LASA collision gatekeeper, duplicate active salt, DDInter interaction)
     * 100% locally via FuzzyDrugResolver + InteractionChecker + medbhasha_v1.db.
     */
    fun runSafetySelfCheckScenario(scenarioIndex: Int) {
        val extraction = when (scenarioIndex) {
            0 -> PrescriptionExtractionResult(
                documentType = "PRESCRIPTION",
                doctorOrClinicNote = "Safety Check: Typo Recovery + Duplicate Salt (Paracetamol)",
                lines = listOf(
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Tab. Npa Ext 665mg 1+0+1 খাবার পরে ৫ দিন",
                        dosageForm = "Tab",
                        suspectedBrandName = "Npa Ext",
                        strength = "665mg",
                        dosePattern = "১+০+১",
                        mealInstructionRaw = "খাবার পরে",
                        durationRaw = "৫ দিন",
                        visionConfidence = 0.93,
                    ),
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Tab. Ace 500mg 1+1+1 খাবার পরে ৫ দিন",
                        dosageForm = "Tab",
                        suspectedBrandName = "Ace",
                        strength = "500mg",
                        dosePattern = "1+1+1",
                        mealInstructionRaw = "খাবার পরে",
                        durationRaw = "5 days",
                        visionConfidence = 0.96,
                    ),
                ),
            )
            1 -> PrescriptionExtractionResult(
                documentType = "PRESCRIPTION",
                doctorOrClinicNote = "Safety Check: LASA Collision + <0.85 Confidence Gatekeeper",
                lines = listOf(
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Tab. Losek 20mg 1+0+1 খাবার আগে ১৪ দিন",
                        dosageForm = "Tab",
                        suspectedBrandName = "Losek",
                        strength = "20mg",
                        dosePattern = "1+0+1",
                        mealInstructionRaw = "খাবার আগে",
                        durationRaw = "১৪ দিন",
                        visionConfidence = 0.92,
                    ),
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Cap. Srg... 20mg 1+0+0 খাবার আগে",
                        dosageForm = "Cap",
                        suspectedBrandName = "Srg",
                        strength = "20mg",
                        dosePattern = "1+0+0",
                        mealInstructionRaw = "খাবার আগে",
                        durationRaw = "চলবে",
                        visionConfidence = 0.74,
                    ),
                ),
            )
            else -> PrescriptionExtractionResult(
                documentType = "PRESCRIPTION",
                doctorOrClinicNote = "Safety Check: Cardiac DDInter Interaction (Clopidogrel + Esomeprazole)",
                lines = listOf(
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Tab. Clopid 75mg 0+1+0 খাবার পরে চলবে",
                        dosageForm = "Tab",
                        suspectedBrandName = "Clopid",
                        strength = "75mg",
                        dosePattern = "0+1+0",
                        mealInstructionRaw = "খাবার পরে",
                        durationRaw = "চলবে",
                        visionConfidence = 0.97,
                    ),
                    ExtractedMedicineLine(
                        rawHandwrittenText = "Tab. Maxpro 20mg 1+0+1 খাবার আগে ১ মাস",
                        dosageForm = "Tab",
                        suspectedBrandName = "Maxpro",
                        strength = "20mg",
                        dosePattern = "1+0+1",
                        mealInstructionRaw = "খাবার আগে",
                        durationRaw = "১ মাস",
                        visionConfidence = 0.96,
                    ),
                ),
            )
        }

        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                coordinator.verifyExtraction(extraction, sourceLabel = "Deterministic Engine Verification")
            }
            val firstBrand = report.items.firstOrNull { it.activeBrand != null }?.activeBrand
            _uiState.update { state ->
                state.copy(
                    scanState = ScanUiState.Result(report),
                    selectedPrescribedBrand = firstBrand ?: state.selectedPrescribedBrand,
                )
            }
        }
    }

    fun confirmPharmacistCandidate(lineId: String, chosenBrand: BdBrandRecord) {
        val current = _uiState.value.scanState as? ScanUiState.Result ?: return
        viewModelScope.launch {
            val updatedItems = current.report.items.map { item ->
                if (item.id == lineId) {
                    item.copy(
                        confirmedBrandOverride = chosenBrand,
                        banglaVoiceScript = BanglaVoiceScriptBuilder.buildScheduleScriptBangla(chosenBrand, item.parsedDosage),
                        englishVoiceScript = BanglaVoiceScriptBuilder.buildScheduleScriptEnglish(chosenBrand, item.parsedDosage),
                    )
                } else {
                    item
                }
            }
            val refreshedAlerts = withContext(Dispatchers.IO) {
                coordinator.computeSafetyAlerts(updatedItems)
            }
            val updatedReport = current.report.copy(
                items = updatedItems,
                safetyAlerts = refreshedAlerts,
                verifiedCount = updatedItems.count { it.canAutoSchedule },
                pharmacistRequiredCount = updatedItems.count { !it.canAutoSchedule },
            )
            _uiState.update {
                it.copy(
                    scanState = ScanUiState.Result(updatedReport, current.qualityInfo, current.scanPreviewBitmap),
                    bannerMessage = "ফার্মাসিস্ট নিশ্চিতকরণ সম্পন্ন: ${chosenBrand.brandName} ${chosenBrand.strength}",
                )
            }
        }
    }

    fun addVerifiedLineToPillbox(lineId: String) {
        val current = _uiState.value.scanState as? ScanUiState.Result ?: return
        val item = current.report.items.firstOrNull { it.id == lineId } ?: return
        val brand = item.activeBrand ?: return
        if (!item.canAutoSchedule) return

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.insertSchedule(
                    MedicationScheduleItem(
                        id = 0,
                        brandName = brand.brandName,
                        genericId = brand.genericId,
                        genericName = brand.generic.genericName,
                        strength = brand.strength,
                        dosageForm = brand.dosageForm,
                        morningQty = item.parsedDosage.morning,
                        noonQty = item.parsedDosage.noon,
                        nightQty = item.parsedDosage.night,
                        mealInstruction = item.parsedDosage.mealInstruction,
                        durationDays = item.parsedDosage.durationDays,
                        isContinuous = item.parsedDosage.isContinuous,
                        banglaTtsScript = item.banglaVoiceScript,
                        englishScript = item.englishVoiceScript,
                        isPharmacistVerified = true,
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
            val updatedItems = current.report.items.map {
                if (it.id == lineId) it.copy(addedToPillbox = true) else it
            }
            _uiState.update {
                it.copy(
                    scanState = ScanUiState.Result(
                        report = current.report.copy(items = updatedItems),
                        qualityInfo = current.qualityInfo,
                        scanPreviewBitmap = current.scanPreviewBitmap,
                    ),
                    bannerMessage = "${brand.brandName} ${brand.strength} অফলাইন পিলবক্সে যোগ হয়েছে।",
                )
            }
            refreshLocalData()
        }
    }

    fun resetScan() {
        _uiState.update { it.copy(scanState = ScanUiState.Idle) }
    }

    // ==================== STRIP RECONCILIATION ====================

    fun selectPrescribedBrandForStrip(brand: BdBrandRecord) {
        _uiState.update {
            it.copy(
                selectedPrescribedBrand = brand,
                stripState = StripUiState.Idle,
            )
        }
    }

    fun processStripImage(bitmap: Bitmap, bypassQualityCheck: Boolean = false) {
        val prescribed = _uiState.value.selectedPrescribedBrand ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(stripState = StripUiState.Scanning) }
            try {
                val quality = withContext(Dispatchers.Default) {
                    ImageQualityAnalyzer.evaluateBitmap(bitmap, isStripMode = true)
                }
                if (!bypassQualityCheck && quality is ImageQualityOutcome.Rejected) {
                    speak(quality.warningBangla, quality.warningEnglish)
                    _uiState.update { it.copy(stripState = StripUiState.QualityWarning(quality, bitmap)) }
                    return@launch
                }

                val extraction = withContext(Dispatchers.IO) {
                    visionExtractor.extractFromBitmap(bitmap, isStripMode = true)
                }
                val firstLine = extraction.lines.firstOrNull()
                if (firstLine == null) {
                    _uiState.update {
                        it.copy(
                            stripState = StripUiState.Error(
                                "স্ট্রিপের লেখা পড়া যায়নি। ফ্ল্যাশ বন্ধ করে কাত করে স্পষ্ট ছবি তুলুন। / Could not read foil strip text.",
                            ),
                        )
                    }
                    return@launch
                }

                val result = withContext(Dispatchers.IO) {
                    coordinator.reconcileStrip(prescribed, firstLine)
                }
                _uiState.update { it.copy(stripState = StripUiState.Checked(result)) }
                speakStripResult(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Strip scan failed", e)
                _uiState.update {
                    it.copy(stripState = StripUiState.Error(e.localizedMessage ?: "Strip verification failed."))
                }
            }
        }
    }

    fun checkManualStripText(stripText: String) {
        val prescribed = _uiState.value.selectedPrescribedBrand ?: return
        if (stripText.isBlank()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val parsed = coordinator.parseManualPrescriptionText(stripText).lines.firstOrNull()
                    ?: ExtractedMedicineLine(
                        rawHandwrittenText = stripText,
                        suspectedBrandName = stripText,
                        visionConfidence = 0.96,
                    )
                coordinator.reconcileStrip(prescribed, parsed)
            }
            _uiState.update { it.copy(stripState = StripUiState.Checked(result)) }
            speakStripResult(result)
        }
    }

    private fun speakStripResult(result: StripCheckResult) {
        when (result) {
            is StripCheckResult.Matched -> speak(result.banglaMessage, result.englishMessage)
            is StripCheckResult.Mismatch -> speak(result.banglaMessage, result.englishMessage)
            is StripCheckResult.UncertainRequirePharmacist -> speak(result.reasonBangla, result.reasonEnglish)
        }
    }

    // ==================== OFFLINE PILLBOX ====================

    fun addManualSchedule(
        brand: BdBrandRecord,
        morning: Int,
        noon: Int,
        night: Int,
        mealInstruction: MealInstruction,
        durationDays: Int?,
        isContinuous: Boolean,
    ) {
        viewModelScope.launch {
            val dosage = ParsedDosage(
                morning = morning,
                noon = noon,
                night = night,
                mealInstruction = mealInstruction,
                durationDays = durationDays,
                isContinuous = isContinuous,
                normalizedPattern = "$morning+$noon+$night",
            )
            val bnScript = BanglaVoiceScriptBuilder.buildScheduleScriptBangla(brand, dosage)
            val enScript = BanglaVoiceScriptBuilder.buildScheduleScriptEnglish(brand, dosage)

            withContext(Dispatchers.IO) {
                repository.insertSchedule(
                    MedicationScheduleItem(
                        id = 0,
                        brandName = brand.brandName,
                        genericId = brand.genericId,
                        genericName = brand.generic.genericName,
                        strength = brand.strength,
                        dosageForm = brand.dosageForm,
                        morningQty = morning,
                        noonQty = noon,
                        nightQty = night,
                        mealInstruction = mealInstruction,
                        durationDays = durationDays,
                        isContinuous = isContinuous,
                        banglaTtsScript = bnScript,
                        englishScript = enScript,
                        isPharmacistVerified = true,
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
            _uiState.update { it.copy(bannerMessage = "${brand.brandName} ${brand.strength} পিলবক্সে সংরক্ষিত হয়েছে।") }
            refreshLocalData()
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.deleteSchedule(scheduleId)
            }
            refreshLocalData()
        }
    }

    fun toggleDoseTaken(scheduleId: Long, slot: DoseSlot) {
        viewModelScope.launch {
            val dateKey = currentDateKey()
            withContext(Dispatchers.IO) {
                repository.toggleDoseTaken(scheduleId, dateKey, slot, System.currentTimeMillis())
            }
            val taken = withContext(Dispatchers.IO) { repository.getTakenDoseKeys(dateKey) }
            _uiState.update { it.copy(takenDoseKeysToday = taken, todayDateKey = dateKey) }
        }
    }

    fun scheduleOfflineAlarms() {
        val schedules = _uiState.value.activeSchedules
        val msg = alarmScheduler.scheduleDailySlotAlarms(schedules)
        _uiState.update { it.copy(bannerMessage = msg) }
        speak(msg, "Offline medication alarms scheduled.")
    }

    // ==================== CATALOG & INTERACTION CHECKER ====================

    fun updateCatalogQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                catalogQuery = query,
                catalogResults = filterCatalog(
                    allBrands = state.allCatalogBrands,
                    query = query,
                    category = state.selectedCategory,
                ),
            )
        }
    }

    fun selectCatalogCategory(category: CatalogCategory) {
        _uiState.update { state ->
            state.copy(
                selectedCategory = category,
                catalogResults = filterCatalog(
                    allBrands = state.allCatalogBrands,
                    query = state.catalogQuery,
                    category = category,
                ),
            )
        }
    }

    private fun filterCatalog(
        allBrands: List<BdBrandRecord>,
        query: String,
        category: CatalogCategory,
    ): List<BdBrandRecord> {
        val byCategory = if (category == CatalogCategory.ALL) {
            allBrands
        } else {
            allBrands.filter { matchesCategory(it.generic.drugClass, category) }
        }
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return byCategory
        val norm = BanglaClinicalStrings.normalizeFullName(trimmed)
        return byCategory.filter { b ->
            b.brandName.lowercase().contains(trimmed) ||
                b.normalizedName.contains(norm) ||
                b.generic.genericName.lowercase().contains(trimmed) ||
                b.generic.drugClass.lowercase().contains(trimmed) ||
                b.manufacturer.lowercase().contains(trimmed)
        }
    }

    private fun matchesCategory(drugClass: String, category: CatalogCategory): Boolean {
        val c = drugClass.lowercase()
        return when (category) {
            CatalogCategory.ALL -> true
            CatalogCategory.PAIN -> c.contains("analgesic") || c.contains("nsaid") || c.contains("pain") || c.contains("opioid") || c.contains("muscle") || c.contains("uric") || c.contains("steroid")
            CatalogCategory.GASTRIC -> c.contains("ppi") || c.contains("p-cab") || c.contains("h2") || c.contains("antacid") || c.contains("antispasmodic") || c.contains("antiemetic") || c.contains("prokinetic") || c.contains("laxative") || c.contains("bile")
            CatalogCategory.HEART -> c.contains("antiplatelet") || c.contains("antihypertensive") || c.contains("calcium channel") || c.contains("arb") || c.contains("ace inhibitor") || c.contains("arni") || c.contains("beta-blocker") || c.contains("statin") || c.contains("anticoagulant") || c.contains("diuretic") || c.contains("antianginal")
            CatalogCategory.DIABETES -> c.contains("antidiabetic") || c.contains("dpp-4") || c.contains("sglt2") || c.contains("biguanide") || c.contains("sulfonylurea")
            CatalogCategory.ANTIBIOTIC -> c.contains("antibiotic") || c.contains("antimicrobial") || c.contains("antifungal")
            CatalogCategory.ALLERGY -> c.contains("antihistamine") || c.contains("leukotriene") || c.contains("bronchodilator") || c.contains("mucolytic") || c.contains("inhaled")
            CatalogCategory.NEURO -> c.contains("neuropathic") || c.contains("benzodiazepine") || c.contains("ssri") || c.contains("antidepressant") || c.contains("sedative")
            CatalogCategory.SUPPLEMENTS -> c.contains("thyroid") || c.contains("prostate") || c.contains("mineral") || c.contains("vitamin") || c.contains("hematinic") || c.contains("electrolyte")
        }
    }

    // ==================== GUIDED BANGLA VOICE ASSISTANT ====================

    fun setVoiceListening(listening: Boolean) {
        _uiState.update { state ->
            state.copy(
                voiceAssistant = state.voiceAssistant.copy(
                    isListening = listening,
                    partialTranscript = if (listening) "" else state.voiceAssistant.partialTranscript,
                ),
            )
        }
    }

    fun updateVoicePartialTranscript(partial: String) {
        _uiState.update { state ->
            state.copy(voiceAssistant = state.voiceAssistant.copy(partialTranscript = partial))
        }
    }

    fun reportVoiceError(messageBangla: String) {
        _uiState.update { state ->
            state.copy(
                voiceAssistant = state.voiceAssistant.copy(
                    isListening = false,
                    lastReplyBangla = messageBangla,
                    isSafetyRefusal = false,
                ),
            )
        }
    }

    fun consumePendingVoiceAction() {
        _uiState.update { it.copy(pendingVoiceAction = null) }
    }

    fun clearVoiceStatus() {
        _uiState.update { state ->
            state.copy(
                voiceAssistant = state.voiceAssistant.copy(
                    isListening = false,
                    partialTranscript = "",
                    lastReplyBangla = "",
                    isSafetyRefusal = false,
                ),
            )
        }
    }

    fun handleSpokenVoiceCommand(transcript: String) {
        handleSpokenVoiceCandidates(listOf(transcript))
    }

    fun handleSpokenVoiceCandidates(candidates: List<String>) {
        val (matchedTranscript, intent) = BanglaVoiceCommandRouter.routeSpokenCandidates(candidates)
        when (intent) {
            is VoiceIntent.SafetyRefusal -> {
                _uiState.update { state ->
                    state.copy(
                        voiceAssistant = VoiceAssistantUiState(
                            isListening = false,
                            lastTranscript = matchedTranscript,
                            lastReplyBangla = intent.fixedBanglaReply,
                            isSafetyRefusal = true,
                        ),
                        bannerMessage = intent.fixedBanglaReply,
                    )
                }
                speak(intent.fixedBanglaReply, intent.fixedEnglishReply)
            }
            VoiceIntent.ReadMorningSchedule -> readSlotScheduleAloud(matchedTranscript, DoseSlot.MORNING)
            VoiceIntent.ReadNoonSchedule -> readSlotScheduleAloud(matchedTranscript, DoseSlot.NOON)
            VoiceIntent.ReadNightSchedule -> readSlotScheduleAloud(matchedTranscript, DoseSlot.NIGHT)
            VoiceIntent.ReadAllSchedule -> readAllScheduleAloud(matchedTranscript)
            VoiceIntent.OpenPrescriptionScanner -> {
                val replyBn = "প্রেসক্রিপশন স্ক্যান করার জন্য ক্যামেরা খোলা হচ্ছে।"
                val replyEn = "Opening prescription camera scanner."
                updateVoiceReply(matchedTranscript, replyBn, false, VoiceNavigationAction.OPEN_PRESCRIPTION_CAMERA)
                speak(replyBn, replyEn)
            }
            VoiceIntent.OpenStripScanner -> {
                val replyBn = "ওষুধের পাতা বা স্ট্রিপ মিলিয়ে দেখার ক্যামেরা খোলা হচ্ছে।"
                val replyEn = "Opening pharmacy foil strip scanner."
                updateVoiceReply(matchedTranscript, replyBn, false, VoiceNavigationAction.OPEN_STRIP_CAMERA)
                speak(replyBn, replyEn)
            }
            VoiceIntent.OpenCatalog -> {
                val replyBn = "বাংলাদেশি ওষুধের অফলাইন তালিকা খোলা হচ্ছে।"
                val replyEn = "Opening offline Bangladeshi medicine catalog."
                updateVoiceReply(matchedTranscript, replyBn, false, VoiceNavigationAction.OPEN_CATALOG)
                speak(replyBn, replyEn)
            }
            VoiceIntent.MarkDoseTaken -> markCurrentSlotDosesTaken(matchedTranscript)
            VoiceIntent.ExplainCurrentMedicine -> explainActiveMedicineAloud(matchedTranscript)
            is VoiceIntent.Unrecognized -> {
                // Before returning unrecognized, check if the user spoke a medicine brand/generic from our 279-brand catalog!
                val mentionedBrand = findMentionedCatalogBrand(candidates)
                if (mentionedBrand != null) {
                    val bn = "${mentionedBrand.brandName} ${mentionedBrand.strength} (${mentionedBrand.generic.genericName})। ${mentionedBrand.generic.banglaPurpose} সতর্কতা: ${mentionedBrand.generic.banglaWarning}"
                    val en = "${mentionedBrand.brandName} ${mentionedBrand.strength}, generic ${mentionedBrand.generic.genericName}. ${mentionedBrand.generic.englishPurpose}"
                    updateVoiceReply(matchedTranscript, bn, false, null)
                    speak(bn, en)
                } else {
                    updateVoiceReply(matchedTranscript, intent.helpBanglaReply, false, null)
                    speak(intent.helpBanglaReply, intent.helpEnglishReply)
                }
            }
        }
    }

    private fun readAllScheduleAloud(transcript: String) {
        val schedules = _uiState.value.activeSchedules
        val (bn, en) = if (schedules.isEmpty()) {
            "আপনার অফলাইন পিলবক্সে এখনো কোনো ওষুধ যোগ করা হয়নি। প্রেসক্রিপশন স্ক্যান করে ওষুধ যোগ করুন।" to
                "Your offline pillbox is currently empty. Scan a prescription or add medicines from the catalog."
        } else {
            val bnList = schedules.joinToString("। ") { it.banglaTtsScript }
            val enList = schedules.joinToString(". ") { it.englishScript }
            "আজ আপনার পিলবক্সে ${BanglaClinicalStrings.toBanglaDigits(schedules.size.toString())}টি ওষুধ আছে। $bnList" to
                "You have ${schedules.size} medicines in your pillbox. $enList"
        }
        updateVoiceReply(transcript, bn, false, VoiceNavigationAction.OPEN_PILLBOX)
        speak(bn, en)
    }

    private fun findMentionedCatalogBrand(candidates: List<String>): BdBrandRecord? {
        val allBrands = _uiState.value.allCatalogBrands
        if (allBrands.isEmpty()) return null

        val banglaToEnglishBrandAliases = mapOf(
            "নাপা" to "napa",
            "প্যারাসিটামল" to "paracetamol",
            "সার্জেল" to "sergel",
            "সারজেল" to "sergel",
            "সেকলো" to "seclo",
            "ম্যাক্সপ্রো" to "maxpro",
            "ম্যাক্স প্রো" to "maxpro",
            "ক্লোপিড" to "clopid",
            "লোসেক" to "losec",
            "ল্যাসিক্স" to "lasix",
            "মোনাস" to "monas",
            "ফেক্সো" to "fexo",
            "অ্যাজিথ" to "azith",
            "এজিথ" to "azith",
            "জিম্যাক্স" to "zimax",
            "কমেট" to "comet",
            "বাইজোরান" to "bizoran",
            "অ্যামডোক্যাল" to "amdocal",
            "ন্যাপ্রক্স" to "naprox",
            "অ্যাটোভা" to "atova",
            "অ্যাসপিরিন" to "aspirin",
            "ইকোস্প্রিন" to "ecosprin",
            "মেটফরমিন" to "metformin",
            "ওমিপ্রাজল" to "omeprazole",
            "ইসোমিপ্রাজল" to "esomeprazole",
            "থাইরক্স" to "thyrox",
            "কোরালক্যাল" to "coralcal",
            "নিউরোবি" to "neuro-b",
            "রিভোট্রিল" to "rivotril",
        )

        for (raw in candidates) {
            val lower = raw.trim().lowercase()
            if (lower.length < 2) continue

            // Check Bangla phonetic aliases first
            for ((bnKey, enTarget) in banglaToEnglishBrandAliases) {
                if (lower.contains(bnKey)) {
                    val hit = allBrands.firstOrNull {
                        it.brandName.lowercase().contains(enTarget) ||
                            it.generic.genericName.lowercase().contains(enTarget)
                    }
                    if (hit != null) return hit
                }
            }

            // Check direct English brand or generic name token
            val tokens = lower.split(Regex("""[\s,।.!?]+""")).filter { it.length >= 3 }
            for (token in tokens) {
                val exact = allBrands.firstOrNull {
                    it.brandName.equals(token, ignoreCase = true) ||
                        it.normalizedName == token
                }
                if (exact != null) return exact
            }
            for (token in tokens) {
                if (token.length >= 4) {
                    val partial = allBrands.firstOrNull {
                        it.brandName.lowercase().contains(token) ||
                            it.generic.genericName.lowercase().contains(token)
                    }
                    if (partial != null) return partial
                }
            }
        }
        return null
    }

    private fun readSlotScheduleAloud(transcript: String, slot: DoseSlot) {
        val schedules = _uiState.value.activeSchedules
        val due = schedules.filter { item ->
            when (slot) {
                DoseSlot.MORNING -> item.morningQty > 0
                DoseSlot.NOON -> item.noonQty > 0
                DoseSlot.NIGHT -> item.nightQty > 0
            }
        }
        val (bn, en) = if (due.isEmpty()) {
            "আপনার পিলবক্সে ${slot.titleBangla} বেলার কোনো ওষুধ নির্ধারিত নেই।" to
                "You have no medicines scheduled for ${slot.titleEnglish} in your pillbox."
        } else {
            val bnList = due.joinToString(", ") { item ->
                val qty = when (slot) {
                    DoseSlot.MORNING -> item.morningQty
                    DoseSlot.NOON -> item.noonQty
                    DoseSlot.NIGHT -> item.nightQty
                }
                val qtyBn = BanglaClinicalStrings.toBanglaDigits(qty.toString())
                "${item.brandName} ${item.strength} $qtyBn টি ${BanglaClinicalStrings.mealLabelBangla(item.mealInstruction)}"
            }
            val enList = due.joinToString(", ") { item ->
                val qty = when (slot) {
                    DoseSlot.MORNING -> item.morningQty
                    DoseSlot.NOON -> item.noonQty
                    DoseSlot.NIGHT -> item.nightQty
                }
                "${item.brandName} ${item.strength} x$qty ${BanglaClinicalStrings.mealLabelEnglish(item.mealInstruction)}"
            }
            "${slot.titleBangla} বেলা আপনার ওষুধ: $bnList।" to
                "Your ${slot.titleEnglish} medicines: $enList."
        }
        updateVoiceReply(transcript, bn, false, null)
        speak(bn, en)
    }

    private fun markCurrentSlotDosesTaken(transcript: String) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val slot = when {
            hour < 12 -> DoseSlot.MORNING
            hour < 18 -> DoseSlot.NOON
            else -> DoseSlot.NIGHT
        }
        val due = _uiState.value.activeSchedules.filter { item ->
            when (slot) {
                DoseSlot.MORNING -> item.morningQty > 0
                DoseSlot.NOON -> item.noonQty > 0
                DoseSlot.NIGHT -> item.nightQty > 0
            }
        }
        if (due.isEmpty()) {
            val bn = "${slot.titleBangla} বেলায় পিলবক্সে কোনো ওষুধ পাওয়া যায়নি।"
            updateVoiceReply(transcript, bn, false, null)
            speak(bn, "No medicines scheduled for ${slot.titleEnglish}.")
            return
        }
        viewModelScope.launch {
            val dateKey = currentDateKey()
            val alreadyTaken = _uiState.value.takenDoseKeysToday
            var markedCount = 0
            withContext(Dispatchers.IO) {
                for (item in due) {
                    val key = "${item.id}_${slot.name}"
                    if (!alreadyTaken.contains(key)) {
                        repository.toggleDoseTaken(item.id, dateKey, slot, System.currentTimeMillis())
                        markedCount++
                    }
                }
            }
            val refreshedTaken = withContext(Dispatchers.IO) { repository.getTakenDoseKeys(dateKey) }
            val bn = if (markedCount > 0) {
                "ধন্যবাদ! ${slot.titleBangla} বেলার ${BanglaClinicalStrings.toBanglaDigits(markedCount.toString())}টি ওষুধ খাওয়া সম্পন্ন হিসেবে সংরক্ষিত হয়েছে।"
            } else {
                "${slot.titleBangla} বেলার সব ওষুধ ইতিমধ্যেই খাওয়া হয়েছে হিসেবে চিহ্নিত আছে।"
            }
            val en = if (markedCount > 0) {
                "Logged $markedCount ${slot.titleEnglish} dose(s) as taken."
            } else {
                "All ${slot.titleEnglish} doses are already marked taken."
            }
            _uiState.update { state ->
                state.copy(
                    takenDoseKeysToday = refreshedTaken,
                    todayDateKey = dateKey,
                    voiceAssistant = VoiceAssistantUiState(
                        isListening = false,
                        lastTranscript = transcript,
                        lastReplyBangla = bn,
                        isSafetyRefusal = false,
                    ),
                    bannerMessage = bn,
                )
            }
            speak(bn, en)
        }
    }

    private fun explainActiveMedicineAloud(transcript: String) {
        val state = _uiState.value
        val scannedBrand = (state.scanState as? ScanUiState.Result)
            ?.report
            ?.items
            ?.firstOrNull { it.activeBrand != null }
            ?.activeBrand
        val brand = scannedBrand ?: state.selectedPrescribedBrand
        if (brand == null) {
            val bn = "প্রথমে একটি প্রেসক্রিপশন স্ক্যান করুন অথবা তালিকা থেকে একটি ওষুধ নির্বাচন করুন।"
            updateVoiceReply(transcript, bn, false, null)
            speak(bn, "Please scan a prescription or select a medicine first.")
            return
        }
        val bn = "${brand.brandName} ${brand.strength} (${brand.generic.genericName})। ${brand.generic.banglaPurpose} সতর্কতা: ${brand.generic.banglaWarning}"
        val en = "${brand.brandName} ${brand.strength}, generic ${brand.generic.genericName}. ${brand.generic.englishPurpose}"
        updateVoiceReply(transcript, bn, false, null)
        speak(bn, en)
    }

    private fun updateVoiceReply(
        transcript: String,
        replyBangla: String,
        isSafetyRefusal: Boolean,
        action: VoiceNavigationAction?,
    ) {
        _uiState.update { state ->
            state.copy(
                voiceAssistant = VoiceAssistantUiState(
                    isListening = false,
                    lastTranscript = transcript,
                    lastReplyBangla = replyBangla,
                    isSafetyRefusal = isSafetyRefusal,
                ),
                pendingVoiceAction = action ?: state.pendingVoiceAction,
            )
        }
    }

    fun toggleBrandInInteractionChecker(brand: BdBrandRecord) {
        viewModelScope.launch {
            val current = _uiState.value.interactionCheckBrands
            val updated = if (current.any { it.brandId == brand.brandId }) {
                current.filterNot { it.brandId == brand.brandId }
            } else {
                (current + brand).takeLast(6)
            }
            val alerts = withContext(Dispatchers.IO) {
                coordinator.checkInteractionsForSelectedBrands(updated)
            }
            _uiState.update {
                it.copy(
                    interactionCheckBrands = updated,
                    interactionCheckAlerts = alerts,
                )
            }
        }
    }

    fun clearInteractionChecker() {
        _uiState.update {
            it.copy(
                interactionCheckBrands = emptyList(),
                interactionCheckAlerts = emptyList(),
            )
        }
    }

    private fun currentDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    class Factory(
        private val repository: MedBhashaRepository,
        private val visionExtractor: GeminiVisionExtractor,
        private val voiceSpeaker: BanglaVoiceSpeaker,
        private val alarmScheduler: PillAlarmScheduler,
        private val initiallyConsentAccepted: Boolean,
        private val onPersistConsentAccepted: () -> Unit,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MedBhashaViewModel(
                repository = repository,
                visionExtractor = visionExtractor,
                voiceSpeaker = voiceSpeaker,
                alarmScheduler = alarmScheduler,
                initiallyConsentAccepted = initiallyConsentAccepted,
                onPersistConsentAccepted = onPersistConsentAccepted,
            ) as T
        }
    }
}
