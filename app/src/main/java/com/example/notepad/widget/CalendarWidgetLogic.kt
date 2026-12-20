package com.example.notepad.widget

import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.ToDo
import java.util.Calendar
import java.util.Date

/**
 * 月曆桌面小工具與 App 內月曆單筆行事曆事項類型（用於區分記事、待辦與提醒事項）
 */
enum class CalendarEventType {
    NOTE,
    TODO,
    REMINDER
}

/**
 * App 內月曆日期格底部長條狀事件標記（整合待辦、提醒與記事色彩與完成／已觸發弱化狀態）
 */
data class CalendarDayBarMarker(
    val type: CalendarEventType,
    val colorLong: Long,
    val isMuted: Boolean = false
)

/**
 * 月曆桌面小工具日期字體大小選項（同步調整國曆日號與農曆／節慶副標字級）
 */
enum class CalendarWidgetDateFontSize(
    val label: String,
    val dayNumberSp: Float,
    val lunarSp: Float
) {
    SMALL(label = "小", dayNumberSp = 9.5f, lunarSp = 7f),
    MEDIUM(label = "標準", dayNumberSp = 11f, lunarSp = 8f),
    LARGE(label = "大", dayNumberSp = 13.5f, lunarSp = 9f),
    EXTRA_LARGE(label = "特大", dayNumberSp = 16f, lunarSp = 10f);

    companion object {
        /**
         * 依儲存字串解析小工具日期字體大小，無效或空白時預設為 [MEDIUM]
         */
        fun fromString(value: String?): CalendarWidgetDateFontSize {
            if (value.isNullOrBlank()) return MEDIUM
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: MEDIUM
        }
    }
}

/**
 * 月曆格子內直接顯示的單筆事項摘要
 */
data class CalendarDayEvent(
    val id: Int,
    val type: CalendarEventType,
    val title: String,
    val isCompleted: Boolean = false,
    val isPinned: Boolean = false
)

/**
 * 月曆桌面小工具單一日期格完整狀態（依當月實際週數動態產生 4~6 週 x 7 天）
 */
data class CalendarDayCellState(
    val dayStartMillis: Long,
    val dayOfMonth: Int,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val visibleEvents: List<CalendarDayEvent>,
    val overflowCount: Int,
    val overflowLabel: String?,
    val lunarLabel: String? = null,
    val isLunarHighlight: Boolean = false,
    val isSunday: Boolean = false
)

/**
 * 經月份對齊、動態週數計算、農曆顯示設定、多筆截斷與色彩語意整理後的月曆小工具狀態
 */
data class ResolvedCalendarWidgetState(
    val year: Int,
    val month: Int,
    val headerTitle: String,
    val quickAddDefaultDateMillis: Long,
    val showLunarDate: Boolean,
    val cells: List<CalendarDayCellState>,
    val weekCount: Int = (cells.size / CalendarWidgetLogic.DAYS_PER_WEEK).coerceAtLeast(1),
    val dateFontSize: CalendarWidgetDateFontSize = CalendarWidgetDateFontSize.MEDIUM
)

/**
 * 月曆桌面小工具核心業務邏輯與格網排程演算法（純 Kotlin 實作，支援完整單元測試）
 */
object CalendarWidgetLogic {

    /** 每個日期格最多直接顯示的文字事項筆數 */
    const val MAX_VISIBLE_EVENTS = 2

    /** 每週固定 7 天 */
    const val DAYS_PER_WEEK = 7

    /** 單月最多橫跨 6 週 */
    const val MAX_WEEK_COUNT = 6

    /** 最大格數上限（6 週 x 7 天） */
    const val GRID_CELL_COUNT = 42

    /** 共用離線農曆門面實例（避免每次繪製重複建立物件） */
    private val sharedLunarFacade by lazy { LunarCalendarFacade() }

    /**
     * 取得指定午夜時間戳對應之農曆簡短標籤與節慶／節氣／初一醒目標記
     */
    fun resolveLunarLabel(dayMidnightMillis: Long): Pair<String, Boolean> {
        val info = sharedLunarFacade.getCalendarInfo(Date(dayMidnightMillis))
        val isHighlight = !info.festival.isNullOrEmpty() ||
            !info.solarTerm.isNullOrEmpty() ||
            info.lunarDate.day == 1
        return info.displayLabel to isHighlight
    }

    /**
     * 取得指定時間戳記所屬之本地年、月（1-12）
     */
    fun currentYearMonth(todayMillis: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = todayMillis
        }
        return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    /**
     * 跨月安全位移計算（支援負數／跨年自動進退位，例如 2026 年 1 月 -1 -> 2025 年 12 月）
     */
    fun shiftMonth(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val zeroBasedTotalMonths = year * 12 + (month - 1) + deltaMonths
        val targetYear = Math.floorDiv(zeroBasedTotalMonths, 12)
        val targetMonth = Math.floorMod(zeroBasedTotalMonths, 12) + 1
        return targetYear to targetMonth
    }

    /**
     * 建立完整月曆視圖資料（依實際週數動態產生 4~6 週 x 7 天）：
     * - 每個日期將同一天的記事（依 `createdAt` 歸類）、待辦（依 `dueDate` 歸類）與提醒（依 `triggerAt` 歸類）彙整排序。
     * - 每個日期格最多直接顯示 [MAX_VISIBLE_EVENTS] 筆事項；超過 2 筆時計算剩餘筆數並產生「＋N 項」標籤。
     */
    fun resolveMonthGrid(
        year: Int,
        month: Int,
        notes: List<Note>,
        todos: List<ToDo>,
        reminders: List<Reminder> = emptyList(),
        todayMillis: Long = System.currentTimeMillis(),
        showLunarDate: Boolean = false,
        dateFontSize: CalendarWidgetDateFontSize = CalendarWidgetDateFontSize.MEDIUM,
        dateNormalizer: (Long) -> Long = ToDoWidgetLogic::normalizeToLocalMidnight,
        lunarLabelProvider: (Long) -> Pair<String, Boolean> = ::resolveLunarLabel
    ): ResolvedCalendarWidgetState {
        val normalizedToday = dateNormalizer(todayMillis)

        val eventsByDay = buildEventsByDayMap(
            notes = notes,
            todos = todos,
            reminders = reminders,
            dateNormalizer = dateNormalizer
        )

        val cursor = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOfMonthMillis = dateNormalizer(cursor.timeInMillis)
        val daysInMonth = cursor.getActualMaximum(Calendar.DAY_OF_MONTH)
        val leadingDaysCount = cursor.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val weekCount = ((leadingDaysCount + daysInMonth + 6) / DAYS_PER_WEEK).coerceIn(4, MAX_WEEK_COUNT)
        val totalCellCount = weekCount * DAYS_PER_WEEK
        cursor.add(Calendar.DAY_OF_MONTH, -leadingDaysCount)

        var todayContainedInMonth = false
        val cells = ArrayList<CalendarDayCellState>(totalCellCount)

        repeat(totalCellCount) { index ->
            val cellYear = cursor.get(Calendar.YEAR)
            val cellMonth = cursor.get(Calendar.MONTH) + 1
            val cellDay = cursor.get(Calendar.DAY_OF_MONTH)
            val cellMidnight = dateNormalizer(cursor.timeInMillis)
            val isCurrentMonth = cellYear == year && cellMonth == month
            val isToday = cellMidnight == normalizedToday
            val isSunday = (index % DAYS_PER_WEEK == 0)
            if (isToday && isCurrentMonth) {
                todayContainedInMonth = true
            }

            val dayEvents = eventsByDay[cellMidnight].orEmpty()
            val visibleEvents = dayEvents.take(MAX_VISIBLE_EVENTS)
            val overflowCount = (dayEvents.size - MAX_VISIBLE_EVENTS).coerceAtLeast(0)
            val overflowLabel = if (overflowCount > 0) "＋${overflowCount} 項" else null
            val (lunarLabel, isLunarHighlight) = if (showLunarDate) {
                lunarLabelProvider(cellMidnight)
            } else {
                null to false
            }

            cells.add(
                CalendarDayCellState(
                    dayStartMillis = cellMidnight,
                    dayOfMonth = cellDay,
                    isCurrentMonth = isCurrentMonth,
                    isToday = isToday,
                    visibleEvents = visibleEvents,
                    overflowCount = overflowCount,
                    overflowLabel = overflowLabel,
                    lunarLabel = lunarLabel,
                    isLunarHighlight = isLunarHighlight,
                    isSunday = isSunday
                )
            )

            cursor.add(Calendar.DAY_OF_MONTH, 1)
        }

        val quickAddDefaultDateMillis = if (todayContainedInMonth) {
            normalizedToday
        } else {
            firstDayOfMonthMillis
        }

        return ResolvedCalendarWidgetState(
            year = year,
            month = month,
            headerTitle = "${year}年 ${month}月",
            quickAddDefaultDateMillis = quickAddDefaultDateMillis,
            showLunarDate = showLunarDate,
            cells = cells,
            weekCount = weekCount,
            dateFontSize = dateFontSize
        )
    }

    /**
     * 彙整 App 內月曆每日長條狀標記清單（涵蓋待辦、提醒與未移入回收桶之記事）：
     * - 排序順序：未完成待辦 → 待觸發提醒 → 記事 → 已完成待辦 → 已觸發提醒。
     * - 已完成或已觸發項目以 `isMuted = true` 標記，供 UI 以柔和低飽和度長條顯示。
     */
    fun resolveDayBarMarkers(
        notes: List<Note>,
        todos: List<ToDo>,
        reminders: List<Reminder>,
        dateNormalizer: (Long) -> Long = ToDoWidgetLogic::normalizeToLocalMidnight
    ): Map<Long, List<CalendarDayBarMarker>> {
        val groupedTodos = HashMap<Long, MutableList<ToDo>>()
        todos.forEach { todo ->
            val dueDate = todo.dueDate ?: return@forEach
            groupedTodos.getOrPut(dateNormalizer(dueDate)) { mutableListOf() }.add(todo)
        }

        val groupedReminders = reminders.groupBy { dateNormalizer(it.triggerAt) }

        val groupedNotes = notes
            .filterNot { it.isTrashed }
            .groupBy { dateNormalizer(it.createdAt) }

        val allDays = (groupedTodos.keys + groupedReminders.keys + groupedNotes.keys).distinct()
        val result = HashMap<Long, List<CalendarDayBarMarker>>(allDays.size)

        allDays.forEach { dayMillis ->
            val dayTodos = groupedTodos[dayMillis].orEmpty()
            val dayReminders = groupedReminders[dayMillis].orEmpty()
            val dayNotes = groupedNotes[dayMillis].orEmpty()

            val activeToDoBars = dayTodos
                .filter { !it.isCompleted }
                .sortedWith(
                    compareByDescending<ToDo> { it.priority.level }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.id }
                )
                .map { CalendarDayBarMarker(CalendarEventType.TODO, it.color, isMuted = false) }

            val pendingReminderBars = dayReminders
                .filter { !it.isFired }
                .sortedWith(
                    compareBy<Reminder> { it.triggerAt }
                        .thenBy { it.id }
                )
                .map { CalendarDayBarMarker(CalendarEventType.REMINDER, it.color, isMuted = false) }

            val noteBars = dayNotes
                .sortedWith(
                    compareByDescending<Note> { it.isPinned }
                        .thenByDescending { it.updatedAt }
                        .thenByDescending { it.id }
                )
                .map { CalendarDayBarMarker(CalendarEventType.NOTE, it.color, isMuted = false) }

            val completedToDoBars = dayTodos
                .filter { it.isCompleted }
                .sortedByDescending { it.createdAt }
                .map { CalendarDayBarMarker(CalendarEventType.TODO, it.color, isMuted = true) }

            val firedReminderBars = dayReminders
                .filter { it.isFired }
                .sortedWith(
                    compareByDescending<Reminder> { it.triggerAt }
                        .thenByDescending { it.id }
                )
                .map { CalendarDayBarMarker(CalendarEventType.REMINDER, it.color, isMuted = true) }

            result[dayMillis] = activeToDoBars + pendingReminderBars + noteBars + completedToDoBars + firedReminderBars
        }

        return result
    }

    private fun buildEventsByDayMap(
        notes: List<Note>,
        todos: List<ToDo>,
        reminders: List<Reminder>,
        dateNormalizer: (Long) -> Long
    ): Map<Long, List<CalendarDayEvent>> {
        val groupedTodos = HashMap<Long, MutableList<ToDo>>()
        todos.forEach { todo ->
            val dueDate = todo.dueDate ?: return@forEach
            groupedTodos.getOrPut(dateNormalizer(dueDate)) { mutableListOf() }.add(todo)
        }

        val groupedReminders = reminders.groupBy { dateNormalizer(it.triggerAt) }

        val groupedNotes = notes
            .filterNot { it.isTrashed }
            .groupBy { dateNormalizer(it.createdAt) }

        val allDays = (groupedTodos.keys + groupedReminders.keys + groupedNotes.keys).distinct()
        val result = HashMap<Long, List<CalendarDayEvent>>(allDays.size)

        allDays.forEach { dayMillis ->
            val dayTodos = groupedTodos[dayMillis].orEmpty()
            val dayReminders = groupedReminders[dayMillis].orEmpty()

            val activeToDoEvents = dayTodos
                .filter { !it.isCompleted }
                .sortedWith(
                    compareByDescending<ToDo> { it.priority.level }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.id }
                )
                .map { todo ->
                    CalendarDayEvent(
                        id = todo.id,
                        type = CalendarEventType.TODO,
                        title = todo.title.ifBlank { "未命名待辦" },
                        isCompleted = false
                    )
                }

            val pendingReminderEvents = dayReminders
                .filter { !it.isFired }
                .sortedWith(
                    compareBy<Reminder> { it.triggerAt }
                        .thenBy { it.id }
                )
                .map { reminder ->
                    CalendarDayEvent(
                        id = reminder.id,
                        type = CalendarEventType.REMINDER,
                        title = reminder.title.ifBlank { "提醒" },
                        isCompleted = false
                    )
                }

            val noteEvents = groupedNotes[dayMillis].orEmpty()
                .sortedWith(
                    compareByDescending<Note> { it.isPinned }
                        .thenByDescending { it.updatedAt }
                        .thenByDescending { it.id }
                )
                .map { note ->
                    CalendarDayEvent(
                        id = note.id,
                        type = CalendarEventType.NOTE,
                        title = note.title.ifBlank { "（無標題）" },
                        isPinned = note.isPinned
                    )
                }

            val completedToDoEvents = dayTodos
                .filter { it.isCompleted }
                .sortedByDescending { it.createdAt }
                .map { todo ->
                    CalendarDayEvent(
                        id = todo.id,
                        type = CalendarEventType.TODO,
                        title = "✓ ${todo.title.ifBlank { "未命名待辦" }}",
                        isCompleted = true
                    )
                }

            val firedReminderEvents = dayReminders
                .filter { it.isFired }
                .sortedWith(
                    compareByDescending<Reminder> { it.triggerAt }
                        .thenByDescending { it.id }
                )
                .map { reminder ->
                    CalendarDayEvent(
                        id = reminder.id,
                        type = CalendarEventType.REMINDER,
                        title = "✓ ${reminder.title.ifBlank { "提醒" }}",
                        isCompleted = true
                    )
                }

            result[dayMillis] = activeToDoEvents +
                pendingReminderEvents +
                noteEvents +
                completedToDoEvents +
                firedReminderEvents
        }

        return result
    }
}
