package com.medbhasha.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medbhasha.android.domain.AlertType
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.DoseSlot
import com.medbhasha.android.domain.InteractionSeverity
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.ui.theme.InterFontFamily
import com.medbhasha.android.ui.theme.MedBhashaColors

@Composable
fun bilingual(language: AppLanguage, bangla: String, english: String): String = when (language) {
    AppLanguage.BANGLA -> bangla
    AppLanguage.ENGLISH -> english
    AppLanguage.BILINGUAL -> "$bangla • $english"
}

@Composable
fun SafetyAlertCard(
    alert: ClinicalSafetyAlert,
    language: AppLanguage,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val isHigh = alert.severity == InteractionSeverity.CONTRAINDICATED || alert.severity == InteractionSeverity.MAJOR
    val accentColor = when {
        isHigh && dark -> MedBhashaColors.DarkDangerRedText
        isHigh -> MedBhashaColors.DangerRedText
        dark -> MedBhashaColors.DarkWarningAmberText
        else -> MedBhashaColors.WarningAmberText
    }
    val bgColor = when {
        isHigh && dark -> MedBhashaColors.DarkDangerRedBg
        isHigh -> MedBhashaColors.DangerRedBg
        dark -> MedBhashaColors.DarkWarningAmberBg
        else -> MedBhashaColors.WarningAmberBg
    }

    val badgeLabel = when (alert.alertType) {
        AlertType.DUPLICATE_ACTIVE_INGREDIENT -> "DUPLICATE SALT • একই উপাদান দুইবার"
        AlertType.DRUG_DRUG_INTERACTION -> "${alert.severity.name} INTERACTION • ওষুধের সতর্কতা"
        AlertType.SAME_THERAPEUTIC_CLASS -> "CLASS OVERLAP • একই শ্রেণির ওষুধ"
        AlertType.DAILY_MAX_DOSE_EXCEEDED -> "MAX DOSE EXCEEDED • অতিরিক্ত মাত্রার ঝুঁকি"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.5.dp, accentColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("clinical_safety_alert_card"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isHigh) Icons.Default.Warning else Icons.Default.GppMaybe,
                        contentDescription = "Clinical warning",
                        tint = accentColor,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                }
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.testTag("alert_speak_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Listen to safety warning",
                        tint = accentColor,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Text(
                text = "${alert.drugAName}  +  ${alert.drugBName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (language != AppLanguage.ENGLISH) {
                Text(
                    text = alert.banglaMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (language != AppLanguage.BANGLA) {
                Text(
                    text = alert.englishMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ClinicalDosageOverview(
    morning: Int,
    noon: Int,
    night: Int,
    mealInstruction: MealInstruction,
    durationDays: Int?,
    isContinuous: Boolean,
    language: AppLanguage,
    modifier: Modifier = Modifier,
) {
    val useEn = language == AppLanguage.ENGLISH
    val mealText = when (language) {
        AppLanguage.BANGLA -> BanglaClinicalStrings.mealLabelBangla(mealInstruction)
        AppLanguage.ENGLISH -> BanglaClinicalStrings.mealLabelEnglish(mealInstruction)
        AppLanguage.BILINGUAL -> "${BanglaClinicalStrings.mealLabelBangla(mealInstruction)} (${BanglaClinicalStrings.mealLabelEnglish(mealInstruction)})"
    }
    val durationText = when {
        isContinuous -> bilingual(language, "নিয়মিত চলবে", "Continue regularly")
        durationDays != null -> bilingual(
            language,
            "মোট ${BanglaClinicalStrings.toBanglaDigits(durationDays.toString())} দিন",
            "$durationDays days",
        )
        else -> null
    }
    val numericCode = "$morning + $noon + $night"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // High-contrast 48.dp minimum touch-target Morning / Noon / Night dosage badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DosageTimeBadge(
                slot = DoseSlot.MORNING,
                quantity = morning,
                useEnglish = useEn,
                modifier = Modifier.weight(1f),
            )
            DosageTimeBadge(
                slot = DoseSlot.NOON,
                quantity = noon,
                useEnglish = useEn,
                modifier = Modifier.weight(1f),
            )
            DosageTimeBadge(
                slot = DoseSlot.NIGHT,
                quantity = night,
                useEnglish = useEn,
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = mealText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (durationText != null) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = numericCode,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = InterFontFamily),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BilingualConsentDialog(
    onSpeakDisclaimer: () -> Unit,
    onAccept: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Clinical safety shield",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "নিরাপত্তা ও ব্যবহারের শর্তাবলী",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Bangladesh Drug & Cosmetics Act 2023 • Non-SaMD Notice",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = BanglaClinicalStrings.DISCLAIMER_BN,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    text = BanglaClinicalStrings.DISCLAIMER_EN,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PrimaryVoiceButton(
                    label = "বাংলায় শুনুন • Listen",
                    onClick = onSpeakDisclaimer,
                    modifier = Modifier.testTag("disclaimer_speak_button"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("disclaimer_accept_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("বুঝেছি ও সম্মত / I Understand")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddScheduleDialog(
    brand: BdBrandRecord,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (morning: Int, noon: Int, night: Int, meal: MealInstruction, durationDays: Int?, isContinuous: Boolean) -> Unit,
) {
    var morning by remember { mutableIntStateOf(1) }
    var noon by remember { mutableIntStateOf(0) }
    var night by remember { mutableIntStateOf(1) }
    var meal by remember { mutableStateOf(MealInstruction.AFTER_MEAL) }
    var durationDays by remember { mutableIntStateOf(7) }
    var isContinuous by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column {
                Text(
                    text = "${brand.brandName} ${brand.strength}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${brand.generic.genericName} • ${brand.manufacturer}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = bilingual(language, "দৈনিক মাত্রা (সকাল + দুপুর + রাত)", "Daily Dose (Morning + Noon + Night)"),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DoseCounter("সকাল", morning) { morning = it }
                    DoseCounter("দুপুর", noon) { noon = it }
                    DoseCounter("রাত", night) { night = it }
                }

                Text(
                    text = bilingual(language, "খাবারের নির্দেশনা", "Meal Timing"),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        MealInstruction.BEFORE_MEAL to "খাবার আগে",
                        MealInstruction.AFTER_MEAL to "খাবার পরে",
                        MealInstruction.WITH_MEAL to "খাবারের সাথে",
                    ).forEach { (option, label) ->
                        FilterChip(
                            selected = meal == option,
                            onClick = { meal = option },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = bilingual(language, "নিয়মিত চলবে", "Ongoing"),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Switch(
                        checked = isContinuous,
                        onCheckedChange = { isContinuous = it },
                    )
                }

                if (!isContinuous) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = bilingual(language, "মেয়াদ (দিন)", "Duration (Days)"),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (durationDays > 1) durationDays-- }) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease days")
                            }
                            Text(
                                text = BanglaClinicalStrings.toBanglaDigits("$durationDays"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(onClick = { if (durationDays < 180) durationDays++ }) {
                                Icon(Icons.Default.Add, contentDescription = "Increase days")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        morning,
                        noon,
                        night,
                        meal,
                        if (isContinuous) null else durationDays,
                        isContinuous,
                    )
                },
                enabled = (morning + noon + night) > 0,
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("confirm_add_schedule_button"),
            ) {
                Text(bilingual(language, "পিলবক্সে যোগ করুন", "Save to Pillbox"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(bilingual(language, "বাতিল", "Cancel"))
            }
        },
    )
}

@Composable
private fun DoseCounter(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (value > 0) onChange(value - 1) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "$value",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = InterFontFamily),
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = { if (value < 4) onChange(value + 1) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase $label", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
