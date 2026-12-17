package com.example.notepad.data.sync

import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableSemester
import com.example.notepad.reminder.TimetableReminderLogic
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * 單一節次解析後之起訖時間（以當日 00:00 起算的分鐘數表示）
 */
data class PeriodTimeRangeMinutes(
    val startMinutes: Int,
    val endMinutes: Int
)

/**
 * 同一天連續相鄰之同門課程合併後區段（供匯出為單一 iCalendar `VEVENT`）
 */
internal data class MergedTimetableBlock(
    val dayOfWeek: Int,
    val startPeriodIndex: Int,
    val endPeriodIndex: Int,
    val startPeriodLabel: String,
    val endPeriodLabel: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val course: TimetableCourse
)

/**
 * RFC 5545 標準 `.ics`（iCalendar）課表匯出工具（純 JVM 實作，無 Android 與外部套件依賴）
 *
 * - 重用 [TimetableReminderLogic.parseStartHourMinute] 解析起始時間；若有第二個 `HH:mm` 且晚於起始則作為結束時間，否則預設加 50 分鐘
 * - 同一天連續相鄰之同門課程（同 `groupId` 或忽略大小寫之同 `courseName`）自動合併為單一 `VEVENT`
 * - 嚴格遵循 RFC 5545：使用 CRLF（`\r\n`）換行、跳脫 `\` / `;` / `,` / `\n`，並依 75 UTF-8 octets 折行且不切斷多位元組字元
 */
object IcsCalendarExporter {

    const val MIME_TYPE: String = "text/calendar"
    const val DEFAULT_WEEK_COUNT: Int = 18
    const val MIN_WEEK_COUNT: Int = 1
    const val MAX_WEEK_COUNT: Int = 52
    const val DEFAULT_PERIOD_DURATION_MINUTES: Int = 50

    private const val CRLF = "\r\n"
    private const val MAX_LINE_OCTETS = 75
    private val TIME_TOKEN_REGEX = Regex("(\\d{1,2})\\s*[:：]\\s*(\\d{2})")
    private val INVALID_FILENAME_REGEX = Regex("[/\\\\:*?\"<>|\\s]+")

    private val BYDAY_MAP = mapOf(
        1 to "MO",
        2 to "TU",
        3 to "WE",
        4 to "TH",
        5 to "FR",
        6 to "SA",
        7 to "SU"
    )

    private val CALENDAR_DAY_MAP = mapOf(
        1 to Calendar.MONDAY,
        2 to Calendar.TUESDAY,
        3 to Calendar.WEDNESDAY,
        4 to Calendar.THURSDAY,
        5 to Calendar.FRIDAY,
        6 to Calendar.SATURDAY,
        7 to Calendar.SUNDAY
    )

    /**
     * 解析節次時間字串為起訖分鐘數；無法解析起始時間時回傳 `null`
     */
    fun parseTimeRange(
        timeLabel: String,
        defaultDurationMinutes: Int = DEFAULT_PERIOD_DURATION_MINUTES
    ): PeriodTimeRangeMinutes? {
        val (startHour, startMinute) = TimetableReminderLogic.parseStartHourMinute(timeLabel) ?: return null
        val startMinutes = startHour * 60 + startMinute
        val validMatches = TIME_TOKEN_REGEX.findAll(timeLabel.trim())
            .mapNotNull { match ->
                val hour = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val minute = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
            }
            .toList()
        val parsedEnd = validMatches.drop(1).firstOrNull { it > startMinutes }
        val endMinutes = parsedEnd ?: (startMinutes + defaultDurationMinutes.coerceAtLeast(1))
        return PeriodTimeRangeMinutes(startMinutes = startMinutes, endMinutes = endMinutes)
    }

    /**
     * 將學期內同一天連續相鄰的同門課程合併為連續區段
     */
    internal fun mergeContiguousCourses(semester: TimetableSemester): List<MergedTimetableBlock> {
        if (semester.courses.isEmpty() || semester.periods.isEmpty()) return emptyList()
        val result = mutableListOf<MergedTimetableBlock>()
        val maxDay = semester.dayCount
        val coursesByDay = semester.courses.values
            .filter { it.dayOfWeek in 1..maxDay && it.courseName.isNotBlank() }
            .groupBy { it.dayOfWeek }

        for (day in coursesByDay.keys.sorted()) {
            val sortedCourses = coursesByDay[day].orEmpty().sortedBy { it.periodIndex }
            var current: MergedTimetableBlock? = null

            for (course in sortedCourses) {
                val period = semester.periods.getOrNull(course.periodIndex) ?: continue
                val range = parseTimeRange(period.timeLabel) ?: continue
                val prev = current
                val isSameCourse = prev != null && (
                    (course.groupId.isNotBlank() && prev.course.groupId == course.groupId) ||
                        prev.course.courseName.trim().equals(course.courseName.trim(), ignoreCase = true)
                    )
                if (prev != null &&
                    isSameCourse &&
                    course.periodIndex == prev.endPeriodIndex + 1 &&
                    range.startMinutes >= prev.startMinutes
                ) {
                    val mergedCourse = prev.course.copy(
                        location = prev.course.location.ifBlank { course.location },
                        note = prev.course.note.ifBlank { course.note }
                    )
                    current = prev.copy(
                        endPeriodIndex = course.periodIndex,
                        endPeriodLabel = period.periodLabel.trim(),
                        endMinutes = maxOf(prev.endMinutes, range.endMinutes),
                        course = mergedCourse
                    )
                } else {
                    if (prev != null) result.add(prev)
                    current = MergedTimetableBlock(
                        dayOfWeek = day,
                        startPeriodIndex = course.periodIndex,
                        endPeriodIndex = course.periodIndex,
                        startPeriodLabel = period.periodLabel.trim(),
                        endPeriodLabel = period.periodLabel.trim(),
                        startMinutes = range.startMinutes,
                        endMinutes = range.endMinutes,
                        course = course
                    )
                }
            }
            if (current != null) result.add(current)
        }
        return result
    }

    /**
     * 將指定學期課表匯出為 RFC 5545 `.ics` 字串（UTF-8 / CRLF / 75-octet 折行）
     *
     * @param semester 目標學期課表
     * @param startDateMillis 開學或起始基準時間（毫秒）；每門課將對齊至該日當天或之後的第一個對應星期
     * @param weekCount 每週重複週數（自動限制於 1..52，預設 18 週）
     * @param timeZone 匯出使用之時區（預設裝置目前時區）
     * @param dtStampMillis 事件產生時間戳記（預設同 [startDateMillis]，方便可重現測試）
     */
    fun exportTimetableToIcs(
        semester: TimetableSemester,
        startDateMillis: Long,
        weekCount: Int = DEFAULT_WEEK_COUNT,
        timeZone: TimeZone = TimeZone.getDefault(),
        dtStampMillis: Long = startDateMillis
    ): String {
        val safeWeeks = weekCount.coerceIn(MIN_WEEK_COUNT, MAX_WEEK_COUNT)
        val rawTzId = timeZone.id.ifBlank { "UTC" }
        val tzParam = if (rawTzId.any { it == ';' || it == ':' || it == ',' }) {
            "\"${rawTzId.replace("\"", "")}\""
        } else {
            rawTzId
        }
        val calendarName = semester.name.trim().ifEmpty { "課表" }

        val utcFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            this.timeZone = TimeZone.getTimeZone("UTC")
        }
        val localFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
            this.timeZone = timeZone
        }
        val dtStamp = utcFormat.format(Date(dtStampMillis))

        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//DayFlow//Timetable Exporter//ZH",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
            "X-WR-CALNAME:${escapeText(calendarName)}",
            "X-WR-TIMEZONE:${escapeText(rawTzId)}"
        )

        val blocks = mergeContiguousCourses(semester)
        for (block in blocks) {
            val byDay = BYDAY_MAP[block.dayOfWeek] ?: continue
            val targetCalDay = CALENDAR_DAY_MAP[block.dayOfWeek] ?: continue
            val baseCal = Calendar.getInstance(timeZone).apply {
                timeInMillis = startDateMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            while (baseCal.get(Calendar.DAY_OF_WEEK) != targetCalDay) {
                baseCal.add(Calendar.DAY_OF_YEAR, 1)
            }
            val startCal = (baseCal.clone() as Calendar).apply {
                add(Calendar.MINUTE, block.startMinutes)
            }
            val endCal = (baseCal.clone() as Calendar).apply {
                add(Calendar.MINUTE, block.endMinutes)
            }

            val courseName = block.course.courseName.trim()
            val uidSeed = "${semester.id}|${block.dayOfWeek}|${block.startPeriodIndex}-${block.endPeriodIndex}|$courseName"
            val uid = "${UUID.nameUUIDFromBytes(uidSeed.toByteArray(Charsets.UTF_8))}@dayflow.local"

            lines.add("BEGIN:VEVENT")
            lines.add("UID:$uid")
            lines.add("DTSTAMP:$dtStamp")
            lines.add("DTSTART;TZID=$tzParam:${localFormat.format(startCal.time)}")
            lines.add("DTEND;TZID=$tzParam:${localFormat.format(endCal.time)}")
            lines.add("RRULE:FREQ=WEEKLY;BYDAY=$byDay;COUNT=$safeWeeks")
            lines.add("SUMMARY:${escapeText(courseName)}")

            val location = block.course.location.trim()
            if (location.isNotEmpty()) {
                lines.add("LOCATION:${escapeText(location)}")
            }

            val periodText = if (block.startPeriodIndex == block.endPeriodIndex) {
                "節次：${block.startPeriodLabel.ifEmpty { (block.startPeriodIndex + 1).toString() }}"
            } else {
                val from = block.startPeriodLabel.ifEmpty { (block.startPeriodIndex + 1).toString() }
                val to = block.endPeriodLabel.ifEmpty { (block.endPeriodIndex + 1).toString() }
                "節次：$from–$to"
            }
            val note = block.course.note.trim()
            val description = if (note.isNotEmpty()) "$periodText\n$note" else periodText
            lines.add("DESCRIPTION:${escapeText(description)}")
            lines.add("END:VEVENT")
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString(CRLF) { foldLine(it) } + CRLF
    }

    /**
     * 依 RFC 5545 TEXT 規則跳脫反斜線、分號、逗號與換行符
     */
    fun escapeText(raw: String): String {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        return buildString(normalized.length + 8) {
            for (ch in normalized) {
                when (ch) {
                    '\\' -> append("\\\\")
                    ';' -> append("\\;")
                    ',' -> append("\\,")
                    '\n' -> append("\\n")
                    else -> append(ch)
                }
            }
        }
    }

    /**
     * 依 RFC 5545 第 3.1 節將單行內容按 UTF-8 位元組上限折行（`\r\n `），避免切斷多位元組字元或代理對
     */
    fun foldLine(line: String, maxOctets: Int = MAX_LINE_OCTETS): String {
        val safeLimit = maxOctets.coerceAtLeast(8)
        if (line.toByteArray(Charsets.UTF_8).size <= safeLimit) return line
        val out = StringBuilder(line.length + 8)
        var currentOctets = 0
        var index = 0
        while (index < line.length) {
            val codePoint = Character.codePointAt(line, index)
            val charCount = Character.charCount(codePoint)
            val cpOctets = when {
                codePoint <= 0x7F -> 1
                codePoint <= 0x7FF -> 2
                codePoint <= 0xFFFF -> 3
                else -> 4
            }
            if (currentOctets > 0 && currentOctets + cpOctets > safeLimit) {
                out.append(CRLF).append(' ')
                currentOctets = 1
            }
            out.append(line, index, index + charCount)
            currentOctets += cpOctets
            index += charCount
        }
        return out.toString()
    }

    /**
     * 產生安全且具辨識度之預設 `.ics` 匯出檔名（過濾路徑與作業系統非法字元）
     */
    fun buildDefaultFileName(semesterName: String): String {
        val cleaned = INVALID_FILENAME_REGEX
            .replace(semesterName.trim(), "_")
            .trim('_', '.')
            .ifEmpty { "timetable" }
        return "DayFlow_${cleaned}.ics"
    }
}
