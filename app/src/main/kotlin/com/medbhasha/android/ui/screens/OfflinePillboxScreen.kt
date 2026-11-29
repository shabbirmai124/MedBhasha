package com.medbhasha.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medbhasha.android.domain.AppLanguage
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.ClinicalSafetyAlert
import com.medbhasha.android.domain.DoseSlot
import com.medbhasha.android.domain.MedicationScheduleItem
import com.medbhasha.android.ui.components.DosageTimeBadge
import com.medbhasha.android.ui.components.PrimaryVoiceButton
import com.medbhasha.android.ui.components.SafetyAlertCard
import com.medbhasha.android.ui.components.bilingual

@Composable
fun OfflinePillboxScreen(
    schedules: List<MedicationScheduleItem>,
    pillboxAlerts: List<ClinicalSafetyAlert>,
    takenKeysToday: Set<String>,
    language: AppLanguage,
    onToggleDoseTaken: (Long, DoseSlot) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onScheduleAlarms: () -> Unit,
    onSpeak: (String, String) -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToCatalog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalDailyDoses = schedules.sumOf { item ->
        (if (item.morningQty > 0) 1 else 0) +
            (if (item.noonQty > 0) 1 else 0) +
            (if (item.nightQty > 0) 1 else 0)
    }
    val takenCount = schedules.sumOf { item ->
        val m = if (item.morningQty > 0 && "${item.id}_${DoseSlot.MORNING.name}" in takenKeysToday) 1 else 0
        val n = if (item.noonQty > 0 && "${item.id}_${DoseSlot.NOON.name}" in takenKeysToday) 1 else 0
        val nt = if (item.nightQty > 0 && "${item.id}_${DoseSlot.NIGHT.name}" in takenKeysToday) 1 else 0
        m + n + nt
    }
    val progress = if (totalDailyDoses > 0) takenCount.toFloat() / totalDailyDoses.toFloat() else 0f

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
            // 1. Clinical Teal Daily Adherence + Offline Alarm Header
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = bilingual(language, "আজকের অফলাইন পিলবক্স", "Today's Offline Pillbox"),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Text(
                                text = if (totalDailyDoses == 0) {
                                    bilingual(language, "এখনও কোনো ওষুধ যুক্ত নেই", "No scheduled doses yet")
                                } else {
                                    "${BanglaClinicalStrings.toBanglaDigits("$takenCount / $totalDailyDoses")} ডোজ সম্পন্ন • $takenCount/$totalDailyDoses doses taken"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            )
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.onPrimary,
                            trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                        )

                        Button(
                            onClick = onScheduleAlarms,
                            enabled = schedules.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimary,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("schedule_offline_alarms_button"),
                        ) {
                            Icon(Icons.Default.Alarm, contentDescription = "Set offline alarms", modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.ENGLISH) {
                                    "Activate Offline Daily Alarms"
                                } else {
                                    "অফলাইন অ্যালার্ম চালু করুন (সকাল • দুপুর • রাত)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 2. Cross-Pillbox Deterministic Safety Alerts
            items(pillboxAlerts) { alert ->
                SafetyAlertCard(
                    alert = alert,
                    language = language,
                    onSpeak = { onSpeak(alert.banglaMessage, alert.englishMessage) },
                )
            }

            if (schedules.isEmpty()) {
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
                                .padding(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Medication,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Text(
                                text = bilingual(language, "আপনার পিলবক্স খালি আছে", "Your Offline Pillbox is Empty"),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = bilingual(
                                    language,
                                    "প্রেসক্রিপশন স্ক্যান করে অথবা ওষুধের তালিকা থেকে যাচাইকৃত ওষুধ যোগ করুন—অ্যালার্ম ইন্টারনেট ছাড়াই কাজ করবে।",
                                    "Scan a prescription or add verified medicines from the offline catalog. Daily alarms run 100% offline.",
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                            ) {
                                Button(
                                    onClick = onNavigateToScan,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 54.dp)
                                        .testTag("empty_pillbox_scan_btn"),
                                ) {
                                    Text(if (language == AppLanguage.ENGLISH) "Scan Rx" else "স্ক্যান করুন")
                                }
                                OutlinedButton(
                                    onClick = onNavigateToCatalog,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 54.dp)
                                        .testTag("empty_pillbox_catalog_btn"),
                                ) {
                                    Text(if (language == AppLanguage.ENGLISH) "Catalog" else "ওষুধ খুঁজুন")
                                }
                            }
                        }
                    }
                }
            } else {
                // 3. Slot Sections: Morning, Noon, Night
                DoseSlot.entries.forEach { slot ->
                    val slotItems = schedules.filter { item ->
                        when (slot) {
                            DoseSlot.MORNING -> item.morningQty > 0
                            DoseSlot.NOON -> item.noonQty > 0
                            DoseSlot.NIGHT -> item.nightQty > 0
                        }
                    }
                    if (slotItems.isNotEmpty()) {
                        item(key = "slot_header_${slot.name}") {
                            SlotHeaderRow(
                                slot = slot,
                                language = language,
                                onSpeakSlot = {
                                    val bnText = "${slot.titleBangla} (${slot.timeBangla}) এর ওষুধ: " +
                                        slotItems.joinToString("। ") { it.banglaTtsScript }
                                    val enText = "${slot.titleEnglish} (${slot.timeEnglish}) doses: " +
                                        slotItems.joinToString(". ") { it.englishScript }
                                    onSpeak(bnText, enText)
                                },
                            )
                        }

                        items(slotItems, key = { "${slot.name}_${it.id}" }) { schedule ->
                            val qty = when (slot) {
                                DoseSlot.MORNING -> schedule.morningQty
                                DoseSlot.NOON -> schedule.noonQty
                                DoseSlot.NIGHT -> schedule.nightQty
                            }
                            val isTaken = "${schedule.id}_${slot.name}" in takenKeysToday
                            PillboxDoseRowCard(
                                item = schedule,
                                slot = slot,
                                qty = qty,
                                isTaken = isTaken,
                                language = language,
                                onToggleTaken = { onToggleDoseTaken(schedule.id, slot) },
                                onSpeak = { onSpeak(schedule.banglaTtsScript, schedule.englishScript) },
                                onDelete = { onDeleteSchedule(schedule.id) },
                            )
                        }
                    }
                }

                item {
                    PrimaryVoiceButton(
                        label = if (language == AppLanguage.ENGLISH) "Read Full Daily Schedule" else "আজকের সব ওষুধ বাংলায় শুনুন",
                        onClick = {
                            val fullBn = schedules.joinToString("। ") { it.banglaTtsScript }
                            val fullEn = schedules.joinToString(". ") { it.englishScript }
                            onSpeak(fullBn, fullEn)
                        },
                        modifier = Modifier.testTag("speak_all_pillbox_button"),
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@Composable
private fun SlotHeaderRow(
    slot: DoseSlot,
    language: AppLanguage,
    onSpeakSlot: () -> Unit,
) {
    val icon: ImageVector = when (slot) {
        DoseSlot.MORNING -> Icons.Default.WbSunny
        DoseSlot.NOON -> Icons.Default.WbTwilight
        DoseSlot.NIGHT -> Icons.Default.NightsStay
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Text(
                text = bilingual(language, "${slot.titleBangla} (${slot.timeBangla})", "${slot.titleEnglish} (${slot.timeEnglish})"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        IconButton(onClick = onSpeakSlot) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Speak ${slot.titleEnglish} doses",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun PillboxDoseRowCard(
    item: MedicationScheduleItem,
    slot: DoseSlot,
    qty: Int,
    isTaken: Boolean,
    language: AppLanguage,
    onToggleTaken: () -> Unit,
    onSpeak: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onToggleTaken,
        shape = RoundedCornerShape(16.dp),
        color = if (isTaken) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.5.dp,
            if (isTaken) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pillbox_item_${item.id}_${slot.name}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (isTaken) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = if (isTaken) "Dose taken" else "Mark dose taken",
                    tint = if (isTaken) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${item.brandName} ${item.strength}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${item.genericName} • ${BanglaClinicalStrings.mealLabelBangla(item.mealInstruction)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                DosageTimeBadge(
                    slot = slot,
                    quantity = qty,
                    useEnglish = language == AppLanguage.ENGLISH,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isTaken) {
                        bilingual(language, "খেয়েছি ✓", "Taken ✓")
                    } else {
                        bilingual(language, "খাওয়া হলে ট্যাপ করুন", "Tap card when taken")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isTaken) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row {
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Listen to dosage instructions",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove medicine from pillbox",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}
