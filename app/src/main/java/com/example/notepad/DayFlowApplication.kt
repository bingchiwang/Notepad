package com.example.notepad

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.NoteImageStorage
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.SyncPreferences
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.data.sync.AndroidNetworkMonitor
import com.example.notepad.data.sync.CloudSyncManager
import com.example.notepad.data.sync.GoogleDriveAuthHelper
import com.example.notepad.data.sync.GoogleDriveRemoteDataSource
import com.example.notepad.data.sync.LocalBackupManager
import com.example.notepad.pomodoro.PomodoroController
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.reminder.TimetableReminderScheduler
import com.example.notepad.widget.CalendarWidgetUpdater
import com.example.notepad.widget.QuickNoteWidgetUpdater
import com.example.notepad.widget.TimetableWidgetUpdater
import com.example.notepad.widget.ToDoWidgetUpdater
import com.example.notepad.widget.TodayScheduleWidgetUpdater
import com.example.notepad.widget.WidgetAppearancePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 應用程式級輕量手動依賴注入容器（掛載於 [DayFlowApplication]）
 *
 * 集中管理跨畫面共用之資料庫、Repository、偏好設定、網路監聽器與雲端同步／備份協調器，
 * 避免螢幕旋轉或深淺色／字體變更重建 [MainActivity] 時重複建立實例與反覆註冊 `NetworkCallback`。
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase = AppDatabase.getDatabase(appContext)
    private val tombstoneDao = database.syncTombstoneDao()

    val taskRepository: TaskRepository = TaskRepository(
        toDoDao = database.toDoDao(),
        reminderDao = database.reminderDao(),
        timeBlockDao = database.timeBlockDao(),
        pomodoroDao = database.pomodoroDao(),
        syncTombstoneDao = tombstoneDao
    )

    val noteRepository: NoteRepository = NoteRepository(
        noteDao = database.noteDao(),
        categoryDao = database.categoryDao(),
        syncTombstoneDao = tombstoneDao
    )

    val themePreferences: ThemePreferences = ThemePreferences(appContext)
    val notificationPreferences: NotificationPreferences = NotificationPreferences(appContext)
    val noteDraftPreferences: NoteDraftPreferences = NoteDraftPreferences(appContext)
    val timetablePreferences: TimetablePreferences = TimetablePreferences(appContext)
    val syncPreferences: SyncPreferences = SyncPreferences(appContext)
    val widgetAppearancePreferences: WidgetAppearancePreferences = WidgetAppearancePreferences(appContext)
    val attachmentStore: NoteAttachmentFileStore = NoteAttachmentFileStore(NoteImageStorage.resolveImageDir(appContext))

    val networkMonitor: AndroidNetworkMonitor = AndroidNetworkMonitor(appContext)
    val googleDriveAuthHelper: GoogleDriveAuthHelper = GoogleDriveAuthHelper(appContext)
    private val remoteDataSource = GoogleDriveRemoteDataSource(googleDriveAuthHelper)

    val cloudSyncManager: CloudSyncManager = CloudSyncManager(
        noteDao = database.noteDao(),
        categoryDao = database.categoryDao(),
        toDoDao = database.toDoDao(),
        reminderDao = database.reminderDao(),
        timeBlockDao = database.timeBlockDao(),
        pomodoroDao = database.pomodoroDao(),
        tombstoneDao = tombstoneDao,
        syncPreferences = syncPreferences,
        themePreferences = themePreferences,
        notificationPreferences = notificationPreferences,
        networkObserver = networkMonitor,
        remoteDataSource = remoteDataSource,
        onReminderSyncedFromCloud = { reminder, isDeleted ->
            if (isDeleted || reminder.isFired) {
                ReminderScheduler.cancelReminder(appContext, reminder.id)
            } else {
                val enabled = notificationPreferences.isNotificationsEnabled()
                ReminderScheduler.scheduleReminder(appContext, reminder, enabled)
            }
        },
        onRemoteDataSynced = {
            val syncedNotifSettings = notificationPreferences.getSettingsOnce()
            ReminderScheduler.syncDailyDigestSchedule(appContext, syncedNotifSettings)
            TimetableReminderScheduler.syncSchedule(appContext)
            QuickNoteWidgetUpdater.notifyDataChanged(appContext)
            ToDoWidgetUpdater.notifyDataChanged(appContext)
            TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
            CalendarWidgetUpdater.notifyDataChanged(appContext)
            TimetableWidgetUpdater.notifyDataChanged(appContext)
        },
        timetablePreferences = timetablePreferences,
        attachmentStore = attachmentStore,
        getGlobalWidgetOpacityPercent = { widgetAppearancePreferences.getGlobalOpacityPercent() },
        onApplyGlobalWidgetOpacityPercent = { opacity ->
            widgetAppearancePreferences.setGlobalOpacityPercent(opacity)
        }
    )

    val localBackupManager: LocalBackupManager = LocalBackupManager(
        noteDao = database.noteDao(),
        categoryDao = database.categoryDao(),
        toDoDao = database.toDoDao(),
        reminderDao = database.reminderDao(),
        timeBlockDao = database.timeBlockDao(),
        pomodoroDao = database.pomodoroDao(),
        tombstoneDao = tombstoneDao,
        syncPreferences = syncPreferences,
        themePreferences = themePreferences,
        notificationPreferences = notificationPreferences,
        timetablePreferences = timetablePreferences,
        attachmentStore = attachmentStore,
        getGlobalWidgetOpacityPercent = { widgetAppearancePreferences.getGlobalOpacityPercent() },
        onApplyGlobalWidgetOpacityPercent = { opacity ->
            widgetAppearancePreferences.setGlobalOpacityPercent(opacity)
        },
        withExclusiveLock = { block -> cloudSyncManager.withSyncLock(block) },
        runInTransaction = { block -> database.withTransaction { block() } }
    )

    val calendarFacade: LunarCalendarFacade = LunarCalendarFacade()

    init {
        // 本地優先寫入後，即時刷新對應桌面小工具並節流觸發雲端同步
        taskRepository.onLocalDataChanged = {
            ToDoWidgetUpdater.notifyDataChanged(appContext)
            TodayScheduleWidgetUpdater.notifyDataChanged(appContext)
            CalendarWidgetUpdater.notifyDataChanged(appContext)
            cloudSyncManager.requestSyncOnDataChanged()
        }
        noteRepository.onNoteFilesRemoved = { removedPaths ->
            applicationScope.launch(Dispatchers.IO) {
                NoteImageStorage.deleteFiles(appContext, removedPaths)
            }
        }
        noteRepository.onLocalDataChanged = {
            QuickNoteWidgetUpdater.notifyDataChanged(appContext)
            CalendarWidgetUpdater.notifyDataChanged(appContext)
            cloudSyncManager.requestSyncOnDataChanged()
        }
        cloudSyncManager.startObserving(applicationScope)
    }

    /**
     * 執行啟動／回到前景時之背景例行維護（清除過期回收桶、同步每日摘要與課前提醒、補結算過期番茄鐘）
     */
    fun runStartupMaintenance() {
        applicationScope.launch(Dispatchers.IO) {
            runCatching { noteRepository.purgeExpiredTrashedNotes() }
            runCatching {
                val notifSettings = notificationPreferences.getSettingsOnce()
                ReminderScheduler.syncDailyDigestSchedule(appContext, notifSettings)
            }
            runCatching {
                PomodoroController.reconcileAndCompleteIfExpired(appContext)
                TimetableReminderScheduler.syncSchedule(appContext)
            }
        }
    }
}

/**
 * DayFlow 應用程式進入點，持有全行程唯一之 [AppContainer]
 */
class DayFlowApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
