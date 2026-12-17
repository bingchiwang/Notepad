package com.example.notepad.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.notepad.data.local.entity.TimetableCodec
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetablePeriod
import com.example.notepad.data.local.entity.TimetableSemester
import com.example.notepad.data.local.entity.TimetableSlot
import com.example.notepad.data.local.entity.TimetableState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.timetableDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "timetable_preferences"
)

/**
 * 多學期課表 DataStore 本機優先持久化管理（支援多學期切換、1～15 列動態增減、多節課程與雲端同步狀態追蹤）
 */
class TimetablePreferences(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.timetableDataStore)

    companion object {
        private val KEY_TIMETABLE_JSON = stringPreferencesKey("timetable_json")
        private val KEY_TIMETABLE_UPDATED_AT = longPreferencesKey("timetable_updated_at")
        private val KEY_TIMETABLE_SYNC_PENDING = booleanPreferencesKey("timetable_sync_pending")
        private val KEY_TIME_COLUMN_COLLAPSED = booleanPreferencesKey("timetable_time_column_collapsed")
    }

    /**
     * 響應式取得完整多學期課表狀態
     */
    val timetableFlow: Flow<TimetableState> = dataStore.data.map { preferences ->
        val decoded = TimetableCodec.decodeStateFromJson(preferences[KEY_TIMETABLE_JSON])
        decoded.copy(
            updatedAt = preferences[KEY_TIMETABLE_UPDATED_AT] ?: 0L,
            syncPending = preferences[KEY_TIMETABLE_SYNC_PENDING] ?: false
        )
    }

    /**
     * 觀察待同步筆數（0 或 1），供雲端同步待上傳計數整合
     */
    val pendingCountFlow: Flow<Int> = timetableFlow.map { state ->
        if (state.syncPending) 1 else 0
    }

    /**
     * 觀察課表畫面「時間」欄是否處於折疊狀態（純本機檢視偏好，預設展開且不觸發雲端同步）
     */
    val isTimeColumnCollapsedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[KEY_TIME_COLUMN_COLLAPSED] ?: false
    }

    /**
     * 儲存課表畫面「時間」欄折疊狀態（不影響雲端待同步旗標）
     */
    suspend fun setTimeColumnCollapsed(collapsed: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_TIME_COLUMN_COLLAPSED] = collapsed
        }
    }

    /**
     * 單次讀取課表「時間」欄折疊狀態（供桌面課表小工具同步整週欄寬使用）
     */
    suspend fun getTimeColumnCollapsedOnce(): Boolean {
        return isTimeColumnCollapsedFlow.first()
    }

    /**
     * 單次讀取目前多學期課表狀態
     */
    suspend fun getTimetableOnce(): TimetableState {
        return timetableFlow.first()
    }

    /**
     * 新增一個學期課表並切換至該學期（不刪除既有學期資料）
     * @return 新建立之 [TimetableSemester]
     */
    suspend fun addSemester(
        name: String,
        copyPeriodsFromActive: Boolean = true,
        updatedAt: Long = System.currentTimeMillis()
    ): TimetableSemester {
        lateinit var created: TimetableSemester
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.addSemester(
                state = current,
                rawName = name,
                copyPeriodsFromActive = copyPeriodsFromActive,
                nowMillis = updatedAt
            )
            created = next.activeSemester
            next
        }
        return created
    }

    /**
     * 切換目前顯示的學期
     */
    suspend fun selectSemester(
        semesterId: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.selectSemester(
                state = current,
                semesterId = semesterId,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 重新命名指定學期
     */
    suspend fun renameSemester(
        semesterId: String,
        newName: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.renameSemester(
                state = current,
                semesterId = semesterId,
                newRawName = newName,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 刪除指定學期（至少保留 1 個學期）
     * @return 是否成功刪除
     */
    suspend fun deleteSemester(
        semesterId: String,
        updatedAt: Long = System.currentTimeMillis()
    ): Boolean {
        var deleted = false
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.deleteSemester(
                state = current,
                semesterId = semesterId,
                nowMillis = updatedAt
            )
            deleted = next.semesters.size < current.semesters.size
            next
        }
        return deleted
    }

    /**
     * 切換目前學期是否顯示週六／週日欄位（關閉時保留既有週末課程）
     */
    suspend fun setIncludeWeekend(
        includeWeekend: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.setIncludeWeekend(
                state = current,
                includeWeekend = includeWeekend,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 在目前學期尾端新增 1 列（上限 15 列）
     */
    suspend fun addPeriod(updatedAt: Long = System.currentTimeMillis()): Boolean {
        var added = false
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.addPeriod(current, nowMillis = updatedAt)
            added = next.periods.size > current.periods.size
            next
        }
        return added
    }

    /**
     * 在目前學期指定索引插入 1 列（`0..periods.size`，上限 15 列；下方列與課程自動下移一格）
     */
    suspend fun insertPeriod(
        insertIndex: Int,
        periodLabel: String? = null,
        timeLabel: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    ): Boolean {
        var inserted = false
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.insertPeriod(
                state = current,
                insertIndex = insertIndex,
                periodLabel = periodLabel,
                timeLabel = timeLabel,
                nowMillis = updatedAt
            )
            inserted = next.periods.size > current.periods.size
            next
        }
        return inserted
    }

    /**
     * 刪除目前學期指定索引的課表列（最少保留 1 列，下方列與課程自動遞補）
     */
    suspend fun removePeriod(
        periodIndex: Int,
        updatedAt: Long = System.currentTimeMillis()
    ): Boolean {
        var removed = false
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.removePeriod(current, periodIndex = periodIndex, nowMillis = updatedAt)
            removed = next.periods.size < current.periods.size
            next
        }
        return removed
    }

    /**
     * 刪除目前學期最末列（最少保留 1 列）
     */
    suspend fun removeLastPeriod(updatedAt: Long = System.currentTimeMillis()): Boolean {
        var removed = false
        mutateState(updatedAt) { current ->
            val next = TimetableLogic.removeLastPeriod(current, nowMillis = updatedAt)
            removed = next.periods.size < current.periods.size
            next
        }
        return removed
    }

    /**
     * 更新目前學期單一節次的節數名稱與時間
     */
    suspend fun updatePeriod(
        periodIndex: Int,
        periodLabel: String,
        timeLabel: String,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.updatePeriod(
                state = current,
                periodIndex = periodIndex,
                newPeriodLabel = periodLabel,
                newTimeLabel = timeLabel,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 新增或更新目前學期指定（節次, 星期）單一課程格
     */
    suspend fun upsertCourse(
        periodIndex: Int,
        dayOfWeek: Int,
        courseName: String,
        location: String = "",
        note: String = "",
        color: Long = TimetableLogic.DEFAULT_COURSE_COLOR,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.upsertCourse(
                state = current,
                periodIndex = periodIndex,
                dayOfWeek = dayOfWeek,
                courseName = courseName,
                location = location,
                note = note,
                color = color,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 於目前學期一次新增或更新一門課的多個上課節次（支援同日與跨星期多選、編輯同步調整節次與群組綁定）
     */
    suspend fun upsertCourseSlots(
        selectedSlots: Set<TimetableSlot>,
        originalSlots: Set<TimetableSlot> = emptySet(),
        courseName: String,
        location: String = "",
        note: String = "",
        color: Long = TimetableLogic.DEFAULT_COURSE_COLOR,
        groupId: String = "",
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.upsertCourseSlots(
                state = current,
                selectedSlots = selectedSlots,
                originalSlots = originalSlots,
                courseName = courseName,
                location = location,
                note = note,
                color = color,
                groupId = groupId,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 於目前學期一次清除多個指定節次的課程（供單格或整門多節課清除使用）
     */
    suspend fun removeCourseSlots(
        slots: Set<TimetableSlot>,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.removeCourseSlots(
                state = current,
                slots = slots,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 清除目前學期單一課程格內容
     */
    suspend fun removeCourse(
        periodIndex: Int,
        dayOfWeek: Int,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        mutateState(updatedAt) { current ->
            TimetableLogic.removeCourse(
                state = current,
                periodIndex = periodIndex,
                dayOfWeek = dayOfWeek,
                nowMillis = updatedAt
            )
        }
    }

    /**
     * 清空目前學期全部課程（保留其他學期及本學期自訂節次與時間）
     */
    suspend fun clearAllCourses(updatedAt: Long = System.currentTimeMillis()) {
        mutateState(updatedAt) { current ->
            TimetableLogic.clearAllCourses(current, nowMillis = updatedAt)
        }
    }

    /**
     * 重設目前學期所有列之節數與時間為預設值（保留既有課程與其他學期）
     */
    suspend fun resetPeriodsToDefault(updatedAt: Long = System.currentTimeMillis()) {
        mutateState(updatedAt) { current ->
            TimetableLogic.resetPeriodsToDefault(current, nowMillis = updatedAt)
        }
    }

    /**
     * 套用來自 Google 雲端硬碟或本機備份之完整多學期課表快照
     */
    suspend fun applyRemoteTimetableState(
        remoteState: TimetableState,
        remoteUpdatedAt: Long,
        syncPending: Boolean = false
    ) {
        val normalized = TimetableLogic.normalizeState(remoteState)
        val encoded = TimetableCodec.encodeStateToJson(normalized)
        dataStore.edit { preferences ->
            preferences[KEY_TIMETABLE_JSON] = encoded
            preferences[KEY_TIMETABLE_UPDATED_AT] = remoteUpdatedAt
            preferences[KEY_TIMETABLE_SYNC_PENDING] = syncPending
        }
    }

    /**
     * 向下相容單學期遠端還原
     */
    suspend fun applyRemoteTimetable(
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>,
        remoteUpdatedAt: Long
    ) {
        val single = TimetableLogic.defaultSemester(periods = periods, courses = courses)
        applyRemoteTimetableState(
            remoteState = TimetableState(semesters = listOf(single), activeSemesterId = single.id),
            remoteUpdatedAt = remoteUpdatedAt
        )
    }

    /**
     * 標記本機課表已成功上傳同步至雲端
     */
    suspend fun markSynced(updatedAt: Long? = null) {
        dataStore.edit { preferences ->
            if (updatedAt != null) {
                preferences[KEY_TIMETABLE_UPDATED_AT] = updatedAt
            }
            preferences[KEY_TIMETABLE_SYNC_PENDING] = false
        }
    }

    private suspend fun mutateState(
        updatedAt: Long,
        transform: (TimetableState) -> TimetableState
    ) {
        dataStore.edit { preferences ->
            val decoded = TimetableCodec.decodeStateFromJson(preferences[KEY_TIMETABLE_JSON])
            val current = decoded.copy(
                updatedAt = preferences[KEY_TIMETABLE_UPDATED_AT] ?: 0L,
                syncPending = preferences[KEY_TIMETABLE_SYNC_PENDING] ?: false
            )
            val next = transform(current)
            if (next == current) return@edit
            preferences[KEY_TIMETABLE_JSON] = TimetableCodec.encodeStateToJson(next)
            preferences[KEY_TIMETABLE_UPDATED_AT] = if (next.updatedAt > 0L) next.updatedAt else updatedAt
            preferences[KEY_TIMETABLE_SYNC_PENDING] = true
        }
    }
}
