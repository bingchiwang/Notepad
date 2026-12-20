package com.example.notepad.data.local.entity

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer
import java.util.UUID

/**
 * 課表 R8 安全顯式 JSON／雲端 Payload 編解碼器（支援多學期與 1～15 列動態課表，完全向下相容舊單學期格式）
 *
 * 使用 Moshi 顯式 [JsonReader] 與 [JsonWriter] 避開反射與 R8 混淆風險。
 */
object TimetableCodec {

    /**
     * 將多學期課表狀態序列化為 JSON 字串供 DataStore 持久化
     */
    fun encodeStateToJson(state: TimetableState): String {
        val normalized = TimetableLogic.normalizeState(state)
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginObject()
            writer.name("activeSemesterId").value(normalized.activeSemesterId)
            writer.name("semesters")
            writer.beginArray()
            normalized.semesters.forEach { semester ->
                writer.beginObject()
                writer.name("id").value(semester.id)
                writer.name("name").value(semester.name)
                writer.name("createdAt").value(semester.createdAt)
                if (semester.includeWeekend) {
                    writer.name("includeWeekend").value(true)
                }
                writePeriodsAndCourses(writer, semester.periods, semester.courses)
                writer.endObject()
            }
            writer.endArray()
            writer.endObject()
        }
        return buffer.readUtf8()
    }

    /**
     * 從 JSON 字串還原多學期課表狀態：
     * - 支援新版多學期格式（`semesters` + `activeSemesterId`）
     * - 完整無損向下相容舊版單學期格式（頂層 `periods` + `courses` 自動升級為「第 1 學期」）
     */
    fun decodeStateFromJson(rawJson: String?): TimetableState {
        if (rawJson.isNullOrBlank()) {
            return TimetableLogic.defaultState()
        }
        return try {
            var activeSemesterId: String? = null
            val parsedSemesters = mutableListOf<TimetableSemester>()
            val legacyPeriods = mutableListOf<TimetablePeriod>()
            val legacyCourses = linkedMapOf<String, TimetableCourse>()

            val buffer = Buffer().writeUtf8(rawJson)
            JsonReader.of(buffer).use { reader ->
                if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                    return TimetableLogic.defaultState()
                }
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "activeSemesterId" -> activeSemesterId = readNullableString(reader)
                        "semesters" -> readSemestersArray(reader, parsedSemesters)
                        "periods" -> readPeriodsArray(reader, legacyPeriods)
                        "courses" -> readCoursesArray(reader, legacyCourses)
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }

            if (parsedSemesters.isNotEmpty()) {
                val resolvedActive = activeSemesterId?.takeIf { id ->
                    parsedSemesters.any { it.id == id }
                } ?: parsedSemesters.first().id
                TimetableLogic.normalizeState(
                    TimetableState(
                        semesters = parsedSemesters,
                        activeSemesterId = resolvedActive
                    )
                )
            } else {
                val normalizedPeriods = TimetableLogic.normalizePeriods(legacyPeriods)
                val validCourses = legacyCourses.filterValues { course ->
                    TimetableLogic.isValidCoordinate(course.periodIndex, course.dayOfWeek, normalizedPeriods.size)
                }
                val migrated = TimetableLogic.defaultSemester(
                    periods = normalizedPeriods,
                    courses = validCourses
                )
                TimetableState(
                    semesters = listOf(migrated),
                    activeSemesterId = migrated.id
                )
            }
        } catch (_: Exception) {
            TimetableLogic.defaultState()
        }
    }

    /**
     * 向下相容單學期 JSON 編碼（供既有測試與呼叫端使用）
     */
    fun encodeToJson(
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>
    ): String {
        val single = TimetableLogic.defaultSemester(periods = periods, courses = courses)
        return encodeStateToJson(
            TimetableState(
                semesters = listOf(single),
                activeSemesterId = single.id
            )
        )
    }

    /**
     * 向下相容單學期 JSON 解碼（回傳作用中學期的節次與課程）
     */
    fun decodeFromJson(rawJson: String?): Pair<List<TimetablePeriod>, Map<String, TimetableCourse>> {
        val state = decodeStateFromJson(rawJson)
        return state.periods to state.courses
    }

    /**
     * 轉換為 Google 雲端硬碟同步 Payload Map（同時附帶多學期清單與作用中學期向下相容欄位）
     */
    fun toCloudPayload(state: TimetableState): Map<String, Any?> {
        val normalized = TimetableLogic.normalizeState(state)
        val active = normalized.activeSemester
        return mapOf(
            "activeSemesterId" to normalized.activeSemesterId,
            "semesters" to normalized.semesters.map { semester ->
                mapOf(
                    "id" to semester.id,
                    "name" to semester.name,
                    "createdAt" to semester.createdAt,
                    "includeWeekend" to semester.includeWeekend,
                    "periods" to periodsToPayloadList(semester.periods),
                    "courses" to coursesToPayloadList(semester.periods, semester.courses)
                )
            },
            // 保留頂層作用中學期欄位供舊版裝置向下相容讀取
            "periods" to periodsToPayloadList(active.periods),
            "courses" to coursesToPayloadList(active.periods, active.courses)
        )
    }

    /**
     * 從 Google 雲端硬碟同步 Payload Map 還原多學期課表狀態（同時相容舊單學期格式）
     */
    fun stateFromCloudPayload(payload: Map<String, Any?>): TimetableState {
        val rawSemesters = payload["semesters"] as? Iterable<*>
        if (rawSemesters != null) {
            val parsedSemesters = mutableListOf<TimetableSemester>()
            rawSemesters.forEach { entry ->
                val map = entry as? Map<*, *> ?: return@forEach
                val id = (map["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: UUID.randomUUID().toString()
                val name = (map["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: TimetableLogic.DEFAULT_SEMESTER_NAME
                val createdAt = (map["createdAt"] as? Number)?.toLong() ?: 0L
                val includeWeekend = (map["includeWeekend"] as? Boolean) ?: false
                val periods = parsePeriodsPayload(map["periods"])
                val courses = parseCoursesPayload(map["courses"], periods.size)
                parsedSemesters.add(
                    TimetableSemester(
                        id = id,
                        name = name,
                        periods = periods,
                        courses = courses,
                        createdAt = createdAt,
                        includeWeekend = includeWeekend
                    )
                )
            }
            if (parsedSemesters.isNotEmpty()) {
                val activeId = (payload["activeSemesterId"] as? String)?.trim()
                    ?.takeIf { id -> parsedSemesters.any { it.id == id } }
                    ?: parsedSemesters.first().id
                return TimetableLogic.normalizeState(
                    TimetableState(
                        semesters = parsedSemesters,
                        activeSemesterId = activeId
                    )
                )
            }
        }

        // 舊版單學期雲端快照無損轉換
        val legacyPeriods = parsePeriodsPayload(payload["periods"])
        val legacyCourses = parseCoursesPayload(payload["courses"], legacyPeriods.size)
        val migrated = TimetableLogic.defaultSemester(
            periods = legacyPeriods,
            courses = legacyCourses
        )
        return TimetableState(
            semesters = listOf(migrated),
            activeSemesterId = migrated.id
        )
    }

    /**
     * 向下相容單學期雲端 Payload 解碼（回傳作用中學期的節次與課程）
     */
    fun fromCloudPayload(payload: Map<String, Any?>): Pair<List<TimetablePeriod>, Map<String, TimetableCourse>> {
        val state = stateFromCloudPayload(payload)
        return state.periods to state.courses
    }

    private fun writePeriodsAndCourses(
        writer: JsonWriter,
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>
    ) {
        val normalizedPeriods = TimetableLogic.normalizePeriods(periods)
        val periodCount = normalizedPeriods.size
        val sortedCourses = courses.values
            .filter {
                TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount, includeWeekend = true) &&
                    it.courseName.isNotBlank()
            }
            .sortedWith(compareBy<TimetableCourse> { it.periodIndex }.thenBy { it.dayOfWeek })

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
            if (course.groupId.isNotBlank()) {
                writer.name("groupId").value(course.groupId)
            }
            writer.endObject()
        }
        writer.endArray()
    }

    private fun periodsToPayloadList(periods: List<TimetablePeriod>): List<Map<String, Any?>> {
        return TimetableLogic.normalizePeriods(periods).map { period ->
            mapOf(
                "index" to period.index,
                "periodLabel" to period.periodLabel,
                "timeLabel" to period.timeLabel
            )
        }
    }

    private fun coursesToPayloadList(
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>
    ): List<Map<String, Any?>> {
        val periodCount = TimetableLogic.normalizePeriods(periods).size
        return courses.values
            .filter {
                TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount, includeWeekend = true) &&
                    it.courseName.isNotBlank()
            }
            .sortedWith(compareBy<TimetableCourse> { it.periodIndex }.thenBy { it.dayOfWeek })
            .map { course ->
                mapOf(
                    "periodIndex" to course.periodIndex,
                    "dayOfWeek" to course.dayOfWeek,
                    "courseName" to course.courseName,
                    "location" to course.location,
                    "note" to course.note,
                    "color" to course.color,
                    "groupId" to course.groupId
                )
            }
    }

    private fun parsePeriodsPayload(raw: Any?): List<TimetablePeriod> {
        val parsedPeriods = mutableListOf<TimetablePeriod>()
        (raw as? Iterable<*>)?.forEach { entry ->
            val map = entry as? Map<*, *> ?: return@forEach
            val idx = (map["index"] as? Number)?.toInt() ?: return@forEach
            if (idx !in 0 until TimetableLogic.MAX_PERIOD_COUNT) return@forEach
            val periodLabel = (map["periodLabel"] as? String)?.trim().orEmpty().ifEmpty { "${idx + 1}" }
            val timeLabel = (map["timeLabel"] as? String)?.trim().orEmpty()
            parsedPeriods.add(TimetablePeriod(index = idx, periodLabel = periodLabel, timeLabel = timeLabel))
        }
        return TimetableLogic.normalizePeriods(parsedPeriods)
    }

    private fun parseCoursesPayload(raw: Any?, periodCount: Int): Map<String, TimetableCourse> {
        val parsedCourses = linkedMapOf<String, TimetableCourse>()
        (raw as? Iterable<*>)?.forEach { entry ->
            val map = entry as? Map<*, *> ?: return@forEach
            val periodIndex = (map["periodIndex"] as? Number)?.toInt() ?: return@forEach
            val dayOfWeek = (map["dayOfWeek"] as? Number)?.toInt() ?: return@forEach
            if (!TimetableLogic.isValidCoordinate(periodIndex, dayOfWeek, periodCount, includeWeekend = true)) return@forEach
            val courseName = (map["courseName"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val location = (map["location"] as? String)?.trim().orEmpty()
            val note = (map["note"] as? String)?.trim().orEmpty()
            val color = (map["color"] as? Number)?.toLong() ?: TimetableLogic.DEFAULT_COURSE_COLOR
            val groupId = (map["groupId"] as? String)?.trim().orEmpty()
            val course = TimetableCourse(
                periodIndex = periodIndex,
                dayOfWeek = dayOfWeek,
                courseName = courseName,
                location = location,
                note = note,
                color = color,
                groupId = groupId
            )
            parsedCourses[course.key] = course
        }
        return parsedCourses
    }

    private fun readSemestersArray(reader: JsonReader, target: MutableList<TimetableSemester>) {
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
            var id: String? = null
            var name: String? = null
            var createdAt = 0L
            var includeWeekend = false
            val periods = mutableListOf<TimetablePeriod>()
            val courses = linkedMapOf<String, TimetableCourse>()
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = readNullableString(reader)
                    "name" -> name = readNullableString(reader)
                    "createdAt" -> createdAt = readNullableLong(reader) ?: 0L
                    "includeWeekend" -> includeWeekend = readNullableBoolean(reader) ?: false
                    "periods" -> readPeriodsArray(reader, periods)
                    "courses" -> readCoursesArray(reader, courses)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val normalizedPeriods = TimetableLogic.normalizePeriods(periods)
            val validCourses = courses.filterValues { course ->
                TimetableLogic.isValidCoordinate(course.periodIndex, course.dayOfWeek, normalizedPeriods.size, includeWeekend = true)
            }
            target.add(
                TimetableSemester(
                    id = id?.trim()?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString(),
                    name = name?.trim()?.takeIf { it.isNotEmpty() } ?: TimetableLogic.DEFAULT_SEMESTER_NAME,
                    periods = normalizedPeriods,
                    courses = validCourses,
                    createdAt = createdAt,
                    includeWeekend = includeWeekend
                )
            )
        }
        reader.endArray()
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

            val validIndex = index?.takeIf { it in 0 until TimetableLogic.MAX_PERIOD_COUNT } ?: continue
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
            var groupId: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "periodIndex" -> periodIndex = readNullableInt(reader)
                    "dayOfWeek" -> dayOfWeek = readNullableInt(reader)
                    "courseName" -> courseName = readNullableString(reader)
                    "location" -> location = readNullableString(reader)
                    "note" -> note = readNullableString(reader)
                    "color" -> color = readNullableLong(reader)
                    "groupId" -> groupId = readNullableString(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val pIdx = periodIndex ?: continue
            val dIdx = dayOfWeek ?: continue
            val cleanName = courseName?.trim().orEmpty()
            if (TimetableLogic.isValidCoordinate(pIdx, dIdx, TimetableLogic.MAX_PERIOD_COUNT, includeWeekend = true) && cleanName.isNotEmpty()) {
                val course = TimetableCourse(
                    periodIndex = pIdx,
                    dayOfWeek = dIdx,
                    courseName = cleanName,
                    location = location?.trim().orEmpty(),
                    note = note?.trim().orEmpty(),
                    color = color ?: TimetableLogic.DEFAULT_COURSE_COLOR,
                    groupId = groupId?.trim().orEmpty()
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

    private fun readNullableBoolean(reader: JsonReader): Boolean? {
        return when (reader.peek()) {
            JsonReader.Token.BOOLEAN -> reader.nextBoolean()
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
