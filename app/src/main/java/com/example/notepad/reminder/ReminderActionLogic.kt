package com.example.notepad.reminder

import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.SyncStatus
import java.util.Calendar
import java.util.TimeZone

/**
 * 通知列與 App 內提醒卡片共用之快速延後（Snooze）預設選項
 */
enum class SnoozeOption(
    val delayMinutes: Int,
    val actionLabel: String,
    val menuLabel: String
) {
    FIFTEEN_MINUTES(
        delayMinutes = 15,
        actionLabel = "延後 15 分",
        menuLabel = "延後 15 分鐘"
    ),
    ONE_HOUR(
        delayMinutes = 60,
        actionLabel = "延後 1 小時",
        menuLabel = "延後 1 小時"
    ),
    TOMORROW_MORNING(
        delayMinutes = 0,
        actionLabel = "明早 09:00",
        menuLabel = "明天早上 09:00"
    )
}

/**
 * 通知列快捷動作與延後提醒（Snooze）核心純邏輯（支援完整單元測試）
 */
object ReminderActionLogic {

    const val SLOT_CONTENT_TAP = 1
    const val SLOT_COMPLETE = 2
    const val SLOT_SNOOZE_15M = 3
    const val SLOT_SNOOZE_60M = 4

    /**
     * 依所選 [SnoozeOption] 計算延後後的新觸發時間戳（毫秒）
     */
    fun calculateSnoozeTriggerAt(
        option: SnoozeOption,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return when (option) {
            SnoozeOption.FIFTEEN_MINUTES,
            SnoozeOption.ONE_HOUR -> calculateSnoozeTriggerAtMinutes(option.delayMinutes, nowMillis)

            SnoozeOption.TOMORROW_MORNING -> {
                Calendar.getInstance(timeZone).apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
        }
    }

    /**
     * 依指定分鐘數計算延後後的新觸發時間戳（至少延後 1 分鐘）
     */
    fun calculateSnoozeTriggerAtMinutes(
        delayMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val safeMinutes = delayMinutes.coerceAtLeast(1)
        return nowMillis + safeMinutes * 60_000L
    }

    /**
     * 建立延後後的提醒副本：更新觸發時間、重置 `isFired = false` 並標記 `PENDING_UPLOAD`
     */
    fun buildSnoozedReminder(
        reminder: Reminder,
        newTriggerAt: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Reminder {
        return reminder.copy(
            triggerAt = newTriggerAt,
            isFired = false,
            updatedAt = updatedAt,
            syncStatus = SyncStatus.PENDING_UPLOAD
        )
    }

    /**
     * 產生無碰撞之 PendingIntent requestCode（避免多則同時存在的通知按鈕互相覆寫）
     */
    fun computeActionRequestCode(reminderId: Int, slotOffset: Int): Int {
        return (reminderId * 10) + slotOffset.coerceIn(0, 9)
    }

    /**
     * 組裝延後提醒成功之友善提示訊息
     */
    fun formatSnoozeFeedback(
        title: String,
        newTriggerAt: Long,
        dateTimeFormatter: (Long) -> String
    ): String {
        val displayTitle = title.trim().ifEmpty { "提醒" }
        return "已將「$displayTitle」延後至 ${dateTimeFormatter(newTriggerAt)} 再提醒"
    }
}
