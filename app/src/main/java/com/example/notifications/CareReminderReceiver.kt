package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

const val VOXCARE_REMINDER_CHANNEL_ID = "voxcare_care_reminders"
const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
const val EXTRA_REMINDER_BODY = "extra_reminder_body"
const val EXTRA_REMINDER_ID = "extra_reminder_id"
const val EXTRA_HIDE_LOCKSCREEN_DETAILS = "extra_hide_lockscreen_details"
const val EXTRA_REMINDER_SOUND_ENABLED = "extra_reminder_sound_enabled"
const val EXTRA_REMINDER_VIBRATION_ENABLED = "extra_reminder_vibration_enabled"

class CareReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "VoxCare Care Reminder"
        val body = intent.getStringExtra(EXTRA_REMINDER_BODY) ?: "It is time for your scheduled home care step."
        val hideLockscreenDetails = intent.getBooleanExtra(EXTRA_HIDE_LOCKSCREEN_DETAILS, true)
        val soundEnabled = intent.getBooleanExtra(EXTRA_REMINDER_SOUND_ENABLED, true)
        val vibrationEnabled = intent.getBooleanExtra(EXTRA_REMINDER_VIBRATION_ENABLED, true)
        val notificationId = (intent.getStringExtra(EXTRA_REMINDER_ID) ?: "vox_default").hashCode()

        val channelId = resolveReminderChannelId(soundEnabled, vibrationEnabled)
        ensureReminderChannel(context, soundEnabled, vibrationEnabled)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingTap = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (soundEnabled || vibrationEnabled) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(!soundEnabled && !vibrationEnabled)
            .setAutoCancel(true)
            .setContentIntent(pendingTap)

        if (!soundEnabled) {
            builder.setSound(null)
        }
        if (!vibrationEnabled) {
            builder.setVibrate(longArrayOf(0L))
        }

        if (hideLockscreenDetails) {
            val publicVersion = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("VoxCare Care Reminder")
                .setContentText("Unlock your phone to view your scheduled care step.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not granted on Android 13+
        }
    }
}

fun resolveReminderChannelId(soundEnabled: Boolean, vibrationEnabled: Boolean): String = when {
    soundEnabled && vibrationEnabled -> VOXCARE_REMINDER_CHANNEL_ID
    soundEnabled && !vibrationEnabled -> "voxcare_reminders_sound_only"
    !soundEnabled && vibrationEnabled -> "voxcare_reminders_vibrate_only"
    else -> "voxcare_reminders_silent"
}

fun ensureReminderChannel(
    context: Context,
    soundEnabled: Boolean = true,
    vibrationEnabled: Boolean = true
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = resolveReminderChannelId(soundEnabled, vibrationEnabled)
        val existing = manager.getNotificationChannel(channelId)
        if (existing == null) {
            val importance = if (soundEnabled || vibrationEnabled) {
                NotificationManager.IMPORTANCE_HIGH
            } else {
                NotificationManager.IMPORTANCE_LOW
            }
            val label = when {
                soundEnabled && vibrationEnabled -> "VoxCare Care Reminders"
                soundEnabled -> "VoxCare Reminders (Sound Only)"
                vibrationEnabled -> "VoxCare Reminders (Vibrate Only)"
                else -> "VoxCare Reminders (Silent)"
            }
            val channel = NotificationChannel(channelId, label, importance).apply {
                description = "Scheduled wound-care, appointment, and prescription reminders."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                enableVibration(vibrationEnabled)
                if (!soundEnabled) {
                    setSound(null, null)
                }
            }
            manager.createNotificationChannel(channel)
        }
    }
}
