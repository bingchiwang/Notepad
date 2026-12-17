package com.example.notepad.pomodoro

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.reminder.NotificationChannelManager
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.widget.QuickNoteWidgetContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 番茄鐘集中協調器（DRY：統一管理狀態轉換、`AlarmManager` 喚醒、前景服務與到期通知）
 */
object PomodoroController {

    private const val TAG = "PomodoroController"
    private const val REQUEST_CODE_ALARM = 900_201
    private const val REQUEST_CODE_OPEN_APP = 900_202
    private const val REQUEST_CODE_PAUSE = 900_203
    private const val REQUEST_CODE_RESUME = 900_204
    private const val REQUEST_CODE_STOP = 900_205

    /**
     * 啟動全新倒數或自暫停恢復，同步排定系統鬧鐘與前景倒數通知
     */
    fun startOrResume(
        context: Context,
        nowWallMillis: Long = System.currentTimeMillis()
    ): PomodoroTimerState {
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, settings ->
            val next = PomodoroTimerLogic.startOrResume(
                state = state,
                durations = settings.durations,
                nowWallMillis = nowWallMillis,
                newSessionId = UUID.randomUUID().toString()
            )
            next to next
        }
        cancelCompletionNotification(appContext)
        updated.endAtWallMillis?.let { endAt ->
            scheduleCompletionAlarm(appContext, endAt, updated.sessionId)
            startTimerForegroundServiceSafely(appContext)
        }
        return updated
    }

    /**
     * 暫停執行中的倒數：取消鬧鐘、結束前景服務並改顯示可滑除之暫停狀態通知（附「繼續」與「重設」）
     */
    fun pause(
        context: Context,
        nowWallMillis: Long = System.currentTimeMillis()
    ): PomodoroTimerState {
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, _ ->
            val next = PomodoroTimerLogic.pause(state, nowWallMillis)
            next to next
        }
        cancelCompletionAlarm(appContext)
        stopTimerService(appContext)
        if (updated.status == PomodoroTimerStatus.PAUSED) {
            postPausedNotification(appContext, updated)
        }
        return updated
    }

    /**
     * 重設目前階段回待機狀態，清除鬧鐘、前景服務與進行中通知
     */
    fun reset(context: Context): PomodoroTimerState {
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, settings ->
            val next = PomodoroTimerLogic.reset(state, settings.durations)
            next to next
        }
        cancelCompletionAlarm(appContext)
        stopTimerService(appContext)
        cancelOngoingNotification(appContext)
        return updated
    }

    fun selectPhase(context: Context, phase: PomodoroPhase): PomodoroTimerState {
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, settings ->
            val next = PomodoroTimerLogic.selectPhase(state, phase, settings.durations)
            next to next
        }
        cancelCompletionAlarm(appContext)
        stopTimerService(appContext)
        cancelOngoingNotification(appContext)
        return updated
    }

    fun skip(context: Context): PomodoroTimerState {
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, settings ->
            val next = PomodoroTimerLogic.skip(state, settings.durations)
            next to next
        }
        cancelCompletionAlarm(appContext)
        stopTimerService(appContext)
        cancelOngoingNotification(appContext)
        return updated
    }

    fun updateTaskTitle(
        context: Context,
        title: String,
        onlyWhenIdle: Boolean = false
    ) {
        val clean = title.trim().ifBlank { PomodoroTimerState.DEFAULT_TASK_TITLE }
        val appContext = context.applicationContext
        val updated = PomodoroStore.updateStateAtomically(appContext) { state, _ ->
            if (onlyWhenIdle && state.status == PomodoroTimerStatus.RUNNING) {
                state to state
            } else {
                val next = state.copy(taskTitle = clean)
                next to next
            }
        }
        if (updated.status == PomodoroTimerStatus.RUNNING && updated.endAtWallMillis != null) {
            updateOngoingNotificationIfPermitted(appContext, updated)
        }
    }

    fun updateSettings(context: Context, settings: PomodoroSettings): PomodoroTimerState {
        return PomodoroStore.saveSettings(context.applicationContext, settings)
    }

    /**
     * 冪等檢查並結算已到期之番茄鐘（同一 `sessionId` 僅會寫入資料庫與發送完成通知一次）
     */
    suspend fun reconcileAndCompleteIfExpired(
        context: Context,
        nowWallMillis: Long = System.currentTimeMillis(),
        postNotification: Boolean = true
    ): PomodoroCompletionResult? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val completion = PomodoroStore.updateStateAtomically(appContext) { state, settings ->
            val result = PomodoroTimerLogic.completeIfExpired(state, settings.durations, nowWallMillis)
            if (result != null) result.nextState to result else state to null
        } ?: return@withContext null

        cancelCompletionAlarm(appContext)
        stopTimerService(appContext)
        cancelOngoingNotification(appContext)

        if (completion.completedPhase == PomodoroPhase.FOCUS) {
            runCatching {
                val record = PomodoroRecord(
                    timestamp = completion.completedAtMillis,
                    durationMinutes = completion.completedMinutes,
                    taskTitle = completion.completedTaskTitle,
                    date = PomodoroTimerLogic.startOfDayMillis(completion.completedAtMillis),
                    syncId = "pomodoro-${completion.sessionId}",
                    updatedAt = completion.completedAtMillis,
                    syncStatus = SyncStatus.PENDING_UPLOAD
                )
                AppDatabase.getDatabase(appContext).pomodoroDao().insertRecord(record)
            }.onFailure { err ->
                Log.w(TAG, "寫入番茄鐘完成紀錄失敗: ${err.message}")
            }
        }

        if (postNotification) {
            val pomodoroSettings = PomodoroStore.readSettings(appContext)
            val masterEnabled = runCatching {
                NotificationPreferences(appContext).isNotificationsEnabled()
            }.getOrDefault(true)
            postCompletionNotification(appContext, completion, pomodoroSettings, masterEnabled)
        }
        completion
    }

    /**
     * 裝置重開機或 App 更新後恢復未過期番茄鐘（不於 BOOT_COMPLETED 強啟前景服務，改重排鬧鐘與更新通知）
     */
    suspend fun restoreAfterBoot(
        context: Context,
        nowWallMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val expired = reconcileAndCompleteIfExpired(appContext, nowWallMillis = nowWallMillis)
        if (expired != null) return
        val state = PomodoroStore.readState(appContext)
        val endAt = state.endAtWallMillis
        if (state.status == PomodoroTimerStatus.RUNNING && endAt != null && endAt > nowWallMillis) {
            scheduleCompletionAlarm(appContext, endAt, state.sessionId)
            updateOngoingNotificationIfPermitted(appContext, state)
        }
    }

    fun buildRunningNotification(context: Context, state: PomodoroTimerState): Notification {
        NotificationChannelManager.ensureChannels(context)
        val endAt = state.endAtWallMillis ?: (System.currentTimeMillis() + state.remainingMillis)
        val emoji = if (state.phase == PomodoroPhase.FOCUS) "🍅" else "☕"
        return NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_POMODORO_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$emoji ${state.phase.title}中 · ${state.taskTitle}")
            .setContentText("點擊返回番茄鐘，倒數結束時將自動提醒")
            .setWhen(endAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(buildOpenPomodoroPendingIntent(context))
            .addAction(0, "暫停", buildActionPendingIntent(context, PomodoroAlarmReceiver.ACTION_PAUSE, REQUEST_CODE_PAUSE))
            .addAction(0, "停止", buildActionPendingIntent(context, PomodoroAlarmReceiver.ACTION_STOP, REQUEST_CODE_STOP))
            .build()
    }

    fun buildCompletionMessage(result: PomodoroCompletionResult): String {
        return if (result.completedPhase == PomodoroPhase.FOCUS) {
            "🍅 專注時段完成！已自動記錄 ${result.completedMinutes} 分鐘（${result.completedTaskTitle}）"
        } else {
            "☕ ${result.completedPhase.title}結束，準備開始下一輪專注！"
        }
    }

    @SuppressLint("MissingPermission")
    private fun postPausedNotification(context: Context, state: PomodoroTimerState) {
        if (!ReminderScheduler.hasNotificationPermission(context)) return
        val manager = NotificationChannelManager.ensureChannels(context)
        val remainingText = PomodoroTimerLogic.formatCountdown(state.remainingMillis)
        val notification = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_POMODORO_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏸️ ${state.phase.title}已暫停（剩餘 $remainingText）")
            .setContentText(state.taskTitle)
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(buildOpenPomodoroPendingIntent(context))
            .addAction(0, "繼續", buildActionPendingIntent(context, PomodoroAlarmReceiver.ACTION_RESUME, REQUEST_CODE_RESUME))
            .addAction(0, "重設", buildActionPendingIntent(context, PomodoroAlarmReceiver.ACTION_STOP, REQUEST_CODE_STOP))
            .build()
        manager.notify(NotificationChannelManager.POMODORO_ONGOING_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    private fun updateOngoingNotificationIfPermitted(context: Context, state: PomodoroTimerState) {
        if (!ReminderScheduler.hasNotificationPermission(context)) return
        val manager = NotificationChannelManager.ensureChannels(context)
        manager.notify(
            NotificationChannelManager.POMODORO_ONGOING_NOTIFICATION_ID,
            buildRunningNotification(context, state)
        )
    }

    @SuppressLint("MissingPermission")
    private fun postCompletionNotification(
        context: Context,
        result: PomodoroCompletionResult,
        settings: PomodoroSettings,
        masterNotificationsEnabled: Boolean
    ) {
        if (settings.vibrationEnabled && !settings.soundEnabled) {
            triggerCompletionVibration(context)
        }
        if (!masterNotificationsEnabled || !ReminderScheduler.hasNotificationPermission(context)) {
            return
        }
        val manager = NotificationChannelManager.ensureChannels(context)
        val channelId = when {
            settings.soundEnabled && settings.vibrationEnabled ->
                NotificationChannelManager.CHANNEL_POMODORO_COMPLETE
            settings.soundEnabled ->
                NotificationChannelManager.CHANNEL_POMODORO_COMPLETE_SOUND_ONLY
            else ->
                NotificationChannelManager.CHANNEL_POMODORO_COMPLETE_SILENT
        }
        val title = if (result.completedPhase == PomodoroPhase.FOCUS) {
            "🍅 專注完成（${result.completedMinutes} 分鐘）"
        } else {
            "☕ ${result.completedPhase.title}結束"
        }
        val body = if (result.completedPhase == PomodoroPhase.FOCUS) {
            "已完成「${result.completedTaskTitle}」，已自動寫入紀錄並切換至短暫休息。"
        } else {
            "休息時間到，點擊開始下一輪專注！"
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(buildOpenPomodoroPendingIntent(context))
        if (!settings.soundEnabled && !settings.vibrationEnabled) {
            builder.setSilent(true)
        }
        manager.notify(NotificationChannelManager.POMODORO_COMPLETE_NOTIFICATION_ID, builder.build())
    }

    @SuppressLint("MissingPermission")
    private fun triggerCompletionVibration(context: Context) {
        runCatching {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                ?: return
            val effect = VibrationEffect.createWaveform(longArrayOf(0L, 260L, 140L, 320L), -1)
            manager.defaultVibrator.vibrate(effect)
        }
    }

    private fun scheduleCompletionAlarm(context: Context, endAtWallMillis: Long, sessionId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            action = PomodoroAlarmReceiver.ACTION_TIMER_FINISHED
            putExtra(PomodoroAlarmReceiver.EXTRA_SESSION_ID, sessionId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtWallMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtWallMillis, pendingIntent)
            }
        }.onFailure { err ->
            Log.w(TAG, "排定番茄鐘結束鬧鐘失敗: ${err.message}")
        }
    }

    private fun cancelCompletionAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            action = PomodoroAlarmReceiver.ACTION_TIMER_FINISHED
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun startTimerForegroundServiceSafely(context: Context) {
        val intent = Intent(context, PomodoroTimerService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            // 若系統於背景限制啟動前景服務，仍有 AlarmManager 喚醒與持久化狀態確保準時結算
            Log.w(TAG, "無法啟動番茄鐘前景服務（將由 AlarmManager 喚醒接手）: ${err.message}")
            val state = PomodoroStore.readState(context)
            if (state.status == PomodoroTimerStatus.RUNNING) {
                updateOngoingNotificationIfPermitted(context, state)
            }
        }
    }

    private fun stopTimerService(context: Context) {
        runCatching {
            context.stopService(Intent(context, PomodoroTimerService::class.java))
        }
    }

    private fun cancelOngoingNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NotificationChannelManager.POMODORO_ONGOING_NOTIFICATION_ID)
    }

    private fun cancelCompletionNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NotificationChannelManager.POMODORO_COMPLETE_NOTIFICATION_ID)
    }

    private fun buildOpenPomodoroPendingIntent(context: Context): PendingIntent {
        val intent = QuickNoteWidgetContract.buildOpenPomodoroTabIntent(context)
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
