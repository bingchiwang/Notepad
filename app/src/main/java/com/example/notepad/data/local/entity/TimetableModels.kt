package com.example.notepad.data.local.entity

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer
import java.util.Calendar

/**
 * 課表單一節次列定義（第一欄「節數」與第二欄「時間」，皆可由使用者自由修改）
 *
 * @property index 節次索引（0..11，共 12 節）
 * @property periodLabel 節數顯示文字（例如 "1"、"第1節"、"早自習"）
 * @property timeLabel 上課時間文字（例如 "08:10-09:00"）
 */
data class TimetablePeriod(
    val index: Int,
    val periodLabel: String,
    val timeLabel: String
)

/**
 * 課表單一課程格子資料（對應 12×7 表格中星期一至星期五的單一節次）
 *
 * @property periodIndex 節次索引（0..11）
 * @property dayOfWeek 星期幾（1 = 星期一 .. 5 = 星期五）
 * @property courseName 課程名稱（必填）
 * @property location 教室或上課地點（選填）
 * @property note 授課教師或課程備註（選填）
 * @property color 課程格底色色碼（自動搭配 WCAG 高對比字色）
 */
data class TimetableCourse(
    val periodIndex: Int,
    val dayOfWeek: Int,
    val courseName: String,
    val location: String = "",
    val note: String = "",
    val color: Long = TimetableLogic.DEFAULT_COURSE_COLOR
) {
    val key: String
        get() = TimetableLogic.cellKey(periodIndex, dayOfWeek)
}

/**
 * 12×7 課表完整狀態（包含 12 個可自訂節次／時間與週一至週五課程對應表）
 */
data class TimetableState(
    val periods: List<TimetablePeriod> = TimetableLogic.defaultPeriods(),
    val courses: Map<String, TimetableCourse> = emptyMap(),
    val updatedAt: Long = 0L,
    val syncPending: Boolean = false
) {
    /**
     * 取得指定節次與星期的課程內容（無課程時回傳 null）
     */
    fun getCourse(periodIndex: Int, dayOfWeek: Int): TimetableCourse? {
        return courses[TimetableLogic.cellKey(periodIndex, dayOfWeek)]
    }
}

/**
 * 12×7 課表純業務邏輯（節次預設、時間分行顯示、編輯與清空、今日星期計算）
 */
object TimetableLogic {

    /** 固定 12 節（表格 12 列） */
    const val PERIOD_COUNT = 12

    /** 固定星期一至星期五 5 欄（加上第一欄節數與第二欄時間共 7 欄） */
    const val DAY_COUNT = 5

    /** 課程預設色（經典藍） */
    const val DEFAULT_COURSE_COLOR = 0xFF2196F3L

    val WEEKDAY_SHORT_LABELS: List<String> = listOf("週一", "週二", "週三", "週四", "週五")
    val WEEKDAY_FULL_LABELS: List<String> = listOf("星期一", "星期二", "星期三", "星期四", "星期五")

    private val DEFAULT_PERIOD_TIMES: List<String> = listOf(
        "08:10-09:00",
        "09:10-10:00",
        "10:10-11:00",
        "11:10-12:00",
        "12:10-13:00",
        "13:10-14:00",
        "14:10-15:00",
        "15:10-16:00",
        "16:10-17:00",
        "17:10-18:00",
        "18:30-19:20",
        "19:25-20:15"
    )

    /**
     * 產生預設 12 節課表節數與時間清單
     */
    fun defaultPeriods(): List<TimetablePeriod> {
        return List(PERIOD_COUNT) { idx ->
            TimetablePeriod(
                index = idx,
                periodLabel = "${idx + 1}",
                timeLabel = DEFAULT_PERIOD_TIMES[idx]
            )
        }
    }

    /**
     * 產生預設空白課表狀態
     */
    fun defaultState(): TimetableState = TimetableState(
        periods = defaultPeriods(),
        courses = emptyMap(),
        updatedAt = 0L,
        syncPending = false
    )

    /**
     * 產生課程格唯一定位鍵值
     */
    fun cellKey(periodIndex: Int, dayOfWeek: Int): String = "${periodIndex}_${dayOfWeek}"

    /**
     * 檢核座標是否位於合法 12×5 課程範圍內
     */
    fun isValidCoordinate(periodIndex: Int, dayOfWeek: Int): Boolean {
        return periodIndex in 0 until PERIOD_COUNT && dayOfWeek in 1..DAY_COUNT
    }

    /**
     * 檢核課程名稱不可為空白並回傳去除前後空白之字串
     */
    fun requireValidCourseName(rawName: String): String {
        val trimmed = rawName.trim()
        require(trimmed.isNotEmpty()) { "課程名稱不得為空白" }
        return trimmed
    }

    /**
     * 正規化節次清單，確保恆為 12 列（索引 0..11），缺漏項自動以預設值補齊
     */
    fun normalizePeriods(raw: List<TimetablePeriod>): List<TimetablePeriod> {
        val byIndex = raw.filter { it.index in 0 until PERIOD_COUNT }.associateBy { it.index }
        val defaults = defaultPeriods()
        return List(PERIOD_COUNT) { idx ->
            byIndex[idx]?.copy(index = idx) ?: defaults[idx]
        }
    }

    /**
     * 更新指定列的節數與時間文字（允許使用者自由修改）
     */
    fun updatePeriod(
        state: TimetableState,
        periodIndex: Int,
        newPeriodLabel: String,
        newTimeLabel: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        if (periodIndex !in 0 until PERIOD_COUNT) return state
        val cleanPeriod = newPeriodLabel.trim().ifEmpty { "${periodIndex + 1}" }
        val cleanTime = newTimeLabel.trim()
        val updatedPeriods = normalizePeriods(state.periods).map { period ->
            if (period.index == periodIndex) {
                period.copy(periodLabel = cleanPeriod, timeLabel = cleanTime)
            } else {
                period
            }
        }
        return state.copy(
            periods = updatedPeriods,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 新增或更新指定課程格（課程名稱不可為空白）
     */
    fun upsertCourse(
        state: TimetableState,
        periodIndex: Int,
        dayOfWeek: Int,
        courseName: String,
        location: String = "",
        note: String = "",
        color: Long = DEFAULT_COURSE_COLOR,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        require(isValidCoordinate(periodIndex, dayOfWeek)) { "無效的課表座標（節次=$periodIndex, 星期=$dayOfWeek）" }
        val validName = requireValidCourseName(courseName)
        val course = TimetableCourse(
            periodIndex = periodIndex,
            dayOfWeek = dayOfWeek,
            courseName = validName,
            location = location.trim(),
            note = note.trim(),
            color = color
        )
        return state.copy(
            courses = state.courses + (course.key to course),
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 移除指定課程格的課程內容
     */
    fun removeCourse(
        state: TimetableState,
        periodIndex: Int,
        dayOfWeek: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        if (!isValidCoordinate(periodIndex, dayOfWeek)) return state
        val key = cellKey(periodIndex, dayOfWeek)
        if (key !in state.courses) return state
        return state.copy(
            courses = state.courses - key,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 清空所有課程內容（保留使用者自訂的節數名稱與時間）
     */
    fun clearAllCourses(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        if (state.courses.isEmpty()) return state
        return state.copy(
            courses = emptyMap(),
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 將 12 列節數與時間恢復為預設值（保留既有課程）
     */
    fun resetPeriodsToDefault(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return state.copy(
            periods = defaultPeriods(),
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 將時間字串（例如 "08:10-09:00" 或 "08:10~09:00"）智慧拆為上下兩行，
     * 確保在手機一屏顯示 7 欄的緊湊時間欄中不發生數字斷行
     */
    fun formatTimeDisplayLines(timeLabel: String): Pair<String, String?> {
        val clean = timeLabel.trim()
        if (clean.isEmpty()) return "" to null
        val delimiters = charArrayOf('-', '~', '～', '–', '—', '\n')
        val splitIndex = clean.indexOfAny(delimiters)
        if (splitIndex in 1 until clean.lastIndex) {
            val first = clean.substring(0, splitIndex).trim()
            val second = clean.substring(splitIndex + 1).trim()
            if (first.isNotEmpty() && second.isNotEmpty()) {
                return first to second
            }
        }
        return clean to null
    }

    /**
     * 取得今日在課表中的星期索引（1 = 星期一 .. 5 = 星期五；週末回傳 null）
     */
    fun currentWeekdayIndex(calendar: Calendar = Calendar.getInstance()): Int? {
        return when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            else -> null
        }
    }

    /**
     * 依星期索引（1..5）取得完整中文名稱
     */
    fun weekdayFullLabel(dayOfWeek: Int): String {
        return WEEKDAY_FULL_LABELS.getOrElse(dayOfWeek - 1) { "星期一" }
    }
}

/**
 * 12×7 課表 R8 安全顯式 JSON／雲端 Payload 編解碼器
 *
 * 使用 Moshi 顯式 [JsonReader] 與 [JsonWriter] 避開反射與 R8 混淆風險。
 */
object TimetableCodec {

    /**
     * 將課表節次與課程資料序列化為 JSON 字串供 DataStore 持久化
     */
    fun encodeToJson(
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>
    ): String {
        val normalizedPeriods = TimetableLogic.normalizePeriods(periods)
        val sortedCourses = courses.values
            .filter { TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek) && it.courseName.isNotBlank() }
            .sortedWith(compareBy<TimetableCourse> { it.periodIndex }.thenBy { it.dayOfWeek })

        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginObject()
            writer.name("periods")
            writer.beginArray()
            normalizedPeriods.forEach { period ->
                writer.beginObject()
                writer.name("index").value(period.index.toLong())
                writer.name("periodLabel").value(period.periodLabel)
                writer.name("timeLabel").value(period.timeLabel)
                writer.endObject()
            }
            writer.endArray()

            writer.name("courses")
            writer.beginArray()
            sortedCourses.forEach { course ->
                writer.beginObject()
                writer.name("periodIndex").value(course.periodIndex.toLong())
                writer.name("dayOfWeek").value(course.dayOfWeek.toLong())
                writer.name("courseName").value(course.courseName)
                writer.name("location").value(course.location)
                writer.name("note").value(course.note)
                writer.name("color").value(course.color)
                writer.endObject()
            }
            writer.endArray()
            writer.endObject()
        }
        return buffer.readUtf8()
    }

    /**
     * 從 JSON 字串還原課表節次與課程資料；格式異常或空白時安全回傳預設 12 節空課表
     */
    fun decodeFromJson(rawJson: String?): Pair<List<TimetablePeriod>, Map<String, TimetableCourse>> {
        if (rawJson.isNullOrBlank()) {
            return TimetableLogic.defaultPeriods() to emptyMap()
        }
        return try {
            val parsedPeriods = mutableListOf<TimetablePeriod>()
            val parsedCourses = linkedMapOf<String, TimetableCourse>()
            val buffer = Buffer().writeUtf8(rawJson)
            JsonReader.of(buffer).use { reader ->
                if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                    return TimetableLogic.defaultPeriods() to emptyMap()
                }
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "periods" -> readPeriodsArray(reader, parsedPeriods)
                        "courses" -> readCoursesArray(reader, parsedCourses)
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            TimetableLogic.normalizePeriods(parsedPeriods) to parsedCourses
        } catch (_: Exception) {
            TimetableLogic.defaultPeriods() to emptyMap()
        }
    }

    /**
     * 轉換為 Google 雲端硬碟同步 Payload Map
     */
    fun toCloudPayload(state: TimetableState): Map<String, Any?> {
        val normalizedPeriods = TimetableLogic.normalizePeriods(state.periods)
        val sortedCourses = state.courses.values
            .filter { TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek) && it.courseName.isNotBlank() }
            .sortedWith(compareBy<TimetableCourse> { it.periodIndex }.thenBy { it.dayOfWeek })

        return mapOf(
            "periods" to normalizedPeriods.map { period ->
                mapOf(
                    "index" to period.index,
                    "periodLabel" to period.periodLabel,
                    "timeLabel" to period.timeLabel
                )
            },
            "courses" to sortedCourses.map { course ->
                mapOf(
                    "periodIndex" to course.periodIndex,
                    "dayOfWeek" to course.dayOfWeek,
                    "courseName" to course.courseName,
                    "location" to course.location,
                    "note" to course.note,
                    "color" to course.color
                )
            }
        )
    }

    /**
     * 從 Google 雲端硬碟同步 Payload Map 還原課表節次與課程
     */
    fun fromCloudPayload(payload: Map<String, Any?>): Pair<List<TimetablePeriod>, Map<String, TimetableCourse>> {
        val parsedPeriods = mutableListOf<TimetablePeriod>()
        (payload["periods"] as? Iterable<*>)?.forEach { entry ->
            val map = entry as? Map<*, *> ?: return@forEach
            val idx = (map["index"] as? Number)?.toInt() ?: return@forEach
            if (idx !in 0 until TimetableLogic.PERIOD_COUNT) return@forEach
            val periodLabel = (map["periodLabel"] as? String)?.trim().orEmpty().ifEmpty { "${idx + 1}" }
            val timeLabel = (map["timeLabel"] as? String)?.trim().orEmpty()
            parsedPeriods.add(TimetablePeriod(index = idx, periodLabel = periodLabel, timeLabel = timeLabel))
        }

        val parsedCourses = linkedMapOf<String, TimetableCourse>()
        (payload["courses"] as? Iterable<*>)?.forEach { entry ->
            val map = entry as? Map<*, *> ?: return@forEach
            val periodIndex = (map["periodIndex"] as? Number)?.toInt() ?: return@forEach
            val dayOfWeek = (map["dayOfWeek"] as? Number)?.toInt() ?: return@forEach
            if (!TimetableLogic.isValidCoordinate(periodIndex, dayOfWeek)) return@forEach
            val courseName = (map["courseName"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val location = (map["location"] as? String)?.trim().orEmpty()
            val note = (map["note"] as? String)?.trim().orEmpty()
            val color = (map["color"] as? Number)?.toLong() ?: TimetableLogic.DEFAULT_COURSE_COLOR
            val course = TimetableCourse(
                periodIndex = periodIndex,
                dayOfWeek = dayOfWeek,
                courseName = courseName,
                location = location,
                note = note,
                color = color
            )
            parsedCourses[course.key] = course
        }

        return TimetableLogic.normalizePeriods(parsedPeriods) to parsedCourses
    }

    private fun readPeriodsArray(reader: JsonReader, target: MutableList<TimetablePeriod>) {
        if (reader.peek() != JsonReader.Token.BEGIN_ARRAY) {
            reader.skipValue()
            return
        }
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            var index: Int? = null
            var periodLabel: String? = null
            var timeLabel: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "index" -> index = readNullableInt(reader)
                    "periodLabel" -> periodLabel = readNullableString(reader)
                    "timeLabel" -> timeLabel = readNullableString(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val validIndex = index?.takeIf { it in 0 until TimetableLogic.PERIOD_COUNT } ?: continue
            target.add(
                TimetablePeriod(
                    index = validIndex,
                    periodLabel = periodLabel?.trim().orEmpty().ifEmpty { "${validIndex + 1}" },
                    timeLabel = timeLabel?.trim().orEmpty()
                )
            )
        }
        reader.endArray()
    }

    private fun readCoursesArray(reader: JsonReader, target: MutableMap<String, TimetableCourse>) {
        if (reader.peek() != JsonReader.Token.BEGIN_ARRAY) {
            reader.skipValue()
            return
        }
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            var periodIndex: Int? = null
            var dayOfWeek: Int? = null
            var courseName: String? = null
            var location: String? = null
            var note: String? = null
            var color: Long? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "periodIndex" -> periodIndex = readNullableInt(reader)
                    "dayOfWeek" -> dayOfWeek = readNullableInt(reader)
                    "courseName" -> courseName = readNullableString(reader)
                    "location" -> location = readNullableString(reader)
                    "note" -> note = readNullableString(reader)
                    "color" -> color = readNullableLong(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val pIdx = periodIndex ?: continue
            val dIdx = dayOfWeek ?: continue
            val cleanName = courseName?.trim().orEmpty()
            if (TimetableLogic.isValidCoordinate(pIdx, dIdx) && cleanName.isNotEmpty()) {
                val course = TimetableCourse(
                    periodIndex = pIdx,
                    dayOfWeek = dIdx,
                    courseName = cleanName,
                    location = location?.trim().orEmpty(),
                    note = note?.trim().orEmpty(),
                    color = color ?: TimetableLogic.DEFAULT_COURSE_COLOR
                )
                target[course.key] = course
            }
        }
        reader.endArray()
    }

    private fun readNullableString(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                null
            }
            JsonReader.Token.STRING -> reader.nextString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readNullableInt(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextInt()
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                null
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readNullableLong(reader: JsonReader): Long? {
        return when (reader.peek()) {
            JsonReader.Token.NUMBER -> reader.nextLong()
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                null
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }
}
