package com.example.notepad.data.local.entity

import com.example.notepad.data.preferences.TestPreferenceDataStore
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Calendar

/**
 * 12×7 課表純邏輯、R8 安全 JSON／雲端編解碼與 DataStore 持久化單元測試
 */
class TimetableLogicAndCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default timetable provides 12 periods and allows custom period label and time edits`() {
        val initial = TimetableLogic.defaultState()
        assertEquals(12, initial.periods.size)
        assertEquals("1", initial.periods.first().periodLabel)
        assertEquals("08:10-09:00", initial.periods.first().timeLabel)
        assertEquals("12", initial.periods.last().periodLabel)

        val edited = TimetableLogic.updatePeriod(
            state = initial,
            periodIndex = 0,
            newPeriodLabel = "早自習",
            newTimeLabel = "07:30-08:00",
            nowMillis = 1234L
        )
        assertEquals("早自習", edited.periods[0].periodLabel)
        assertEquals("07:30-08:00", edited.periods[0].timeLabel)
        assertEquals("2", edited.periods[1].periodLabel)
        assertTrue(edited.syncPending)
        assertEquals(1234L, edited.updatedAt)
    }

    @Test
    fun `course upsert validates name and coordinates, and clear or reset preserve the other half`() {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.updatePeriod(state, 2, "第三節", "10:20-11:10", nowMillis = 100L)
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 2,
            dayOfWeek = 1,
            courseName = "  微積分  ",
            location = "  工館 201 ",
            note = " 王教授 ",
            color = 0xFF4CAF50L,
            nowMillis = 200L
        )
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 5,
            dayOfWeek = 5,
            courseName = "體育",
            nowMillis = 300L
        )

        val mondayCourse = state.getCourse(2, 1)!!
        assertEquals("微積分", mondayCourse.courseName)
        assertEquals("工館 201", mondayCourse.location)
        assertEquals("王教授", mondayCourse.note)
        assertEquals(0xFF4CAF50L, mondayCourse.color)
        assertEquals(2, state.courses.size)

        // 清空全部課程應保留自訂節次與時間
        val clearedCourses = TimetableLogic.clearAllCourses(state, nowMillis = 400L)
        assertTrue(clearedCourses.courses.isEmpty())
        assertEquals("第三節", clearedCourses.periods[2].periodLabel)
        assertEquals("10:20-11:10", clearedCourses.periods[2].timeLabel)

        // 重設節次與時間應保留既有課程
        val resetPeriods = TimetableLogic.resetPeriodsToDefault(state, nowMillis = 500L)
        assertEquals("3", resetPeriods.periods[2].periodLabel)
        assertEquals("10:10-11:00", resetPeriods.periods[2].timeLabel)
        assertEquals(2, resetPeriods.courses.size)

        // 移除單一課程
        val removed = TimetableLogic.removeCourse(state, 2, 1, nowMillis = 600L)
        assertNull(removed.getCourse(2, 1))
        assertEquals(1, removed.courses.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `upsertCourse rejects blank course name`() {
        TimetableLogic.upsertCourse(
            state = TimetableLogic.defaultState(),
            periodIndex = 0,
            dayOfWeek = 1,
            courseName = "   "
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `upsertCourse rejects weekend dayOfWeek outside Monday to Friday`() {
        TimetableLogic.upsertCourse(
            state = TimetableLogic.defaultState(),
            periodIndex = 0,
            dayOfWeek = 6,
            courseName = "週末補課"
        )
    }

    @Test
    fun `formatTimeDisplayLines splits range strings cleanly and currentWeekdayIndex maps Mon to Fri`() {
        assertEquals("08:10" to "09:00", TimetableLogic.formatTimeDisplayLines("08:10-09:00"))
        assertEquals("08:10" to "09:00", TimetableLogic.formatTimeDisplayLines("08:10 ~ 09:00"))
        assertEquals("13:10" to "14:00", TimetableLogic.formatTimeDisplayLines("13:10–14:00"))
        assertEquals("午休" to null, TimetableLogic.formatTimeDisplayLines("午休"))
        assertEquals("" to null, TimetableLogic.formatTimeDisplayLines("   "))

        val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14) }
        val friday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18) }
        val saturday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 19) }
        assertEquals(1, TimetableLogic.currentWeekdayIndex(monday))
        assertEquals(5, TimetableLogic.currentWeekdayIndex(friday))
        assertNull(TimetableLogic.currentWeekdayIndex(saturday))
    }

    @Test
    fun `codec roundtrips JSON and cloud payload accurately and degrades gracefully on malformed input`() {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.updatePeriod(state, 0, "A", "07:50-08:40", nowMillis = 10L)
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 0,
            dayOfWeek = 3,
            courseName = "資料結構",
            location = "資電館 305",
            note = "帶筆電",
            color = 0xFF9C27B0L,
            nowMillis = 20L
        )

        val json = TimetableCodec.encodeToJson(state.periods, state.courses)
        val (decodedPeriods, decodedCourses) = TimetableCodec.decodeFromJson(json)
        assertEquals(12, decodedPeriods.size)
        assertEquals("A", decodedPeriods[0].periodLabel)
        assertEquals("07:50-08:40", decodedPeriods[0].timeLabel)
        val decodedCourse = decodedCourses[TimetableLogic.cellKey(0, 3)]!!
        assertEquals("資料結構", decodedCourse.courseName)
        assertEquals("資電館 305", decodedCourse.location)
        assertEquals("帶筆電", decodedCourse.note)
        assertEquals(0xFF9C27B0L, decodedCourse.color)

        val payload = TimetableCodec.toCloudPayload(state)
        val (cloudPeriods, cloudCourses) = TimetableCodec.fromCloudPayload(payload)
        assertEquals(decodedPeriods, cloudPeriods)
        assertEquals(decodedCourses, cloudCourses)

        val (fallbackPeriods, fallbackCourses) = TimetableCodec.decodeFromJson("{broken json")
        assertEquals(12, fallbackPeriods.size)
        assertTrue(fallbackCourses.isEmpty())
    }

    @Test
    fun `TimetablePreferences persists custom periods, courses, and syncPending state`() = runTest {
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_test.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)

        val initial = prefs.getTimetableOnce()
        assertEquals(12, initial.periods.size)
        assertFalse(initial.syncPending)

        prefs.updatePeriod(1, "第2節", "09:15-10:05", updatedAt = 1000L)
        prefs.upsertCourse(
            periodIndex = 1,
            dayOfWeek = 2,
            courseName = "演算法",
            location = "理學院 102",
            note = "李教授",
            color = 0xFFFF9800L,
            updatedAt = 2000L
        )

        val loaded = prefs.getTimetableOnce()
        assertEquals("第2節", loaded.periods[1].periodLabel)
        assertEquals("09:15-10:05", loaded.periods[1].timeLabel)
        assertEquals("演算法", loaded.getCourse(1, 2)?.courseName)
        assertEquals(2000L, loaded.updatedAt)
        assertTrue(loaded.syncPending)

        prefs.markSynced(2000L)
        assertFalse(prefs.getTimetableOnce().syncPending)
    }
}
