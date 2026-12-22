package com.example.intervaltimer.service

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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.intervaltimer.R
import com.example.intervaltimer.audio.TonePlayer
import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.data.TimerRepository
import com.example.intervaltimer.data.TimerSegment
import com.example.intervaltimer.data.TimerSession
import com.example.intervaltimer.data.TimerStatus
import com.example.intervaltimer.detail.TimerDetailActivity
import com.example.intervaltimer.segment.SegmentEndActivity
import com.example.intervaltimer.util.TimerConstants
import com.example.intervaltimer.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * 前台计时服务：驱动精确倒计时、维护会话状态机、段到点提示、开机/被杀恢复。
 *
 * 使用 specialUse 类型（无 3 分钟超时），可长时间后台倒计时。
 * 计时基于单调时钟 SystemClock.elapsedRealtime()，避免 sleep 累积误差。
 */
class TimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null
    private lateinit var repository: TimerRepository
    private lateinit var tonePlayer: TonePlayer

    private var session: TimerSession? = null

    override fun onCreate() {
        super.onCreate()
        repository = TimerRepository(this)
        tonePlayer = TonePlayer(this)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TimerConstants.ACTION_START_SERVICE -> handleStart(intent)
            TimerConstants.ACTION_CONFIRM_NEXT -> handleConfirmNext()
            TimerConstants.ACTION_SET_NEXT_DURATION -> handleSetNextDuration(intent)
            TimerConstants.ACTION_PAUSE -> handlePauseResume()
            TimerConstants.ACTION_STOP_SERVICE -> handleStop()
            else -> {
                // START_STICKY 被杀后重启：尝试从持久化恢复
                serviceScope.launch { restoreOrStop() }
            }
        }
        return START_STICKY
    }

    // ---------- 命令处理 ----------

    private fun handleStart(intent: Intent) {
        serviceScope.launch {
            val newSession = buildSessionFromIntent(intent)
            session = newSession
            startRunning(newSession)
        }
    }

    private fun buildSessionFromIntent(intent: Intent): TimerSession {
        val id = intent.getLongExtra(TimerConstants.EXTRA_SESSION_ID, System.currentTimeMillis())
        val modeName = intent.getStringExtra(TimerConstants.EXTRA_MODE) ?: RunMode.PRESET.name
        val mode = RunMode.entries.firstOrNull { it.name == modeName } ?: RunMode.PRESET
        val segments = parseSegments(intent.getStringExtra(TimerConstants.EXTRA_SEGMENTS))
        return TimerSession(id = id, mode = mode, segments = segments, currentIndex = 0, status = TimerStatus.RUNNING)
    }

    private suspend fun startRunning(s: TimerSession) {
        val now = SystemClock.elapsedRealtime()
        val current = s.currentSegment
        val running = if (current != null) {
            // 暂停恢复时从暂停时的剩余时长继续，否则用整段时长
            val effectiveDuration = if (s.status == TimerStatus.PAUSED) {
                s.pausedRemainingSeconds ?: current.durationSeconds
            } else {
                current.durationSeconds
            }
            s.copy(
                status = TimerStatus.RUNNING,
                pausedRemainingSeconds = null,
                segmentStartedAtElapsed = now,
                segmentEndAtElapsed = now + effectiveDuration * 1000L,
            )
        } else {
            s.copy(status = TimerStatus.FINISHED)
        }
        session = running
        repository.saveSession(running)
        prepareForegroundForRunning(running)
        startTicker(running)
    }

    private fun handleConfirmNext() {
        serviceScope.launch {
            val s = session ?: run { restoreFromRepo(); return@launch }
            advanceToNext(s)
        }
    }

    private fun handleSetNextDuration(intent: Intent) {
        serviceScope.launch {
            val s = session ?: run { restoreFromRepo(); return@launch }
            val seconds = intent.getLongExtra(TimerConstants.EXTRA_NEXT_DURATION, 0L)
            if (seconds <= 0) return@launch
            val nextIndex = s.currentIndex + 1
            val nextSegment = TimerSegment(
                id = System.currentTimeMillis(),
                label = "段 ${nextIndex + 1}",
                durationSeconds = seconds,
            )
            // 手动模式：追加到段列表并推进
            val advanced = s.copy(
                segments = s.segments + nextSegment,
                currentIndex = nextIndex,
            )
            startRunning(advanced)
        }
    }

    private fun handlePauseResume() {
        serviceScope.launch {
            val s = session ?: return@launch
            when (s.status) {
                TimerStatus.RUNNING -> {
                    // 暂停：记录当前段剩余时长，清除结束时刻
                    val now = SystemClock.elapsedRealtime()
                    val remaining = s.remainingSeconds(now)
                    val paused = s.copy(
                        status = TimerStatus.PAUSED,
                        segmentEndAtElapsed = null,
                        pausedRemainingSeconds = remaining,
                    )
                    session = paused
                    repository.saveSession(paused)
                    stopTicker()
                    TimerServiceState.update(paused, remaining)
                    updateNotification(paused, remaining)
                }

                TimerStatus.PAUSED -> startRunning(s)

                else -> { /* 忽略 */ }
            }
        }
    }

    private fun handleStop() {
        serviceScope.launch {
            repository.clearSession()
            session = null
            TimerServiceState.clear()
            stopTicker()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    // ---------- 段间衔接 ----------

    private fun advanceToNext(s: TimerSession) {
        if (s.isLastSegment) {
            // 最后一个段确认后 → 完成
            val finished = s.copy(status = TimerStatus.FINISHED)
            session = finished
            serviceScope.launch {
                repository.saveSession(finished)
                TimerServiceState.update(finished, 0L)
                stopTicker()
                stopForeground(STOP_FOREGROUND_REMOVE)
                // 保留完成状态供 UI 展示后再停止
                notifyFinished(finished)
                stopSelf()
            }
        } else {
            val advanced = s.copy(
                currentIndex = s.currentIndex + 1,
                status = TimerStatus.RUNNING,
            )
            serviceScope.launch { startRunning(advanced) }
        }
    }

    // ---------- 倒计时循环 ----------

    private fun startTicker(s: TimerSession) {
        stopTicker()
        tickerJob = serviceScope.launch {
            var lastSecond = -1L
            while (isActive) {
                val end = s.segmentEndAtElapsed ?: break
                val now = SystemClock.elapsedRealtime()
                val remainingMs = end - now
                val remainingSec = (remainingMs / 1000L).coerceAtLeast(0L)

                if (remainingMs <= 0 && s.status != TimerStatus.SEGMENT_END) {
                    // 段到点
                    onSegmentEnd(s, remainingMs)
                    break
                }
                if (remainingSec != lastSecond) {
                    lastSecond = remainingSec
                    TimerServiceState.update(s, remainingSec)
                    updateNotification(s.copy(status = TimerStatus.RUNNING), remainingSec)
                }
                // 省电优化：离到点较远时低频轮询（500ms），临近到点时高频（100ms）保证及时触发
                delay(if (remainingMs > 3_000L) 500L else 100L)
            }
        }
    }

    private fun onSegmentEnd(s: TimerSession, overdueMs: Long) {
        tonePlayer.playTone()
        tonePlayer.vibrate()
        val ended = s.copy(status = TimerStatus.SEGMENT_END)
        session = ended
        serviceScope.launch {
            repository.saveSession(ended)
            TimerServiceState.update(ended, 0L)
            // 高优先级全屏提醒（锁屏可用）+ 前台通知"下一段"动作推进
            postSegmentEndAlert(ended)
            postSegmentEndNotification(ended)
        }
        if (overdueMs > 0) {
            // 服务被杀/延迟恢复且已过时：直接视为已到点（SEGMENT_END）
        }
    }

    /** 段到点高优先级提醒：fullScreenIntent 拉起全屏确认页。 */
    private fun postSegmentEndAlert(s: TimerSession) {
        val next = PendingIntent.getActivity(
            this, 11,
            Intent(this, SegmentEndActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alert = NotificationCompat.Builder(this, TimerConstants.NOTIFICATION_CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("“${s.currentSegment?.label ?: "本段"}”已完成")
            .setContentText(if (s.isLastSegment) "这是最后一段，全部完成" else "点击确认进入下一段")
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(next, true)
            .build()
        try {
            getSystemService(NotificationManager::class.java).notify(TimerConstants.NOTIFICATION_ID_ALERT, alert)
        } catch (e: Exception) {
            // 若无法显示全屏意图（如权限/系统限制），回退为启动确认页
            try {
                startActivity(
                    Intent(this, SegmentEndActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            } catch (e2: Exception) {
                // 忽略
            }
        }
    }

    // ---------- 恢复 ----------

    private suspend fun restoreFromRepo() {
        val persisted = repository.session.first()
        if (persisted == null || persisted.status == TimerStatus.IDLE || persisted.status == TimerStatus.CANCELLED) {
            stopSelf()
            return
        }
        session = persisted
        when (persisted.status) {
            TimerStatus.RUNNING -> {
                val now = SystemClock.elapsedRealtime()
                val end = persisted.segmentEndAtElapsed ?: now
                if (now >= end) {
                    // 已过时：进入 SEGMENT_END
                    onSegmentEnd(persisted, now - end)
                } else {
                    startRunning(persisted)
                }
            }

            TimerStatus.SEGMENT_END -> {
                // 保持等待确认，直接发确认通知
                TimerServiceState.update(persisted, 0L)
                prepareForegroundForSegmentEnd(persisted)
                postSegmentEndNotification(persisted)
            }

            TimerStatus.PAUSED -> {
                val remaining = persisted.remainingSeconds(SystemClock.elapsedRealtime())
                TimerServiceState.update(persisted, remaining)
                prepareForegroundForRunning(persisted.copy(status = TimerStatus.PAUSED))
            }

            TimerStatus.FINISHED -> {
                // 已完成，无需重启
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            else -> stopSelf()
        }
    }

    private suspend fun restoreOrStop() {
        session?.let { startTickerOrReForeground(it) } ?: restoreFromRepo()
    }

    private suspend fun startTickerOrReForeground(s: TimerSession) {
        // 已在内存中有会话：若 RUNNING 继续
        if (s.status == TimerStatus.RUNNING) {
            startRunning(s)
        } else {
            restoreFromRepo()
        }
    }

    // ---------- 通知 ----------

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                TimerConstants.NOTIFICATION_CHANNEL_TIMER,
                getString(R.string.notification_channel_timer),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

            // 段到点提醒渠道：高优先级，配合 fullScreenIntent 锁屏全屏提示
            val alertChannel = NotificationChannel(
                TimerConstants.NOTIFICATION_CHANNEL_ALERT,
                "段到点提醒",
                NotificationManager.IMPORTANCE_HIGH,
            )
            alertChannel.description = "每段倒计时结束时提醒你确认进入下一段"
            alertChannel.enableVibration(false)
            getSystemService(NotificationManager::class.java).createNotificationChannel(alertChannel)
        }
    }

    private fun prepareForegroundForRunning(s: TimerSession) {
        val notif = buildNotification(s.copy(status = TimerStatus.RUNNING), s.currentSegment?.durationSeconds ?: 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif)
        }
    }

    private fun prepareForegroundForSegmentEnd(s: TimerSession) {
        val notif = buildNotification(s, 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif)
        }
    }

    private fun buildNotification(s: TimerSession, remainingSec: Long): Notification {
        val contentText = when (s.status) {
            TimerStatus.SEGMENT_END -> "第 ${s.currentIndex + 1} 段已完成，点击确认进入下一段"
            TimerStatus.PAUSED -> "已暂停 · 剩余 ${TimeFormat.formatClock(remainingSec)}"
            TimerStatus.FINISHED -> "全部完成"
            else -> "${s.currentSegment?.label ?: "计时"} · 剩余 ${TimeFormat.formatClock(remainingSec)}"
        }

        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, TimerDetailActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // 通知动作：下一段 / 暂停(继续) / 停止
        val confirmIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TimerForegroundService::class.java).setAction(TimerConstants.ACTION_CONFIRM_NEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pauseIntent = PendingIntent.getService(
            this, 2,
            Intent(this, TimerForegroundService::class.java).setAction(TimerConstants.ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 3,
            Intent(this, TimerForegroundService::class.java).setAction(TimerConstants.ACTION_STOP_SERVICE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, TimerConstants.NOTIFICATION_CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_timer_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentIntent)
            .apply {
                if (s.status == TimerStatus.RUNNING) {
                    // 通知内进度条：当前段剩余比例
                    val total = s.currentSegment?.durationSeconds ?: 0L
                    if (total > 0) {
                        setProgress(100, (remainingSec * 100 / total).toInt().coerceIn(0, 100), false)
                    }
                }
            }
            .addAction(0, "下一段", confirmIntent)
            .apply {
                val pauseLabel = if (s.status == TimerStatus.PAUSED) "继续" else "暂停"
                addAction(0, pauseLabel, pauseIntent)
            }
            .addAction(0, "停止", stopIntent)
            .build()
    }

    private fun postSegmentEndNotification(s: TimerSession) {
        val notif = buildNotification(s, 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(TimerConstants.NOTIFICATION_ID_TIMER, notif)
        }
        getSystemService(NotificationManager::class.java).notify(TimerConstants.NOTIFICATION_ID_TIMER, notif)
    }

    private fun updateNotification(s: TimerSession, remainingSec: Long = -1L) {
        if (s.status == TimerStatus.SEGMENT_END && remainingSec < 0) return
        val notif = buildNotification(s, remainingSec.coerceAtLeast(0L))
        getSystemService(NotificationManager::class.java).notify(TimerConstants.NOTIFICATION_ID_TIMER, notif)
    }

    private fun notifyFinished(s: TimerSession) {
        val notif = buildNotification(s, 0L)
        getSystemService(NotificationManager::class.java).notify(TimerConstants.NOTIFICATION_ID_TIMER, notif)
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    // ---------- 工具 ----------

    private fun parseSegments(raw: String?): List<TimerSegment> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                TimerSegment(
                    id = obj.optLong("id", i.toLong()),
                    label = obj.optString("label", "段 ${i + 1}"),
                    durationSeconds = obj.optLong("durationSeconds", 60L),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        /** 编码段序列为 JSON 字符串（传给服务 intent）。 */
        fun encodeSegments(segments: List<TimerSegment>): String {
            val arr = JSONArray()
            segments.forEachIndexed { index, seg ->
                arr.put(
                    JSONObject().apply {
                        put("id", seg.id)
                        put("label", seg.label)
                        put("durationSeconds", seg.durationSeconds)
                    }
                )
            }
            return arr.toString()
        }

        /** 便捷启动入口。 */
        fun start(context: Context, sessionId: Long, mode: RunMode, segments: List<TimerSegment>) {
            val intent = Intent(context, TimerForegroundService::class.java).apply {
                action = TimerConstants.ACTION_START_SERVICE
                putExtra(TimerConstants.EXTRA_SESSION_ID, sessionId)
                putExtra(TimerConstants.EXTRA_MODE, mode.name)
                putExtra(TimerConstants.EXTRA_SEGMENTS, encodeSegments(segments))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** 发送命令到服务。 */
        private fun command(context: Context, action: String) {
            val intent = Intent(context, TimerForegroundService::class.java).setAction(action)
            context.startService(intent)
        }

        /** SEGMENT_END 确认，进入下一段（预设模式）。 */
        fun confirmNext(context: Context) = command(context, TimerConstants.ACTION_CONFIRM_NEXT)

        /** 手动模式：设置下一段时长并继续。 */
        fun setNextDuration(context: Context, seconds: Long) {
            val intent = Intent(context, TimerForegroundService::class.java).apply {
                action = TimerConstants.ACTION_SET_NEXT_DURATION
                putExtra(TimerConstants.EXTRA_NEXT_DURATION, seconds)
            }
            context.startService(intent)
        }

        /** 暂停 / 继续。 */
        fun pauseResume(context: Context) = command(context, TimerConstants.ACTION_PAUSE)

        /** 停止整个会话。 */
        fun stop(context: Context) = command(context, TimerConstants.ACTION_STOP_SERVICE)
    }
}
