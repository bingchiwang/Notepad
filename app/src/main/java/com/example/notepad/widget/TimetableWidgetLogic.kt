package com.example.notepad.widget

import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetableState
import kotlin.math.pow

/**
 * 課表桌面小工具顯示模式（支援頂部一鍵雙模式切換）
 */
enum class TimetableWidgetMode(
    val titleLabel: String,
    val toggleActionLabel: String
) {
    /** 預設模式：完整 N×7 每週課表網格（節數｜時間｜週一～週五） */
    WEEK(
        titleLabel = "每週課表",
        toggleActionLabel = "今日"
    ),

    /** 今日模式：單日課程清單（含時間、節數、課名、教室與備註，可切換週一～週五） */
    TODAY(
        titleLabel = "今日課表",
        toggleActionLabel = "整週"
    );

    fun toggled(): TimetableWidgetMode = when (this) {
        WEEK -> TODAY
        TODAY -> WEEK
    }

    companion object {
        fun fromString(raw: String?): TimetableWidgetMode {
            if (raw.isNullOrBlank()) return WEEK
            return entries.find { it.name.equals(raw.trim(), ignoreCase = true) } ?: WEEK
        }
    }
}

/**
 * 整週網格模式中的單一課程格呈現模型（對齊 App 內 TimetableCourseCell：圓角表面卡片配 2dp 課程主題色邊框與粗體課名／次要色副標）
 */
data class TimetableWidgetGridCell(
    val courseName: String,
    val location: String,
    val displayText: String,
    val borderColorInt: Int,
    val textColorInt: Int,
    val bgColorInt: Int = borderColorInt,
    val subtitle: String = location
)

/**
 * 整週靜態格網依實際節數與天數自動調整之字級與顯示密度配置（確保 1～15 節於一屏內清晰可讀不裁切）
 */
data class TimetableWidgetGridDensity(
    val courseTextSp: Float,
    val periodTextSp: Float,
    val timeTextSp: Float,
    val showSubtitle: Boolean,
    val showTwoLineTime: Boolean
)

/**
 * 整週網格模式中的單一節次列模型（1 列含節數、時間與週一～週五／日共 5 或 7 格）
 */
data class TimetableWidgetGridRow(
    val periodIndex: Int,
    val periodLabel: String,
    val timeDisplay: String,
    val cells: List<TimetableWidgetGridCell?>,
    val startTimeLine: String = timeDisplay.substringBefore('\n')
)

/**
 * 今日清單模式中的單筆課程卡片模型
 */
data class TimetableWidgetDayItem(
    val periodIndex: Int,
    val periodLabel: String,
    val timeLabel: String,
    val courseName: String,
    val detailLine: String,
    val accentColorInt: Int
)

/**
 * 課表桌面小工具完整解析狀態（供整週／今日雙模式渲染與單元測試驗證）
 */
data class ResolvedTimetableWidgetState(
    val mode: TimetableWidgetMode,
    val periodCount: Int,
    val totalCourseCount: Int,
    val todayWeekday: Int?,
    val selectedDayOfWeek: Int,
    val headerTitle: String,
    val headerBadgeText: String,
    val toggleButtonText: String,
    val dayHeaderText: String,
    val weekRows: List<TimetableWidgetGridRow>,
    val dayItems: List<TimetableWidgetDayItem>,
    val dayEmptyMessage: String,
    val includeWeekend: Boolean = false,
    val dayCount: Int = TimetableLogic.DAY_COUNT
)

/**
 * 課表桌面小工具純業務邏輯（無 Android 依賴，支援完整單元測試）
 */
object TimetableWidgetLogic {

    const val DARK_INK_ARGB: Int = 0xFF121316.toInt()
    const val PURE_WHITE_ARGB: Int = 0xFFFFFFFF.toInt()

    /**
     * 將課表狀態解析為桌面小工具渲染所需之完整雙模式資料
     */
    fun resolveWidgetState(
        state: TimetableState,
        mode: TimetableWidgetMode = TimetableWidgetMode.WEEK,
        selectedDayOverride: Int? = null,
        todayWeekday: Int? = TimetableLogic.currentWeekdayIndex(includeWeekend = state.includeWeekend)
    ): ResolvedTimetableWidgetState {
        val periods = TimetableLogic.normalizePeriods(state.periods)
        val periodCount = periods.size
        val includeWeekend = state.includeWeekend
        val dayCount = state.dayCount
        val validCourses = state.courses.filterValues { course ->
            TimetableLogic.isValidCoordinate(
                course.periodIndex,
                course.dayOfWeek,
                periodCount,
                includeWeekend = includeWeekend
            )
        }

        val resolvedDay = (selectedDayOverride ?: todayWeekday ?: 1).coerceIn(1, dayCount)
        val isViewingActualToday = todayWeekday != null && resolvedDay == todayWeekday

        val weekRows = periods.map { period ->
            val (startLine, endLine) = TimetableLogic.formatTimeDisplayLines(period.timeLabel)
            val timeDisplay = if (endLine != null) "$startLine\n$endLine" else startLine
            val cells = (1..dayCount).map { day ->
                validCourses[TimetableLogic.cellKey(period.index, day)]?.let { course ->
                    val borderInt = course.color.toInt()
                    val textInt = bestOnColorInt(borderInt)
                    val subtitle = course.location.ifBlank { course.note }
                    val display = if (subtitle.isNotBlank()) {
                        "${course.courseName}\n$subtitle"
                    } else {
                        course.courseName
                    }
                    TimetableWidgetGridCell(
                        courseName = course.courseName,
                        location = course.location,
                        displayText = display,
                        borderColorInt = borderInt,
                        textColorInt = textInt,
                        subtitle = subtitle
                    )
                }
            }
            TimetableWidgetGridRow(
                periodIndex = period.index,
                periodLabel = period.periodLabel,
                timeDisplay = timeDisplay,
                cells = cells,
                startTimeLine = startLine
            )
        }

        val dayItems = periods.mapNotNull { period ->
            val course = validCourses[TimetableLogic.cellKey(period.index, resolvedDay)] ?: return@mapNotNull null
            val detailParts = buildList {
                if (course.location.isNotBlank()) add("📍 ${course.location}")
                if (course.note.isNotBlank()) add(course.note)
            }
            TimetableWidgetDayItem(
                periodIndex = period.index,
                periodLabel = "節 ${period.periodLabel}",
                timeLabel = period.timeLabel.ifBlank { "未設時間" },
                courseName = course.courseName,
                detailLine = detailParts.joinToString(" · "),
                accentColorInt = course.color.toInt()
            )
        }

        val dayNameFull = TimetableLogic.weekdayFullLabel(resolvedDay)
        val dayNameShort = TimetableLogic.weekdayShortLabel(resolvedDay)
        val dayHeaderText = when {
            isViewingActualToday -> "$dayNameFull（今日）"
            todayWeekday == null && selectedDayOverride == null -> "$dayNameFull（週末預覽）"
            else -> dayNameFull
        }

        val headerTitle = if (state.semesters.size > 1 && mode == TimetableWidgetMode.WEEK) {
            state.activeSemester.name
        } else {
            mode.titleLabel
        }

        val headerBadgeText = when (mode) {
            TimetableWidgetMode.WEEK -> "${periodCount}列·${validCourses.size}堂"
            TimetableWidgetMode.TODAY -> "${dayNameShort}·${dayItems.size}堂"
        }

        val dayEmptyMessage = when {
            isViewingActualToday -> "今天（$dayNameFull）沒有排定課程"
            else -> "${dayNameFull}沒有排定課程"
        }

        return ResolvedTimetableWidgetState(
            mode = mode,
            periodCount = periodCount,
            totalCourseCount = validCourses.size,
            todayWeekday = todayWeekday,
            selectedDayOfWeek = resolvedDay,
            headerTitle = headerTitle,
            headerBadgeText = headerBadgeText,
            toggleButtonText = mode.toggleActionLabel,
            dayHeaderText = dayHeaderText,
            weekRows = weekRows,
            dayItems = dayItems,
            dayEmptyMessage = dayEmptyMessage,
            includeWeekend = includeWeekend,
            dayCount = dayCount
        )
    }

    /**
     * 取得與 App 內課表表頭一致之星期標題清單（5 天顯示「週一～週五」，7 天切換為精簡單字「一～日」）
     */
    fun headerDayLabels(dayCount: Int): List<String> {
        return if (dayCount >= TimetableLogic.MAX_DAY_COUNT) {
            TimetableLogic.ALL_DAY_SINGLE_CHAR_LABELS
        } else {
            TimetableLogic.WEEKDAY_SHORT_LABELS
        }
    }

    /**
     * 依實際顯示節數（1..15）與天數（5 或 7）計算靜態完整格網之自適應字級與副標顯示策略
     */
    fun resolveGridDensity(periodCount: Int, dayCount: Int): TimetableWidgetGridDensity {
        val isWeekendWide = dayCount >= TimetableLogic.MAX_DAY_COUNT
        return when {
            periodCount <= 8 -> TimetableWidgetGridDensity(
                courseTextSp = if (isWeekendWide) 9f else 10f,
                periodTextSp = 9.5f,
                timeTextSp = 8f,
                showSubtitle = true,
                showTwoLineTime = true
            )
            periodCount <= 12 -> TimetableWidgetGridDensity(
                courseTextSp = if (isWeekendWide) 8f else 9f,
                periodTextSp = 8.5f,
                timeTextSp = 7.5f,
                showSubtitle = !isWeekendWide,
                showTwoLineTime = true
            )
            else -> TimetableWidgetGridDensity(
                courseTextSp = if (isWeekendWide) 7.5f else 8.2f,
                periodTextSp = 8f,
                timeTextSp = 7f,
                showSubtitle = false,
                showTwoLineTime = false
            )
        }
    }

    /**
     * 在星期一（1）至 [dayCount]（5 = 週五、7 = 週日）之間循環切換日期
     */
    fun shiftWeekday(currentDay: Int, delta: Int, dayCount: Int = TimetableLogic.DAY_COUNT): Int {
        val safeDayCount = if (dayCount >= TimetableLogic.MAX_DAY_COUNT) {
            TimetableLogic.MAX_DAY_COUNT
        } else {
            TimetableLogic.DAY_COUNT
        }
        val zeroBased = (currentDay - 1).coerceIn(0, safeDayCount - 1)
        val shifted = ((zeroBased + delta) % safeDayCount + safeDayCount) % safeDayCount
        return shifted + 1
    }

    /**
     * 依 WCAG 2.1 相對明度演算法計算背景色之最佳高對比前景字色（深墨色或純白色）
     */
    fun bestOnColorInt(argb: Int): Int {
        val red = ((argb ushr 16) and 0xFF) / 255.0
        val green = ((argb ushr 8) and 0xFF) / 255.0
        val blue = (argb and 0xFF) / 255.0
        val luminance = 0.2126 * linearize(red) + 0.7152 * linearize(green) + 0.0722 * linearize(blue)
        val contrastWithWhite = (1.0 + 0.05) / (luminance + 0.05)
        val contrastWithDark = (luminance + 0.05) / (0.0055 + 0.05)
        return if (contrastWithDark >= contrastWithWhite) DARK_INK_ARGB else PURE_WHITE_ARGB
    }

    private fun linearize(channel: Double): Double {
        return if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
    }
}
