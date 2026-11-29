package com.medbhasha.android.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.medbhasha.android.MainActivity
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.DoseSlot
import com.medbhasha.android.domain.MedicationScheduleItem
import java.util.Calendar

class PillboxAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slotTitle = intent.getStringExtra(EXTRA_SLOT_TITLE) ?: "ওষুধ খাওয়ার সময় হয়েছে"
        val body = intent.getStringExtra(EXTRA_MEDICINES_TEXT) ?: "আপনার নির্ধারিত ওষুধ গ্রহণ করুন।"

        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(slotTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify((System.currentTimeMillis() % 100_000).toInt(), notification)
    }

    companion object {
        const val CHANNEL_ID = "medbhasha_pillbox_alarms"
        const val EXTRA_SLOT_TITLE = "extra_slot_title"
        const val EXTRA_MEDICINES_TEXT = "extra_medicines_text"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "MedBhasha Pillbox Reminders (ওষুধের রিমাইন্ডার)",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Offline Bangla & English medication reminder alerts"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}

class PillAlarmScheduler(
    private val context: Context,
) {
    fun scheduleDailySlotAlarms(items: List<MedicationScheduleItem>): String {
        if (items.isEmpty()) {
            return "পিলবক্সে কোনো ওষুধ সংরক্ষিত নেই / No active schedules to alarm."
        }
        PillboxAlarmReceiver.ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val morningMeds = items.filter { it.morningQty > 0 }
        val noonMeds = items.filter { it.noonQty > 0 }
        val nightMeds = items.filter { it.nightQty > 0 }

        var scheduledCount = 0
        if (morningMeds.isNotEmpty()) {
            scheduleSlot(alarmManager, 2001, DoseSlot.MORNING, "সকালের ওষুধ • Morning Dose", morningMeds)
            scheduledCount++
        }
        if (noonMeds.isNotEmpty()) {
            scheduleSlot(alarmManager, 2002, DoseSlot.NOON, "দুপুরের ওষুধ • Noon Dose", noonMeds)
            scheduledCount++
        }
        if (nightMeds.isNotEmpty()) {
            scheduleSlot(alarmManager, 2003, DoseSlot.NIGHT, "রাতের ওষুধ • Night Dose", nightMeds)
            scheduledCount++
        }

        val countBn = BanglaClinicalStrings.toBanglaDigits(scheduledCount.toString())
        return "সফল! মোট ${countBn}টি অফলাইন অ্যালার্ম চালু হয়েছে (সকাল ৮:০০, দুপুর ১:৩০, রাত ৯:০০)।"
    }

    private fun scheduleSlot(
        alarmManager: AlarmManager,
        requestCode: Int,
        slot: DoseSlot,
        slotTitle: String,
        meds: List<MedicationScheduleItem>,
    ) {
        val summary = meds.joinToString("\n") { "${it.brandName} ${it.strength}: ${it.banglaTtsScript}" }
        val intent = Intent(context, PillboxAlarmReceiver::class.java).apply {
            putExtra(PillboxAlarmReceiver.EXTRA_SLOT_TITLE, slotTitle)
            putExtra(PillboxAlarmReceiver.EXTRA_MEDICINES_TEXT, summary)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, slot.defaultHour)
            set(Calendar.MINUTE, slot.defaultMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }
}
