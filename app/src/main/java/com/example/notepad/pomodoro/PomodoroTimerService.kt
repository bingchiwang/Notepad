package com.example.notepad.pomodoro

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.notepad.reminder.NotificationChannelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 番茄鐘前景計時服務（`foregroundServiceType="specialUse"`）
 *
 * 使用系統原生倒數 Chronometer 通知顯示於通知列與鎖定畫面（無每秒 IPC 喚醒耗電），
 * 並以單次 `delay(remainingMillis)` 搭配 `AlarmManager` 雙重確保到期準時結算。
 */
class PomodoroTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var completionJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val state = PomodoroStore.readState(applicationContext)
        // 必須在收到 startForegroundService 後立即呼叫 startForeground，避免系統拋出逾時例外
        val notification = PomodoroController.buildRunningNotification(applicationContext, state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationChannelManager.POMODORO_ONGOING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(
                NotificationChannelManager.POMODORO_ONGOING_NOTIFICATION_ID,
                notification
            )
        }

        if (state.status != PomodoroTimerStatus.RUNNING || state.endAtWallMillis == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        completionJob?.cancel()
        completionJob = serviceScope.launch {
            val remaining = PomodoroTimerLogic.computeRemainingMillis(state, System.currentTimeMillis())
            if (remaining > 0L) {
                delay(remaining)
            }
            PomodoroController.reconcileAndCompleteIfExpired(applicationContext)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        completionJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
