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
 * 單一學期課表資料（包含該學期獨立之名稱、1～15 列節次時間與週一至週五課程）
 */
data class TimetableSemester(
    val id: String = UUID.randomUUID().toString(),
    val name: String = TimetableLogic.DEFAULT_SEMESTER_NAME,
    val periods: List<TimetablePeriod> = TimetableLogic.defaultPeriods(),
    val courses: Map<String, TimetableCourse> = emptyMap(),
    val createdAt: Long = 0L,
    val includeWeekend: Boolean = false
) {
    /** 本學期實際顯示之天數（5 = 週一至週五，7 = 含週六、週日） */
    val dayCount: Int
        get() = if (includeWeekend) TimetableLogic.MAX_DAY_COUNT else TimetableLogic.DAY_COUNT
}

/**
 * 支援多學期切換與動態列數（1～15 列 × 7 欄）之每週課表完整狀態
 *
 * 保留 [periods]、[courses] 與 [getCourse] 存取目前作用中學期，確保小工具與既有呼叫端無縫相容。
 */
data class TimetableState(
    val semesters: List<TimetableSemester> = listOf(TimetableLogic.defaultSemester()),
    val activeSemesterId: String = TimetableLogic.DEFAULT_SEMESTER_ID,
    val updatedAt: Long = 0L,
    val syncPending: Boolean = false
) {
    /** 目前選取顯示中的學期課表 */
    val activeSemester: TimetableSemester
        get() = semesters.firstOrNull { it.id == activeSemesterId }
            ?: semesters.firstOrNull()
            ?: TimetableLogic.defaultSemester()

    /** 目前學期之 1～15 列節次與時間清單 */
    val periods: List<TimetablePeriod>
        get() = activeSemester.periods

    /** 目前學期是否顯示週六／週日欄位 */
    val includeWeekend: Boolean
        get() = activeSemester.includeWeekend

    /** 目前學期顯示天數（5 或 7） */
    val dayCount: Int
        get() = activeSemester.dayCount

    /** 目前學期之週一至週日課程對應表（含隱藏中的週末課程，避免切換開關誤刪） */
    val courses: Map<String, TimetableCourse>
        get() = activeSemester.courses

    /** 目前學期實際可見之課程（依 [includeWeekend] 過濾 1..5 或 1..7） */
    val visibleCourses: Map<String, TimetableCourse>
        get() = if (includeWeekend) {
            activeSemester.courses
        } else {
            activeSemester.courses.filterValues { it.dayOfWeek in 1..TimetableLogic.DAY_COUNT }
        }

    /**
     * 取得目前學期指定節次與星期的課程內容（無課程時回傳 null）
     */
    fun getCourse(periodIndex: Int, dayOfWeek: Int): TimetableCourse? {
        return activeSemester.courses[TimetableLogic.cellKey(periodIndex, dayOfWeek)]
    }
}

/**
 * 每週課表純業務邏輯（多學期管理、1～15 列動態增減、多節課程管理、時間分行與今日星期計算）
 */
object TimetableLogic {

    /** 預設第一學期固定識別碼（供既有單學期資料無損遷移） */
    const val DEFAULT_SEMESTER_ID = "default_semester"

    /** 預設第一學期顯示名稱 */
    const val DEFAULT_SEMESTER_NAME = "第 1 學期"

    /** 最少保留 1 列 */
    const val MIN_PERIOD_COUNT = 1

    /** 預設 12 列（向下相容既有 12×7 課表） */
    const val DEFAULT_PERIOD_COUNT = 12

    /** 最多可擴增至 15 列 */
    const val MAX_PERIOD_COUNT = 15

    /** 向下相容常數別名（預設節數 12） */
    const val PERIOD_COUNT = DEFAULT_PERIOD_COUNT

    /** 預設星期一至星期五 5 欄（加上節數與時間共 7 欄） */
    const val DAY_COUNT = 5

    /** 開啟週末後最多 7 欄（星期一至星期日） */
    const val MAX_DAY_COUNT = 7

    /** 課程預設色（經典藍） */
    const val DEFAULT_COURSE_COLOR = 0xFF2196F3L

    val WEEKDAY_SHORT_LABELS: List<String> = listOf("週一", "週二", "週三", "週四", "週五")
    val WEEKDAY_SINGLE_CHAR_LABELS: List<String> = listOf("一", "二", "三", "四", "五")
    val WEEKDAY_FULL_LABELS: List<String> = listOf("星期一", "星期二", "星期三", "星期四", "星期五")

    val ALL_DAY_SHORT_LABELS: List<String> = WEEKDAY_SHORT_LABELS + listOf("週六", "週日")
    val ALL_DAY_SINGLE_CHAR_LABELS: List<String> = WEEKDAY_SINGLE_CHAR_LABELS + listOf("六", "日")
    val ALL_DAY_FULL_LABELS: List<String> = WEEKDAY_FULL_LABELS + listOf("星期六", "星期日")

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
     * 產生預設單一學期課表
     */
    fun defaultSemester(
        id: String = DEFAULT_SEMESTER_ID,
        name: String = DEFAULT_SEMESTER_NAME,
        periods: List<TimetablePeriod> = defaultPeriods(DEFAULT_PERIOD_COUNT),
        courses: Map<String, TimetableCourse> = emptyMap(),
        createdAt: Long = 0L,
        includeWeekend: Boolean = false
    ): TimetableSemester {
        val normalized = normalizePeriods(periods)
        val validCourses = courses.filterValues { course ->
            isValidCoordinate(course.periodIndex, course.dayOfWeek, normalized.size, includeWeekend = true)
        }
        return TimetableSemester(
            id = id.trim().ifEmpty { DEFAULT_SEMESTER_ID },
            name = name.trim().ifEmpty { DEFAULT_SEMESTER_NAME },
            periods = normalized,
            courses = validCourses,
            createdAt = createdAt,
            includeWeekend = includeWeekend
        )
    }

    /**
     * 產生預設空白課表狀態（內含「第 1 學期」12×7 空白課表）
     */
    fun defaultState(): TimetableState {
        val initialSemester = defaultSemester()
        return TimetableState(
            semesters = listOf(initialSemester),
            activeSemesterId = initialSemester.id,
            updatedAt = 0L,
            syncPending = false
        )
    }

    /**
     * 正規化多學期狀態，確保至少包含 1 個學期且 `activeSemesterId` 有效
     */
    fun normalizeState(state: TimetableState): TimetableState {
        val cleanSemesters = state.semesters
            .distinctBy { it.id }
            .map { semester ->
                defaultSemester(
                    id = semester.id,
                    name = semester.name,
                    periods = semester.periods,
                    courses = semester.courses,
                    createdAt = semester.createdAt,
                    includeWeekend = semester.includeWeekend
                )
            }
            .ifEmpty { listOf(defaultSemester()) }

        val validActiveId = if (cleanSemesters.any { it.id == state.activeSemesterId }) {
            state.activeSemesterId
        } else {
            cleanSemesters.first().id
        }
        return state.copy(
            semesters = cleanSemesters,
            activeSemesterId = validActiveId
        )
    }

    /**
     * 產生新學期預設建議名稱（避免與現有學期重名，例如「第 2 學期」、「第 3 學期」）
     */
    fun suggestNextSemesterName(existingSemesters: List<TimetableSemester>): String {
        val existingNames = existingSemesters.map { it.name.trim().lowercase() }.toSet()
        var seq = existingSemesters.size + 1
        while ("第 $seq 學期".lowercase() in existingNames) {
            seq += 1
        }
        return "第 $seq 學期"
    }

    /**
     * 檢核學期名稱不可為空白且不得與其他學期重複（忽略大小寫與前後空白）
     */
    fun requireValidSemesterName(
        rawName: String,
        existingSemesters: List<TimetableSemester>,
        excludeSemesterId: String? = null
    ): String {
        val trimmed = rawName.trim()
        require(trimmed.isNotEmpty()) { "學期名稱不得為空白" }
        val duplicated = existingSemesters.any { semester ->
            semester.id != excludeSemesterId &&
                semester.name.trim().equals(trimmed, ignoreCase = true)
        }
        require(!duplicated) { "學期名稱「$trimmed」已存在，請使用其他名稱" }
        return trimmed
    }

    /**
     * 新增一個學期課表並自動切換至該新學期（完整保留既有所有學期資料）
     *
     * @param copyPeriodsFromActive true 時沿用目前學期之列數、節數名稱與時間（課程維持空白），false 使用預設 12 節
     */
    fun addSemester(
        state: TimetableState,
        rawName: String,
        copyPeriodsFromActive: Boolean = true,
        newId: String = UUID.randomUUID().toString(),
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val normalized = normalizeState(state)
        val validName = requireValidSemesterName(rawName, normalized.semesters)
        val initialPeriods = if (copyPeriodsFromActive) {
            normalizePeriods(normalized.activeSemester.periods)
        } else {
            defaultPeriods(DEFAULT_PERIOD_COUNT)
        }
        val created = TimetableSemester(
            id = newId.trim().ifEmpty { UUID.randomUUID().toString() },
            name = validName,
            periods = initialPeriods,
            courses = emptyMap(),
            createdAt = nowMillis,
            includeWeekend = if (copyPeriodsFromActive) normalized.activeSemester.includeWeekend else false
        )
        return normalized.copy(
            semesters = normalized.semesters + created,
            activeSemesterId = created.id,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 切換目前檢視／編輯中的學期
     */
    fun selectSemester(
        state: TimetableState,
        semesterId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val normalized = normalizeState(state)
        if (normalized.activeSemesterId == semesterId) return normalized
        if (normalized.semesters.none { it.id == semesterId }) return normalized
        return normalized.copy(
            activeSemesterId = semesterId,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 重新命名指定學期課表
     */
    fun renameSemester(
        state: TimetableState,
        semesterId: String,
        newRawName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val normalized = normalizeState(state)
        if (normalized.semesters.none { it.id == semesterId }) return normalized
        val validName = requireValidSemesterName(
            rawName = newRawName,
            existingSemesters = normalized.semesters,
            excludeSemesterId = semesterId
        )
        val updatedList = normalized.semesters.map { semester ->
            if (semester.id == semesterId) semester.copy(name = validName) else semester
        }
        return normalized.copy(
            semesters = updatedList,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 刪除指定學期課表（至少需保留 1 個學期；若刪除目前學期則自動切換至相鄰學期）
     */
    fun deleteSemester(
        state: TimetableState,
        semesterId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val normalized = normalizeState(state)
        if (normalized.semesters.size <= 1) return normalized
        val removeIndex = normalized.semesters.indexOfFirst { it.id == semesterId }
        if (removeIndex < 0) return normalized

        val remaining = normalized.semesters.filterNot { it.id == semesterId }
        val nextActiveId = if (normalized.activeSemesterId == semesterId) {
            val fallbackIndex = removeIndex.coerceAtMost(remaining.lastIndex)
            remaining[fallbackIndex].id
        } else {
            normalized.activeSemesterId
        }
        return normalized.copy(
            semesters = remaining,
            activeSemesterId = nextActiveId,
            updatedAt = nowMillis,
            syncPending = true
        )
    }

    /**
     * 切換目前學期是否顯示週六／週日欄位（關閉時保留既有的週末課程資料，重新開啟即可還原顯示）
     */
    fun setIncludeWeekend(
        state: TimetableState,
        includeWeekend: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            if (active.includeWeekend == includeWeekend) active else active.copy(includeWeekend = includeWeekend)
        }
    }

    /**
     * 產生課程格唯一定位鍵值
     */
    fun cellKey(periodIndex: Int, dayOfWeek: Int): String = "${periodIndex}_${dayOfWeek}"

    /**
     * 檢核座標是否位於合法課表範圍內（預設上限 15 列 × 週一至週五；`includeWeekend = true` 開放週六／週日 `1..7`）
     */
    fun isValidCoordinate(
        periodIndex: Int,
        dayOfWeek: Int,
        periodCount: Int = MAX_PERIOD_COUNT,
        includeWeekend: Boolean = false
    ): Boolean {
        val safeCount = periodCount.coerceIn(MIN_PERIOD_COUNT, MAX_PERIOD_COUNT)
        val maxDay = if (includeWeekend) MAX_DAY_COUNT else DAY_COUNT
        return periodIndex in 0 until safeCount && dayOfWeek in 1..maxDay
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
     * 在目前學期尾端新增 1 列（上限 [MAX_PERIOD_COUNT] = 15 列；達上限時維持原狀態不變）
     */
    fun addPeriod(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return insertPeriod(
            state = state,
            insertIndex = normalizePeriods(state.periods).size,
            nowMillis = nowMillis
        )
    }

    /**
     * 在目前學期指定位置插入 1 列（`insertIndex` 範圍 `0..periods.size`，上限 [MAX_PERIOD_COUNT] = 15 列）：
     * - 與 [removePeriod] 對稱：保留既有各列之自訂節數名稱與時間，僅重新編號索引
     * - 插入點（含）以下之既有課程自動下移一格，並保留 `groupId` 多節群組關聯
     * - 尾端新增預設帶入序號與 [defaultTimeForIndex]；列間或最上方插入預設優先採用未重複序號（若重複則標為「新增」）且時間留空待填，避免重複誤觸提醒
     */
    fun insertPeriod(
        state: TimetableState,
        insertIndex: Int,
        periodLabel: String? = null,
        timeLabel: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            val currentPeriods = normalizePeriods(active.periods)
            if (currentPeriods.size >= MAX_PERIOD_COUNT || insertIndex !in 0..currentPeriods.size) {
                return@updateActiveSemester active
            }
            val isAppending = insertIndex == currentPeriods.size
            val cleanLabel = periodLabel?.trim().orEmpty().ifEmpty {
                val candidate = "${insertIndex + 1}"
                if (isAppending || currentPeriods.none { it.periodLabel == candidate }) {
                    candidate
                } else {
                    "新增"
                }
            }
            val cleanTime = (timeLabel ?: if (isAppending) defaultTimeForIndex(insertIndex) else "").trim()
            val inserted = TimetablePeriod(
                index = insertIndex,
                periodLabel = cleanLabel,
                timeLabel = cleanTime
            )
            val updatedPeriods = buildList(currentPeriods.size + 1) {
                addAll(currentPeriods.subList(0, insertIndex))
                add(inserted)
                addAll(currentPeriods.subList(insertIndex, currentPeriods.size))
            }.mapIndexed { newIdx, period -> period.copy(index = newIdx) }

            val shiftedCourses = linkedMapOf<String, TimetableCourse>()
            active.courses.values.forEach { course ->
                val target = if (course.periodIndex >= insertIndex) {
                    course.copy(periodIndex = course.periodIndex + 1)
                } else {
                    course
                }
                if (isValidCoordinate(target.periodIndex, target.dayOfWeek, updatedPeriods.size, includeWeekend = true)) {
                    shiftedCourses[target.key] = target
                }
            }
            active.copy(periods = updatedPeriods, courses = shiftedCourses)
        }
    }

    /**
     * 刪除目前學期指定索引之節次列（最少保留 [MIN_PERIOD_COUNT] = 1 列）：
     * - 該列之課程一併移除
     * - 下方各列索引與其課程自動向上遞補一格，確保其他節次課程完全不錯位
     */
    fun removePeriod(
        state: TimetableState,
        periodIndex: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            val currentPeriods = normalizePeriods(active.periods)
            if (currentPeriods.size <= MIN_PERIOD_COUNT || periodIndex !in currentPeriods.indices) {
                return@updateActiveSemester active
            }
            val remainingPeriods = currentPeriods
                .filterNot { it.index == periodIndex }
                .mapIndexed { newIdx, period -> period.copy(index = newIdx) }

            val shiftedCourses = linkedMapOf<String, TimetableCourse>()
            active.courses.values.forEach { course ->
                when {
                    course.periodIndex < periodIndex -> {
                        shiftedCourses[course.key] = course
                    }
                    course.periodIndex > periodIndex -> {
                        val shifted = course.copy(periodIndex = course.periodIndex - 1)
                        if (isValidCoordinate(shifted.periodIndex, shifted.dayOfWeek, remainingPeriods.size, includeWeekend = true)) {
                            shiftedCourses[shifted.key] = shifted
                        }
                    }
                }
            }
            active.copy(periods = remainingPeriods, courses = shiftedCourses)
        }
    }

    /**
     * 刪除目前學期課表最末列（最少保留 1 列）
     */
    fun removeLastPeriod(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        val currentPeriods = normalizePeriods(state.periods)
        return removePeriod(state, currentPeriods.lastIndex, nowMillis)
    }

    /**
     * 統計目前學期指定節次列上已排入的課程堂數（供刪除確認提示使用）
     */
    fun countCoursesInPeriod(state: TimetableState, periodIndex: Int): Int {
        return state.courses.values.count { it.periodIndex == periodIndex }
    }

    /**
     * 更新目前學期指定列的節數與時間文字（允許使用者自由修改）
     */
    fun updatePeriod(
        state: TimetableState,
        periodIndex: Int,
        newPeriodLabel: String,
        newTimeLabel: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            val normalized = normalizePeriods(active.periods)
            if (periodIndex !in normalized.indices) return@updateActiveSemester active
            val cleanPeriod = newPeriodLabel.trim().ifEmpty { "${periodIndex + 1}" }
            val cleanTime = newTimeLabel.trim()
            val updatedPeriods = normalized.map { period ->
                if (period.index == periodIndex) {
                    period.copy(periodLabel = cleanPeriod, timeLabel = cleanTime)
                } else {
                    period
                }
            }
            active.copy(periods = updatedPeriods)
        }
    }

    /**
     * 於目前學期新增或更新單一課程格（課程名稱不可為空白）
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
        return updateActiveSemester(state, nowMillis) { active ->
            val periodCount = normalizePeriods(active.periods).size
            require(isValidCoordinate(periodIndex, dayOfWeek, periodCount, includeWeekend = active.includeWeekend)) {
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
            active.copy(courses = active.courses + (course.key to course))
        }
    }

    /**
     * 找出目前學期中與指定課程屬於「同一門課」的所有已排節次：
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
                isValidCoordinate(candidate.periodIndex, candidate.dayOfWeek, periodCount, includeWeekend = true) &&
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
        if (isValidCoordinate(anchorCourse.periodIndex, anchorCourse.dayOfWeek, periodCount, includeWeekend = true)) {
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
     * 於目前學期將一門課一次儲存至多個節次（支援同日與跨星期多選、編輯增減節次及群組識別綁定）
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
        return updateActiveSemester(state, nowMillis) { active ->
            val periodCount = normalizePeriods(active.periods).size
            val validSelected = selectedSlots.filter {
                isValidCoordinate(it.periodIndex, it.dayOfWeek, periodCount, includeWeekend = active.includeWeekend)
            }
            require(validSelected.isNotEmpty()) { "請至少選擇一節上課時段" }
            val validName = requireValidCourseName(courseName)
            val cleanLocation = location.trim()
            val cleanNote = note.trim()
            val resolvedGroupId = groupId.trim().ifEmpty { UUID.randomUUID().toString() }

            val updatedCourses = active.courses.toMutableMap()
            originalSlots.forEach { slot ->
                if (slot !in validSelected) {
                    updatedCourses.remove(slot.key)
                }
            }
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
            active.copy(courses = updatedCourses)
        }
    }

    /**
     * 於目前學期一次清除多個指定節次的課程（供單格清除或整門多節課批次清除使用）
     */
    fun removeCourseSlots(
        state: TimetableState,
        slots: Set<TimetableSlot>,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        if (slots.isEmpty()) return state
        return updateActiveSemester(state, nowMillis) { active ->
            val keysToRemove = slots.map { it.key }.toSet()
            val remaining = active.courses.filterKeys { it !in keysToRemove }
            if (remaining.size == active.courses.size) active else active.copy(courses = remaining)
        }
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
     * 移除目前學期指定課程格的課程內容
     */
    fun removeCourse(
        state: TimetableState,
        periodIndex: Int,
        dayOfWeek: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            val periodCount = normalizePeriods(active.periods).size
            if (!isValidCoordinate(periodIndex, dayOfWeek, periodCount, includeWeekend = true)) return@updateActiveSemester active
            val key = cellKey(periodIndex, dayOfWeek)
            if (key !in active.courses) return@updateActiveSemester active
            active.copy(courses = active.courses - key)
        }
    }

    /**
     * 清空目前學期所有課程內容（保留其他學期及本學期自訂節數、時間與列數）
     */
    fun clearAllCourses(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            if (active.courses.isEmpty()) active else active.copy(courses = emptyMap())
        }
    }

    /**
     * 將目前學期所有列的節數與時間恢復為預設值（保留列數、所有既有課程與其他學期）
     */
    fun resetPeriodsToDefault(
        state: TimetableState,
        nowMillis: Long = System.currentTimeMillis()
    ): TimetableState {
        return updateActiveSemester(state, nowMillis) { active ->
            val currentCount = normalizePeriods(active.periods).size
            active.copy(periods = defaultPeriods(currentCount))
        }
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
     * 取得今日在課表中的星期索引（1 = 星期一 .. 7 = 星期日；`includeWeekend = false` 時週末回傳 null）
     */
    fun currentWeekdayIndex(
        calendar: Calendar = Calendar.getInstance(),
        includeWeekend: Boolean = false
    ): Int? {
        return when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> if (includeWeekend) 6 else null
            Calendar.SUNDAY -> if (includeWeekend) 7 else null
            else -> null
        }
    }

    /**
     * 依星期索引（1..7）取得完整中文名稱
     */
    fun weekdayFullLabel(dayOfWeek: Int): String {
        return ALL_DAY_FULL_LABELS.getOrElse(dayOfWeek - 1) { "星期一" }
    }

    /**
     * 依星期索引（1..7）取得精簡中文名稱（週一..週日）
     */
    fun weekdayShortLabel(dayOfWeek: Int): String {
        return ALL_DAY_SHORT_LABELS.getOrElse(dayOfWeek - 1) { "週一" }
    }

    private fun updateActiveSemester(
        state: TimetableState,
        nowMillis: Long,
        transform: (TimetableSemester) -> TimetableSemester
    ): TimetableState {
        val normalized = normalizeState(state)
        val active = normalized.activeSemester
        val updatedActive = transform(active)
        if (updatedActive == active) return normalized
        val updatedSemesters = normalized.semesters.map { semester ->
            if (semester.id == active.id) updatedActive else semester
        }
        return normalized.copy(
            semesters = updatedSemesters,
            updatedAt = nowMillis,
            syncPending = true
        )
    }
}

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
