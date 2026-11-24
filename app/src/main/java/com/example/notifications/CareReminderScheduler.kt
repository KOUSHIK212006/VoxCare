package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.CareReminder
import java.util.Calendar

class CareReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    init {
        ensureReminderChannel(appContext, soundEnabled = true, vibrationEnabled = true)
    }

    fun syncReminders(
        reminders: List<CareReminder>,
        notificationsEnabled: Boolean,
        hideLockscreenDetails: Boolean = true,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        reminders.forEach { reminder ->
            if (notificationsEnabled && reminder.enabled) {
                scheduleReminder(
                    reminder = reminder,
                    hideLockscreenDetails = hideLockscreenDetails,
                    soundEnabled = soundEnabled,
                    vibrationEnabled = vibrationEnabled
                )
            } else {
                cancelReminder(reminder.id)
            }
        }
    }

    fun scheduleReminder(
        reminder: CareReminder,
        hideLockscreenDetails: Boolean = true,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        if (reminder.id.isBlank() || !reminder.enabled) return
        val pendingIntent = buildPendingIntent(
            reminderId = reminder.id,
            title = reminder.title,
            body = reminder.description.ifBlank { "Scheduled care reminder (${reminder.formattedTime()})" },
            hideLockscreenDetails = hideLockscreenDetails,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled
        )

        val triggerAtMillis = Calendar.getInstance().apply {
            val isoParts = reminder.scheduledDateIso.trim().split("-")
            if (isoParts.size == 3) {
                val y = isoParts[0].toIntOrNull()
                val m = isoParts[1].toIntOrNull()
                val d = isoParts[2].toIntOrNull()
                if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, d)
                }
            }
            set(Calendar.HOUR_OF_DAY, reminder.hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, reminder.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (reminder.scheduledDateIso.isBlank() && timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

        if (triggerAtMillis <= System.currentTimeMillis()) {
            cancelReminder(reminder.id)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelRemindersForMedication(reminders: List<CareReminder>, medicationId: String) {
        if (medicationId.isBlank()) return
        reminders.filter { it.medicationId == medicationId }.forEach { cancelReminder(it.id) }
    }

    fun cancelReminder(reminderId: String) {
        if (reminderId.isBlank()) return
        val intent = Intent(appContext, CareReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun sendTestNotificationNow(
        title: String,
        body: String,
        hideLockscreenDetails: Boolean = true,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ): Boolean {
        val channelId = resolveReminderChannelId(soundEnabled, vibrationEnabled)
        ensureReminderChannel(appContext, soundEnabled, vibrationEnabled)
        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingTap = PendingIntent.getActivity(
            appContext,
            9001,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (soundEnabled || vibrationEnabled) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(!soundEnabled && !vibrationEnabled)
            .setAutoCancel(true)
            .setContentIntent(pendingTap)

        if (!soundEnabled) builder.setSound(null)
        if (!vibrationEnabled) builder.setVibrate(longArrayOf(0L))

        if (hideLockscreenDetails) {
            val publicVersion = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("VoxCare Care Reminder")
                .setContentText("Unlock your phone to view your scheduled care step.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        }

        return try {
            NotificationManagerCompat.from(appContext).notify(9001, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun buildPendingIntent(
        reminderId: String,
        title: String,
        body: String,
        hideLockscreenDetails: Boolean,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean
    ): PendingIntent {
        val intent = Intent(appContext, CareReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_REMINDER_TITLE, title)
            putExtra(EXTRA_REMINDER_BODY, body)
            putExtra(EXTRA_HIDE_LOCKSCREEN_DETAILS, hideLockscreenDetails)
            putExtra(EXTRA_REMINDER_SOUND_ENABLED, soundEnabled)
            putExtra(EXTRA_REMINDER_VIBRATION_ENABLED, vibrationEnabled)
        }
        return PendingIntent.getBroadcast(
            appContext,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
