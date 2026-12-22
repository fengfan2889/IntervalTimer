package com.example.intervaltimer.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.intervaltimer.util.TimerConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 休息提醒闹钟/通知动作接收器。
 */
class RestReminderReceiver : BroadcastReceiver() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                val store = RestReminderStore(context)
                val logStore = RestReminderLogStore(context)
                val settings = store.settings.first()
                when (action) {
                    TimerConstants.ACTION_REST_REMINDER_TICK -> handleTick(context, store, logStore, settings)
                    TimerConstants.ACTION_REST_ACK -> handleAck(context, store, logStore, settings, RestReminderLogEvent.ACK)
                    TimerConstants.ACTION_REST_SNOOZE_TONIGHT -> handleAck(context, store, logStore, settings, RestReminderLogEvent.SNOOZE) // 同语义：静默到窗口结束
                    TimerConstants.ACTION_REST_DISABLE -> handleDisable(context, store, logStore)
                    TimerConstants.ACTION_REST_DISMISS -> handleDismiss(logStore)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleTick(
        context: Context,
        store: RestReminderStore,
        logStore: RestReminderLogStore,
        settings: RestReminderSettings,
    ) {
        if (!settings.enabled) {
            RestReminderScheduler.cancel(context)
            RestReminderForegroundService.stop(context)
            return
        }

        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        val inWindow = RestReminderLogic.isInWindow(minuteOfDay, settings.startMinutesOfDay, settings.endMinutesOfDay)
        val silenced = settings.isSilenced(now)

        if (inWindow && !silenced) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (pm.isInteractive) {
                RestReminderNotifier.show(context, settings)
                // 仅在提醒真正发出后记录，记录当时的强度档位
                writeLog(logStore, RestReminderLogEvent.REMINDER_SHOWN, settings)
            }
            // 屏幕灭：跳过不补发
        }

        // 固定节拍：无论是否提醒都安排下一次
        val refreshed = store.settings.first()
        RestReminderScheduler.scheduleNext(context, refreshed, now)
        RestReminderForegroundService.refresh(context, refreshed)
    }

    private suspend fun handleAck(
        context: Context,
        store: RestReminderStore,
        logStore: RestReminderLogStore,
        settings: RestReminderSettings,
        event: RestReminderLogEvent,
    ) {
        val now = System.currentTimeMillis()
        val until = RestReminderLogic.windowEndEpochMillis(now, settings.startMinutesOfDay, settings.endMinutesOfDay)
        store.setSilenceUntil(until)
        RestReminderNotifier.cancel(context)
        val refreshed = store.settings.first()
        RestReminderScheduler.scheduleNext(context, refreshed, now)
        writeLog(logStore, event)
    }

    private suspend fun handleDisable(context: Context, store: RestReminderStore, logStore: RestReminderLogStore) {
        store.setEnabled(false)
        store.clearSilence()
        RestReminderScheduler.cancel(context)
        RestReminderNotifier.cancel(context)
        RestReminderForegroundService.stop(context)
        writeLog(logStore, RestReminderLogEvent.DISABLE)
    }

    /** "稍后"：全屏页关闭，不改变静默/闹钟/通知计划，仅记录一次 DISMISS。 */
    private suspend fun handleDismiss(logStore: RestReminderLogStore) {
        writeLog(logStore, RestReminderLogEvent.DISMISS)
    }

    /** 埋点失败不得影响提醒主链路，故吞写日志异常。 */
    private suspend fun writeLog(
        logStore: RestReminderLogStore,
        event: RestReminderLogEvent,
        settings: RestReminderSettings? = null,
    ) {
        runCatching {
            val now = System.currentTimeMillis()
            logStore.append(
                RestReminderLog(
                    id = now,
                    timestamp = now,
                    event = event,
                    intensity = if (event == RestReminderLogEvent.REMINDER_SHOWN) settings?.intensity else null,
                )
            )
        }
    }
}
