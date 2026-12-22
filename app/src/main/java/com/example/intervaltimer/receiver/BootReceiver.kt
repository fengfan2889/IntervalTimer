package com.example.intervaltimer.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.intervaltimer.data.TimerRepository
import com.example.intervaltimer.data.TimerStatus
import com.example.intervaltimer.reminder.RestReminderForegroundService
import com.example.intervaltimer.reminder.RestReminderScheduler
import com.example.intervaltimer.reminder.RestReminderStore
import com.example.intervaltimer.service.TimerForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * 开机自启：若存在运行中/待确认的会话，则重启前台计时服务以恢复倒计时。
 *
 * - 使用 goAsync() + IO 协程读取 DataStore，避免在主线程阻塞导致 ANR
 * - BOOT_COMPLETED 属于 Android 12+ 前台服务后台启动的豁免场景，可正常拉起；
 *   仍保留 try/catch 降级（部分国产 ROM 会拦截）
 */
class BootReceiver : BroadcastReceiver() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }

        val pendingResult = goAsync()
        scope.launch {
            try {
                // 恢复分段计时会话
                val session = TimerRepository(context).session.firstOrNull()
                if (session != null && (session.status == TimerStatus.RUNNING || session.status == TimerStatus.SEGMENT_END)) {
                    try {
                        val serviceIntent = Intent(context, TimerForegroundService::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(serviceIntent)
                        } else {
                            context.startService(serviceIntent)
                        }
                    } catch (e: Exception) {
                        // 受限设备/国产 ROM 拦截后台启动，交由用户手动打开应用恢复
                    }
                }

                // 恢复休息提醒调度
                val restSettings = RestReminderStore(context).settings.first()
                if (restSettings.enabled) {
                    RestReminderScheduler.scheduleNext(context, restSettings)
                    RestReminderForegroundService.refresh(context, restSettings)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}