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
import com.medbhasha.android.voice.BanglaVoiceScriptBuilder
import com.medbhasha.android.voice.BanglaVoiceSpeaker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "MedBhashaViewModel"

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val messageBangla: String, val messageEnglish: String) : ScanUiState
    data class QualityWarning(val outcome: ImageQualityOutcome.Rejected, val pendingBitmap: Bitmap) : ScanUiState
    data class Result(val report: VerificationReport, val qualityInfo: ImageQualityOutcome.Acceptable? = null) : ScanUiState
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
    val catalogResults: List<BdBrandRecord> = emptyList(),
    val interactionCheckBrands: List<BdBrandRecord> = emptyList(),
    val interactionCheckAlerts: List<ClinicalSafetyAlert> = emptyList(),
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
            val catalog = repository.searchBrands(_uiState.value.catalogQuery, limit = 60)
            val defaultBrand = _uiState.value.selectedPrescribedBrand
                ?: catalog.firstOrNull { it.brandName.equals("Sergel", ignoreCase = true) && it.strength == "20mg" }
                ?: catalog.firstOrNull()

            _uiState.update { state ->
                state.copy(
                    dbStats = stats,
                    activeSchedules = schedules,
                    pillboxAlerts = alerts,
                    takenDoseKeysToday = taken,
                    todayDateKey = dateKey,
                    catalogResults = catalog,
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
                        scanState = ScanUiState.Result(report, qualityAccepted),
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
                    scanState = ScanUiState.Result(updatedReport, current.qualityInfo),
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
                    scanState = ScanUiState.Result(current.report.copy(items = updatedItems), current.qualityInfo),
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
        _uiState.update { it.copy(catalogQuery = query) }
        viewModelScope.launch(Dispatchers.IO) {
            val matches = repository.searchBrands(query, limit = 60)
            _uiState.update { it.copy(catalogResults = matches) }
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
