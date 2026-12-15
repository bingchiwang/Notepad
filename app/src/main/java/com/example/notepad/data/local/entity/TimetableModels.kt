package com.example.notepad.data.local.entity

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer
import java.util.Calendar
import java.util.UUID

/**
 * 課表單一節次列定義（第一欄「節數」與第二欄「時間」，皆可由使用者自由修改）
 *
 * @property index 節次索引（0..N-1，支援 1～15 列自由增減）
 * @property periodLabel 節數顯示文字（例如 "1"、"第1節"、"早自習"）
 * @property timeLabel 上課時間文字（例如 "08:10-09:00"）
 */
data class TimetablePeriod(
    val index: Int,
    val periodLabel: String,
    val timeLabel: String
)

/**
 * 課表單一時段座標（節次索引 0..N-1 × 星期 1..5）
 */
data class TimetableSlot(
    val periodIndex: Int,
    val dayOfWeek: Int
) {
    val key: String
        get() = TimetableLogic.cellKey(periodIndex, dayOfWeek)
}

/**
 * 課表單一課程格子資料（對應 N×7 表格中星期一至星期五的單一節次）
 *
 * @property periodIndex 節次索引（0..periods.lastIndex）
 * @property dayOfWeek 星期幾（1 = 星期一 .. 5 = 星期五）
 * @property courseName 課程名稱（必填）
 * @property location 教室或上課地點（選填）
 * @property note 授課教師或課程備註（選填）
 * @property color 課程格底色色碼（自動搭配 WCAG 高對比字色）
 * @property groupId 同門多節課程群組識別碼（空字串代表舊版單格資料，編輯時將自動依欄位比對升級）
 */
data class TimetableCourse(
    val periodIndex: Int,
    val dayOfWeek: Int,
    val courseName: String,
    val location: String = "",
    val note: String = "",
    val color: Long = TimetableLogic.DEFAULT_COURSE_COLOR,
    val groupId: String = ""
) {
    val key: String
        get() = TimetableLogic.cellKey(periodIndex, dayOfWeek)

    val slot: TimetableSlot
        get() = TimetableSlot(periodIndex = periodIndex, dayOfWeek = dayOfWeek)
}

/**
 * 可動態增減列數（1～15 列 × 7 欄）之每週課表完整狀態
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
 * 每週課表純業務邏輯（1～15 列動態增減、節次預設、時間分行顯示、課程編輯與今日星期計算）
 */
object TimetableLogic {

    /** 最少保留 1 列 */
    const val MIN_PERIOD_COUNT = 1

    /** 預設 12 列（向下相容既有 12×7 課表） */
    const val DEFAULT_PERIOD_COUNT = 12

    /** 最多可擴增至 15 列 */
    const val MAX_PERIOD_COUNT = 15

    /** 向下相容常數別名（預設節數 12） */
    const val PERIOD_COUNT = DEFAULT_PERIOD_COUNT

    /** 固定星期一至星期五 5 欄（加上第一欄節數與第二欄時間共 7 欄） */
    const val DAY_COUNT = 5

    /** 課程預設色（經典藍） */
    const val DEFAULT_COURSE_COLOR = 0xFF2196F3L

    val WEEKDAY_SHORT_LABELS: List<String> = listOf("週一", "週二", "週三", "週四", "週五")
    val WEEKDAY_SINGLE_CHAR_LABELS: List<String> = listOf("一", "二", "三", "四", "五")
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
        "19:25-20:15",
        "20:20-21:10",
        "21:15-22:05",
        "22:10-23:00"
    )

    /**
     * 取得指定列索引（0..14）對應的預設時間區間文字
     */
    fun defaultTimeForIndex(index: Int): String {
        return DEFAULT_PERIOD_TIMES.getOrElse(index) { "" }
    }

    /**
     * 產生指定列數（1～15，預設 12）的預設課表節數與時間清單
     */
    fun defaultPeriods(count: Int = DEFAULT_PERIOD_COUNT): List<TimetablePeriod> {
        val safeCount = count.coerceIn(MIN_PERIOD_COUNT, MAX_PERIOD_COUNT)
        return List(safeCount) { idx ->
            TimetablePeriod(
                index = idx,
                periodLabel = "${idx + 1}",
                timeLabel = defaultTimeForIndex(idx)
            )
        }
    }

    /**
     * 產生預設 12×7 空白課表狀態
     */
    fun defaultState(): TimetableState = TimetableState(
        periods = defaultPeriods(DEFAULT_PERIOD_COUNT),
        courses = emptyMap(),
        updatedAt = 0L,
        syncPending = false
    )

    /**
     * 產生課程格唯一定位鍵值
     */
    fun cellKey(periodIndex: Int, dayOfWeek: Int): String = "${periodIndex}_${dayOfWeek}"

    /**
     * 檢核座標是否位於合法課表範圍內（預設上限 15 列 × 週一至週五）
     */
    fun isValidCoordinate(
        periodIndex: Int,
        dayOfWeek: Int,
        periodCount: Int = MAX_PERIOD_COUNT
    ): Boolean {
        val safeCount = periodCount.coerceIn(MIN_PERIOD_COUNT, MAX_PERIOD_COUNT)
        return periodIndex in 0 until safeCount && dayOfWeek in 1..DAY_COUNT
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
     * 正規化節次清單：
     * - 保留實際儲存之列數（1～15 列），依原始索引排序後連續重新編號為 `0..size-1`
     * - 若原始清單為空，回傳預設 12 列
     */
    fun normalizePeriods(raw: List<TimetablePeriod>): List<TimetablePeriod> {
        if (raw.isEmpty()) return defaultPeriods(DEFAULT_PERIOD_COUNT)
        val sortedUnique = raw
            .filter { it.index in 0 until MAX_PERIOD_COUNT }
            .sortedBy { it.index }
            .distinctBy { it.index }
            .take(MAX_PERIOD_COUNT)
        if (sortedUnique.isEmpty()) return defaultPeriods(DEFAULT_PERIOD_COUNT)
        return sortedUnique.mapIndexed { newIdx, period ->
            period.copy(
                index = newIdx,
                periodLabel = period.periodLabel.trim().ifEmpty { "${newIdx + 1}" },
                timeLabel = period.timeLabel.trim()
            )
        }
    }

    /**
     * 新增 1 列於課表尾端（上限 [MAX_PERIOD_COUNT] = 15 列；達上限時維持原狀態不變）
     */
    fun addPeriod(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val currentPeriods = normalizePeriods(state.periods)
        if (currentPeriods.size >= MAX_PERIOD_COUNT) return state
        val newIndex = currentPeriods.size
        val newPeriod = TimetablePeriod(
            index = newIndex,
            periodLabel = "${newIndex + 1}",
            timeLabel = defaultTimeForIndex(newIndex)
        )
        return state.copy(
            periods = currentPeriods + newPeriod,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 刪除指定索引之節次列（最少保留 [MIN_PERIOD_COUNT] = 1 列）：
     * - 該列之課程一併移除
     * - 下方各列索引與其課程自動向上遞補一格，確保其他節次課程完全不錯位
     */
    fun removePeriod(
        state: TimetableState,
        periodIndex: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val currentPeriods = normalizePeriods(state.periods)
        if (currentPeriods.size <= MIN_PERIOD_COUNT || periodIndex !in currentPeriods.indices) {
            return state
        }
        val remainingPeriods = currentPeriods
            .filterNot { it.index == periodIndex }
            .mapIndexed { newIdx, period -> period.copy(index = newIdx) }

        val shiftedCourses = linkedMapOf<String, TimetableCourse>()
        state.courses.values.forEach { course ->
            when {
                course.periodIndex < periodIndex -> {
                    shiftedCourses[course.key] = course
                }
                course.periodIndex > periodIndex -> {
                    val shifted = course.copy(periodIndex = course.periodIndex - 1)
                    if (isValidCoordinate(shifted.periodIndex, shifted.dayOfWeek, remainingPeriods.size)) {
                        shiftedCourses[shifted.key] = shifted
                    }
                }
                // course.periodIndex == periodIndex：隨該列移除
            }
        }

        return state.copy(
            periods = remainingPeriods,
            courses = shiftedCourses,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 刪除課表最末列（最少保留 1 列）
     */
    fun removeLastPeriod(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val currentPeriods = normalizePeriods(state.periods)
        return removePeriod(state, currentPeriods.lastIndex, nowMillis)
    }

    /**
     * 統計指定節次列上目前已排入的課程堂數（供刪除確認提示使用）
     */
    fun countCoursesInPeriod(state: TimetableState, periodIndex: Int): Int {
        return state.courses.values.count { it.periodIndex == periodIndex }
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
        val normalized = normalizePeriods(state.periods)
        if (periodIndex !in normalized.indices) return state
        val cleanPeriod = newPeriodLabel.trim().ifEmpty { "${periodIndex + 1}" }
        val cleanTime = newTimeLabel.trim()
        val updatedPeriods = normalized.map { period ->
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
        val periodCount = normalizePeriods(state.periods).size
        require(isValidCoordinate(periodIndex, dayOfWeek, periodCount)) {
            "無效的課表座標（節次=$periodIndex, 星期=$dayOfWeek, 總列數=$periodCount）"
        }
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
     * 找出與指定課程屬於「同一門課」的所有已排節次：
     * - 若具 `groupId`，以相同 `groupId` 精準匹配
     * - 若為舊版未設 `groupId` 之資料，改以相同（課程名稱、地點、備註、顏色）自動歸納
     */
    fun findRelatedSlots(
        state: TimetableState,
        anchorCourse: TimetableCourse
    ): Set<TimetableSlot> {
        val periodCount = normalizePeriods(state.periods).size
        val matched = state.courses.values
            .filter { candidate ->
                isValidCoordinate(candidate.periodIndex, candidate.dayOfWeek, periodCount) &&
                    if (anchorCourse.groupId.isNotBlank()) {
                        candidate.groupId == anchorCourse.groupId
                    } else {
                        candidate.groupId.isBlank() &&
                            candidate.courseName == anchorCourse.courseName &&
                            candidate.location == anchorCourse.location &&
                            candidate.note == anchorCourse.note &&
                            candidate.color == anchorCourse.color
                    }
            }
            .map { it.slot }
            .toMutableSet()
        if (isValidCoordinate(anchorCourse.periodIndex, anchorCourse.dayOfWeek, periodCount)) {
            matched.add(anchorCourse.slot)
        }
        return matched
    }

    /**
     * 檢查使用者勾選的節次集合中，哪些格子目前已有「其他不同課程」（將被覆蓋）
     */
    fun findConflictingCourses(
        state: TimetableState,
        selectedSlots: Set<TimetableSlot>,
        excludedSlots: Set<TimetableSlot> = emptySet()
    ): List<TimetableCourse> {
        return selectedSlots
            .asSequence()
            .filter { it !in excludedSlots }
            .mapNotNull { slot -> state.getCourse(slot.periodIndex, slot.dayOfWeek) }
            .sortedWith(compareBy<TimetableCourse> { it.dayOfWeek }.thenBy { it.periodIndex })
            .toList()
    }

    /**
     * 一門課一次儲存至多個節次（支援同日與跨星期多選、編輯增減節次及群組識別綁定）：
     * - 至少須選取 1 節課，且課程名稱不得為空白
     * - 自動移除 `originalSlots - selectedSlots`（編輯時取消勾選之原節次）
     * - 為本次選取的所有節次賦予統一 `groupId`
     */
    fun upsertCourseSlots(
        state: TimetableState,
        selectedSlots: Set<TimetableSlot>,
        originalSlots: Set<TimetableSlot> = emptySet(),
        courseName: String,
        location: String = "",
        note: String = "",
        color: Long = DEFAULT_COURSE_COLOR,
        groupId: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val periodCount = normalizePeriods(state.periods).size
        val validSelected = selectedSlots.filter {
            isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount)
        }
        require(validSelected.isNotEmpty()) { "請至少選擇一節上課時段" }
        val validName = requireValidCourseName(courseName)
        val cleanLocation = location.trim()
        val cleanNote = note.trim()
        val resolvedGroupId = groupId.trim().ifEmpty { UUID.randomUUID().toString() }

        val updatedCourses = state.courses.toMutableMap()
        // 移除本次編輯中取消勾選的原本同門課節次
        originalSlots.forEach { slot ->
            if (slot !in validSelected) {
                updatedCourses.remove(slot.key)
            }
        }
        // 寫入本次選取的全部節次
        validSelected.forEach { slot ->
            val course = TimetableCourse(
                periodIndex = slot.periodIndex,
                dayOfWeek = slot.dayOfWeek,
                courseName = validName,
                location = cleanLocation,
                note = cleanNote,
                color = color,
                groupId = resolvedGroupId
            )
            updatedCourses[course.key] = course
        }

        return state.copy(
            courses = updatedCourses,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 一次清除多個指定節次的課程（供單格清除或整門多節課批次清除使用）
     */
    fun removeCourseSlots(
        state: TimetableState,
        slots: Set<TimetableSlot>,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        if (slots.isEmpty()) return state
        val keysToRemove = slots.map { it.key }.toSet()
        val remaining = state.courses.filterKeys { it !in keysToRemove }
        if (remaining.size == state.courses.size) return state
        return state.copy(
            courses = remaining,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 將已選節次集合格式化為精簡可讀摘要（例如「週一 1、2 節 · 週三 3 節」）
     */
    fun formatSelectedSlotsSummary(
        periods: List<TimetablePeriod>,
        slots: Set<TimetableSlot>
    ): String {
        if (slots.isEmpty()) return "尚未選擇節次"
        val periodLabelByIndex = periods.associate { it.index to it.periodLabel }
        return slots
            .groupBy { it.dayOfWeek }
            .toSortedMap()
            .entries
            .joinToString(" · ") { (day, daySlots) ->
                val labels = daySlots
                    .sortedBy { it.periodIndex }
                    .map { periodLabelByIndex[it.periodIndex] ?: "${it.periodIndex + 1}" }
                    .joinToString("、")
                "${weekdayShortLabel(day)} $labels 節"
            }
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
        val periodCount = normalizePeriods(state.periods).size
        if (!isValidCoordinate(periodIndex, dayOfWeek, periodCount)) return state
        val key = cellKey(periodIndex, dayOfWeek)
        if (key !in state.courses) return state
        return state.copy(
            courses = state.courses - key,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 清空所有課程內容（保留使用者自訂的節數名稱、時間與列數）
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
     * 將目前所有列的節數與時間恢復為預設值（保留目前列數與所有既有課程）
     */
    fun resetPeriodsToDefault(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val currentCount = normalizePeriods(state.periods).size
        return state.copy(
            periods = defaultPeriods(currentCount),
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

    /**
     * 依星期索引（1..5）取得精簡中文名稱（週一..週五）
     */
    fun weekdayShortLabel(dayOfWeek: Int): String {
        return WEEKDAY_SHORT_LABELS.getOrElse(dayOfWeek - 1) { "週一" }
    }
}

/**
 * 課表 R8 安全顯式 JSON／雲端 Payload 編解碼器（支援 1～15 列動態課表）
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
        val periodCount = normalizedPeriods.size
        val sortedCourses = courses.values
            .filter {
                TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount) &&
                    it.courseName.isNotBlank()
            }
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
                if (course.groupId.isNotBlank()) {
                    writer.name("groupId").value(course.groupId)
                }
                writer.endObject()
            }
            writer.endArray()
            writer.endObject()
        }
        return buffer.readUtf8()
    }

    /**
     * 從 JSON 字串還原課表節次與課程資料；格式異常或空白時安全回傳預設 12 列空課表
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
            val normalizedPeriods = TimetableLogic.normalizePeriods(parsedPeriods)
            val validCourses = parsedCourses.filterValues { course ->
                TimetableLogic.isValidCoordinate(course.periodIndex, course.dayOfWeek, normalizedPeriods.size)
            }
            normalizedPeriods to validCourses
        } catch (_: Exception) {
            TimetableLogic.defaultPeriods() to emptyMap()
        }
    }

    /**
     * 轉換為 Google 雲端硬碟同步 Payload Map
     */
    fun toCloudPayload(state: TimetableState): Map<String, Any?> {
        val normalizedPeriods = TimetableLogic.normalizePeriods(state.periods)
        val periodCount = normalizedPeriods.size
        val sortedCourses = state.courses.values
            .filter {
                TimetableLogic.isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount) &&
                    it.courseName.isNotBlank()
            }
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
                    "color" to course.color,
                    "groupId" to course.groupId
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
            if (idx !in 0 until TimetableLogic.MAX_PERIOD_COUNT) return@forEach
            val periodLabel = (map["periodLabel"] as? String)?.trim().orEmpty().ifEmpty { "${idx + 1}" }
            val timeLabel = (map["timeLabel"] as? String)?.trim().orEmpty()
            parsedPeriods.add(TimetablePeriod(index = idx, periodLabel = periodLabel, timeLabel = timeLabel))
        }

        val normalizedPeriods = TimetableLogic.normalizePeriods(parsedPeriods)
        val periodCount = normalizedPeriods.size
        val parsedCourses = linkedMapOf<String, TimetableCourse>()
        (payload["courses"] as? Iterable<*>)?.forEach { entry ->
            val map = entry as? Map<*, *> ?: return@forEach
            val periodIndex = (map["periodIndex"] as? Number)?.toInt() ?: return@forEach
            val dayOfWeek = (map["dayOfWeek"] as? Number)?.toInt() ?: return@forEach
            if (!TimetableLogic.isValidCoordinate(periodIndex, dayOfWeek, periodCount)) return@forEach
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

        return normalizedPeriods to parsedCourses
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
            if (TimetableLogic.isValidCoordinate(pIdx, dIdx, TimetableLogic.MAX_PERIOD_COUNT) && cleanName.isNotEmpty()) {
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
}
