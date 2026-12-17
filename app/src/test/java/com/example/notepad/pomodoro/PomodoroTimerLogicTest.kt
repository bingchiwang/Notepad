package com.example.notepad.pomodoro

import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.WidgetDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * [PomodoroTimerLogic] 單元測試：
 * 驗證持久化牆上時間狀態轉換、系統時間回撥夾限、跨午夜歸日、冪等結算防重、自訂時長與通知深層連結解析。
 */
class PomodoroTimerLogicTest {

    @Test
    fun `start pause resume reset and skip preserve accurate wall-clock timing`() {
        val durations = PomodoroDurations(focusMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15)
        val t0 = 1_000_000L

        val initial = PomodoroTimerState(taskTitle = "複習演算法")
        val running = PomodoroTimerLogic.startOrResume(initial, durations, nowWallMillis = t0, newSessionId = "s-1")
        assertEquals(PomodoroTimerStatus.RUNNING, running.status)
        assertEquals(t0 + 25 * 60_000L, running.endAtWallMillis)
        assertEquals("s-1", running.sessionId)
        assertEquals(25, running.plannedDurationMinutes)

        // 經過 10 分鐘後暫停（即使中間進入背景 10 分鐘未呼叫 tick，剩餘仍精準為 15 分鐘）
        val paused = PomodoroTimerLogic.pause(running, nowWallMillis = t0 + 10 * 60_000L)
        assertEquals(PomodoroTimerStatus.PAUSED, paused.status)
        assertNull(paused.endAtWallMillis)
        assertEquals(15 * 60_000L, paused.remainingMillis)

        // 2 小時後恢復倒數：保留原 sessionId 與 15 分鐘剩餘
        val tResume = t0 + 120 * 60_000L
        val resumed = PomodoroTimerLogic.startOrResume(paused, durations, nowWallMillis = tResume, newSessionId = "s-ignored")
        assertEquals(PomodoroTimerStatus.RUNNING, resumed.status)
        assertEquals("s-1", resumed.sessionId)
        assertEquals(tResume + 15 * 60_000L, resumed.endAtWallMillis)

        // 重設回滿額待機並保留任務名稱
        val reset = PomodoroTimerLogic.reset(resumed, durations)
        assertEquals(PomodoroTimerStatus.IDLE, reset.status)
        assertEquals(25 * 60_000L, reset.remainingMillis)
        assertEquals("複習演算法", reset.taskTitle)

        // 跳過專注 -> 短暫休息 -> 專注
        val toBreak = PomodoroTimerLogic.skip(reset, durations)
        assertEquals(PomodoroPhase.SHORT_BREAK, toBreak.phase)
        assertEquals(5 * 60_000L, toBreak.remainingMillis)
        val backFocus = PomodoroTimerLogic.skip(toBreak, durations)
        assertEquals(PomodoroPhase.FOCUS, backFocus.phase)
    }

    @Test
    fun `computeRemainingMillis clamps backward clock jump and formats countdown with ceil seconds`() {
        val durations = PomodoroDurations(focusMinutes = 25)
        val t0 = 5_000_000L
        val running = PomodoroTimerLogic.startOrResume(PomodoroTimerState(), durations, t0, "s-clamp")

        // 系統時間往回調 1 小時：剩餘不得超過 25 分鐘上限
        assertEquals(25 * 60_000L, PomodoroTimerLogic.computeRemainingMillis(running, t0 - 3_600_000L))
        // 超過結束時間：剩餘夾限為 0
        assertEquals(0L, PomodoroTimerLogic.computeRemainingMillis(running, t0 + 30 * 60_000L))

        // 無條件進位至秒：剩餘 1ms 仍顯示 00:01，0ms 才顯示 00:00
        assertEquals(0, PomodoroTimerLogic.remainingSecondsCeil(0L))
        assertEquals(1, PomodoroTimerLogic.remainingSecondsCeil(1L))
        assertEquals(1, PomodoroTimerLogic.remainingSecondsCeil(999L))
        assertEquals(1, PomodoroTimerLogic.remainingSecondsCeil(1000L))
        assertEquals(2, PomodoroTimerLogic.remainingSecondsCeil(1001L))
        assertEquals("00:01", PomodoroTimerLogic.formatCountdown(250L))
        assertEquals("25:00", PomodoroTimerLogic.formatCountdown(25 * 60_000L))
    }

    @Test
    fun `completeIfExpired is strictly idempotent by sessionId and normalizes cross-midnight date`() {
        val durations = PomodoroDurations(focusMinutes = 30, shortBreakMinutes = 5)
        val tz = TimeZone.getTimeZone("Asia/Taipei")
        val startMillis = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 17, 23, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val running = PomodoroTimerLogic.startOrResume(
            PomodoroTimerState(taskTitle = "深夜衝刺"),
            durations,
            startMillis,
            "s-midnight"
        )

        // 尚未到期不得結算
        assertNull(PomodoroTimerLogic.completeIfExpired(running, durations, startMillis + 10 * 60_000L))

        // 到期後於 00:16 結算：completedAtMillis 取原本到期時刻 00:15（12/18）
        val wakeMillis = startMillis + 31 * 60_000L
        val completion = PomodoroTimerLogic.completeIfExpired(running, durations, wakeMillis)
        assertNotNull(completion)
        assertEquals(PomodoroPhase.FOCUS, completion!!.completedPhase)
        assertEquals(30, completion.completedMinutes)
        assertEquals("深夜衝刺", completion.completedTaskTitle)
        assertEquals("s-midnight", completion.sessionId)
        assertEquals(startMillis + 30 * 60_000L, completion.completedAtMillis)

        val expectedMidnight = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 18, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedMidnight, PomodoroTimerLogic.startOfDayMillis(completion.completedAtMillis, tz))

        // 下一狀態切為短暫休息待機，且再次呼叫絕不重複結算
        assertEquals(PomodoroPhase.SHORT_BREAK, completion.nextState.phase)
        assertEquals(PomodoroTimerStatus.IDLE, completion.nextState.status)
        assertEquals("s-midnight", completion.nextState.lastCompletedSessionId)
        assertNull(PomodoroTimerLogic.completeIfExpired(completion.nextState, durations, wakeMillis))

        // 即使傳入重複同一 sessionId 的過期狀態也不得重複結算
        val duplicateExpired = running.copy(lastCompletedSessionId = "s-midnight")
        assertNull(PomodoroTimerLogic.completeIfExpired(duplicateExpired, durations, wakeMillis))
    }

    @Test
    fun `applyDurations clamps bounds leaves active timer intact and parses pomodoro deep link`() {
        val clamped = PomodoroDurations(focusMinutes = 999, shortBreakMinutes = 0, longBreakMinutes = -5).normalized()
        assertEquals(120, clamped.focusMinutes)
        assertEquals(1, clamped.shortBreakMinutes)
        assertEquals(1, clamped.longBreakMinutes)

        val custom = PomodoroDurations(focusMinutes = 45, shortBreakMinutes = 10, longBreakMinutes = 20)
        val idle = PomodoroTimerState()
        val updatedIdle = PomodoroTimerLogic.applyDurations(idle, custom)
        assertEquals(45, updatedIdle.plannedDurationMinutes)
        assertEquals(45 * 60_000L, updatedIdle.remainingMillis)

        // 進行中修改設定不干擾當前倒數
        val running = PomodoroTimerLogic.startOrResume(PomodoroTimerState(), PomodoroDurations(), 1000L, "s-keep")
        val unchanged = PomodoroTimerLogic.applyDurations(running, custom)
        assertEquals(25, unchanged.plannedDurationMinutes)
        assertEquals(25 * 60_000L, unchanged.totalDurationMillis)

        assertEquals(
            WidgetDeepLink.OpenPomodoroTab,
            QuickNoteWidgetContract.parseWidgetDeepLink(QuickNoteWidgetContract.ACTION_OPEN_POMODORO_TAB)
        )
    }
}
