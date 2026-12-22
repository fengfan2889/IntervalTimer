package com.example.intervaltimer.util

/**
 * 全局常量。
 */
object TimerConstants {
    /** 前台服务通知 ID */
    const val NOTIFICATION_ID_TIMER = 1001

    /** 通知渠道 ID */
    const val NOTIFICATION_CHANNEL_TIMER = "timer_channel"

    /** 段到点提醒渠道 ID（高优先级，用于 fullScreenIntent 锁屏全屏提示） */
    const val NOTIFICATION_CHANNEL_ALERT = "alert_channel"

    /** 段到点提醒通知 ID */
    const val NOTIFICATION_ID_ALERT = 1002

    /** 前台服务启动动作 */
    const val ACTION_START_SERVICE = "com.example.intervaltimer.action.START_SERVICE"

    /** 前台服务停止动作 */
    const val ACTION_STOP_SERVICE = "com.example.intervaltimer.action.STOP_SERVICE"

    /** 段结束确认动作 */
    const val ACTION_SEGMENT_END = "com.example.intervaltimer.action.SEGMENT_END"

    /** 确认进入下一段 */
    const val ACTION_CONFIRM_NEXT = "com.example.intervaltimer.action.CONFIRM_NEXT"

    /** 设置下一段时长（逐段手动模式） */
    const val ACTION_SET_NEXT_DURATION = "com.example.intervaltimer.action.SET_NEXT_DURATION"

    /** 暂停 / 继续 */
    const val ACTION_PAUSE = "com.example.intervaltimer.action.PAUSE"

    /** Intent Extra：会话 ID */
    const val EXTRA_SESSION_ID = "extra_session_id"

    /** Intent Extra：段下标 */
    const val EXTRA_SEGMENT_INDEX = "extra_segment_index"

    /** Intent Extra：运行模式 */
    const val EXTRA_MODE = "extra_mode"

    /** Intent Extra：段序列（JSON 字符串） */
    const val EXTRA_SEGMENTS = "extra_segments"

    /** Intent Extra：下一段时长（秒，逐段手动模式） */
    const val EXTRA_NEXT_DURATION = "extra_next_duration"

    /** 最小可设置时长（秒） */
    const val MIN_SEGMENT_SECONDS = 1L

    /** 最大可设置时长（秒）= 3 小时 */
    const val MAX_SEGMENT_SECONDS = 3L * 60L * 60L

    // -------------------- 休息提醒（Phase 7） --------------------

    /** 休息提醒通知渠道 ID */
    const val NOTIFICATION_CHANNEL_REST = "rest_reminder_channel"

    /** 休息提醒通知 ID */
    const val NOTIFICATION_ID_REST = 2001

    /** 休息提醒高可靠前台服务通知 ID */
    const val NOTIFICATION_ID_REST_FGS = 2002

    /** 休息提醒闹钟触发 */
    const val ACTION_REST_REMINDER_TICK = "com.example.intervaltimer.action.REST_REMINDER_TICK"

    /** 我已休息（本窗口今日不再提醒） */
    const val ACTION_REST_ACK = "com.example.intervaltimer.action.REST_ACK"

    /** 暂停今晚 */
    const val ACTION_REST_SNOOZE_TONIGHT = "com.example.intervaltimer.action.REST_SNOOZE_TONIGHT"

    /** 关闭休息提醒功能 */
    const val ACTION_REST_DISABLE = "com.example.intervaltimer.action.REST_DISABLE"

    /** 稍后（全屏页关闭，只记 DISMISS 日志，不改变提醒计划） */
    const val ACTION_REST_DISMISS = "com.example.intervaltimer.action.REST_DISMISS"

    /** 高可靠模式前台服务启动/刷新 */
    const val ACTION_REST_FGS_START = "com.example.intervaltimer.action.REST_FGS_START"

    /** 高可靠模式前台服务停止 */
    const val ACTION_REST_FGS_STOP = "com.example.intervaltimer.action.REST_FGS_STOP"

    /** 默认起始时间 23:00 */
    const val REST_DEFAULT_START_MINUTES = 23 * 60

    /** 默认停止时间 06:00（次日） */
    const val REST_DEFAULT_END_MINUTES = 6 * 60

    /** 默认间隔（分钟） */
    const val REST_DEFAULT_INTERVAL_MINUTES = 5

    /** 间隔范围（分钟） */
    const val REST_MIN_INTERVAL_MINUTES = 1
    const val REST_MAX_INTERVAL_MINUTES = 60
}
