package com.example.intervaltimer.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.intervaltimer.util.TimerConstants

/**
 * 休息提醒调度（默认方案A：精确闹钟固定节拍）。
 */
object RestReminderScheduler {

    fun scheduleNext(context: Context, settings: RestReminderSettings, nowMillis: Long = System.currentTimeMillis()) {
        if (!settings.enabled) {
            cancel(context)
            return
        }
        val triggerAt = RestReminderLogic.nextTriggerEpochMillis(
            nowMillis = nowMillis,
            startMinute = settings.startMinutesOfDay,
            endMinute = settings.endMinutesOfDay,
            intervalMinutes = settings.intervalMinutes,
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        // 优先精确闹钟；无权限/受限时降级
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            // 精确闹钟被系统拒绝时降级
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } catch (_: Exception) {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, RestReminderReceiver::class.java).apply {
            action = TimerConstants.ACTION_REST_REMINDER_TICK
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, 2001, intent, flags)
    }
}
