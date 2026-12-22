package com.example.intervaltimer.reminder

/**
 * 休息提醒强度档位。
 */
enum class RestReminderIntensity {
    /** 仅通知 */
    NOTIFICATION_ONLY,

    /** 通知 + 震动 */
    VIBRATE,

    /** 通知 + 声音 */
    SOUND,

    /** 通知 + 声音 + 震动 */
    SOUND_VIBRATE,

    /** 全屏强提醒（通知 + 声音 + 震动 + 全屏页面） */
    FULL_SCREEN_STRONG,
}

/**
 * 休息提醒设置（持久化）。
 */
data class RestReminderSettings(
    val enabled: Boolean = false,
    /** 起始时间（当天分钟数，0-1439） */
    val startMinutesOfDay: Int = 23 * 60,
    /** 停止时间（当天分钟数，0-1439；可早于起始时间表示跨日窗口） */
    val endMinutesOfDay: Int = 6 * 60,
    /** 固定节拍间隔（分钟） */
    val intervalMinutes: Int = 5,
    val intensity: RestReminderIntensity = RestReminderIntensity.FULL_SCREEN_STRONG,
    /** 高可靠常驻模式（可选前台服务） */
    val highReliabilityEnabled: Boolean = false,
    /** 静默截止时间戳（epoch millis）；在此之前不提醒（暂停今晚/我已休息） */
    val silenceUntilEpochMillis: Long = 0L,
) {
    fun isSilenced(nowEpochMillis: Long): Boolean = nowEpochMillis < silenceUntilEpochMillis
}
