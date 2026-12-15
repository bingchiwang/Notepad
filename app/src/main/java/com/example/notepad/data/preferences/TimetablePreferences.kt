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
import com.example.notepad.data.local.entity.TimetableSlot
import com.example.notepad.data.local.entity.TimetableState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.timetableDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "timetable_preferences"
)

/**
 * 12×7 課表 DataStore 本機優先持久化管理（支援自訂節次／時間、週一至週五課程與雲端同步狀態追蹤）
 */
class TimetablePreferences(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.timetableDataStore)

    companion object {
        private val KEY_TIMETABLE_JSON = stringPreferencesKey("timetable_json")
        private val KEY_TIMETABLE_UPDATED_AT = longPreferencesKey("timetable_updated_at")
        private val KEY_TIMETABLE_SYNC_PENDING = booleanPreferencesKey("timetable_sync_pending")
    }

    /**
     * 響應式取得完整 12×7 課表狀態
     */
    val timetableFlow: Flow<TimetableState> = dataStore.data.map { preferences ->
        val rawJson = preferences[KEY_TIMETABLE_JSON]
        val (periods, courses) = TimetableCodec.decodeFromJson(rawJson)
        TimetableState(
            periods = periods,
            courses = courses,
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
     * 單次讀取目前課表狀態
     */
    suspend fun getTimetableOnce(): TimetableState {
        return timetableFlow.first()
    }

    /**
     * 新增 1 列於課表尾端（上限 15 列）
     * @return 是否成功新增（已達 15 列上限時回傳 false）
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
     * 刪除指定索引的課表列（最少保留 1 列，下方列與課程自動遞補）
     * @return 是否成功刪除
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
     * 刪除最末列（最少保留 1 列）
     * @return 是否成功刪除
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
     * 更新單一節次的節數名稱與時間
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
     * 新增或更新指定（節次, 星期）課程格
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
     * 一門課一次新增或更新多個上課節次（支援同日與跨星期多選、編輯同步調整節次與群組綁定）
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
     * 一次清除多個指定節次的課程（供單格或整門多節課清除使用）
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
     * 清除單一課程格內容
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
     * 清空全部課程（保留自訂節次與時間）
     */
    suspend fun clearAllCourses(updatedAt: Long = System.currentTimeMillis()) {
        mutateState(updatedAt) { current ->
            TimetableLogic.clearAllCourses(current, nowMillis = updatedAt)
        }
    }

    /**
     * 重設全部 12 節之節數與時間為預設值（保留既有課程）
     */
    suspend fun resetPeriodsToDefault(updatedAt: Long = System.currentTimeMillis()) {
        mutateState(updatedAt) { current ->
            TimetableLogic.resetPeriodsToDefault(current, nowMillis = updatedAt)
        }
    }

    /**
     * 套用來自 Google 雲端硬碟之課表快照並清除待同步標記
     */
    suspend fun applyRemoteTimetable(
        periods: List<TimetablePeriod>,
        courses: Map<String, TimetableCourse>,
        remoteUpdatedAt: Long
    ) {
        val normalized = TimetableLogic.normalizePeriods(periods)
        val encoded = TimetableCodec.encodeToJson(normalized, courses)
        dataStore.edit { preferences ->
            preferences[KEY_TIMETABLE_JSON] = encoded
            preferences[KEY_TIMETABLE_UPDATED_AT] = remoteUpdatedAt
            preferences[KEY_TIMETABLE_SYNC_PENDING] = false
        }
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
            val (periods, courses) = TimetableCodec.decodeFromJson(preferences[KEY_TIMETABLE_JSON])
            val current = TimetableState(
                periods = periods,
                courses = courses,
                updatedAt = preferences[KEY_TIMETABLE_UPDATED_AT] ?: 0L,
                syncPending = preferences[KEY_TIMETABLE_SYNC_PENDING] ?: false
            )
            val next = transform(current)
            if (next == current) return@edit
            preferences[KEY_TIMETABLE_JSON] = TimetableCodec.encodeToJson(next.periods, next.courses)
            preferences[KEY_TIMETABLE_UPDATED_AT] = if (next.updatedAt > 0L) next.updatedAt else updatedAt
            preferences[KEY_TIMETABLE_SYNC_PENDING] = true
        }
    }
}
