package com.example.notepad.reminder

import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.SubtaskLogic
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.NotificationSettings
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 每日摘要通知彙整內容（供 `NotificationCompat.InboxStyle` 使用）
 */
data class DailyDigestContent(
    val title: String,
    val summaryText: String,
    val inboxLines: List<String>,
    val overdueCount: Int,
    val dueTodayCount: Int,
    val todayTimeBlockCount: Int,
    val highPriorityBacklogCount: Int
)

/**
 * 豐富化後的提醒通知內文（包含關聯待辦優先級與子步驟完成進度）
 */
data class RichReminderText(
    val contentText: String,
    val bigText: String,
    val metaLine: String?
)

/**
 * 通知體驗進階純業務邏輯（勿擾時段、每日摘要、豐富通知內文）
 *
 * 所有函式均無 Android Framework 依賴，支援跨時區單元測試完整覆蓋。
 */
object NotificationExperienceLogic {

    /** 每日摘要 InboxStyle 最多顯示行數 */
    const val MAX_DIGEST_LINES = 5

    /**
     * 格式化小時與分鐘為 `HH:mm` 字串
     */
    fun formatHourMinute(hour: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    /**
     * 格式化勿擾時段區間文字（例如 `22:00–07:00`）
     */
    fun formatQuietHoursRange(settings: NotificationSettings): String {
        val start = formatHourMinute(settings.quietHoursStartHour, settings.quietHoursStartMinute)
        val end = formatHourMinute(settings.quietHoursEndHour, settings.quietHoursEndMinute)
        return "$start–$end"
    }

    /**
     * 判斷指定時間戳是否落在勿擾時段內（含起點、不含終點）
     * - 支援跨午夜時段（如 `22:00–07:00`）與同日時段（如 `13:00–14:30`）
     * - 未啟用勿擾或起迄時間相同時回傳 `false`
     */
    fun isWithinQuietHours(
        timeMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!settings.quietHoursEnabled) return false

        val startMinutes = settings.quietHoursStartHour.coerceIn(0, 23) * 60 +
            settings.quietHoursStartMinute.coerceIn(0, 59)
        val endMinutes = settings.quietHoursEndHour.coerceIn(0, 23) * 60 +
            settings.quietHoursEndMinute.coerceIn(0, 59)
        if (startMinutes == endMinutes) return false

        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = timeMillis
        }
        val currentMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

        return if (startMinutes < endMinutes) {
            // 同日時段：start <= current < end
            currentMinutes in startMinutes until endMinutes
        } else {
            // 跨午夜時段：current >= start 或 current < end
            currentMinutes >= startMinutes || currentMinutes < endMinutes
        }
    }

    /**
     * 計算目前勿擾時段結束的精準時間戳（毫秒），供「順延至勿擾結束」策略重排提醒使用
     */
    fun calculateQuietHoursEndMillis(
        nowMillis: Long,
        settings: NotificationSettings,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val endHour = settings.quietHoursEndHour.coerceIn(0, 23)
        val endMinute = settings.quietHoursEndMinute.coerceIn(0, 59)

        val candidate = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, endMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 若今天的結束時刻已早於或等於現在（例如 23:15 時的 07:00），則順延至明日結束時刻
        if (candidate.timeInMillis <= nowMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return candidate.timeInMillis
    }

    /**
     * 計算下一次每日摘要通知觸發時間戳（若今日該時刻尚未到則排今日，否則排明日同刻）
     */
    fun calculateNextDailyDigestTriggerAt(
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val candidate = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (candidate.timeInMillis <= nowMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return candidate.timeInMillis
    }

    /**
     * 彙整今日逾期任務、今日到期任務、今日時間規劃與高優先待辦，組裝每日摘要通知內容
     */
    fun buildDailyDigestContent(
        todos: List<ToDo>,
        timeBlocks: List<TimeBlock>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DailyDigestContent {
        val dayStart = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayEnd = Calendar.getInstance(timeZone).apply {
            timeInMillis = dayStart
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }.timeInMillis

        val activeTodos = todos.filter { !it.isCompleted }
        val overdueTodos = activeTodos
            .filter { it.dueDate != null && it.dueDate < dayStart }
            .sortedWith(compareByDescending<ToDo> { it.priority.level }.thenBy { it.dueDate })
        val dueTodayTodos = activeTodos
            .filter { it.dueDate != null && it.dueDate in dayStart..dayEnd }
            .sortedByDescending { it.priority.level }
        val highPriorityBacklog = activeTodos
            .filter { it.dueDate == null && it.priority == Priority.HIGH }
            .sortedByDescending { it.createdAt }
        val todayBlocks = timeBlocks
            .filter { !it.isCompleted && it.date in dayStart..dayEnd }
            .sortedBy { it.startTime }

        val summaryParts = mutableListOf<String>()
        if (overdueTodos.isNotEmpty()) summaryParts.add("逾期 ${overdueTodos.size} 項")
        if (dueTodayTodos.isNotEmpty()) summaryParts.add("今日到期 ${dueTodayTodos.size} 項")
        if (todayBlocks.isNotEmpty()) summaryParts.add("今日行程 ${todayBlocks.size} 筆")
        if (summaryParts.isEmpty() && highPriorityBacklog.isNotEmpty()) {
            summaryParts.add("高優先待辦 ${highPriorityBacklog.size} 項")
        }

        val summaryText = if (summaryParts.isEmpty()) {
            "今日沒有逾期或到期任務，安排一段專注時光吧！"
        } else {
            summaryParts.joinToString(" · ")
        }

        val lines = mutableListOf<String>()
        overdueTodos.forEach { todo ->
            if (lines.size < MAX_DIGEST_LINES) {
                lines.add("⚠️ [逾期] ${formatToDoDigestTitle(todo)}")
            }
        }
        dueTodayTodos.forEach { todo ->
            if (lines.size < MAX_DIGEST_LINES) {
                lines.add("📌 [今日] ${formatToDoDigestTitle(todo)}")
            }
        }
        todayBlocks.forEach { block ->
            if (lines.size < MAX_DIGEST_LINES) {
                lines.add("🗓️ ${block.startTime} ${block.title}")
            }
        }
        if (lines.isEmpty()) {
            highPriorityBacklog.forEach { todo ->
                if (lines.size < MAX_DIGEST_LINES) {
                    lines.add("🔴 [高優先] ${formatToDoDigestTitle(todo)}")
                }
            }
        }

        val totalInteresting = overdueTodos.size + dueTodayTodos.size + todayBlocks.size
        val title = if (totalInteresting > 0) {
            "☀️ 今日摘要（$summaryText）"
        } else {
            "☀️ 今日行程與待辦摘要"
        }

        return DailyDigestContent(
            title = title,
            summaryText = summaryText,
            inboxLines = lines,
            overdueCount = overdueTodos.size,
            dueTodayCount = dueTodayTodos.size,
            todayTimeBlockCount = todayBlocks.size,
            highPriorityBacklogCount = highPriorityBacklog.size
        )
    }

    /**
     * 結合關聯待辦之優先級標籤與子步驟進度，建立豐富化通知內文
     */
    fun buildRichReminderText(
        baseMessage: String,
        linkedToDo: ToDo?
    ): RichReminderText {
        val cleanBase = baseMessage.trim()
        if (linkedToDo == null) {
            val fallback = cleanBase.ifEmpty { "您的設定提醒時間到了！" }
            return RichReminderText(
                contentText = fallback,
                bigText = fallback,
                metaLine = null
            )
        }

        val priorityBadge = when (linkedToDo.priority) {
            Priority.HIGH -> "🔴 高優先"
            Priority.MEDIUM -> "🟠 中優先"
            Priority.LOW -> "🟢 低優先"
        }
        val metaParts = mutableListOf(priorityBadge)
        if (linkedToDo.subtasks.isNotEmpty()) {
            val progress = SubtaskLogic.computeProgress(linkedToDo.subtasks)
            metaParts.add("子步驟 ${progress.summaryLabel}")
        }
        val metaLine = metaParts.joinToString(" · ")

        val contentText = if (cleanBase.isEmpty()) {
            metaLine
        } else {
            "$metaLine ｜ $cleanBase"
        }
        val bigText = if (cleanBase.isEmpty()) {
            metaLine
        } else {
            "$metaLine\n$cleanBase"
        }

        return RichReminderText(
            contentText = contentText,
            bigText = bigText,
            metaLine = metaLine
        )
    }

    /**
     * 組裝設定中心「提醒與系統通知」收合時的精簡摘要列
     */
    fun buildSettingsSummary(
        settings: NotificationSettings,
        hasPermission: Boolean,
        canScheduleExactAlarms: Boolean
    ): String {
        if (!settings.notificationsEnabled) return "已關閉提醒通知"
        if (!hasPermission) return "已開啟（⚠️ 尚未授與系統通知權限）"

        val parts = mutableListOf("已開啟")
        if (settings.dailyDigestEnabled) {
            parts.add("摘要 ${formatHourMinute(settings.dailyDigestHour, settings.dailyDigestMinute)}")
        }
        if (settings.quietHoursEnabled) {
            parts.add("勿擾 ${formatQuietHoursRange(settings)}")
        }
        if (!canScheduleExactAlarms) {
            parts.add("⚠️ 精準鬧鐘未授權")
        }
        return parts.joinToString("・")
    }

    private fun formatToDoDigestTitle(todo: ToDo): String {
        return if (todo.subtasks.isNotEmpty()) {
            val progress = SubtaskLogic.computeProgress(todo.subtasks)
            "${todo.title}（${progress.summaryLabel}）"
        } else {
            todo.title
        }
    }
}
