package com.medbhasha.android.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.medbhasha.android.viewmodel.MedBhashaViewModel
import kotlinx.serialization.Serializable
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedBhashaAppRoot(
    viewModel: MedBhashaViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var activeCapturePurpose by remember { mutableStateOf<CapturePurpose?>(null) }
    var showCameraDialog by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        val purpose = activeCapturePurpose ?: return@rememberLauncherForActivityResult
        activeCapturePurpose = null
        if (uri == null) return@rememberLauncherForActivityResult
        val bitmap = decodeAndResizeBitmapFromUri(context, uri) ?: return@rememberLauncherForActivityResult
        when (purpose) {
            CapturePurpose.PRESCRIPTION -> viewModel.processPrescriptionImage(bitmap)
            CapturePurpose.STRIP -> viewModel.processStripImage(bitmap)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showCameraDialog = true
        } else {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }
    }

    fun launchCameraFor(purpose: CapturePurpose) {
        activeCapturePurpose = purpose
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showCameraDialog = true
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
            NavTabItem(CatalogRoute, "ওষুধ", "Catalog", Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_catalog"),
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

    val langBadge = when (uiState.language) {
        AppLanguage.BILINGUAL -> "বাং/EN"
        AppLanguage.BANGLA -> "বাংলা"
        AppLanguage.ENGLISH -> "EN"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
                                )
                                Text(
                                    text = "WCAG AAA CLINICAL SAFETY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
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
                                    .padding(end = 12.dp)
                                    .testTag("language_toggle_button"),
                            ) {
                                Text(
                                    text = langBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                            allCatalogBrands = uiState.catalogResults,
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
                            brands = uiState.catalogResults,
                            dbStats = uiState.dbStats,
                            selectedForInteractionCheck = uiState.interactionCheckBrands,
                            interactionAlerts = uiState.interactionCheckAlerts,
                            language = uiState.language,
                            onQueryChange = { viewModel.updateCatalogQuery(it) },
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

    if (showCameraDialog) {
        val purpose = activeCapturePurpose ?: CapturePurpose.PRESCRIPTION
        val title = if (purpose == CapturePurpose.STRIP) {
            "ওষুধের স্ট্রিপ স্ক্যান / Scan Foil Strip"
        } else {
            "প্রেসক্রিপশন স্ক্যান / Scan Prescription"
        }
        val subtitle = if (purpose == CapturePurpose.STRIP) {
            "ফ্ল্যাশ এড়াতে স্ট্রিপটি সামান্য কাত করে ধরুন • Tilt slightly to avoid glare"
        } else {
            "স্পষ্ট আলোয় ফ্রেমের ভেতরে ধরুন • Hold steady inside frame"
        }

        CameraCaptureDialog(
            title = title,
            subtitle = subtitle,
            onImageCaptured = { capturedFile ->
                showCameraDialog = false
                val bitmap = decodeAndResizeBitmapFromFile(capturedFile)
                activeCapturePurpose = null
                if (bitmap != null) {
                    when (purpose) {
                        CapturePurpose.PRESCRIPTION -> viewModel.processPrescriptionImage(bitmap)
                        CapturePurpose.STRIP -> viewModel.processStripImage(bitmap)
                    }
                }
            },
            onPickFromGallery = {
                showCameraDialog = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onDismiss = {
                showCameraDialog = false
                activeCapturePurpose = null
            },
        )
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

private fun decodeAndResizeBitmap(rawBytes: ByteArray): Bitmap? {
    val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
    val maxDim = 1280
    val longest = maxOf(original.width, original.height)
    if (longest <= maxDim) return original

    val scale = maxDim.toDouble() / longest.toDouble()
    val targetW = (original.width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (original.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(original, targetW, targetH, true)
    if (scaled !== original) {
        original.recycle()
    }
    return scaled
}
