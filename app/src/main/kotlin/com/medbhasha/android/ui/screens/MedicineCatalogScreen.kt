package com.medbhasha.android.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.DatabaseStats
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.ui.components.AddScheduleDialog
import com.medbhasha.android.ui.components.SafetyAlertCard
import com.medbhasha.android.ui.components.bilingual
import com.medbhasha.android.viewmodel.CatalogCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineCatalogScreen(
    query: String,
    selectedCategory: CatalogCategory,
    brands: List<BdBrandRecord>,
    dbStats: DatabaseStats,
    selectedForInteractionCheck: List<BdBrandRecord>,
    interactionAlerts: List<ClinicalSafetyAlert>,
    language: AppLanguage,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (CatalogCategory) -> Unit,
    onToggleInteractionBrand: (BdBrandRecord) -> Unit,
    onClearInteractionCheck: () -> Unit,
    onAddManualSchedule: (BdBrandRecord, Int, Int, Int, MealInstruction, Int?, Boolean) -> Unit,
    onVerifyStripForBrand: (BdBrandRecord) -> Unit,
    onSpeak: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scheduleDialogBrand by remember { mutableStateOf<BdBrandRecord?>(null) }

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
            // Search & Offline DB Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = bilingual(
                            language,
                            "বাংলাদেশি ওষুধের অফলাইন তালিকা (${BanglaClinicalStrings.toBanglaDigits(dbStats.brandCount.toString())} ব্র্যান্ড)",
                            "Offline BD Medicine Catalog (${dbStats.brandCount} Brands)",
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("ব্র্যান্ড বা জেনেরিক খুঁজুন (Napa, Sergel, Clopid)") },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search medicines") },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("catalog_search_input"),
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(CatalogCategory.entries) { category ->
                            val isSelected = category == selectedCategory
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectCategory(category) },
                                label = {
                                    Text(
                                        text = if (language == AppLanguage.ENGLISH) category.labelEnglish else category.labelBangla,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("catalog_category_${category.name.lowercase()}"),
                            )
                        }
                    }

                    Text(
                        text = bilingual(
                            language,
                            "মোট ${BanglaClinicalStrings.toBanglaDigits(brands.size.toString())}টি ব্র্যান্ড • ${BanglaClinicalStrings.toBanglaDigits(dbStats.genericCount.toString())}টি জেনেরিক • ${BanglaClinicalStrings.toBanglaDigits(dbStats.interactionCount.toString())}টি DDInter রুল",
                            "Showing ${brands.size} brands • ${dbStats.genericCount} generics • ${dbStats.interactionCount} DDInter rules",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Deterministic Multi-Drug Interaction Checker Panel
            if (selectedForInteractionCheck.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("interaction_checker_panel"),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                    Text(
                                        text = bilingual(language, "ড্রাগ ইন্টারঅ্যাকশন যাচাই", "Interaction Checker"),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                TextButton(onClick = onClearInteractionCheck) {
                                    Text(if (language == AppLanguage.ENGLISH) "Clear" else "মুছুন")
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                selectedForInteractionCheck.forEach { b ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onToggleInteractionBrand(b) },
                                        label = { Text("${b.brandName} ${b.strength}") },
                                        trailingIcon = { Icon(Icons.Default.Clear, contentDescription = "Remove", modifier = Modifier.size(16.dp)) },
                                    )
                                }
                            }

                            if (selectedForInteractionCheck.size < 2) {
                                Text(
                                    text = bilingual(language, "যাচাই করতে আরও অন্তত ১টি ওষুধ বাছুন।", "Select at least 1 more medicine to compare."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (interactionAlerts.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Text(
                                            text = bilingual(
                                                language,
                                                "কোনো ডুপ্লিকেট উপাদান বা মেজর ইন্টারঅ্যাকশন পাওয়া যায়নি।",
                                                "No duplicate active salts or major DDInter conflicts found.",
                                            ),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                            } else {
                                interactionAlerts.forEach { alert ->
                                    SafetyAlertCard(
                                        alert = alert,
                                        language = language,
                                        onSpeak = { onSpeak(alert.banglaMessage, alert.englishMessage) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Catalog Brand List
            items(brands, key = { it.brandId }) { brand ->
                val isSelectedForCheck = selectedForInteractionCheck.any { it.brandId == brand.brandId }
                CatalogBrandCard(
                    brand = brand,
                    isSelectedForCheck = isSelectedForCheck,
                    language = language,
                    onSpeak = {
                        val bn = "${brand.brandName} ${brand.strength}। জেনেরিক নাম ${brand.generic.genericName}। ${brand.generic.banglaPurpose} সতর্কতা: ${brand.generic.banglaWarning}"
                        val en = "${brand.brandName} ${brand.strength}, generic ${brand.generic.genericName}. ${brand.generic.englishPurpose}"
                        onSpeak(bn, en)
                    },
                    onToggleCheck = { onToggleInteractionBrand(brand) },
                    onAddPillbox = { scheduleDialogBrand = brand },
                    onCheckStrip = { onVerifyStripForBrand(brand) },
                )
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }

    scheduleDialogBrand?.let { brand ->
        AddScheduleDialog(
            brand = brand,
            language = language,
            onDismiss = { scheduleDialogBrand = null },
            onConfirm = { m, n, nt, meal, days, cont ->
                onAddManualSchedule(brand, m, n, nt, meal, days, cont)
                scheduleDialogBrand = null
            },
        )
    }
}

@Composable
private fun CatalogBrandCard(
    brand: BdBrandRecord,
    isSelectedForCheck: Boolean,
    language: AppLanguage,
    onSpeak: () -> Unit,
    onToggleCheck: () -> Unit,
    onAddPillbox: () -> Unit,
    onCheckStrip: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isSelectedForCheck) 2.dp else 1.5.dp,
            if (isSelectedForCheck) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("catalog_brand_${brand.normalizedName}"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${brand.brandName} ${brand.strength}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${brand.generic.genericName} • ${brand.dosageForm}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${brand.manufacturer}  •  ৳${BanglaClinicalStrings.toBanglaDigits(String.format("%.2f", brand.unitPriceBdt))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(onClick = onSpeak) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Speak medicine info",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            if (language != AppLanguage.ENGLISH) {
                Text(
                    text = brand.generic.banglaPurpose,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "সতর্কতা: ${brand.generic.banglaWarning}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (language != AppLanguage.BANGLA) {
                Text(
                    text = "${brand.generic.drugClass} — ${brand.generic.englishPurpose}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onToggleCheck,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = if (isSelectedForCheck) Icons.Default.Check else Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSelectedForCheck) {
                                if (language == AppLanguage.ENGLISH) "Selected" else "নির্বাচিত"
                            } else {
                                if (language == AppLanguage.ENGLISH) "Compare" else "তুলনা করুন"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onCheckStrip,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = if (language == AppLanguage.ENGLISH) "Check Strip" else "স্ট্রিপ যাচাই",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Button(
                    onClick = onAddPillbox,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (language == AppLanguage.ENGLISH) "Add to Offline Pillbox" else "অফলাইন পিলবক্সে যোগ করুন",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
