package com.example.intervaltimer.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.intervaltimer.R
import com.example.intervaltimer.audio.TonePlayer
import com.example.intervaltimer.util.TimerConstants

object RestReminderNotifier {

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                TimerConstants.NOTIFICATION_CHANNEL_REST,
                "休息提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "晚间屏幕使用休息提醒"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun show(context: Context, settings: RestReminderSettings) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java)

        val fullScreenIntent = PendingIntent.getActivity(
            context,
            2101,
            Intent(context, RestReminderActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val ackIntent = actionPendingIntent(context, TimerConstants.ACTION_REST_ACK, 2102)
        val snoozeIntent = actionPendingIntent(context, TimerConstants.ACTION_REST_SNOOZE_TONIGHT, 2103)
        val disableIntent = actionPendingIntent(context, TimerConstants.ACTION_REST_DISABLE, 2104)
        val openIntent = PendingIntent.getActivity(
            context,
            2105,
            Intent(context, com.example.intervaltimer.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, TimerConstants.NOTIFICATION_CHANNEL_REST)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("该休息了")
            .setContentText("已到休息提醒时间：检测到屏幕仍在使用，请放下手机休息。")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "我已休息", ackIntent)
            .addAction(0, "暂停今晚", snoozeIntent)
            .addAction(0, "关闭功能", disableIntent)

        when (settings.intensity) {
            RestReminderIntensity.NOTIFICATION_ONLY -> {
                builder.setDefaults(0)
            }
            RestReminderIntensity.VIBRATE -> {
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            }
            RestReminderIntensity.SOUND -> {
                builder.setDefaults(NotificationCompat.DEFAULT_SOUND)
            }
            RestReminderIntensity.SOUND_VIBRATE -> {
                builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            }
            RestReminderIntensity.FULL_SCREEN_STRONG -> {
                builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
                builder.setFullScreenIntent(fullScreenIntent, true)
            }
        }

        val notification = builder.build().apply {
            if (settings.intensity == RestReminderIntensity.FULL_SCREEN_STRONG) {
                flags = flags or Notification.FLAG_INSISTENT
            }
        }

        // 对于声音/震动档位也用 TonePlayer 做兜底（与现有行为一致，且更可控）
        playByIntensity(context, settings.intensity)

        nm.notify(TimerConstants.NOTIFICATION_ID_REST, notification)

        // 全屏强提醒时同时尝试直接拉起（部分机型 fullScreenIntent 受限）
        if (settings.intensity == RestReminderIntensity.FULL_SCREEN_STRONG) {
            try {
                context.startActivity(
                    Intent(context, RestReminderActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            } catch (_: Exception) {
                // 降级为通知
            }
        }
    }

    fun cancel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.cancel(TimerConstants.NOTIFICATION_ID_REST)
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, RestReminderReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun playByIntensity(context: Context, intensity: RestReminderIntensity) {
        val tone = TonePlayer(context)
        when (intensity) {
            RestReminderIntensity.NOTIFICATION_ONLY -> Unit
            RestReminderIntensity.VIBRATE -> tone.vibrate()
            RestReminderIntensity.SOUND -> tone.playTone()
            RestReminderIntensity.SOUND_VIBRATE, RestReminderIntensity.FULL_SCREEN_STRONG -> {
                tone.playTone()
                tone.vibrate()
            }
        }
    }
}
