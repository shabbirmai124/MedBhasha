package com.medbhasha.android.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import com.medbhasha.android.R
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.DatabaseStats
import com.medbhasha.android.domain.ResolutionOutcome
import com.medbhasha.android.domain.VerifiedLineItem
import com.medbhasha.android.ui.components.ClinicalDosageOverview
import com.medbhasha.android.ui.components.MedicineCardStatus
import com.medbhasha.android.ui.components.MedicineStatusCard
import com.medbhasha.android.ui.components.PrimaryVoiceButton
import com.medbhasha.android.ui.components.SafetyAlertCard
import com.medbhasha.android.ui.components.bilingual
import com.medbhasha.android.ui.theme.InterFontFamily
import com.medbhasha.android.ui.theme.MedBhashaColors
import com.medbhasha.android.viewmodel.ScanUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanPrescriptionScreen(
    scanState: ScanUiState,
    dbStats: DatabaseStats,
    language: AppLanguage,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onVerifyManualText: (String) -> Unit,
    onRunSafetyScenario: (Int) -> Unit,
    onBypassQualityCheck: (Bitmap) -> Unit,
    onConfirmPharmacistCandidate: (String, BdBrandRecord) -> Unit,
    onAddToPillbox: (String) -> Unit,
    onVerifyStripForBrand: (BdBrandRecord) -> Unit,
    onSpeak: (String, String) -> Unit,
    onResetScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManualInput by rememberSaveable { mutableStateOf(false) }
    var manualText by rememberSaveable { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Clinical Emerald Teal Hero Banner (WCAG AAA high-contrast white on deep teal)
            item {
                ClinicalTealHeroCard(
                    dbStats = dbStats,
                    language = language,
                )
            }

            // 2. Primary Capture & Manual Verification Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = bilingual(language, "প্রেসক্রিপশন স্ক্যান করুন", "Scan Prescription"),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Button(
                            onClick = onLaunchCamera,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .testTag("scan_camera_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Scan prescription with camera",
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (language == AppLanguage.ENGLISH) {
                                    "Scan Prescription Photo"
                                } else {
                                    "ক্যামেরায় প্রেসক্রিপশন স্ক্যান"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onLaunchGallery,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 52.dp)
                                    .testTag("scan_gallery_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Pick prescription photo",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (language == AppLanguage.ENGLISH) "Gallery" else "গ্যালারি",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = { showManualInput = !showManualInput },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 52.dp)
                                    .testTag("toggle_manual_entry_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = "Type prescription manually",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (language == AppLanguage.ENGLISH) "Type Rx" else "লিখে যাচাই",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (scanState !is ScanUiState.Idle) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = onResetScan,
                                    modifier = Modifier.testTag("reset_scan_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Clear scan result",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (language == AppLanguage.ENGLISH) "Clear Result" else "ফলাফল মুছুন",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showManualInput) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = manualText,
                                    onValueChange = { manualText = it },
                                    label = { Text("উদাহরণ: Napa Extend 665mg ১+০+১ খাবার পরে ৫ দিন") },
                                    placeholder = { Text("প্রতি লাইনে একটি ওষুধ লিখুন / One medicine per line") },
                                    textStyle = MaterialTheme.typography.bodyLarge,
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_rx_input"),
                                )
                                Button(
                                    onClick = { onVerifyManualText(manualText) },
                                    enabled = manualText.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .testTag("verify_manual_rx_button"),
                                ) {
                                    Text(
                                        text = bilingual(language, "অফলাইনে যাচাই করুন", "Verify Locally"),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = bilingual(
                                    language,
                                    "অফলাইন নিরাপত্তা পরীক্ষা",
                                    "Offline Safety Self-Tests",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AssistChip(
                                    onClick = { onRunSafetyScenario(0) },
                                    label = { Text("Typo + Duplicate Salt") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("scenario_typo_duplicate_chip"),
                                )
                                AssistChip(
                                    onClick = { onRunSafetyScenario(1) },
                                    label = { Text("LASA + <85% Gate") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("scenario_lasa_gate_chip"),
                                )
                                AssistChip(
                                    onClick = { onRunSafetyScenario(2) },
                                    label = { Text("Cardiac DDInter") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("scenario_ddinter_chip"),
                                )
                            }
                        }
                    }
                }
            }

            // 3. Scan State Result Rendering
            when (scanState) {
                is ScanUiState.Idle -> {
                    item { ClinicalGuaranteesCard(language = language) }
                }

                is ScanUiState.Scanning -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.5.dp,
                                )
                                Text(
                                    text = scanState.messageBangla,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = scanState.messageEnglish,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                is ScanUiState.QualityWarning -> {
                    item {
                        MedicineStatusCard(
                            status = MedicineCardStatus.PHARMACIST_CONFIRM,
                            statusLabel = "ছবির মান অস্পষ্ট • QUALITY WARNING",
                            modifier = Modifier.testTag("quality_warning_card"),
                        ) {
                            Text(
                                text = scanState.outcome.warningBangla,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = scanState.outcome.warningEnglish,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onLaunchCamera,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 52.dp),
                                ) {
                                    Text(
                                        text = if (language == AppLanguage.ENGLISH) "Retake" else "আবার তুলুন",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onBypassQualityCheck(scanState.pendingBitmap) },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 52.dp),
                                ) {
                                    Text(
                                        text = if (language == AppLanguage.ENGLISH) "Proceed" else "তবুও পড়ুন",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                is ScanUiState.Error -> {
                    item {
                        MedicineStatusCard(
                            status = MedicineCardStatus.CRITICAL_ALERT,
                            statusLabel = "স্ক্যান সম্পন্ন হয়নি • ERROR",
                            modifier = Modifier.testTag("scan_error_card"),
                        ) {
                            Text(
                                text = scanState.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Button(
                                onClick = onLaunchCamera,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp),
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(bilingual(language, "আবার চেষ্টা করুন", "Try Again"))
                            }
                        }
                    }
                }

                is ScanUiState.Result -> {
                    val report = scanState.report

                    scanState.scanPreviewBitmap?.let { previewBmp ->
                        item {
                            val imageBitmap = remember(previewBmp) { previewBmp.asImageBitmap() }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scanned_image_preview_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = bilingual(
                                            language,
                                            "স্ক্যান করা ছবি (সোজা ও স্পষ্টকৃত)",
                                            "Scanned Capture (Orientation Corrected)",
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Image(
                                        bitmap = imageBitmap,
                                        contentDescription = "Scanned prescription image preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = report.sourceLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                )
                                Text(
                                    text = "যাচাইকৃত: ${BanglaClinicalStrings.toBanglaDigits(report.verifiedCount.toString())}  •  ফার্মাসিস্ট যাচাই: ${BanglaClinicalStrings.toBanglaDigits(report.pharmacistRequiredCount.toString())}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                if (report.doctorNote.isNotBlank()) {
                                    Text(
                                        text = report.doctorNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                    )
                                }
                            }
                        }
                    }

                    // Deterministic Safety Alerts
                    items(report.safetyAlerts) { alert ->
                        SafetyAlertCard(
                            alert = alert,
                            language = language,
                            onSpeak = { onSpeak(alert.banglaMessage, alert.englishMessage) },
                        )
                    }

                    // Medicine Status Cards
                    items(report.items, key = { it.id }) { lineItem ->
                        VerifiedMedicineLineCard(
                            item = lineItem,
                            language = language,
                            onSpeak = { onSpeak(lineItem.banglaVoiceScript, lineItem.englishVoiceScript) },
                            onConfirmCandidate = { chosen -> onConfirmPharmacistCandidate(lineItem.id, chosen) },
                            onAddToPillbox = { onAddToPillbox(lineItem.id) },
                            onVerifyStrip = { brand -> onVerifyStripForBrand(brand) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@Composable
private fun ClinicalTealHeroCard(
    dbStats: DatabaseStats,
    language: AppLanguage,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 156.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MedBhashaColors.ClinicalTealDark),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_medbhasha_hero_1795942536132),
            contentDescription = "MedBhasha clinical prescription and blister foil safety illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MedBhashaColors.ClinicalTealDark.copy(alpha = 0.96f),
                            MedBhashaColors.ClinicalTeal.copy(alpha = 0.82f),
                            MedBhashaColors.ClinicalTealDark.copy(alpha = 0.35f),
                        ),
                    ),
                ),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            ) {
                Text(
                    text = "OFFLINE • ${BanglaClinicalStrings.toBanglaDigits(dbStats.brandCount.toString())} BD BRANDS",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (language == AppLanguage.ENGLISH) {
                        "Prescription Safety\nin Clear Bangla"
                    } else {
                        "প্রেসক্রিপশন ও স্ট্রিপ\nনিরাপদ বাংলা অনুবাদ"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
                Text(
                    text = if (language == AppLanguage.ENGLISH) {
                        "Offline generic verification & Bangla voice"
                    } else {
                        "অফলাইন জেনেরিক যাচাই ও স্পষ্ট বাংলা কণ্ঠ"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE6F4EC),
                )
            }
        }
    }
}

@Composable
private fun ClinicalGuaranteesCard(language: AppLanguage) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = bilingual(language, "ক্লিনিক্যাল নিরাপত্তা প্রোটোকল", "Clinical Safety Architecture"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SafetyGuaranteeRow(
                code = "01",
                title = bilingual(language, "৮৫% কনফিডেন্স গেটকিপার", "0.85 Confidence Gatekeeper"),
                subtitle = "অস্পষ্ট লেখা বা LASA ব্র্যান্ডে অটো-শিডিউল বন্ধ রেখে ফার্মাসিস্ট যাচাই চায়।",
            )
            SafetyGuaranteeRow(
                code = "02",
                title = bilingual(language, "ডুপ্লিকেট উপাদান ও DDInter যাচাই", "Duplicate Salt & DDInter Lookup"),
                subtitle = "Napa + Ace বা Clopid + Seclo-র মতো ঝুঁকি স্থানীয় SQLite ডাটাবেজ থেকে নির্ভুলভাবে ধরে।",
            )
            SafetyGuaranteeRow(
                code = "03",
                title = bilingual(language, "বাংলায় ভয়েস ও অফলাইন পিলবক্স", "Bangla Voice & Offline Alarms"),
                subtitle = "১+০+১ বা খাবার আগে/পরে নিয়ম বাংলা কণ্ঠে শোনায় ও সময়মতো অ্যালার্ম দেয়।",
            )
        }
    }
}

@Composable
private fun SafetyGuaranteeRow(
    code: String,
    title: String,
    subtitle: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = code,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = InterFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerifiedMedicineLineCard(
    item: VerifiedLineItem,
    language: AppLanguage,
    onSpeak: () -> Unit,
    onConfirmCandidate: (BdBrandRecord) -> Unit,
    onAddToPillbox: () -> Unit,
    onVerifyStrip: (BdBrandRecord) -> Unit,
) {
    val resolvedBrand = item.activeBrand
    val isPharmacistBlocked = !item.canAutoSchedule
    val dark = isSystemInDarkTheme()

    val status = if (isPharmacistBlocked) {
        MedicineCardStatus.PHARMACIST_CONFIRM
    } else {
        MedicineCardStatus.VERIFIED_SAFE
    }

    val resolvedViaGeneric = (item.outcome as? ResolutionOutcome.Verified)?.resolvedViaGenericFallback == true
    val statusLabel = when {
        isPharmacistBlocked -> "ফার্মাসিস্ট যাচাই প্রয়োজন • PHARMACIST CONFIRM"
        item.confirmedBrandOverride != null -> "ফার্মাসিস্ট নিশ্চিতকৃত • CONFIRMED"
        resolvedViaGeneric -> "জেনেরিক সল্ট যাচাইকৃত • GENERIC VERIFIED (${(item.extractedLine.visionConfidence * 100).toInt()}%)"
        else -> "নিরাপদ যাচাইকৃত • VERIFIED (${(item.extractedLine.visionConfidence * 100).toInt()}%)"
    }

    MedicineStatusCard(
        status = status,
        statusLabel = statusLabel,
        modifier = Modifier.testTag(if (isPharmacistBlocked) "pharmacist_confirm_card" else "verified_medicine_card"),
    ) {
        Text(
            text = "Rx: ${item.extractedLine.rawHandwrittenText}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (resolvedBrand != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${resolvedBrand.brandName} ${resolvedBrand.strength}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${resolvedBrand.generic.genericName} • ${resolvedBrand.dosageForm} • ${resolvedBrand.manufacturer}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val metaParts = buildList {
                    add(resolvedBrand.generic.drugClass)
                    if (resolvedBrand.unitPriceBdt > 0.0) {
                        add("৳${BanglaClinicalStrings.toBanglaDigits(String.format("%.2f", resolvedBrand.unitPriceBdt))}/unit")
                    }
                    if (resolvedBrand.generic.maxDailyMg > 0) {
                        add("Max ${BanglaClinicalStrings.toBanglaDigits(resolvedBrand.generic.maxDailyMg.toString())} mg/দিন")
                    }
                }
                Text(
                    text = metaParts.joinToString("  •  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            ClinicalDosageOverview(
                morning = item.parsedDosage.morning,
                noon = item.parsedDosage.noon,
                night = item.parsedDosage.night,
                mealInstruction = item.parsedDosage.mealInstruction,
                durationDays = item.parsedDosage.durationDays,
                isContinuous = item.parsedDosage.isContinuous,
                language = language,
            )

            if (language != AppLanguage.ENGLISH) {
                Text(
                    text = resolvedBrand.generic.banglaPurpose,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "সতর্কতা: ${resolvedBrand.generic.banglaWarning}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (language != AppLanguage.BANGLA) {
                Text(
                    text = resolvedBrand.generic.englishPurpose,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Full-width 64.dp PrimaryVoiceButton with haptic feedback
            PrimaryVoiceButton(
                label = if (language == AppLanguage.ENGLISH) "Listen Instructions" else "বাংলায় নিয়ম শুনুন",
                onClick = onSpeak,
                modifier = Modifier.testTag("medicine_speak_button"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onAddToPillbox,
                    enabled = !item.addedToPillbox,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .heightIn(min = 52.dp)
                        .testTag("add_to_pillbox_button"),
                ) {
                    Icon(
                        imageVector = if (item.addedToPillbox) Icons.Default.CheckCircle else Icons.Default.AddCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (item.addedToPillbox) {
                            if (language == AppLanguage.ENGLISH) "Added" else "যুক্ত হয়েছে"
                        } else {
                            if (language == AppLanguage.ENGLISH) "Add Pillbox" else "পিলবক্সে যোগ"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = { onVerifyStrip(resolvedBrand) },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 52.dp)
                        .testTag("verify_strip_shortcut_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Medication,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (language == AppLanguage.ENGLISH) "Check Strip" else "স্ট্রিপ যাচাই",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (item.outcome is ResolutionOutcome.PharmacistConfirmationRequired) {
            val gate = item.outcome
            val amberText = if (dark) MedBhashaColors.DarkWarningAmberText else MedBhashaColors.WarningAmberText

            Text(
                text = gate.reasonBangla,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = gate.reasonEnglish,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            PrimaryVoiceButton(
                label = if (language == AppLanguage.ENGLISH) "Listen Pharmacist Warning" else "সতর্কতা বাংলায় শুনুন",
                onClick = onSpeak,
                modifier = Modifier.testTag("medicine_speak_button"),
            )

            Text(
                text = bilingual(
                    language,
                    "অটো-শিডিউল বন্ধ রাখা হয়েছে। ফার্মাসিস্ট নিশ্চিত করলে নিচের সঠিক ওষুধটি বাছুন:",
                    "Auto-scheduling LOCKED. Tap only after pharmacist confirmation:",
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = amberText,
            )

            if (gate.candidates.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    gate.candidates.forEach { cand ->
                        OutlinedButton(
                            onClick = { onConfirmCandidate(cand.brand) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .testTag("confirm_candidate_${cand.brand.normalizedName}"),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = "${cand.brand.brandName} ${cand.brand.strength}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = cand.brand.generic.genericName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
