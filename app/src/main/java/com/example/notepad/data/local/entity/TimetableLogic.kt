package com.example.notepad.data.local.entity

import java.util.Calendar
import java.util.UUID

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
