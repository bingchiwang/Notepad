package com.example.notepad

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.NoteImageStorage
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.PersonalizationSettings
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
import com.example.notepad.ui.app.AppNavigation
import com.example.notepad.ui.theme.NotepadTheme
import com.example.notepad.widget.CalendarWidgetUpdater
import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.QuickNoteWidgetUpdater
import com.example.notepad.widget.TimetableWidgetUpdater
import com.example.notepad.widget.ToDoWidgetUpdater
import com.example.notepad.widget.TodayScheduleWidgetUpdater
import com.example.notepad.widget.WidgetAppearancePreferences
import com.example.notepad.widget.WidgetDeepLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var networkMonitor: AndroidNetworkMonitor? = null
    private val widgetDeepLinkFlow = MutableStateFlow<WidgetDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val database = AppDatabase.getDatabase(this)
        val tombstoneDao = database.syncTombstoneDao()
        val taskRepository = TaskRepository(
            toDoDao = database.toDoDao(),
            reminderDao = database.reminderDao(),
            timeBlockDao = database.timeBlockDao(),
            pomodoroDao = database.pomodoroDao(),
            syncTombstoneDao = tombstoneDao
        )
        val noteRepository = NoteRepository(
            noteDao = database.noteDao(),
            categoryDao = database.categoryDao(),
            syncTombstoneDao = tombstoneDao
        )
        val themePreferences = ThemePreferences(this)
        val notificationPreferences = NotificationPreferences(this)
        val noteDraftPreferences = NoteDraftPreferences(this)
        val timetablePreferences = TimetablePreferences(this)
        val syncPreferences = SyncPreferences(this)
        val monitor = AndroidNetworkMonitor(this).also { networkMonitor = it }
        val googleDriveAuthHelper = GoogleDriveAuthHelper(this)
        val remoteDataSource = GoogleDriveRemoteDataSource(googleDriveAuthHelper)
        val widgetAppearancePreferences = WidgetAppearancePreferences(this)
        val attachmentStore = NoteAttachmentFileStore(NoteImageStorage.resolveImageDir(this))
        val cloudSyncManager = CloudSyncManager(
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
            networkObserver = monitor,
            remoteDataSource = remoteDataSource,
            onReminderSyncedFromCloud = { reminder, isDeleted ->
                if (isDeleted || reminder.isFired) {
                    ReminderScheduler.cancelReminder(this@MainActivity, reminder.id)
                } else {
                    val enabled = notificationPreferences.isNotificationsEnabled()
                    ReminderScheduler.scheduleReminder(this@MainActivity, reminder, enabled)
                }
            },
            onRemoteDataSynced = {
                val syncedNotifSettings = notificationPreferences.getSettingsOnce()
                ReminderScheduler.syncDailyDigestSchedule(this@MainActivity, syncedNotifSettings)
                TimetableReminderScheduler.syncSchedule(this@MainActivity)
                QuickNoteWidgetUpdater.notifyDataChanged(this@MainActivity)
                ToDoWidgetUpdater.notifyDataChanged(this@MainActivity)
                TodayScheduleWidgetUpdater.notifyDataChanged(this@MainActivity)
                CalendarWidgetUpdater.notifyDataChanged(this@MainActivity)
                TimetableWidgetUpdater.notifyDataChanged(this@MainActivity)
            },
            timetablePreferences = timetablePreferences,
            attachmentStore = attachmentStore,
            getGlobalWidgetOpacityPercent = { widgetAppearancePreferences.getGlobalOpacityPercent() },
            onApplyGlobalWidgetOpacityPercent = { opacity ->
                widgetAppearancePreferences.setGlobalOpacityPercent(opacity)
            }
        )
        val localBackupManager = LocalBackupManager(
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

        // 本地優先寫入後，即時重新整理桌面小工具並通知雲端同步協調器（有網同步，離線保留 PENDING_UPLOAD）
        taskRepository.onLocalDataChanged = {
            ToDoWidgetUpdater.notifyDataChanged(this)
            TodayScheduleWidgetUpdater.notifyDataChanged(this)
            CalendarWidgetUpdater.notifyDataChanged(this)
            cloudSyncManager.requestSyncOnDataChanged()
        }
        noteRepository.onNoteFilesRemoved = { removedPaths ->
            lifecycleScope.launch(Dispatchers.IO) {
                NoteImageStorage.deleteFiles(this@MainActivity, removedPaths)
            }
        }
        noteRepository.onLocalDataChanged = {
            QuickNoteWidgetUpdater.notifyDataChanged(this)
            CalendarWidgetUpdater.notifyDataChanged(this)
            cloudSyncManager.requestSyncOnDataChanged()
        }
        cloudSyncManager.startObserving(lifecycleScope)

        // 啟動時於背景自動清除過期回收桶記事，並同步系統通知頻道與每日摘要排程
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { noteRepository.purgeExpiredTrashedNotes() }
            runCatching {
                val notifSettings = notificationPreferences.getSettingsOnce()
                ReminderScheduler.syncDailyDigestSchedule(this@MainActivity, notifSettings)
            }
            runCatching {
                PomodoroController.reconcileAndCompleteIfExpired(this@MainActivity)
                TimetableReminderScheduler.syncSchedule(this@MainActivity)
            }
        }

        val calendarFacade = LunarCalendarFacade()

        setContent {
            val personalization by themePreferences.personalizationFlow.collectAsState(
                initial = PersonalizationSettings()
            )
            val useDarkTheme = personalization.themeMode.shouldUseDarkTheme(isSystemInDarkTheme())

            // 隨主題切換即時更新系統狀態欄與導覽列圖示對比色彩，確保深/淺色模式下皆清晰不反光
            LaunchedEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT
                    ) { useDarkTheme }
                )
            }

            NotepadTheme(
                darkTheme = useDarkTheme,
                personalization = personalization
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val pendingWidgetDeepLink by widgetDeepLinkFlow.collectAsState()
                    AppNavigation(
                        taskRepository = taskRepository,
                        noteRepository = noteRepository,
                        calendarFacade = calendarFacade,
                        themePreferences = themePreferences,
                        notificationPreferences = notificationPreferences,
                        noteDraftPreferences = noteDraftPreferences,
                        timetablePreferences = timetablePreferences,
                        syncPreferences = syncPreferences,
                        cloudSyncManager = cloudSyncManager,
                        googleDriveAuthHelper = googleDriveAuthHelper,
                        localBackupManager = localBackupManager,
                        pendingWidgetDeepLink = pendingWidgetDeepLink,
                        onConsumeWidgetDeepLink = { widgetDeepLinkFlow.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * 統一處理外部系統分享（`ACTION_SEND` 純文字／單張圖片）、桌面小工具與 App Shortcuts 深層連結
     */
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            val sharedImageUri: Uri? = if (intent.type?.startsWith("image/") == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            } else {
                null
            }
            // 清除 action 避免螢幕旋轉或設定變更後重複匯入同一份分享內容
            intent.action = null
            if (sharedImageUri != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    val imported = NoteImageStorage.importFromUri(this@MainActivity, sharedImageUri)
                    val paths = listOfNotNull(imported)
                    if (paths.isNotEmpty() || !sharedText.isNullOrBlank() || !sharedSubject.isNullOrBlank()) {
                        widgetDeepLinkFlow.value = WidgetDeepLink.CreateNote(
                            initialTitle = sharedSubject?.ifBlank { null },
                            initialContent = sharedText?.ifBlank { null },
                            initialImagePaths = paths
                        )
                    }
                }
            } else if (!sharedText.isNullOrBlank() || !sharedSubject.isNullOrBlank()) {
                widgetDeepLinkFlow.value = WidgetDeepLink.CreateNote(
                    initialTitle = sharedSubject?.ifBlank { null },
                    initialContent = sharedText?.ifBlank { null }
                )
            }
            return
        }
        QuickNoteWidgetContract.parseWidgetDeepLink(intent)?.let { deepLink ->
            widgetDeepLinkFlow.value = deepLink
        }
    }

    override fun onDestroy() {
        networkMonitor?.unregister()
        networkMonitor = null
        super.onDestroy()
    }
}
