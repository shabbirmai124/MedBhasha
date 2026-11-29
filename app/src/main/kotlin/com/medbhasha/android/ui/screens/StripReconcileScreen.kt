package com.medbhasha.android.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.StripCheckResult
import com.medbhasha.android.ui.components.MedicineCardStatus
import com.medbhasha.android.ui.components.MedicineStatusCard
import com.medbhasha.android.ui.components.PrimaryVoiceButton
import com.medbhasha.android.ui.components.bilingual
import com.medbhasha.android.viewmodel.StripUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StripReconcileScreen(
    selectedPrescribedBrand: BdBrandRecord?,
    allCatalogBrands: List<BdBrandRecord>,
    stripState: StripUiState,
    language: AppLanguage,
    onSelectPrescribedBrand: (BdBrandRecord) -> Unit,
    onLaunchStripCamera: () -> Unit,
    onLaunchStripGallery: () -> Unit,
    onCheckManualStripText: (String) -> Unit,
    onBypassQualityCheck: (Bitmap) -> Unit,
    onSpeak: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showBrandPicker by remember { mutableStateOf(false) }
    var manualStripText by rememberSaveable { mutableStateOf("") }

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
            // Header
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = bilingual(language, "ফার্মেসির স্ট্রিপ মিলিয়ে দেখুন", "Pharmacy Foil Strip Verification"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text(
                            text = bilingual(
                                language,
                                "প্রেসক্রিপশনের ওষুধের সাথে ফার্মেসি থেকে কেনা পাতার জেনেরিক ও মাত্রা (mg) যাচাই করুন।",
                                "Verify whether the blister strip matches the prescribed active salt & exact mg strength.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                        )
                    }
                }
            }

            // Step 1: Prescribed Medicine Card
            item {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "STEP 1 • ${bilingual(language, "প্রেসক্রিপশনের ওষুধ", "Prescribed Medicine")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = { showBrandPicker = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("change_prescribed_brand_button"),
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (language == AppLanguage.ENGLISH) "Change" else "পরিবর্তন",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }

                        if (selectedPrescribedBrand != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "${selectedPrescribedBrand.brandName} ${selectedPrescribedBrand.strength}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${selectedPrescribedBrand.generic.genericName} • ${selectedPrescribedBrand.dosageForm}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = selectedPrescribedBrand.manufacturer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Scan or Type Strip Card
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
                            text = "STEP 2 • ${bilingual(language, "ওষুধের স্ট্রিপ স্ক্যান বা লিখুন", "Scan or Type Foil Strip")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                        )

                        Button(
                            onClick = onLaunchStripCamera,
                            enabled = selectedPrescribedBrand != null,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .testTag("strip_camera_button"),
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Scan foil strip", modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (language == AppLanguage.ENGLISH) "Scan Foil Strip" else "ক্যামেরায় স্ট্রিপ স্ক্যান",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        OutlinedButton(
                            onClick = onLaunchStripGallery,
                            enabled = selectedPrescribedBrand != null,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("strip_gallery_button"),
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick strip photo", modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.ENGLISH) "Choose Strip Photo from Gallery" else "গ্যালারি থেকে স্ট্রিপের ছবি দিন",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }

                        OutlinedTextField(
                            value = manualStripText,
                            onValueChange = { manualStripText = it },
                            label = { Text("স্ট্রিপের নাম ও মাত্রা (যেমন: Maxpro 20mg)") },
                            textStyle = MaterialTheme.typography.bodyLarge,
                            singleLine = true,
                            trailingIcon = {
                                TextButton(
                                    onClick = { onCheckManualStripText(manualStripText) },
                                    enabled = manualStripText.isNotBlank() && selectedPrescribedBrand != null,
                                    modifier = Modifier.testTag("manual_strip_check_button"),
                                ) {
                                    Text("যাচাই", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_strip_input"),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = bilingual(language, "দ্রুত স্ট্রিপ পরীক্ষা (অফলাইন):", "Quick Reconciliation Tests:"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AssistChip(
                                    onClick = {
                                        manualStripText = "Maxpro 20mg"
                                        onCheckManualStripText("Maxpro 20mg")
                                    },
                                    label = { Text("Maxpro 20mg (Match)") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("strip_test_equiv_chip"),
                                )
                                AssistChip(
                                    onClick = {
                                        manualStripText = "Maxpro 40mg"
                                        onCheckManualStripText("Maxpro 40mg")
                                    },
                                    label = { Text("Maxpro 40mg (Wrong mg)") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("strip_test_wrong_mg_chip"),
                                )
                                AssistChip(
                                    onClick = {
                                        manualStripText = "Napa 500mg"
                                        onCheckManualStripText("Napa 500mg")
                                    },
                                    label = { Text("Napa 500mg (Wrong Salt)") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("strip_test_wrong_salt_chip"),
                                )
                            }
                        }
                    }
                }
            }

            // Step 3: Reconciliation Verdict
            when (stripState) {
                is StripUiState.Idle -> Unit

                is StripUiState.Scanning -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "স্ট্রিপের লেখা যাচাই হচ্ছে...",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }

                is StripUiState.QualityWarning -> {
                    item {
                        MedicineStatusCard(
                            status = MedicineCardStatus.PHARMACIST_CONFIRM,
                            statusLabel = "ফ্ল্যাশ / ঝাপসা সতর্কতা • GLARE WARNING",
                        ) {
                            Text(stripState.outcome.warningBangla, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onLaunchStripCamera,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp),
                                ) {
                                    Text("আবার তুলুন")
                                }
                                OutlinedButton(
                                    onClick = { onBypassQualityCheck(stripState.pendingBitmap) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp),
                                ) {
                                    Text("তবুও যাচাই করুন")
                                }
                            }
                        }
                    }
                }

                is StripUiState.Error -> {
                    item {
                        MedicineStatusCard(
                            status = MedicineCardStatus.CRITICAL_ALERT,
                            statusLabel = "ত্রুটি • STRIP READ ERROR",
                        ) {
                            Text(stripState.message, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                is StripUiState.Checked -> {
                    item {
                        StripVerdictCard(
                            result = stripState.result,
                            language = language,
                            onSpeak = onSpeak,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }

    if (showBrandPicker) {
        PrescribedBrandPickerDialog(
            brands = allCatalogBrands,
            onSelect = {
                onSelectPrescribedBrand(it)
                showBrandPicker = false
            },
            onDismiss = { showBrandPicker = false },
        )
    }
}

@Composable
private fun StripVerdictCard(
    result: StripCheckResult,
    language: AppLanguage,
    onSpeak: (String, String) -> Unit,
) {
    when (result) {
        is StripCheckResult.Matched -> {
            MedicineStatusCard(
                status = MedicineCardStatus.VERIFIED_SAFE,
                statusLabel = if (result.isGenericEquivalentBrand) {
                    "নিরাপদ মিল • EQUIVALENT GENERIC MATCH"
                } else {
                    "সঠিক ওষুধ মিলেছে • EXACT MATCH"
                },
                modifier = Modifier.testTag("strip_verdict_matched"),
            ) {
                ComparisonTable(
                    prescribedLabel = "${result.prescribedBrand.brandName} ${result.prescribedBrand.strength} (${result.prescribedBrand.generic.genericName})",
                    scannedLabel = "${result.scannedBrand.brandName} ${result.scannedBrand.strength} (${result.scannedBrand.generic.genericName})",
                )
                if (language != AppLanguage.ENGLISH) {
                    Text(result.banglaMessage, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                if (language != AppLanguage.BANGLA) {
                    Text(result.englishMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PrimaryVoiceButton(
                    label = if (language == AppLanguage.ENGLISH) "Listen Verification" else "বাংলায় ফলাফল শুনুন",
                    onClick = { onSpeak(result.banglaMessage, result.englishMessage) },
                )
            }
        }

        is StripCheckResult.Mismatch -> {
            MedicineStatusCard(
                status = MedicineCardStatus.CRITICAL_ALERT,
                statusLabel = if (result.isStrengthMismatch) {
                    "ভুল মাত্রা! খাবেন না • STRENGTH MISMATCH"
                } else {
                    "ভুল ওষুধ! খাবেন না • GENERIC MISMATCH"
                },
                modifier = Modifier.testTag("strip_verdict_mismatch"),
            ) {
                val scannedDesc = result.scannedBrand?.let {
                    "${it.brandName} ${it.strength} (${it.generic.genericName})"
                } ?: result.scannedRawText

                ComparisonTable(
                    prescribedLabel = "${result.prescribedBrand.brandName} ${result.prescribedBrand.strength} (${result.prescribedBrand.generic.genericName})",
                    scannedLabel = scannedDesc,
                )
                if (language != AppLanguage.ENGLISH) {
                    Text(
                        text = result.banglaMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (language != AppLanguage.BANGLA) {
                    Text(result.englishMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PrimaryVoiceButton(
                    label = if (language == AppLanguage.ENGLISH) "Listen Alert" else "সতর্কতা বাংলায় শুনুন",
                    onClick = { onSpeak(result.banglaMessage, result.englishMessage) },
                )
            }
        }

        is StripCheckResult.UncertainRequirePharmacist -> {
            MedicineStatusCard(
                status = MedicineCardStatus.PHARMACIST_CONFIRM,
                statusLabel = "ফার্মাসিস্টকে দেখান • PHARMACIST CONFIRM",
                modifier = Modifier.testTag("strip_verdict_uncertain"),
            ) {
                Text(result.reasonBangla, style = MaterialTheme.typography.bodyLarge)
                Text(result.reasonEnglish, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryVoiceButton(
                    label = if (language == AppLanguage.ENGLISH) "Listen Warning" else "বাংলায় শুনুন",
                    onClick = { onSpeak(result.reasonBangla, result.reasonEnglish) },
                )
            }
        }
    }
}

@Composable
private fun ComparisonTable(
    prescribedLabel: String,
    scannedLabel: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text("PRESCRIBED • প্রেসক্রিপশন", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(prescribedLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Column {
                Text("FOIL STRIP • স্ট্রিপ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(scannedLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PrescribedBrandPickerDialog(
    brands: List<BdBrandRecord>,
    onSelect: (BdBrandRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(search, brands) {
        if (search.isBlank()) {
            brands
        } else {
            val q = search.trim().lowercase()
            brands.filter {
                it.brandName.lowercase().contains(q) ||
                    it.generic.genericName.lowercase().contains(q) ||
                    it.strength.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "প্রেসক্রিপশনের ওষুধ বাছুন",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search brand or generic...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.brandId }) { brand ->
                        Surface(
                            onClick = { onSelect(brand) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${brand.brandName} ${brand.strength}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${brand.generic.genericName} • ${brand.manufacturer}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন / Close") }
        },
    )
}
