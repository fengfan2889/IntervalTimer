package com.example.intervaltimer.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.intervaltimer.MainActivity
import com.example.intervaltimer.R
import com.example.intervaltimer.util.TimerConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 可选高可靠模式：功能开启时保持轻量前台服务与常驻通知。
 */
class RestReminderForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TimerConstants.ACTION_REST_FGS_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        scope.launch {
            val settings = RestReminderStore(this@RestReminderForegroundService).settings.first()
            if (!settings.enabled || !settings.highReliabilityEnabled) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }
            ensureChannel()
            val notif = buildNotification(settings)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    TimerConstants.NOTIFICATION_ID_REST_FGS,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(TimerConstants.NOTIFICATION_ID_REST_FGS, notif)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                TimerConstants.NOTIFICATION_CHANNEL_REST,
                "休息提醒",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "休息提醒高可靠模式常驻通知"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(settings: RestReminderSettings): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            2201,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = "已开启：${RestReminderLogic.formatMinutesOfDay(settings.startMinutesOfDay)}-" +
            "${RestReminderLogic.formatMinutesOfDay(settings.endMinutesOfDay)} 每${settings.intervalMinutes}分钟（屏幕亮时提醒）"
        return NotificationCompat.Builder(this, TimerConstants.NOTIFICATION_CHANNEL_REST)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("休息提醒运行中")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        fun refresh(context: Context, settings: RestReminderSettings) {
            if (settings.enabled && settings.highReliabilityEnabled) {
                val intent = Intent(context, RestReminderForegroundService::class.java)
                    .setAction(TimerConstants.ACTION_REST_FGS_START)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                stop(context)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RestReminderForegroundService::class.java)
                .setAction(TimerConstants.ACTION_REST_FGS_STOP)
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // 服务未在运行
            }
        }
    }
}
