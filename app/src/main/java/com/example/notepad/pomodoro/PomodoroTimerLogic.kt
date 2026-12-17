package com.example.notepad.pomodoro

import java.util.Calendar
import java.util.TimeZone

/**
 * 番茄鐘計時階段列舉（純資料模型，無 Android／Compose 依賴）
 */
enum class PomodoroPhase(
    val key: String,
    val title: String,
    val defaultMinutes: Int
) {
    FOCUS("FOCUS", "專注工作", 25),
    SHORT_BREAK("SHORT_BREAK", "短暫休息", 5),
    LONG_BREAK("LONG_BREAK", "深度休息", 15);

    companion object {
        fun fromKey(raw: String?): PomodoroPhase {
            return entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: FOCUS
        }
    }
}

/**
 * 番茄鐘計時狀態
 */
enum class PomodoroTimerStatus(val key: String) {
    IDLE("IDLE"),
    RUNNING("RUNNING"),
    PAUSED("PAUSED");

    companion object {
        fun fromKey(raw: String?): PomodoroTimerStatus {
            return entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: IDLE
        }
    }
}

/**
 * 自訂番茄鐘各階段分鐘數設定
 */
data class PomodoroDurations(
    val focusMinutes: Int = PomodoroPhase.FOCUS.defaultMinutes,
    val shortBreakMinutes: Int = PomodoroPhase.SHORT_BREAK.defaultMinutes,
    val longBreakMinutes: Int = PomodoroPhase.LONG_BREAK.defaultMinutes
) {
    fun minutesFor(phase: PomodoroPhase): Int {
        return when (phase) {
            PomodoroPhase.FOCUS -> focusMinutes
            PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
            PomodoroPhase.LONG_BREAK -> longBreakMinutes
        }
    }

    fun normalized(): PomodoroDurations = PomodoroDurations(
        focusMinutes = focusMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES),
        shortBreakMinutes = shortBreakMinutes.coerceIn(MIN_BREAK_MINUTES, MAX_BREAK_MINUTES),
        longBreakMinutes = longBreakMinutes.coerceIn(MIN_BREAK_MINUTES, MAX_BREAK_MINUTES)
    )

    companion object {
        const val MIN_FOCUS_MINUTES = 1
        const val MAX_FOCUS_MINUTES = 120
        const val MIN_BREAK_MINUTES = 1
        const val MAX_BREAK_MINUTES = 60
        const val MILLIS_PER_MINUTE = 60_000L
    }
}

/**
 * 番茄鐘個人化偏好（自訂時長、結束音效與震動開關）
 */
data class PomodoroSettings(
    val durations: PomodoroDurations = PomodoroDurations(),
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true
)

/**
 * 持久化之番茄鐘計時狀態快照（以 `endAtWallMillis` 取代記憶體每秒遞減，防止背景／Doze 漂移與重啟遺失）
 */
data class PomodoroTimerState(
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val status: PomodoroTimerStatus = PomodoroTimerStatus.IDLE,
    val plannedDurationMinutes: Int = PomodoroPhase.FOCUS.defaultMinutes,
    val totalDurationMillis: Long = PomodoroPhase.FOCUS.defaultMinutes * PomodoroDurations.MILLIS_PER_MINUTE,
    val remainingMillis: Long = PomodoroPhase.FOCUS.defaultMinutes * PomodoroDurations.MILLIS_PER_MINUTE,
    val endAtWallMillis: Long? = null,
    val taskTitle: String = DEFAULT_TASK_TITLE,
    val sessionId: String = "",
    val lastCompletedSessionId: String = ""
) {
    companion object {
        const val DEFAULT_TASK_TITLE = "自由專注"
    }
}

/**
 * 計時自然到期之結算結果（附唯一 `sessionId` 供冪等防重）
 */
data class PomodoroCompletionResult(
    val completedPhase: PomodoroPhase,
    val completedMinutes: Int,
    val completedTaskTitle: String,
    val completedAtMillis: Long,
    val sessionId: String,
    val nextState: PomodoroTimerState
)

/**
 * 番茄鐘持久計時狀態機純邏輯（零 Android 依賴，便於單元測試與多入口一致結算）
 */
object PomodoroTimerLogic {

    /**
     * 開始全新階段或從暫停狀態恢復倒數（執行中呼叫維持原狀態不變）
     */
    fun startOrResume(
        state: PomodoroTimerState,
        durations: PomodoroDurations,
        nowWallMillis: Long,
        newSessionId: String
    ): PomodoroTimerState {
        val cleanDurations = durations.normalized()
        return when (state.status) {
            PomodoroTimerStatus.RUNNING -> state

            PomodoroTimerStatus.PAUSED -> {
                val safeRemaining = state.remainingMillis.coerceIn(1_000L, state.totalDurationMillis.coerceAtLeast(1_000L))
                val activeSession = state.sessionId.ifBlank { newSessionId }
                state.copy(
                    status = PomodoroTimerStatus.RUNNING,
                    remainingMillis = safeRemaining,
                    endAtWallMillis = nowWallMillis + safeRemaining,
                    sessionId = activeSession
                )
            }

            PomodoroTimerStatus.IDLE -> {
                val minutes = cleanDurations.minutesFor(state.phase)
                val totalMillis = minutes * PomodoroDurations.MILLIS_PER_MINUTE
                state.copy(
                    status = PomodoroTimerStatus.RUNNING,
                    plannedDurationMinutes = minutes,
                    totalDurationMillis = totalMillis,
                    remainingMillis = totalMillis,
                    endAtWallMillis = nowWallMillis + totalMillis,
                    sessionId = newSessionId
                )
            }
        }
    }

    /**
     * 暫停執行中的計時並凍結剩餘毫秒數（若非執行中則原樣回傳）
     */
    fun pause(
        state: PomodoroTimerState,
        nowWallMillis: Long
    ): PomodoroTimerState {
        if (state.status != PomodoroTimerStatus.RUNNING) return state
        val remaining = computeRemainingMillis(state, nowWallMillis)
        return state.copy(
            status = PomodoroTimerStatus.PAUSED,
            remainingMillis = remaining,
            endAtWallMillis = null
        )
    }

    /**
     * 重設目前階段回待機狀態並套用最新設定分鐘數（保留任務名稱與最後完成 sessionId）
     */
    fun reset(
        state: PomodoroTimerState,
        durations: PomodoroDurations
    ): PomodoroTimerState {
        val minutes = durations.normalized().minutesFor(state.phase)
        val totalMillis = minutes * PomodoroDurations.MILLIS_PER_MINUTE
        return state.copy(
            status = PomodoroTimerStatus.IDLE,
            plannedDurationMinutes = minutes,
            totalDurationMillis = totalMillis,
            remainingMillis = totalMillis,
            endAtWallMillis = null,
            sessionId = ""
        )
    }

    /**
     * 切換至指定階段並重設為待機狀態
     */
    fun selectPhase(
        state: PomodoroTimerState,
        phase: PomodoroPhase,
        durations: PomodoroDurations
    ): PomodoroTimerState {
        val minutes = durations.normalized().minutesFor(phase)
        val totalMillis = minutes * PomodoroDurations.MILLIS_PER_MINUTE
        return state.copy(
            phase = phase,
            status = PomodoroTimerStatus.IDLE,
            plannedDurationMinutes = minutes,
            totalDurationMillis = totalMillis,
            remainingMillis = totalMillis,
            endAtWallMillis = null,
            sessionId = ""
        )
    }

    /**
     * 手動跳過目前階段（不寫入完成紀錄）：專注 → 短暫休息，休息 → 專注
     */
    fun skip(
        state: PomodoroTimerState,
        durations: PomodoroDurations
    ): PomodoroTimerState {
        val nextPhase = nextPhaseAfter(state.phase)
        return selectPhase(state, nextPhase, durations)
    }

    /**
     * 套用新的自訂時長設定：僅於待機（`IDLE`）時立即更新目前顯示，避免干擾進行中或暫停中的倒數
     */
    fun applyDurations(
        state: PomodoroTimerState,
        durations: PomodoroDurations
    ): PomodoroTimerState {
        if (state.status != PomodoroTimerStatus.IDLE) return state
        return reset(state, durations)
    }

    /**
     * 計算指定牆上時間之剩餘毫秒數（自動夾限於 `0..totalDurationMillis`，防止系統時間回撥暴增）
     */
    fun computeRemainingMillis(
        state: PomodoroTimerState,
        nowWallMillis: Long
    ): Long {
        val safeTotal = state.totalDurationMillis.coerceAtLeast(1_000L)
        if (state.status != PomodoroTimerStatus.RUNNING) {
            return state.remainingMillis.coerceIn(0L, safeTotal)
        }
        val endAt = state.endAtWallMillis ?: return state.remainingMillis.coerceIn(0L, safeTotal)
        return (endAt - nowWallMillis).coerceIn(0L, safeTotal)
    }

    /**
     * 將剩餘毫秒數無條件進位為秒數（避免剩餘 0.2 秒時過早顯示 `00:00`）
     */
    fun remainingSecondsCeil(remainingMillis: Long): Int {
        if (remainingMillis <= 0L) return 0
        return ((remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    /**
     * 判斷計時是否已到期；若到期且尚未結算過同一 `sessionId`，回傳結算結果與下一階段待機狀態。
     * 透過 `lastCompletedSessionId` 確保前景服務、鬧鐘與恢復流程同時觸發時絕不重複記帳或推播。
     */
    fun completeIfExpired(
        state: PomodoroTimerState,
        durations: PomodoroDurations,
        nowWallMillis: Long
    ): PomodoroCompletionResult? {
        if (state.status != PomodoroTimerStatus.RUNNING) return null
        if (computeRemainingMillis(state, nowWallMillis) > 0L) return null
        val activeSessionId = state.sessionId.ifBlank { "fallback-${state.endAtWallMillis ?: nowWallMillis}" }
        if (activeSessionId == state.lastCompletedSessionId) return null

        val nextPhase = nextPhaseAfter(state.phase)
        val nextMinutes = durations.normalized().minutesFor(nextPhase)
        val nextTotalMillis = nextMinutes * PomodoroDurations.MILLIS_PER_MINUTE
        val completedAt = (state.endAtWallMillis ?: nowWallMillis).coerceAtMost(nowWallMillis)
        val completedMinutes = state.plannedDurationMinutes.coerceAtLeast(1)

        return PomodoroCompletionResult(
            completedPhase = state.phase,
            completedMinutes = completedMinutes,
            completedTaskTitle = state.taskTitle.ifBlank { PomodoroTimerState.DEFAULT_TASK_TITLE },
            completedAtMillis = completedAt,
            sessionId = activeSessionId,
            nextState = state.copy(
                phase = nextPhase,
                status = PomodoroTimerStatus.IDLE,
                plannedDurationMinutes = nextMinutes,
                totalDurationMillis = nextTotalMillis,
                remainingMillis = nextTotalMillis,
                endAtWallMillis = null,
                sessionId = "",
                lastCompletedSessionId = activeSessionId
            )
        )
    }

    fun nextPhaseAfter(phase: PomodoroPhase): PomodoroPhase {
        return if (phase == PomodoroPhase.FOCUS) PomodoroPhase.SHORT_BREAK else PomodoroPhase.FOCUS
    }

    /**
     * 將時間戳正規化為所屬時區之當日午夜 00:00:00.000（用於跨午夜完成之紀錄歸日）
     */
    fun startOfDayMillis(
        timestampMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * 格式化 `MM:SS`（供通知與非 Compose 環境使用）
     */
    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = remainingSecondsCeil(remainingMillis)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val minText = if (minutes < 10) "0$minutes" else "$minutes"
        val secText = if (seconds < 10) "0$seconds" else "$seconds"
        return "$minText:$secText"
    }
}
