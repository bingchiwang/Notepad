package com.example.notepad.widget

import com.example.notepad.data.local.entity.TimetableLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雙模式課表桌面小工具核心邏輯與深度連結單元測試
 */
class TimetableWidgetLogicTest {

    @Test
    fun `week mode builds all dynamic rows up to 15 with WCAG contrast cell colors`() {
        var state = TimetableLogic.defaultState()
        repeat(3) { state = TimetableLogic.addPeriod(state) }
        assertEquals(15, state.periods.size)

        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 0,
            dayOfWeek = 1,
            courseName = "微積分",
            location = "工館 201",
            color = 0xFFFFEB3BL // 明亮黃 -> 應配深墨字色
        )
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 14,
            dayOfWeek = 5,
            courseName = "夜間專題",
            color = 0xFF9C27B0L // 典雅紫（深底）-> 應配亮白字色
        )

        val resolved = TimetableWidgetLogic.resolveWidgetState(
            state = state,
            mode = TimetableWidgetMode.WEEK,
            todayWeekday = 1
        )

        assertEquals(TimetableWidgetMode.WEEK, resolved.mode)
        assertEquals(15, resolved.periodCount)
        assertEquals(15, resolved.weekRows.size)
        assertEquals("15列·2堂", resolved.headerBadgeText)
        assertEquals("今日", resolved.toggleButtonText)

        val firstCell = resolved.weekRows[0].cells[0]
        assertNotNull(firstCell)
        assertEquals("微積分\n工館 201", firstCell?.displayText)
        assertEquals(0xFFFFEB3BL.toInt(), firstCell?.borderColorInt)
        assertEquals(TimetableWidgetLogic.DARK_INK_ARGB, firstCell?.textColorInt)

        val lastRowFriday = resolved.weekRows[14].cells[4]
        assertNotNull(lastRowFriday)
        assertEquals("夜間專題", lastRowFriday?.displayText)
        assertEquals(0xFF9C27B0L.toInt(), lastRowFriday?.borderColorInt)
        assertEquals(TimetableWidgetLogic.PURE_WHITE_ARGB, lastRowFriday?.textColorInt)
        assertNull(resolved.weekRows[0].cells[1])
    }

    @Test
    fun `today mode filters selected weekday courses and handles weekend preview cleanly`() {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 1,
            dayOfWeek = 3,
            courseName = "演算法",
            location = "理學院 102",
            note = "李教授",
            color = 0xFF4CAF50L
        )
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 0,
            dayOfWeek = 1,
            courseName = "國文"
        )

        val wedToday = TimetableWidgetLogic.resolveWidgetState(
            state = state,
            mode = TimetableWidgetMode.TODAY,
            todayWeekday = 3
        )
        assertEquals("今日課表", wedToday.headerTitle)
        assertEquals("整週", wedToday.toggleButtonText)
        assertEquals("週三·1堂", wedToday.headerBadgeText)
        assertEquals("星期三（今日）", wedToday.dayHeaderText)
        assertEquals(1, wedToday.dayItems.size)
        assertEquals("演算法", wedToday.dayItems[0].courseName)
        assertEquals("📍 理學院 102 · 李教授", wedToday.dayItems[0].detailLine)

        // 週末自動預覽星期一
        val weekendPreview = TimetableWidgetLogic.resolveWidgetState(
            state = state,
            mode = TimetableWidgetMode.TODAY,
            selectedDayOverride = null,
            todayWeekday = null
        )
        assertEquals(1, weekendPreview.selectedDayOfWeek)
        assertEquals("星期一（週末預覽）", weekendPreview.dayHeaderText)
        assertEquals(1, weekendPreview.dayItems.size)

        // 無課程之星期產生清晰空狀態訊息
        val emptyTuesday = TimetableWidgetLogic.resolveWidgetState(
            state = state,
            mode = TimetableWidgetMode.TODAY,
            selectedDayOverride = 2,
            todayWeekday = 3
        )
        assertTrue(emptyTuesday.dayItems.isEmpty())
        assertEquals("星期二沒有排定課程", emptyTuesday.dayEmptyMessage)
    }

    @Test
    fun `shiftWeekday cycles Monday to Friday and deep link parses timetable action`() {
        assertEquals(5, TimetableWidgetLogic.shiftWeekday(1, -1))
        assertEquals(1, TimetableWidgetLogic.shiftWeekday(5, 1))
        assertEquals(3, TimetableWidgetLogic.shiftWeekday(2, 1))

        assertEquals(TimetableWidgetMode.TODAY, TimetableWidgetMode.WEEK.toggled())
        assertEquals(TimetableWidgetMode.WEEK, TimetableWidgetMode.TODAY.toggled())
        assertEquals(TimetableWidgetMode.TODAY, TimetableWidgetMode.fromString("today"))
        assertEquals(TimetableWidgetMode.WEEK, TimetableWidgetMode.fromString("invalid"))

        assertEquals(
            WidgetDeepLink.OpenTimetableTab,
            QuickNoteWidgetContract.parseWidgetDeepLink(QuickNoteWidgetContract.ACTION_OPEN_TIMETABLE_TAB)
        )

        // 多學期時整週模式標題顯示目前學期名稱，切換學期即呈現對應學期課程
        var multiState = TimetableLogic.defaultState()
        multiState = TimetableLogic.upsertCourse(multiState, 0, 1, "上學期微積分")
        multiState = TimetableLogic.addSemester(multiState, "115-2 學期", newId = "sem-next")
        multiState = TimetableLogic.upsertCourse(multiState, 0, 1, "下學期線代")
        val resolvedNext = TimetableWidgetLogic.resolveWidgetState(multiState, TimetableWidgetMode.WEEK, todayWeekday = 1)
        assertEquals("115-2 學期", resolvedNext.headerTitle)
        assertEquals("下學期線代", resolvedNext.weekRows[0].cells[0]?.courseName)
    }

    @Test
    fun `headerDayLabels and course subtitle fallback match in-app timetable presentation`() {
        assertEquals(
            listOf("週一", "週二", "週三", "週四", "週五"),
            TimetableWidgetLogic.headerDayLabels(5)
        )
        assertEquals(
            listOf("一", "二", "三", "四", "五", "六", "日"),
            TimetableWidgetLogic.headerDayLabels(7)
        )

        var state = TimetableLogic.defaultState()
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 0,
            dayOfWeek = 2,
            courseName = "作業系統",
            location = "",
            note = "王教授"
        )
        val resolved = TimetableWidgetLogic.resolveWidgetState(state, TimetableWidgetMode.WEEK, todayWeekday = 2)
        val cell = resolved.weekRows[0].cells[1]
        assertNotNull(cell)
        assertEquals("王教授", cell?.subtitle)
        assertEquals("作業系統\n王教授", cell?.displayText)
        assertEquals("08:10", resolved.weekRows[0].startTimeLine)
    }

    @Test
    fun `resolveGridDensity adapts font size and subtitle across period and day counts`() {
        val compact8x5 = TimetableWidgetLogic.resolveGridDensity(periodCount = 8, dayCount = 5)
        val standard12x5 = TimetableWidgetLogic.resolveGridDensity(periodCount = 12, dayCount = 5)
        val standard12x7 = TimetableWidgetLogic.resolveGridDensity(periodCount = 12, dayCount = 7)
        val dense15x5 = TimetableWidgetLogic.resolveGridDensity(periodCount = 15, dayCount = 5)
        val dense15x7 = TimetableWidgetLogic.resolveGridDensity(periodCount = 15, dayCount = 7)

        assertTrue(compact8x5.courseTextSp > standard12x5.courseTextSp)
        assertTrue(standard12x5.courseTextSp > dense15x5.courseTextSp)
        assertTrue(standard12x5.courseTextSp > standard12x7.courseTextSp)
        assertTrue(dense15x5.courseTextSp > dense15x7.courseTextSp)

        assertTrue(compact8x5.showSubtitle)
        assertTrue(compact8x5.showTwoLineTime)
        assertTrue(standard12x5.showSubtitle)
        assertTrue(!standard12x7.showSubtitle)
        assertTrue(!dense15x5.showSubtitle)
        assertTrue(!dense15x5.showTwoLineTime)
    }
}
