package com.example.notepad.data.local.entity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * ToDoDueDateLogic 單元測試（驗證快捷日期計算、去重、選取比對、相對狀態與年月邊界切換）
 */
class ToDoDueDateLogicTest {

    private val taipeiTz: TimeZone = TimeZone.getTimeZone("Asia/Taipei")

    private fun dateMillis(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 30): Long {
        return Calendar.getInstance(taipeiTz).apply {
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `buildAvailablePresets resolves and deduplicates dates on weekday and weekend`() {
        // 2026-12-15 為星期二：6 個快捷日期皆不重疊
        val tuesday = dateMillis(2026, 12, 15)
        val tuesdayPresets = ToDoDueDateLogic.buildAvailablePresets(tuesday, taipeiTz)
        assertEquals(6, tuesdayPresets.size)
        assertEquals(
            listOf(
                DueDatePreset.TODAY,
                DueDatePreset.TOMORROW,
                DueDatePreset.DAY_AFTER_TOMORROW,
                DueDatePreset.THIS_WEEKEND,
                DueDatePreset.NEXT_MONDAY,
                DueDatePreset.IN_ONE_WEEK
            ),
            tuesdayPresets.map { it.preset }
        )
        assertEquals("本週六 12/19", tuesdayPresets[3].chipText)
        assertEquals("下週一 12/21", tuesdayPresets[4].chipText)
        assertEquals("7 天後 12/22", tuesdayPresets[5].chipText)

        // 2026-12-18 為星期五：「明天」已是週六，應自動省略重複的 THIS_WEEKEND
        val friday = dateMillis(2026, 12, 18)
        val fridayPresets = ToDoDueDateLogic.buildAvailablePresets(friday, taipeiTz)
        assertFalse(fridayPresets.any { it.preset == DueDatePreset.THIS_WEEKEND })
        assertEquals(fridayPresets.size, fridayPresets.map { it.dateMillis }.toSet().size)

        // 2026-12-19 為星期六：「後天」已是週一且「本週六」應跳至下週六（+7），故同時去重 NEXT_MONDAY 與 IN_ONE_WEEK
        val saturday = dateMillis(2026, 12, 19)
        val saturdayPresets = ToDoDueDateLogic.buildAvailablePresets(saturday, taipeiTz)
        assertEquals(saturdayPresets.size, saturdayPresets.map { it.dateMillis }.toSet().size)
        assertFalse(saturdayPresets.any { it.preset == DueDatePreset.NEXT_MONDAY })
        assertFalse(saturdayPresets.any { it.preset == DueDatePreset.IN_ONE_WEEK })
        assertTrue(saturdayPresets.any { it.preset == DueDatePreset.THIS_WEEKEND && it.chipText == "下週六 12/26" })

        // 2026-12-20 為星期日：「明天」已是週一，應自動省略重複的 NEXT_MONDAY
        val sunday = dateMillis(2026, 12, 20)
        val sundayPresets = ToDoDueDateLogic.buildAvailablePresets(sunday, taipeiTz)
        assertFalse(sundayPresets.any { it.preset == DueDatePreset.NEXT_MONDAY })
        assertEquals(sundayPresets.size, sundayPresets.map { it.dateMillis }.toSet().size)
    }

    @Test
    fun `findMatchingPreset normalizes time-of-day and returns null for custom dates`() {
        val today = dateMillis(2026, 12, 15, hour = 21, minute = 45)
        val presets = ToDoDueDateLogic.buildAvailablePresets(today, taipeiTz)

        // 同日不同時分仍正確比對為 TOMORROW
        assertEquals(
            DueDatePreset.TOMORROW,
            ToDoDueDateLogic.findMatchingPreset(dateMillis(2026, 12, 16, hour = 23, minute = 59), presets, taipeiTz)
        )
        // 未在快捷清單中的日期回傳 null（UI 將高亮「自訂日期」）
        assertNull(ToDoDueDateLogic.findMatchingPreset(dateMillis(2027, 1, 10), presets, taipeiTz))
        assertNull(ToDoDueDateLogic.findMatchingPreset(null, presets, taipeiTz))
    }

    @Test
    fun `formatDueDateWithWeekday and formatRelativeStatus handle overdue tomorrow and upcoming`() {
        val today = dateMillis(2026, 12, 15)
        assertEquals("2026年12月18日（週五）", ToDoDueDateLogic.formatDueDateWithWeekday(dateMillis(2026, 12, 18), taipeiTz))

        val overdue = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 12), today, taipeiTz)
        assertEquals("已逾期 3 天", overdue.label)
        assertEquals(DueDateRelativeSeverity.OVERDUE, overdue.severity)

        val yesterday = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 14), today, taipeiTz)
        assertEquals("昨天（已逾期 1 天）", yesterday.label)
        assertEquals(DueDateRelativeSeverity.OVERDUE, yesterday.severity)

        val sameDay = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 15), today, taipeiTz)
        assertEquals("今天到期", sameDay.label)
        assertEquals(DueDateRelativeSeverity.TODAY, sameDay.severity)

        val tomorrow = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 16), today, taipeiTz)
        assertEquals("明天到期・將顯示明日警示", tomorrow.label)
        assertEquals(DueDateRelativeSeverity.TOMORROW, tomorrow.severity)

        val dayAfter = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 17), today, taipeiTz)
        assertEquals("後天到期", dayAfter.label)
        assertEquals(DueDateRelativeSeverity.UPCOMING, dayAfter.severity)

        val future = ToDoDueDateLogic.formatRelativeStatus(dateMillis(2026, 12, 25), today, taipeiTz)
        assertEquals("10 天後到期", future.label)
        assertEquals(DueDateRelativeSeverity.UPCOMING, future.severity)
    }

    @Test
    fun `shiftYearMonth rolls across years cleanly and respects bounds`() {
        assertEquals(2027 to 1, ToDoDueDateLogic.shiftYearMonth(2026, 12, 1))
        assertEquals(2025 to 12, ToDoDueDateLogic.shiftYearMonth(2026, 1, -1))
        assertEquals(2028 to 2, ToDoDueDateLogic.shiftYearMonth(2026, 12, 14))
        assertEquals(1900 to 1, ToDoDueDateLogic.shiftYearMonth(1900, 1, -5))
        assertEquals(2100 to 12, ToDoDueDateLogic.shiftYearMonth(2100, 12, 5))
    }
}
