package com.example.notepad.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.ui.components.DateFormatter
import kotlinx.coroutines.flow.first

/**
 * 待辦任務切換完成狀態的綜合結果
 */
data class ToDoCompletionOutcome(
    val cancelledReminderCount: Int = 0,
    val nextRecurringToDo: ToDo? = null
)

/**
 * 系統提醒排程管理器（規範 4.4）
 * - 驗證時間有效性（不可排程過去時間）
 * - 遵守全域通知總開關控制
 * - 支援任務完成時自動取消關聯之尚未觸發提醒
 */
object ReminderScheduler {

    private const val ACTION_REMINDER = "com.example.notepad.ACTION_REMINDER_NOTIFICATION"

    /**
     * 純邏輯檢核是否允許排程提醒（方便單元測試驗證規範 4.4）
     */
    fun isReminderScheduleAllowed(
        triggerAt: Long,
        notificationsEnabled: Boolean,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return notificationsEnabled && triggerAt > currentTimeMillis
    }

    /**
     * 純邏輯篩選開機或更新後需要重新排程的提醒清單（方便單元測試驗證規範 3.4）：
     * - 必須開啟全域通知總開關
     * - 必須尚未觸發（`!isFired`）且晚於目前時間（`triggerAt > currentTimeMillis`）
     * - 若有關聯待辦事項，該待辦必須仍為未完成狀態
     */
    fun filterRemindersToReschedule(
        reminders: List<Reminder>,
        todos: List<ToDo>,
        notificationsEnabled: Boolean,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): List<Reminder> {
        if (!notificationsEnabled) return emptyList()
        val completedToDoIds = todos
            .asSequence()
            .filter { it.isCompleted }
            .map { it.id }
            .toSet()

        return reminders.filter { reminder ->
            !reminder.isFired &&
                isReminderScheduleAllowed(reminder.triggerAt, true, currentTimeMillis) &&
                (reminder.linkedToDoId == null || reminder.linkedToDoId !in completedToDoIds)
        }
    }

    /**
     * 檢查目前是否具備系統通知權限（Android 13+ 需 POST_NOTIFICATIONS，並同步檢查系統通知開關狀態）
     */
    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * 檢查系統是否允許排定 Android 12+ 精準鬧鐘（避免 Doze 模式下背景通知延遲）
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            alarmManager.canScheduleExactAlarms()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 排定每日摘要通知鬧鐘；若總開關或每日摘要未啟用則自動取消既有排程
     * @return 下次觸發時間戳（毫秒），未排程時回傳 null
     */
    fun scheduleDailyDigest(
        context: Context,
        settings: NotificationSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (!settings.notificationsEnabled || !settings.dailyDigestEnabled) {
            cancelDailyDigest(context)
            return null
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val triggerAt = NotificationExperienceLogic.calculateNextDailyDigestTriggerAt(
            hour = settings.dailyDigestHour,
            minute = settings.dailyDigestMinute,
            nowMillis = nowMillis
        )
        val intent = Intent(context, DailyDigestReceiver::class.java).apply {
            action = DailyDigestReceiver.ACTION_DAILY_DIGEST
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            DailyDigestReceiver.REQUEST_CODE_DIGEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }
            triggerAt
        } catch (e: Exception) {
            Log.e("ReminderScheduler", "Failed to schedule daily digest: ${e.message}")
            null
        }
    }

    /**
     * 取消每日摘要通知排程
     */
    fun cancelDailyDigest(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DailyDigestReceiver::class.java).apply {
            action = DailyDigestReceiver.ACTION_DAILY_DIGEST
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            DailyDigestReceiver.REQUEST_CODE_DIGEST_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    /**
     * 依目前通知設定同步每日摘要排程（啟用則重排、停用則取消）
     */
    fun syncDailyDigestSchedule(
        context: Context,
        settings: NotificationSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        return if (settings.notificationsEnabled && settings.dailyDigestEnabled) {
            scheduleDailyDigest(context, settings, nowMillis)
        } else {
            cancelDailyDigest(context)
            null
        }
    }

    /**
     * 排定單一系統提醒（若通知總開關關閉或時間已過期，則不安排排程）
     * @return true 表示已成功送出排程，false 表示因關閉或過期而未排程
     */
    fun scheduleReminder(
        context: Context,
        reminder: Reminder,
        notificationsEnabled: Boolean = true
    ): Boolean {
        if (!isReminderScheduleAllowed(reminder.triggerAt, notificationsEnabled)) {
            return false
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminder.id)
            putExtra(ReminderReceiver.EXTRA_REMINDER_TITLE, reminder.title)
            putExtra(ReminderReceiver.EXTRA_REMINDER_MESSAGE, reminder.message)
            putExtra(ReminderReceiver.EXTRA_LINKED_TODO_ID, reminder.linkedToDoId ?: -1)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.triggerAt,
                    pendingIntent
                )
            }
            true
        } catch (e: Exception) {
            Log.e("ReminderScheduler", "Failed to schedule exact alarm: ${e.message}")
            false
        }
    }

    /**
     * 取消指定 ID 之鬧鐘通知排程並一併清除通知列上已顯示之對應通知
     */
    fun cancelReminder(context: Context, reminderId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        dismissNotification(context, reminderId)
    }

    /**
     * 關閉通知列上對應 reminderId 之通知卡片，若群組已無其餘提醒一併清理折疊摘要
     */
    fun dismissNotification(context: Context, reminderId: Int) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        notificationManager.cancel(reminderId)
        NotificationChannelManager.cleanupReminderGroupSummaryIfEmpty(context)
    }

    /**
     * 快速延後提醒（Snooze）：更新提醒時間、重置 `isFired = false` 並重新排定系統鬧鐘
     * @return 更新後的 [Reminder] 與是否已成功重新排程鬧鐘
     */
    suspend fun snoozeReminder(
        context: Context,
        taskRepository: TaskRepository,
        reminder: Reminder,
        option: SnoozeOption,
        notificationsEnabled: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Reminder, Boolean> {
        val newTriggerAt = ReminderActionLogic.calculateSnoozeTriggerAt(
            option = option,
            nowMillis = nowMillis
        )
        val snoozed = ReminderActionLogic.buildSnoozedReminder(
            reminder = reminder,
            newTriggerAt = newTriggerAt,
            updatedAt = nowMillis
        )
        cancelReminder(context, reminder.id)
        taskRepository.updateReminder(snoozed)
        val scheduled = scheduleReminder(
            context = context,
            reminder = snoozed,
            notificationsEnabled = notificationsEnabled
        )
        return snoozed to scheduled
    }

    /**
     * 切換任務完成狀態、自動生成重複任務之下一期待辦，並連動取消尚未觸發的關聯提醒（規範 4.4）
     * @return 本次被自動取消的關聯提醒數量與自動生成的下期待辦（若有）
     */
    suspend fun updateToDoCompletionAndSyncReminders(
        context: Context,
        taskRepository: TaskRepository,
        toDo: ToDo,
        isCompleted: Boolean
    ): ToDoCompletionOutcome {
        val nextRecurringToDo = taskRepository.completeToDoWithRecurrence(
            toDo = toDo,
            isCompleted = isCompleted
        )
        if (!isCompleted) return ToDoCompletionOutcome()

        val pendingReminders = taskRepository.getPendingRemindersByToDoId(toDo.id)
        pendingReminders.forEach { reminder ->
            cancelReminder(context, reminder.id)
            taskRepository.markReminderAsFired(reminder.id)
        }
        return ToDoCompletionOutcome(
            cancelledReminderCount = pendingReminders.size,
            nextRecurringToDo = nextRecurringToDo
        )
    }

    /**
     * 統一組裝待辦狀態切換後的使用者提示反饋訊息（遵循 DRY 原則）
     */
    fun formatCompletionFeedback(
        title: String,
        isCompleted: Boolean,
        outcome: ToDoCompletionOutcome
    ): String {
        if (!isCompleted) {
            return "已將「$title」標記為進行中"
        }
        val parts = mutableListOf("已完成「$title」")
        val nextDue = outcome.nextRecurringToDo?.dueDate
        if (nextDue != null) {
            parts.add("已自動產生下期（${DateFormatter.formatDate(nextDue)}）")
        } else if (outcome.nextRecurringToDo != null) {
            parts.add("已自動產生下期任務")
        }
        if (outcome.cancelledReminderCount > 0) {
            parts.add("並取消 ${outcome.cancelledReminderCount} 個關聯提醒")
        }
        return parts.joinToString("，")
    }

    /**
     * 切換全域通知總開關並同步更新系統排程（規範 4.4）
     * - 關閉時：立即取消所有待觸發鬧鐘排程
     * - 開啟時：重新排程尚未觸發且未過期的未來提醒
     */
    suspend fun toggleNotificationsMasterSwitch(
        context: Context,
        taskRepository: TaskRepository,
        notificationPreferences: NotificationPreferences,
        enabled: Boolean
    ) {
        notificationPreferences.setNotificationsEnabled(enabled)
        val allReminders = taskRepository.allReminders.first()
        val now = System.currentTimeMillis()

        if (!enabled) {
            allReminders.filter { !it.isFired }.forEach { reminder ->
                cancelReminder(context, reminder.id)
            }
            cancelDailyDigest(context)
            TimetableReminderScheduler.cancel(context)
        } else {
            allReminders.filter { !it.isFired && it.triggerAt > now }.forEach { reminder ->
                scheduleReminder(context, reminder, notificationsEnabled = true)
            }
            val latestSettings = notificationPreferences.getSettingsOnce()
            syncDailyDigestSchedule(context, latestSettings, now)
            TimetableReminderScheduler.syncSchedule(context, now)
        }
    }

    /**
     * 於手機重新開機（`ACTION_BOOT_COMPLETED`）或應用程式更新完成（`ACTION_MY_PACKAGE_REPLACED`）後，
     * 從本機 Room 資料庫撈取所有未過期且未觸發的提醒並重新向 `AlarmManager` 排程（規範 3.4），
     * 同時依設定恢復每日摘要通知排程。
     * @return 成功重新排程的系統提醒筆數
     */
    suspend fun rescheduleUpcomingReminders(
        context: Context,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): Int {
        val appContext = context.applicationContext
        val settings = NotificationPreferences(appContext).getSettingsOnce()
        if (!settings.notificationsEnabled) {
            cancelDailyDigest(appContext)
            return 0
        }

        syncDailyDigestSchedule(appContext, settings, currentTimeMillis)

        val database = AppDatabase.getDatabase(appContext)
        val upcomingReminders = database.reminderDao().getUpcomingUnfiredRemindersOnce(currentTimeMillis)
        if (upcomingReminders.isEmpty()) return 0

        val allToDos = database.toDoDao().getAllToDosOnce()
        val remindersToSchedule = filterRemindersToReschedule(
            reminders = upcomingReminders,
            todos = allToDos,
            notificationsEnabled = true,
            currentTimeMillis = currentTimeMillis
        )

        var scheduledCount = 0
        remindersToSchedule.forEach { reminder ->
            if (scheduleReminder(appContext, reminder, notificationsEnabled = true)) {
                scheduledCount += 1
            }
        }
        return scheduledCount
    }
}
