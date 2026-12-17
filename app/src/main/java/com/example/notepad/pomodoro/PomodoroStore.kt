package com.example.notepad.pomodoro

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 番茄鐘計時狀態與個人化偏好之 `SharedPreferences` 同步持久化倉儲
 *
 * 採用單例鎖與 [StateFlow]，確保 `PomodoroScreen`、`PomodoroTimerService`、
 * `PomodoroAlarmReceiver` 與 `BootCompletedReceiver` 讀寫一致且無跨執行緒競態。
 */
object PomodoroStore {

    private const val PREFS_NAME = "dayflow_pomodoro_prefs"
    private const val KEY_PHASE = "phase"
    private const val KEY_STATUS = "status"
    private const val KEY_PLANNED_MINUTES = "planned_minutes"
    private const val KEY_TOTAL_MILLIS = "total_millis"
    private const val KEY_REMAINING_MILLIS = "remaining_millis"
    private const val KEY_END_AT_MILLIS = "end_at_millis"
    private const val KEY_TASK_TITLE = "task_title"
    private const val KEY_SESSION_ID = "session_id"
    private const val KEY_LAST_COMPLETED_SESSION_ID = "last_completed_session_id"
    private const val KEY_FOCUS_MINUTES = "focus_minutes"
    private const val KEY_SHORT_BREAK_MINUTES = "short_break_minutes"
    private const val KEY_LONG_BREAK_MINUTES = "long_break_minutes"
    private const val KEY_SOUND_ENABLED = "sound_enabled"
    private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
    private const val NO_END_TIME = -1L

    private val lock = Any()
    private var stateFlowInternal: MutableStateFlow<PomodoroTimerState>? = null
    private var settingsFlowInternal: MutableStateFlow<PomodoroSettings>? = null

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun stateFlow(context: Context): StateFlow<PomodoroTimerState> {
        synchronized(lock) {
            return ensureStateFlowLocked(context).asStateFlow()
        }
    }

    fun settingsFlow(context: Context): StateFlow<PomodoroSettings> {
        synchronized(lock) {
            return ensureSettingsFlowLocked(context).asStateFlow()
        }
    }

    fun readState(context: Context): PomodoroTimerState {
        synchronized(lock) {
            return ensureStateFlowLocked(context).value
        }
    }

    fun readSettings(context: Context): PomodoroSettings {
        synchronized(lock) {
            return ensureSettingsFlowLocked(context).value
        }
    }

    /**
     * 在互斥鎖內原子性轉換並持久化狀態，回傳自訂結果（供冪等結算與控制指令使用）
     */
    fun <T> updateStateAtomically(
        context: Context,
        transform: (PomodoroTimerState, PomodoroSettings) -> Pair<PomodoroTimerState, T>
    ): T {
        synchronized(lock) {
            val settings = ensureSettingsFlowLocked(context).value
            val current = ensureStateFlowLocked(context).value
            val (updated, result) = transform(current, settings)
            if (updated != current) {
                writeStateLocked(prefs(context), updated)
                ensureStateFlowLocked(context).value = updated
            }
            return result
        }
    }

    fun saveSettings(context: Context, settings: PomodoroSettings): PomodoroTimerState {
        val cleanSettings = settings.copy(durations = settings.durations.normalized())
        synchronized(lock) {
            val sharedPrefs = prefs(context)
            sharedPrefs.edit {
                putInt(KEY_FOCUS_MINUTES, cleanSettings.durations.focusMinutes)
                putInt(KEY_SHORT_BREAK_MINUTES, cleanSettings.durations.shortBreakMinutes)
                putInt(KEY_LONG_BREAK_MINUTES, cleanSettings.durations.longBreakMinutes)
                putBoolean(KEY_SOUND_ENABLED, cleanSettings.soundEnabled)
                putBoolean(KEY_VIBRATION_ENABLED, cleanSettings.vibrationEnabled)
            }
            ensureSettingsFlowLocked(context).value = cleanSettings
            val currentState = ensureStateFlowLocked(context).value
            val updatedState = PomodoroTimerLogic.applyDurations(currentState, cleanSettings.durations)
            if (updatedState != currentState) {
                writeStateLocked(sharedPrefs, updatedState)
                ensureStateFlowLocked(context).value = updatedState
            }
            return updatedState
        }
    }

    private fun ensureSettingsFlowLocked(context: Context): MutableStateFlow<PomodoroSettings> {
        settingsFlowInternal?.let { return it }
        val sharedPrefs = prefs(context)
        val loaded = PomodoroSettings(
            durations = PomodoroDurations(
                focusMinutes = sharedPrefs.getInt(KEY_FOCUS_MINUTES, PomodoroPhase.FOCUS.defaultMinutes),
                shortBreakMinutes = sharedPrefs.getInt(KEY_SHORT_BREAK_MINUTES, PomodoroPhase.SHORT_BREAK.defaultMinutes),
                longBreakMinutes = sharedPrefs.getInt(KEY_LONG_BREAK_MINUTES, PomodoroPhase.LONG_BREAK.defaultMinutes)
            ).normalized(),
            soundEnabled = sharedPrefs.getBoolean(KEY_SOUND_ENABLED, true),
            vibrationEnabled = sharedPrefs.getBoolean(KEY_VIBRATION_ENABLED, true)
        )
        return MutableStateFlow(loaded).also { settingsFlowInternal = it }
    }

    private fun ensureStateFlowLocked(context: Context): MutableStateFlow<PomodoroTimerState> {
        stateFlowInternal?.let { return it }
        val sharedPrefs = prefs(context)
        val settings = ensureSettingsFlowLocked(context).value
        val phase = PomodoroPhase.fromKey(sharedPrefs.getString(KEY_PHASE, null))
        val status = PomodoroTimerStatus.fromKey(sharedPrefs.getString(KEY_STATUS, null))
        val defaultMinutes = settings.durations.minutesFor(phase)
        val plannedMinutes = sharedPrefs.getInt(KEY_PLANNED_MINUTES, defaultMinutes).coerceAtLeast(1)
        val defaultTotal = plannedMinutes * PomodoroDurations.MILLIS_PER_MINUTE
        val totalMillis = sharedPrefs.getLong(KEY_TOTAL_MILLIS, defaultTotal).coerceAtLeast(1_000L)
        val remainingMillis = sharedPrefs.getLong(KEY_REMAINING_MILLIS, totalMillis).coerceIn(0L, totalMillis)
        val rawEndAt = sharedPrefs.getLong(KEY_END_AT_MILLIS, NO_END_TIME)
        val endAt = rawEndAt.takeIf { it > 0L && status == PomodoroTimerStatus.RUNNING }
        val loaded = PomodoroTimerState(
            phase = phase,
            status = if (status == PomodoroTimerStatus.RUNNING && endAt == null) PomodoroTimerStatus.IDLE else status,
            plannedDurationMinutes = plannedMinutes,
            totalDurationMillis = totalMillis,
            remainingMillis = remainingMillis,
            endAtWallMillis = endAt,
            taskTitle = sharedPrefs.getString(KEY_TASK_TITLE, PomodoroTimerState.DEFAULT_TASK_TITLE)
                ?.takeIf { it.isNotBlank() } ?: PomodoroTimerState.DEFAULT_TASK_TITLE,
            sessionId = sharedPrefs.getString(KEY_SESSION_ID, "").orEmpty(),
            lastCompletedSessionId = sharedPrefs.getString(KEY_LAST_COMPLETED_SESSION_ID, "").orEmpty()
        )
        return MutableStateFlow(loaded).also { stateFlowInternal = it }
    }

    private fun writeStateLocked(sharedPrefs: SharedPreferences, state: PomodoroTimerState) {
        sharedPrefs.edit(commit = true) {
            putString(KEY_PHASE, state.phase.key)
            putString(KEY_STATUS, state.status.key)
            putInt(KEY_PLANNED_MINUTES, state.plannedDurationMinutes)
            putLong(KEY_TOTAL_MILLIS, state.totalDurationMillis)
            putLong(KEY_REMAINING_MILLIS, state.remainingMillis)
            putLong(KEY_END_AT_MILLIS, state.endAtWallMillis ?: NO_END_TIME)
            putString(KEY_TASK_TITLE, state.taskTitle)
            putString(KEY_SESSION_ID, state.sessionId)
            putString(KEY_LAST_COMPLETED_SESSION_ID, state.lastCompletedSessionId)
        }
    }
}
