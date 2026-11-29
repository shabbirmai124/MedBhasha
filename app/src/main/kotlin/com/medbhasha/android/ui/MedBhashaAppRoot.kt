package com.medbhasha.android.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.ui.components.BilingualConsentDialog
import com.medbhasha.android.ui.components.CameraCaptureDialog
import com.medbhasha.android.ui.screens.MedicineCatalogScreen
import com.medbhasha.android.ui.screens.OfflinePillboxScreen
import com.medbhasha.android.ui.screens.ScanPrescriptionScreen
import com.medbhasha.android.ui.screens.StripReconcileScreen
import com.medbhasha.android.ui.theme.MedBhashaColors
import com.medbhasha.android.viewmodel.MedBhashaViewModel
import com.medbhasha.android.viewmodel.VoiceAssistantUiState
import com.medbhasha.android.viewmodel.VoiceNavigationAction
import com.medbhasha.android.voice.BanglaSpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.roundToInt

@Serializable
data object ScanRoute

@Serializable
data object StripRoute

@Serializable
data object PillboxRoute

@Serializable
data object CatalogRoute

private enum class CapturePurpose {
    PRESCRIPTION,
    STRIP,
}

private data class NavTabItem(
    val route: Any,
    val labelBangla: String,
    val labelEnglish: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedBhashaAppRoot(
    viewModel: MedBhashaViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val speechRecognizer = remember(context) { BanglaSpeechRecognizer(context.applicationContext) }
    var showVoiceSheet by remember { mutableStateOf(false) }

    DisposableEffect(speechRecognizer) {
        onDispose { speechRecognizer.stopAndRelease() }
    }

    var activeCapturePurpose by remember { mutableStateOf<CapturePurpose?>(null) }
    var showCameraOverlay by remember { mutableStateOf(false) }
    var pendingSystemCameraFile by remember { mutableStateOf<File?>(null) }

    fun dispatchCapturedBitmap(purpose: CapturePurpose, bitmap: Bitmap?) {
        if (bitmap == null) {
            scope.launch {
                snackbarHostState.showSnackbar("ছবিটি পড়া যায়নি। আবার চেষ্টা করুন। / Could not decode image.")
            }
            return
        }
        when (purpose) {
            CapturePurpose.PRESCRIPTION -> viewModel.processPrescriptionImage(bitmap)
            CapturePurpose.STRIP -> viewModel.processStripImage(bitmap)
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant) — decoded off main thread
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        val purpose = activeCapturePurpose ?: return@rememberLauncherForActivityResult
        activeCapturePurpose = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { decodeAndResizeBitmapFromUri(context, uri) }
            dispatchCapturedBitmap(purpose, bitmap)
        }
    }

    // System Camera fallback (TakePicture via FileProvider) for any OEM CameraX quirk
    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
        val purpose = activeCapturePurpose
        val file = pendingSystemCameraFile
        pendingSystemCameraFile = null
        activeCapturePurpose = null
        if (saved && purpose != null && file != null && file.exists()) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeAndResizeBitmapFromFile(file) }
                dispatchCapturedBitmap(purpose, bitmap)
            }
        }
    }

    fun launchSystemCameraFallback() {
        val purpose = activeCapturePurpose ?: CapturePurpose.PRESCRIPTION
        showCameraOverlay = false
        val photoFile = File(context.cacheDir, "medbhasha_sys_cam_${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        }.getOrNull()
        if (uri != null) {
            activeCapturePurpose = purpose
            pendingSystemCameraFile = photoFile
            runCatching {
                systemCameraLauncher.launch(uri)
            }.onFailure {
                pendingSystemCameraFile = null
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
        } else {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showCameraOverlay = true
        } else {
            // Permission denied -> offer zero-permission Photo Picker immediately
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }
    }

    // Primary Voice Input: Native Android RecognizerIntent dialog (reliable on MIUI/Samsung/Vivo)
    val speechIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.setVoiceListening(false)
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.filter { it.isNotBlank() }
                .orEmpty()
            if (matches.isNotEmpty()) {
                viewModel.handleSpokenVoiceCandidates(matches)
            } else {
                viewModel.reportVoiceError("কোনো কথা শোনা যায়নি। আবার চেষ্টা করুন অথবা নিচের দ্রুত বাটনে চাপ দিন।")
            }
        }
    }

    fun startGuidedVoiceListening() {
        viewModel.stopSpeaking()
        if (uiState.voiceAssistant.isListening) {
            speechRecognizer.stopListening()
            viewModel.setVoiceListening(false)
            return
        }

        // Prefer native Android Voice Dialog when available (works cleanly on almost every phone)
        if (BanglaSpeechRecognizer.canResolveSpeechActivity(context)) {
            val launched = runCatching {
                speechIntentLauncher.launch(BanglaSpeechRecognizer.buildSpeechRecognitionIntent(context))
                true
            }.getOrDefault(false)
            if (launched) return
        }

        // Fallback to inline SpeechRecognizer
        speechRecognizer.startListening(
            onListeningChanged = { viewModel.setVoiceListening(it) },
            onPartialResult = { viewModel.updateVoicePartialTranscript(it) },
            onFinalCandidates = { candidates -> viewModel.handleSpokenVoiceCandidates(candidates) },
            onError = { errBn -> viewModel.reportVoiceError(errBn) },
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startGuidedVoiceListening()
        } else {
            viewModel.reportVoiceError("মাইক্রোফোন অনুমতি দেওয়া হয়নি—নিচের দ্রুত বাটনগুলোতে ট্যাপ করেও ভয়েস কমান্ড চালাতে পারবেন।")
        }
    }

    fun triggerVoiceAssistantMic() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (BanglaSpeechRecognizer.canResolveSpeechActivity(context)) {
            startGuidedVoiceListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startGuidedVoiceListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun launchCameraFor(purpose: CapturePurpose) {
        activeCapturePurpose = purpose
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showCameraOverlay = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchPhotoPickerFor(purpose: CapturePurpose) {
        activeCapturePurpose = purpose
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(uiState.pendingVoiceAction) {
        when (uiState.pendingVoiceAction) {
            VoiceNavigationAction.OPEN_PRESCRIPTION_CAMERA -> {
                viewModel.consumePendingVoiceAction()
                showVoiceSheet = false
                navigateToTab(ScanRoute)
                launchCameraFor(CapturePurpose.PRESCRIPTION)
            }
            VoiceNavigationAction.OPEN_STRIP_CAMERA -> {
                viewModel.consumePendingVoiceAction()
                showVoiceSheet = false
                navigateToTab(StripRoute)
                launchCameraFor(CapturePurpose.STRIP)
            }
            VoiceNavigationAction.OPEN_CATALOG -> {
                viewModel.consumePendingVoiceAction()
                showVoiceSheet = false
                navigateToTab(CatalogRoute)
            }
            VoiceNavigationAction.OPEN_PILLBOX -> {
                viewModel.consumePendingVoiceAction()
                navigateToTab(PillboxRoute)
            }
            null -> Unit
        }
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    val navTabs = remember {
        listOf(
            NavTabItem(ScanRoute, "স্ক্যান", "Scan", Icons.Filled.DocumentScanner, Icons.Outlined.DocumentScanner, "nav_scan"),
            NavTabItem(StripRoute, "স্ট্রিপ", "Strip", Icons.Filled.LocalPharmacy, Icons.Outlined.LocalPharmacy, "nav_strip"),
            NavTabItem(PillboxRoute, "পিলবক্স", "Pillbox", Icons.Filled.Medication, Icons.Outlined.Medication, "nav_pillbox"),
            NavTabItem(CatalogRoute, "ওষুধ", "Catalog", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_catalog"),
        )
    }

    val langBadge = when (uiState.language) {
        AppLanguage.BILINGUAL -> "বাং/EN"
        AppLanguage.BANGLA -> "বাংলা"
        AppLanguage.ENGLISH -> "EN"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showVoiceSheet = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Open Guided Bangla Voice Assistant",
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        text = {
                            Text(
                                text = if (uiState.language == AppLanguage.ENGLISH) "Voice" else "মুখে বলুন",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.testTag("guided_voice_mic_button"),
                    )
                },
                topBar = {
                    Column {
                        CenterAlignedTopAppBar(
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = { viewModel.openDisclaimer() },
                                    modifier = Modifier.testTag("safety_info_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Clinical safety notice",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            },
                            title = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "MedBhasha • মেডভাষা",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "CLINICAL SAFETY • OFFLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            actions = {
                                Surface(
                                    onClick = { viewModel.cycleLanguage() },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .testTag("language_toggle_button"),
                                ) {
                                    Text(
                                        text = langBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                navTabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.labelEnglish,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (uiState.language == AppLanguage.ENGLISH) tab.labelEnglish else tab.labelBangla,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 12.dp),
                            ) {
                                navTabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.labelEnglish,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (uiState.language == AppLanguage.ENGLISH) tab.labelEnglish else tab.labelBangla,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ScanRoute,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable<ScanRoute> {
                            ScanPrescriptionScreen(
                                scanState = uiState.scanState,
                                dbStats = uiState.dbStats,
                                language = uiState.language,
                                onLaunchCamera = { launchCameraFor(CapturePurpose.PRESCRIPTION) },
                                onLaunchGallery = { launchPhotoPickerFor(CapturePurpose.PRESCRIPTION) },
                                onVerifyManualText = { viewModel.verifyManualPrescriptionText(it) },
                                onRunSafetyScenario = { viewModel.runSafetySelfCheckScenario(it) },
                                onBypassQualityCheck = { bmp -> viewModel.processPrescriptionImage(bmp, bypassQualityCheck = true) },
                                onConfirmPharmacistCandidate = { id, brand -> viewModel.confirmPharmacistCandidate(id, brand) },
                                onAddToPillbox = { id -> viewModel.addVerifiedLineToPillbox(id) },
                                onVerifyStripForBrand = { brand ->
                                    viewModel.selectPrescribedBrandForStrip(brand)
                                    navigateToTab(StripRoute)
                                },
                                onSpeak = { bn, en -> viewModel.speak(bn, en) },
                                onResetScan = { viewModel.resetScan() },
                            )
                        }

                        composable<StripRoute> {
                            StripReconcileScreen(
                                selectedPrescribedBrand = uiState.selectedPrescribedBrand,
                                allCatalogBrands = uiState.allCatalogBrands,
                                stripState = uiState.stripState,
                                language = uiState.language,
                                onSelectPrescribedBrand = { viewModel.selectPrescribedBrandForStrip(it) },
                                onLaunchStripCamera = { launchCameraFor(CapturePurpose.STRIP) },
                                onLaunchStripGallery = { launchPhotoPickerFor(CapturePurpose.STRIP) },
                                onCheckManualStripText = { viewModel.checkManualStripText(it) },
                                onBypassQualityCheck = { bmp -> viewModel.processStripImage(bmp, bypassQualityCheck = true) },
                                onSpeak = { bn, en -> viewModel.speak(bn, en) },
                            )
                        }

                        composable<PillboxRoute> {
                            OfflinePillboxScreen(
                                schedules = uiState.activeSchedules,
                                pillboxAlerts = uiState.pillboxAlerts,
                                takenKeysToday = uiState.takenDoseKeysToday,
                                language = uiState.language,
                                onToggleDoseTaken = { id, slot -> viewModel.toggleDoseTaken(id, slot) },
                                onDeleteSchedule = { id -> viewModel.deleteSchedule(id) },
                                onScheduleAlarms = { viewModel.scheduleOfflineAlarms() },
                                onSpeak = { bn, en -> viewModel.speak(bn, en) },
                                onNavigateToScan = { navigateToTab(ScanRoute) },
                                onNavigateToCatalog = { navigateToTab(CatalogRoute) },
                            )
                        }

                        composable<CatalogRoute> {
                            MedicineCatalogScreen(
                                query = uiState.catalogQuery,
                                selectedCategory = uiState.selectedCategory,
                                brands = uiState.catalogResults,
                                dbStats = uiState.dbStats,
                                selectedForInteractionCheck = uiState.interactionCheckBrands,
                                interactionAlerts = uiState.interactionCheckAlerts,
                                language = uiState.language,
                                onQueryChange = { viewModel.updateCatalogQuery(it) },
                                onSelectCategory = { viewModel.selectCatalogCategory(it) },
                                onToggleInteractionBrand = { viewModel.toggleBrandInInteractionChecker(it) },
                                onClearInteractionCheck = { viewModel.clearInteractionChecker() },
                                onAddManualSchedule = { brand, m, n, nt, meal, days, cont ->
                                    viewModel.addManualSchedule(brand, m, n, nt, meal, days, cont)
                                },
                                onVerifyStripForBrand = { brand ->
                                    viewModel.selectPrescribedBrandForStrip(brand)
                                    navigateToTab(StripRoute)
                                },
                                onSpeak = { bn, en -> viewModel.speak(bn, en) },
                            )
                        }
                    }
                }
            }
        }

        // Full-screen in-Activity CameraX Overlay (prevents Dialog SurfaceView/MIUI camera bugs)
        if (showCameraOverlay) {
            val purpose = activeCapturePurpose ?: CapturePurpose.PRESCRIPTION
            val title = if (purpose == CapturePurpose.STRIP) {
                "ওষুধের স্ট্রিপ স্ক্যান"
            } else {
                "প্রেসক্রিপশন স্ক্যান"
            }
            val subtitle = if (purpose == CapturePurpose.STRIP) {
                "ফ্ল্যাশ এড়াতে স্ট্রিপটি সামান্য কাত করে ধরুন • ট্যাপ করলে ফোকাস হবে"
            } else {
                "স্পষ্ট আলোয় ফ্রেমের ভেতরে ধরুন • ট্যাপ করলে ফোকাস হবে"
            }

            CameraCaptureDialog(
                title = title,
                subtitle = subtitle,
                onImageCaptured = { capturedFile ->
                    showCameraOverlay = false
                    val capturedPurpose = activeCapturePurpose ?: CapturePurpose.PRESCRIPTION
                    activeCapturePurpose = null
                    scope.launch {
                        val bitmap = withContext(Dispatchers.IO) { decodeAndResizeBitmapFromFile(capturedFile) }
                        dispatchCapturedBitmap(capturedPurpose, bitmap)
                    }
                },
                onPickFromGallery = {
                    showCameraOverlay = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onUseSystemCamera = { launchSystemCameraFallback() },
                onDismiss = {
                    showCameraOverlay = false
                    activeCapturePurpose = null
                },
            )
        }
    }

    // Guided Bangla Voice Assistant Sheet (1-tap voice + instant offline Bangla command buttons)
    if (showVoiceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                speechRecognizer.stopListening()
                viewModel.setVoiceListening(false)
                showVoiceSheet = false
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            GuidedVoiceAssistantSheetContent(
                voiceState = uiState.voiceAssistant,
                language = uiState.language,
                onMicClick = { triggerVoiceAssistantMic() },
                onQuickCommand = { spokenCommand ->
                    viewModel.handleSpokenVoiceCommand(spokenCommand)
                },
            )
        }
    }

    if (uiState.showDisclaimerDialog) {
        BilingualConsentDialog(
            onSpeakDisclaimer = {
                viewModel.speak(BanglaClinicalStrings.DISCLAIMER_BN, BanglaClinicalStrings.DISCLAIMER_EN)
            },
            onAccept = { viewModel.acceptDisclaimer() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuidedVoiceAssistantSheetContent(
    voiceState: VoiceAssistantUiState,
    language: AppLanguage,
    onMicClick: () -> Unit,
    onQuickCommand: (String) -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val replyBg = when {
        voiceState.isSafetyRefusal && dark -> MedBhashaColors.DarkWarningAmberBg
        voiceState.isSafetyRefusal -> MedBhashaColors.WarningAmberBg
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val replyFg = when {
        voiceState.isSafetyRefusal && dark -> MedBhashaColors.DarkWarningAmberText
        voiceState.isSafetyRefusal -> MedBhashaColors.WarningAmberText
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (language == AppLanguage.ENGLISH) {
                "Guided Bangla Voice Assistant"
            } else {
                "বাংলা ভয়েস সহায়ক • Guided Voice"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (voiceState.lastTranscript.isNotBlank() || voiceState.partialTranscript.isNotBlank() || voiceState.lastReplyBangla.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = replyBg,
                border = BorderStroke(
                    1.2.dp,
                    if (voiceState.isSafetyRefusal) replyFg else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val heard = when {
                        voiceState.isListening && voiceState.partialTranscript.isNotBlank() ->
                            "শুনছি: \"${voiceState.partialTranscript}\""
                        voiceState.lastTranscript.isNotBlank() ->
                            "আপনি বলেছেন: \"${voiceState.lastTranscript}\""
                        else -> ""
                    }
                    if (heard.isNotBlank()) {
                        Text(
                            text = heard,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (voiceState.lastReplyBangla.isNotBlank()) {
                        Text(
                            text = voiceState.lastReplyBangla,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (voiceState.isSafetyRefusal) FontWeight.Bold else FontWeight.Medium,
                            color = replyFg,
                        )
                    }
                }
            }
        }

        Button(
            onClick = onMicClick,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (voiceState.isListening) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .testTag("voice_sheet_speak_button"),
        ) {
            Icon(
                imageVector = if (voiceState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = "Speak command",
                modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = when {
                    voiceState.isListening -> "শুনছি... বন্ধ করতে চাপ দিন"
                    language == AppLanguage.ENGLISH -> "Tap & Speak (Bangla / English)"
                    else -> "এখনই বলুন (বাংলা / English)"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(
            text = if (language == AppLanguage.ENGLISH) {
                "Or tap a quick command (works 100% offline):"
            } else {
                "অথবা নিচের যেকোনো কমান্ডে ট্যাপ করুন (অফলাইনে কাজ করে):"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val quickCommands = listOf(
            "সকালের ওষুধ" to "সকালে কী ওষুধ খাবো",
            "দুপুরের ওষুধ" to "দুপুরে কী ওষুধ খাবো",
            "রাতের ওষুধ" to "রাতে কী ওষুধ খাবো",
            "আজকের সব ওষুধ" to "আজকের সব ওষুধ বলুন",
            "প্রেসক্রিপশন স্ক্যান" to "প্রেসক্রিপশন স্ক্যান করুন",
            "স্ট্রিপ মেলান" to "ওষুধের পাতা মেলান",
            "ওষুধ খাইয়েছি" to "ওষুধ খাইয়েছি",
            "এটা কিসের ওষুধ?" to "এটা কিসের ওষুধ",
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            quickCommands.forEach { (chipLabel, spokenPhrase) ->
                AssistChip(
                    onClick = { onQuickCommand(spokenPhrase) },
                    label = {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

private fun decodeAndResizeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    val rawBytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return null
    return decodeAndResizeBitmap(rawBytes)
}

private fun decodeAndResizeBitmapFromFile(file: File): Bitmap? {
    val rawBytes = runCatching { file.readBytes() }.getOrNull() ?: return null
    return decodeAndResizeBitmap(rawBytes)
}

/**
 * Decodes JPEG/PNG bytes with memory-safe inSampleSize, applies EXIF orientation rotation
 * so portrait CameraX captures are always upright for Gemini OCR, and preserves up to 1600px
 * clarity for small handwritten prescription text and foil-strip generic labels.
 */
private fun decodeAndResizeBitmap(rawBytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val maxDim = 1600
    var sampleSize = 1
    while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDim * 2) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(rawBytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val rotated = applyExifOrientation(decoded, orientation)

    val longest = maxOf(rotated.width, rotated.height)
    if (longest <= maxDim) return rotated

    val scale = maxDim.toDouble() / longest.toDouble()
    val targetW = (rotated.width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (rotated.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
    if (scaled !== rotated) {
        rotated.recycle()
    }
    return scaled
}

private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(-1f, 1f)
        }
        else -> return source
    }
    val transformed = runCatching {
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }.getOrNull() ?: return source
    if (transformed !== source) {
        source.recycle()
    }
    return transformed
}
