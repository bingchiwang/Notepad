package com.example.notepad.data.sync

import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * [IcsCalendarExporter] RFC 5545 `.ics` 課表匯出純邏輯單元測試
 */
class IcsCalendarExporterTest {

    @Test
    fun `exportTimetableToIcs merges contiguous same-course periods and aligns first occurrence`() {
        val taipei = TimeZone.getTimeZone("Asia/Taipei")
        // 2026-12-17 為星期四
        val startMillis = Calendar.getInstance(taipei).apply {
            clear()
            set(2026, Calendar.DECEMBER, 17, 10, 0, 0)
        }.timeInMillis

        val periods = listOf(
            TimetablePeriod(0, "1", "08:10-09:00"),
            TimetablePeriod(1, "2", "09:10-10:00"),
            TimetablePeriod(2, "3", "10:10-11:00"),
            TimetablePeriod(3, "4", "11:10-12:00")
        )
        val courses = listOf(
            TimetableCourse(0, 1, "資料結構", location = "R201", groupId = "g1"),
            TimetableCourse(1, 1, "資料結構", note = "林教授", groupId = "g1"),
            TimetableCourse(3, 1, "資料結構", location = "R201", groupId = "g1"),
            TimetableCourse(2, 4, "微積分", location = "A101"),
            TimetableCourse(0, 5, "english"),
            TimetableCourse(1, 5, "ENGLISH", location = "語教館")
        ).associateBy { it.key }
        val semester = TimetableLogic.defaultSemester(
            id = "sem-115-1",
            name = "115上",
            periods = periods,
            courses = courses
        )

        val ics = IcsCalendarExporter.exportTimetableToIcs(
            semester = semester,
            startDateMillis = startMillis,
            weekCount = 18,
            timeZone = taipei
        )
        val unfolded = ics.replace("\r\n ", "")

        assertEquals(4, Regex("BEGIN:VEVENT").findAll(unfolded).count())
        // 週一 1-2 節合併並對齊至 2026-12-21
        assertTrue(unfolded.contains("DTSTART;TZID=Asia/Taipei:20261221T081000\r\n"))
        assertTrue(unfolded.contains("DTEND;TZID=Asia/Taipei:20261221T100000\r\n"))
        assertTrue(unfolded.contains("RRULE:FREQ=WEEKLY;BYDAY=MO;COUNT=18\r\n"))
        assertTrue(unfolded.contains("DESCRIPTION:節次：1–2\\n林教授\r\n"))
        // 週一第 4 節未相鄰，應維持獨立事件
        assertTrue(unfolded.contains("DTSTART;TZID=Asia/Taipei:20261221T111000\r\n"))
        // 週四課對齊至當日 2026-12-17
        assertTrue(unfolded.contains("DTSTART;TZID=Asia/Taipei:20261217T101000\r\n"))
        assertTrue(unfolded.contains("RRULE:FREQ=WEEKLY;BYDAY=TH;COUNT=18\r\n"))
        // 週五無 groupId 忽略大小寫合併，並補齊後節次地點
        assertTrue(unfolded.contains("DTSTART;TZID=Asia/Taipei:20261218T081000\r\n"))
        assertTrue(unfolded.contains("DTEND;TZID=Asia/Taipei:20261218T100000\r\n"))
        assertTrue(unfolded.contains("LOCATION:語教館\r\n"))

        // 週數邊界夾限 1..52
        val maxIcs = IcsCalendarExporter.exportTimetableToIcs(semester, startMillis, weekCount = 100, timeZone = taipei)
        assertTrue(maxIcs.contains("COUNT=52"))
        val minIcs = IcsCalendarExporter.exportTimetableToIcs(semester, startMillis, weekCount = 0, timeZone = taipei)
        assertTrue(minIcs.contains("COUNT=1"))
    }

    @Test
    fun `exportTimetableToIcs enforces RFC 5545 escaping CRLF and 75-octet UTF-8 folding`() {
        val utc = TimeZone.getTimeZone("UTC")
        val longTitle = "演算法與資料結構實務專題研討（進階班）🚀📚—第一組、第二組；第三組\\總整理"
        val semester = TimetableLogic.defaultSemester(
            id = "sem-escape",
            name = "115,上;學期",
            periods = listOf(TimetablePeriod(0, "1", "08:10-09:00")),
            courses = mapOf(
                TimetableLogic.cellKey(0, 1) to TimetableCourse(
                    periodIndex = 0,
                    dayOfWeek = 1,
                    courseName = longTitle,
                    location = "工學院\\A棟;301,室",
                    note = "請帶筆電\r\n繳交報告;含原始碼,與投影片"
                )
            )
        )

        val ics = IcsCalendarExporter.exportTimetableToIcs(
            semester = semester,
            startDateMillis = 1_797_465_600_000L,
            timeZone = utc
        )

        assertTrue(ics.endsWith("\r\n"))
        val stripped = ics.replace("\r\n", "")
        assertFalse(stripped.contains('\n'))
        assertFalse(stripped.contains('\r'))

        val physicalLines = ics.dropLast(2).split("\r\n")
        assertTrue(physicalLines.any { it.startsWith(" ") })
        physicalLines.forEach { rawLine ->
            val octets = rawLine.toByteArray(Charsets.UTF_8).size
            assertTrue("Line exceeded 75 octets ($octets): $rawLine", octets <= 75)
            assertFalse(rawLine.contains('\uFFFD'))
        }

        val unfolded = ics.replace("\r\n ", "")
        assertTrue(unfolded.contains("X-WR-CALNAME:115\\,上\\;學期\r\n"))
        assertTrue(unfolded.contains("SUMMARY:${IcsCalendarExporter.escapeText(longTitle)}\r\n"))
        assertTrue(unfolded.contains("LOCATION:工學院\\\\A棟\\;301\\,室\r\n"))
        assertTrue(unfolded.contains("DESCRIPTION:節次：1\\n請帶筆電\\n繳交報告\\;含原始碼\\,與投影片\r\n"))
    }

    @Test
    fun `parseTimeRange fallback empty semester and buildDefaultFileName handle edge cases`() {
        assertEquals(PeriodTimeRangeMinutes(490, 540), IcsCalendarExporter.parseTimeRange("08:10-09:00"))
        assertEquals(PeriodTimeRangeMinutes(545, 595), IcsCalendarExporter.parseTimeRange("9：05"))
        assertEquals(PeriodTimeRangeMinutes(600, 650), IcsCalendarExporter.parseTimeRange("10:00-09:00"))
        assertNull(IcsCalendarExporter.parseTimeRange("午休"))

        val semester = TimetableLogic.defaultSemester(
            id = "sem-empty",
            name = "空白學期",
            periods = listOf(TimetablePeriod(0, "午", "午休")),
            courses = mapOf(
                TimetableLogic.cellKey(0, 2) to TimetableCourse(0, 2, "社團")
            )
        )
        val ics = IcsCalendarExporter.exportTimetableToIcs(
            semester = semester,
            startDateMillis = 0L,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
        assertFalse(ics.contains("BEGIN:VEVENT"))

        assertEquals("DayFlow_115_上_學期_資工.ics", IcsCalendarExporter.buildDefaultFileName("115 上/學期: *資工*? "))
        assertEquals("DayFlow_timetable.ics", IcsCalendarExporter.buildDefaultFileName("  ///...  "))
    }
}
