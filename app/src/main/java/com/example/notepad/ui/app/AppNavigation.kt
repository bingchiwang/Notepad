package com.example.notepad.ui.app

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.example.notepad.calendar.LunarCalendarFacade
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.data.preferences.QuietHoursBehavior
import com.example.notepad.data.preferences.SyncPreferences
import com.example.notepad.data.preferences.ThemeMode
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.data.repository.TaskRepository
import com.example.notepad.data.sync.BackupPreview
import com.example.notepad.data.sync.CloudSyncManager
import com.example.notepad.data.sync.GoogleDriveAuthHelper
import com.example.notepad.data.sync.GoogleDriveAuthStartResult
import com.example.notepad.data.sync.LocalBackupManager
import com.example.notepad.reminder.NotificationExperienceLogic
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.reminder.TimetableReminderScheduler
import com.example.notepad.search.GlobalSearchScope
import com.example.notepad.ui.components.AppSettingsDialog
import com.example.notepad.ui.components.BackupRestoreConfirmDialog
import com.example.notepad.ui.components.CloudSyncDialog
import com.example.notepad.ui.components.GlobalSearchDialog
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.screens.CalendarScreen
import com.example.notepad.ui.screens.NoteEditorScreen
import com.example.notepad.ui.screens.NotesScreen
import com.example.notepad.ui.screens.PomodoroScreen
import com.example.notepad.ui.screens.ScheduleScreen
import com.example.notepad.ui.screens.TaskDetailScreen
import com.example.notepad.ui.screens.TaskScreen
import com.example.notepad.ui.screens.TimetableScreen
import com.example.notepad.widget.CalendarWidgetDateFontSize
import com.example.notepad.widget.CalendarWidgetPreferences
import com.example.notepad.widget.CalendarWidgetUpdater
import com.example.notepad.widget.TimetableWidgetUpdater
import com.example.notepad.widget.WidgetAppearanceHelper
import com.example.notepad.widget.WidgetAppearancePreferences
import com.example.notepad.widget.WidgetDeepLink
import com.example.notepad.widget.WidgetOpacityLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 應用程式全局導航架構（遵循操作規範 1、6 & 系統欄安全防護）
 * - 使用 statusBarsPadding、navigationBarsPadding 與 displayCutoutPadding 避免介面與按鈕被手機導覽列、狀態欄或挖孔遮擋
 * - 在所有主要頁面保留一致的底部導覽方式與頂部主題／通知設定入口
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AppNavigation(
    taskRepository: TaskRepository,
    noteRepository: NoteRepository,
    calendarFacade: LunarCalendarFacade,
    themePreferences: ThemePreferences,
    notificationPreferences: NotificationPreferences,
    noteDraftPreferences: NoteDraftPreferences,
    timetablePreferences: TimetablePreferences,
    syncPreferences: SyncPreferences,
    cloudSyncManager: CloudSyncManager,
    googleDriveAuthHelper: GoogleDriveAuthHelper,
    modifier: Modifier = Modifier,
    localBackupManager: LocalBackupManager? = null,
    pendingWidgetDeepLink: WidgetDeepLink? = null,
    onConsumeWidgetDeepLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val personalization by themePreferences.personalizationFlow.collectAsState(
        initial = PersonalizationSettings()
    )
    val isNotesGridLayout by themePreferences.notesGridLayoutFlow.collectAsState(initial = false)
    val currentThemeMode = personalization.themeMode
    val todayHeaderSubtitle = remember(calendarFacade) {
        val now = Date()
        val solarPart = SimpleDateFormat("M月d日 E", Locale.TRADITIONAL_CHINESE).format(now)
        val lunarPart = calendarFacade.getLunarDate(now).getFormattedString()
        "$solarPart・農曆$lunarPart"
    }
    val notificationSettings by notificationPreferences.settingsFlow.collectAsState(
        initial = NotificationSettings()
    )
    val notificationsEnabled = notificationSettings.notificationsEnabled
    val syncUiState by cloudSyncManager.uiState.collectAsState()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCloudSyncDialog by remember { mutableStateOf(false) }
    var showGlobalSearchDialog by remember { mutableStateOf(false) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var pendingRestoreTarget by remember { mutableStateOf<Pair<Uri, BackupPreview>?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { targetUri ->
        val manager = localBackupManager ?: return@rememberLauncherForActivityResult
        if (targetUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBackupBusy = true
            try {
                val result = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(targetUri)
                        ?: return@withContext null
                    stream.use { manager.exportBackup(it) }
                }
                if (result == null) {
                    showFeedback(context, "匯出備份失敗：無法開啟目標檔案")
                } else {
                    showFeedback(context, result.message)
                }
            } catch (e: Exception) {
                showFeedback(context, "匯出備份失敗：${e.localizedMessage ?: "發生錯誤"}")
            } finally {
                isBackupBusy = false
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        val manager = localBackupManager ?: return@rememberLauncherForActivityResult
        if (sourceUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBackupBusy = true
            try {
                val inspectResult = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(sourceUri)
                        ?: return@withContext Result.failure<BackupPreview>(IllegalStateException("無法讀取所選檔案"))
                    stream.use { manager.inspectBackup(it) }
                }
                inspectResult
                    .onSuccess { preview ->
                        pendingRestoreTarget = sourceUri to preview
                    }
                    .onFailure { err ->
                        showFeedback(context, "無法讀取備份檔：${err.localizedMessage ?: "格式不正確"}")
                    }
            } catch (e: Exception) {
                showFeedback(context, "無法讀取備份檔：${e.localizedMessage ?: "發生錯誤"}")
            } finally {
                isBackupBusy = false
            }
        }
    }

    fun updatePersonalization(feedbackText: String, action: suspend () -> Unit) {
        coroutineScope.launch {
            try {
                action()
                syncPreferences.markSettingsPending()
                cloudSyncManager.requestSyncOnDataChanged()
                showFeedback(context, feedbackText)
            } catch (e: Exception) {
                showFeedback(context, "個人化設定更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
            }
        }
    }

    val topLevelRoutes = remember {
        setOf(NotesRoute, TaskRoute, TimetableRoute, CalendarRoute, ScheduleRoute)
    }

    val navigationState = rememberNavigationState(
        startRoute = NotesRoute,
        topLevelRoutes = topLevelRoutes
    )
    val navigator = remember { Navigator(navigationState) }
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>()

    var activePomodoroTask by remember { mutableStateOf<String?>("自由專注") }
    var openAddToDoFromWidget by remember { mutableStateOf(false) }
    var initialTaskTrackFromWidget by remember { mutableStateOf<Int?>(null) }
    var calendarDateFromWidget by remember { mutableStateOf<Long?>(null) }
    var openCalendarQuickAddFromWidget by remember { mutableStateOf(false) }
    var scheduleTabOnLaunch by remember { mutableStateOf<Int?>(null) }

    val currentTopRoute = navigationState.topLevelRoute
    val currentLeafRoute = navigationState.backStacks[currentTopRoute]?.lastOrNull() ?: currentTopRoute
    val isDetailScreen = currentLeafRoute is NoteEditorRoute || currentLeafRoute is TaskDetailRoute
    val visibleNavTabs = personalization.visibleNavTabs

    // 當使用者自訂移除主介面「課表」分頁時，若目前正停留在課表頁則自動切回首個可見分頁
    LaunchedEffect(personalization.showTimetableTab) {
        if (!personalization.showTimetableTab && navigationState.topLevelRoute == TimetableRoute) {
            navigationState.topLevelRoute = personalization.visibleNavTabs.firstOrNull()?.toNavRoute() ?: NotesRoute
        }
    }

    // 處理來自桌面小工具（快速記事／待辦事項／今日行程）的深度連結導航
    LaunchedEffect(pendingWidgetDeepLink) {
        val deepLink = pendingWidgetDeepLink ?: return@LaunchedEffect
        when (deepLink) {
            is WidgetDeepLink.CreateNote -> {
                navigationState.topLevelRoute = NotesRoute
                navigationState.backStacks[NotesRoute]?.let { notesStack ->
                    while (notesStack.size > 1) {
                        notesStack.removeLastOrNull()
                    }
                    notesStack.add(
                        NoteEditorRoute(
                            noteId = null,
                            initialCategoryId = deepLink.categoryId,
                            initialTitle = deepLink.initialTitle,
                            initialContent = deepLink.initialContent,
                            initialImagePaths = deepLink.initialImagePaths,
                            autoLaunchVoice = deepLink.autoLaunchVoice
                        )
                    )
                }
            }
            is WidgetDeepLink.EditNote -> {
                navigationState.topLevelRoute = NotesRoute
                navigationState.backStacks[NotesRoute]?.let { notesStack ->
                    while (notesStack.size > 1) {
                        notesStack.removeLastOrNull()
                    }
                    notesStack.add(NoteEditorRoute(noteId = deepLink.noteId))
                }
            }
            is WidgetDeepLink.OpenToDoTab -> {
                navigationState.topLevelRoute = TaskRoute
                navigationState.backStacks[TaskRoute]?.let { taskStack ->
                    while (taskStack.size > 1) {
                        taskStack.removeLastOrNull()
                    }
                }
                initialTaskTrackFromWidget = 0
                openAddToDoFromWidget = deepLink.openAddDialog
            }
            is WidgetDeepLink.OpenToDoDetail -> {
                navigationState.topLevelRoute = TaskRoute
                navigationState.backStacks[TaskRoute]?.let { taskStack ->
                    while (taskStack.size > 1) {
                        taskStack.removeLastOrNull()
                    }
                    taskStack.add(TaskDetailRoute(deepLink.taskId))
                }
            }
            is WidgetDeepLink.OpenScheduleTab -> {
                navigationState.topLevelRoute = ScheduleRoute
                navigationState.backStacks[ScheduleRoute]?.let { scheduleStack ->
                    while (scheduleStack.size > 1) {
                        scheduleStack.removeLastOrNull()
                    }
                }
                scheduleTabOnLaunch = 0
            }
            is WidgetDeepLink.OpenPomodoroTab -> {
                navigationState.topLevelRoute = ScheduleRoute
                navigationState.backStacks[ScheduleRoute]?.let { scheduleStack ->
                    while (scheduleStack.size > 1) {
                        scheduleStack.removeLastOrNull()
                    }
                }
                scheduleTabOnLaunch = 1
            }
            is WidgetDeepLink.OpenRemindersTrack -> {
                navigationState.topLevelRoute = TaskRoute
                navigationState.backStacks[TaskRoute]?.let { taskStack ->
                    while (taskStack.size > 1) {
                        taskStack.removeLastOrNull()
                    }
                }
                initialTaskTrackFromWidget = 1
            }
            is WidgetDeepLink.OpenTimetableTab -> {
                navigationState.topLevelRoute = TimetableRoute
                navigationState.backStacks[TimetableRoute]?.let { timetableStack ->
                    while (timetableStack.size > 1) {
                        timetableStack.removeLastOrNull()
                    }
                }
                if (!personalization.showTimetableTab) {
                    showFeedback(context, "已開啟課表（底部列目前已隱藏課表，可於設定中心加回）")
                }
            }
            is WidgetDeepLink.OpenCalendarDay -> {
                navigationState.topLevelRoute = CalendarRoute
                navigationState.backStacks[CalendarRoute]?.let { calendarStack ->
                    while (calendarStack.size > 1) {
                        calendarStack.removeLastOrNull()
                    }
                }
                calendarDateFromWidget = deepLink.dateMillis
                openCalendarQuickAddFromWidget = deepLink.openQuickAdd
            }
        }
        onConsumeWidgetDeepLink()
    }

    val entryProvider = entryProvider<NavKey> {
        entry<NotesRoute>(
            metadata = ListDetailSceneStrategy.listPane(
                detailPlaceholder = { Text("請選取一篇記事以瀏覽或編輯") }
            )
        ) {
            NotesScreen(
                noteRepository = noteRepository,
                noteDraftPreferences = noteDraftPreferences,
                onAddNoteClick = {
                    navigator.navigate(NoteEditorRoute(noteId = null))
                },
                onVoiceQuickNoteClick = { transcript, categoryId ->
                    navigator.navigate(
                        NoteEditorRoute(
                            noteId = null,
                            initialCategoryId = categoryId,
                            initialContent = transcript
                        )
                    )
                },
                onNoteClick = { noteId ->
                    navigator.navigate(NoteEditorRoute(noteId = noteId))
                },
                isGridView = isNotesGridLayout,
                onToggleGridView = {
                    coroutineScope.launch {
                        themePreferences.setNotesGridLayout(!isNotesGridLayout)
                    }
                }
            )
        }

        entry<NoteEditorRoute>(
            metadata = ListDetailSceneStrategy.detailPane()
        ) { key ->
            NoteEditorScreen(
                noteId = key.noteId,
                noteRepository = noteRepository,
                noteDraftPreferences = noteDraftPreferences,
                taskRepository = taskRepository,
                onNavigateBack = { navigator.goBack() },
                initialCategoryId = key.initialCategoryId,
                initialCreatedAtMillis = key.initialCreatedAtMillis,
                initialTitle = key.initialTitle,
                initialContent = key.initialContent,
                initialImagePaths = key.initialImagePaths,
                autoLaunchVoice = key.autoLaunchVoice
            )
        }

        entry<TaskRoute>(
            metadata = ListDetailSceneStrategy.listPane(
                detailPlaceholder = { Text("請選取一項待做事項以查看詳細內容") }
            )
        ) {
            TaskScreen(
                taskRepository = taskRepository,
                calendarFacade = calendarFacade,
                onTaskClick = { taskId ->
                    navigator.navigate(TaskDetailRoute(taskId))
                },
                onStartPomodoro = { taskName ->
                    activePomodoroTask = taskName
                    scheduleTabOnLaunch = 1
                    navigator.navigate(ScheduleRoute)
                },
                notificationsEnabled = notificationsEnabled,
                openAddToDoOnLaunch = openAddToDoFromWidget,
                onConsumeOpenAddToDo = { openAddToDoFromWidget = false },
                initialTrackOnLaunch = initialTaskTrackFromWidget,
                onConsumeInitialTrack = { initialTaskTrackFromWidget = null }
            )
        }

        entry<TaskDetailRoute>(
            metadata = ListDetailSceneStrategy.detailPane()
        ) { key ->
            TaskDetailScreen(
                taskId = key.taskId,
                taskRepository = taskRepository,
                notificationsEnabled = notificationsEnabled,
                onNavigateBack = { navigator.goBack() }
            )
        }

        entry<TimetableRoute> {
            TimetableScreen(
                timetablePreferences = timetablePreferences,
                onTimetableChanged = {
                    TimetableWidgetUpdater.notifyDataChanged(context)
                    cloudSyncManager.requestSyncOnDataChanged()
                    coroutineScope.launch(Dispatchers.IO) {
                        TimetableReminderScheduler.syncSchedule(context)
                    }
                }
            )
        }

        entry<CalendarRoute> {
            CalendarScreen(
                calendarFacade = calendarFacade,
                taskRepository = taskRepository,
                notificationsEnabled = notificationsEnabled,
                personalization = personalization,
                noteRepository = noteRepository,
                onNoteClick = { noteId ->
                    navigator.navigate(NoteEditorRoute(noteId = noteId))
                },
                onToDoClick = { taskId ->
                    navigator.navigate(TaskDetailRoute(taskId = taskId))
                },
                onQuickCreateNoteForDate = { targetDateMillis ->
                    navigator.navigate(
                        NoteEditorRoute(
                            noteId = null,
                            initialCreatedAtMillis = targetDateMillis
                        )
                    )
                },
                initialSelectedDateMillis = calendarDateFromWidget,
                onConsumeInitialDate = { calendarDateFromWidget = null },
                openQuickAddOnLaunch = openCalendarQuickAddFromWidget,
                onConsumeOpenQuickAdd = { openCalendarQuickAddFromWidget = false }
            )
        }

        entry<ScheduleRoute> {
            ScheduleScreen(
                taskRepository = taskRepository,
                initialTab = scheduleTabOnLaunch,
                onConsumeInitialTab = { scheduleTabOnLaunch = null },
                initialPomodoroTaskTitle = activePomodoroTask
            )
        }

        entry<PomodoroRoute> {
            PomodoroScreen(
                taskRepository = taskRepository,
                initialTaskTitle = activePomodoroTask
            )
        }
    }

    // 整體容器安全避開頂部狀態欄、相機挖孔與手機底部系統導覽列，避免任何按鈕或內容遭遮擋
    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
    ) {
        val navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            navigationDrawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
        val navItemColors = NavigationSuiteDefaults.itemColors(
            navigationBarItemColors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )

        NavigationSuiteScaffold(
            modifier = Modifier.fillMaxSize(),
            navigationSuiteColors = navigationSuiteColors,
            navigationSuiteItems = {
                visibleNavTabs.forEach { tab ->
                    val route = tab.toNavRoute()
                    item(
                        selected = currentTopRoute == route,
                        onClick = { navigator.navigate(route) },
                        icon = { Icon(tab.navIcon(), contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        colors = navItemColors
                    )
                }
            }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 所有頂層主畫面顯示一致的 DayFlow 暖紙頂部列（品牌月暈徽章 + 今日農曆副標 + 膠囊快捷操作群）
                if (!isDetailScreen) {
                    val (headerIcon, headerTitle) = when (currentTopRoute) {
                        NotesRoute -> Icons.Default.EditNote to "記事本"
                        TaskRoute -> Icons.AutoMirrored.Filled.List to "待辦與提醒"
                        TimetableRoute -> Icons.Default.TableChart to "每週課表"
                        CalendarRoute -> Icons.Default.DateRange to "月曆"
                        ScheduleRoute -> Icons.Default.Schedule to "時間規畫表"
                        else -> Icons.Default.EditNote to "記事本"
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedContent(
                                targetState = headerIcon to headerTitle,
                                transitionSpec = {
                                    (fadeIn() + slideInVertically { it / 4 }) togetherWith
                                        (fadeOut() + slideOutVertically { -it / 4 })
                                },
                                label = "header_title_transition",
                                modifier = Modifier.weight(1f)
                            ) { (animatedIcon, animatedTitle) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(modifier = Modifier.size(38.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = animatedIcon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                        // 呼應 DayFlow 右上暖金彎月點綴
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiary)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = animatedTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = todayHeaderSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    // 0. 跨模組全域搜尋入口
                                    IconButton(
                                        onClick = { showGlobalSearchDialog = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "全域搜尋",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    // 1. 雲端同步狀態指示與管理入口
                                    val syncIcon = when {
                                        syncUiState.isSyncing -> Icons.Default.CloudSync
                                        !syncUiState.syncSettings.syncEnabled ||
                                            !syncUiState.isOnline ||
                                            !syncUiState.isCloudConfigured -> Icons.Default.CloudOff
                                        syncUiState.pendingCount > 0 -> Icons.Default.CloudUpload
                                        else -> Icons.Default.CloudDone
                                    }
                                    val syncTint = when {
                                        syncUiState.isSyncing -> MaterialTheme.colorScheme.primary
                                        !syncUiState.isOnline || !syncUiState.isCloudConfigured -> MaterialTheme.colorScheme.error
                                        syncUiState.pendingCount > 0 -> MaterialTheme.colorScheme.tertiary
                                        syncUiState.syncSettings.syncEnabled -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    IconButton(
                                        onClick = { showCloudSyncDialog = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (syncUiState.pendingCount > 0) {
                                                    Badge {
                                                        val label = if (syncUiState.pendingCount > 99) {
                                                            "99+"
                                                        } else {
                                                            syncUiState.pendingCount.toString()
                                                        }
                                                        Text(label)
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = syncIcon,
                                                contentDescription = "雲端同步狀態",
                                                tint = syncTint,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }

                                    // 2. 一鍵循環切換外觀模式（跟隨系統 -> 淺色模式 -> 深色模式）
                                    val themeIcon = when (currentThemeMode) {
                                        ThemeMode.LIGHT -> Icons.Default.LightMode
                                        ThemeMode.DARK -> Icons.Default.DarkMode
                                        ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                    }
                                    IconButton(
                                        onClick = {
                                            val nextMode = when (currentThemeMode) {
                                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                                ThemeMode.LIGHT -> ThemeMode.DARK
                                                ThemeMode.DARK -> ThemeMode.SYSTEM
                                            }
                                            updatePersonalization("已切換為${nextMode.label}") {
                                                themePreferences.setThemeMode(nextMode)
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = themeIcon,
                                            contentDescription = "一鍵切換主題模式",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    // 3. 設定中心入口（若提醒總開關已關閉，於右上顯示紅點提醒）
                                    IconButton(
                                        onClick = { showSettingsDialog = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (!notificationsEnabled) {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(8.dp)
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = "設定中心",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                }

                NavDisplay(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    entries = navigationState.toEntries(entryProvider),
                    onBack = { navigator.goBack() },
                    sceneStrategies = listOf(listDetailStrategy)
                )
            }
        }
    }

    if (showSettingsDialog) {
        var widgetDateFontSize by remember {
            mutableStateOf(CalendarWidgetPreferences(context).getGlobalDateFontSize())
        }
        var widgetOpacityPercent by remember {
            mutableIntStateOf(WidgetAppearancePreferences(context).getGlobalOpacityPercent())
        }
        LaunchedEffect(syncUiState.syncSettings.settingsUpdatedAt) {
            widgetOpacityPercent = WidgetAppearancePreferences(context).getGlobalOpacityPercent()
        }

        AppSettingsDialog(
            personalization = personalization,
            notificationSettings = notificationSettings,
            syncUiState = syncUiState,
            widgetDateFontSize = widgetDateFontSize,
            onWidgetDateFontSizeSelected = { fontSize ->
                widgetDateFontSize = fontSize
                CalendarWidgetUpdater.updateAllWidgetsDateFontSize(context, fontSize)
                showFeedback(context, "已調整小工具月曆日期字體為「${fontSize.label}」")
            },
            widgetOpacityPercent = widgetOpacityPercent,
            onWidgetOpacityPreviewChanged = { previewPercent ->
                widgetOpacityPercent = previewPercent
            },
            onWidgetOpacityCommitted = { committedPercent ->
                widgetOpacityPercent = committedPercent
                WidgetAppearanceHelper.updateAllWidgetsOpacity(context, committedPercent)
                coroutineScope.launch {
                    syncPreferences.markSettingsPending()
                    cloudSyncManager.requestSyncOnDataChanged()
                }
                showFeedback(
                    context,
                    "已將全部桌面小工具背景不透明度設為 ${WidgetOpacityLogic.formatSummary(committedPercent)}"
                )
            },
            onThemeModeSelected = { mode ->
                updatePersonalization("已切換為${mode.label}") {
                    themePreferences.setThemeMode(mode)
                }
            },
            onColorPaletteSelected = { palette ->
                updatePersonalization("已套用「${palette.label}」主題配色") {
                    themePreferences.setColorPalette(palette)
                }
            },
            onDynamicColorChanged = { enabled ->
                val feedback = if (enabled) {
                    if (personalization.buttonColorLong != null) {
                        "已開啟系統桌布動態色彩（清除自訂按鍵色後生效）"
                    } else {
                        "已套用系統桌布動態色彩"
                    }
                } else {
                    "已關閉系統桌布動態色彩"
                }
                updatePersonalization(feedback) {
                    themePreferences.setDynamicColorEnabled(enabled)
                }
            },
            onButtonColorSelected = { colorLong ->
                val feedback = if (colorLong == null) "已恢復預設按鍵顏色" else "已套用自訂按鍵顏色（文字對比已同步優化）"
                updatePersonalization(feedback) {
                    themePreferences.setButtonColor(colorLong)
                }
            },
            onCalendarStyleSelected = { style ->
                updatePersonalization("已切換月曆樣式為「${style.label}」") {
                    themePreferences.setCalendarStyle(style)
                }
            },
            onCalendarAccentColorSelected = { colorLong ->
                val feedback = if (colorLong == null) "月曆選色已恢復依樣式預設" else "已更新月曆選取色（文字對比已同步保護）"
                updatePersonalization(feedback) {
                    themePreferences.setCalendarAccentColor(colorLong)
                }
            },
            onFontScaleSelected = { fontScale ->
                updatePersonalization("已調整字體大小為「${fontScale.label}」") {
                    themePreferences.setFontScale(fontScale)
                }
            },
            onShowTimetableTabChanged = { show ->
                val feedback = if (show) {
                    "已於主介面顯示「課表」分頁"
                } else {
                    "已自主介面移除「課表」分頁（原課表資料已保留，可隨時加回）"
                }
                updatePersonalization(feedback) {
                    themePreferences.setShowTimetableTab(show)
                }
            },
            onNavTabOrderChanged = { newOrder ->
                updatePersonalization("已更新主介面導覽列順序") {
                    themePreferences.setNavTabOrder(newOrder)
                }
            },
            onResetNavBarDefaults = {
                updatePersonalization("已恢復主介面導覽列預設顯示與順序") {
                    themePreferences.resetNavBarDefaults()
                }
            },
            onResetPersonalization = {
                widgetDateFontSize = CalendarWidgetDateFontSize.MEDIUM
                CalendarWidgetUpdater.updateAllWidgetsDateFontSize(
                    context = context,
                    fontSize = CalendarWidgetDateFontSize.MEDIUM
                )
                widgetOpacityPercent = WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT
                WidgetAppearanceHelper.updateAllWidgetsOpacity(
                    context = context,
                    opacityPercent = WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT
                )
                updatePersonalization("已重設外觀、導覽列、小工具與字體大小為預設值") {
                    themePreferences.resetPersonalizationDefaults()
                }
            },
            onNotificationsToggled = { enabled ->
                coroutineScope.launch {
                    try {
                        ReminderScheduler.toggleNotificationsMasterSwitch(
                            context = context,
                            taskRepository = taskRepository,
                            notificationPreferences = notificationPreferences,
                            enabled = enabled
                        )
                        syncPreferences.markSettingsPending()
                        cloudSyncManager.requestSyncOnDataChanged()
                        showFeedback(
                            context,
                            if (enabled) "已開啟提醒通知並恢復未來排程" else "已關閉提醒通知功能"
                        )
                    } catch (e: Exception) {
                        showFeedback(context, "通知設定更新失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDailyDigestChanged = { enabled, hour, minute ->
                coroutineScope.launch {
                    try {
                        notificationPreferences.setDailyDigest(enabled, hour, minute)
                        val updatedSettings = notificationPreferences.getSettingsOnce()
                        ReminderScheduler.syncDailyDigestSchedule(context, updatedSettings)
                        syncPreferences.markSettingsPending()
                        cloudSyncManager.requestSyncOnDataChanged()
                        val timeText = NotificationExperienceLogic.formatHourMinute(hour, minute)
                        showFeedback(
                            context,
                            if (enabled) "已開啟每日摘要（每日 $timeText 推播）" else "已關閉每日摘要通知"
                        )
                    } catch (e: Exception) {
                        showFeedback(context, "每日摘要設定失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onQuietHoursChanged = { enabled, startHour, startMinute, endHour, endMinute, behavior ->
                coroutineScope.launch {
                    try {
                        notificationPreferences.setQuietHours(
                            enabled = enabled,
                            startHour = startHour,
                            startMinute = startMinute,
                            endHour = endHour,
                            endMinute = endMinute,
                            behavior = behavior
                        )
                        val updatedSettings = notificationPreferences.getSettingsOnce()
                        syncPreferences.markSettingsPending()
                        cloudSyncManager.requestSyncOnDataChanged()
                        val rangeText = NotificationExperienceLogic.formatQuietHoursRange(updatedSettings)
                        showFeedback(
                            context,
                            if (enabled) {
                                "已啟用勿擾時段 $rangeText（${behavior.label}）"
                            } else {
                                "已關閉勿擾時段"
                            }
                        )
                    } catch (e: Exception) {
                        showFeedback(context, "勿擾時段設定失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onSyncNow = {
                coroutineScope.launch {
                    try {
                        val result = cloudSyncManager.syncNow(isManual = true)
                        showFeedback(context, result.message)
                    } catch (e: Exception) {
                        showFeedback(context, "雲端同步失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onOpenCloudSyncSettings = {
                showSettingsDialog = false
                showCloudSyncDialog = true
            },
            isBackupBusy = isBackupBusy,
            onExportBackup = {
                if (localBackupManager == null) {
                    showFeedback(context, "本機備份服務尚未就緒")
                } else {
                    exportBackupLauncher.launch(LocalBackupManager.buildDefaultFileName())
                }
            },
            onImportBackup = {
                if (localBackupManager == null) {
                    showFeedback(context, "本機備份服務尚未就緒")
                } else {
                    importBackupLauncher.launch(
                        arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                    )
                }
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showCloudSyncDialog) {
        var isAuthorizingGoogle by remember { mutableStateOf(false) }
        var googleAuthError by remember { mutableStateOf<String?>(null) }

        val googleAuthLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                coroutineScope.launch {
                    isAuthorizingGoogle = true
                    googleAuthError = null
                    try {
                        val profile = googleDriveAuthHelper.completeAuthorizationFromResult(
                            activityContext = context,
                            resultData = result.data
                        )
                        syncPreferences.updateGoogleDriveAccount(
                            email = profile.email,
                            displayName = profile.displayName
                        )
                        showFeedback(context, "已連結 Google 帳號：${profile.email}")
                        val syncResult = cloudSyncManager.syncNow(isManual = true)
                        showFeedback(context, syncResult.message)
                    } catch (e: Exception) {
                        val msg = e.localizedMessage ?: "Google 帳號授權解析失敗"
                        googleAuthError = msg
                        showFeedback(context, msg)
                    } finally {
                        isAuthorizingGoogle = false
                    }
                }
            } else {
                isAuthorizingGoogle = false
                googleAuthError = "已取消連結 Google 帳號"
                showFeedback(context, "已取消連結 Google 帳號")
            }
        }

        CloudSyncDialog(
            uiState = syncUiState,
            isAuthorizingGoogle = isAuthorizingGoogle,
            googleAuthError = googleAuthError,
            onAuthorizeGoogleDrive = {
                coroutineScope.launch {
                    isAuthorizingGoogle = true
                    googleAuthError = null
                    try {
                        when (val startResult = googleDriveAuthHelper.beginAuthorization(context)) {
                            is GoogleDriveAuthStartResult.Authorized -> {
                                val profile = startResult.profile
                                syncPreferences.updateGoogleDriveAccount(
                                    email = profile.email,
                                    displayName = profile.displayName
                                )
                                showFeedback(context, "已連結 Google 帳號：${profile.email}")
                                isAuthorizingGoogle = false
                                val syncResult = cloudSyncManager.syncNow(isManual = true)
                                showFeedback(context, syncResult.message)
                            }

                            is GoogleDriveAuthStartResult.NeedsUserResolution -> {
                                googleAuthLauncher.launch(
                                    IntentSenderRequest.Builder(startResult.intentSender).build()
                                )
                            }
                        }
                    } catch (e: Exception) {
                        val msg = e.localizedMessage ?: "啟動 Google 帳號授權失敗"
                        googleAuthError = msg
                        showFeedback(context, msg)
                        isAuthorizingGoogle = false
                    }
                }
            },
            onDisconnectGoogleDrive = {
                coroutineScope.launch {
                    try {
                        syncPreferences.clearGoogleDriveAccount()
                        googleAuthError = null
                        showFeedback(context, "已中斷 Google 雲端硬碟連結")
                    } catch (e: Exception) {
                        showFeedback(context, "中斷連結失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onSaveConfig = { enabled ->
                coroutineScope.launch {
                    try {
                        val current = syncPreferences.getSyncSettingsOnce()
                        syncPreferences.updateConfiguration(
                            cloudProvider = com.example.notepad.data.preferences.CloudBackendProvider.GOOGLE_DRIVE,
                            syncEnabled = enabled,
                            syncAccountId = current.syncAccountId
                        )
                        showFeedback(context, "已儲存 Google 雲端同步設定")
                        if (enabled) {
                            cloudSyncManager.requestSyncOnDataChanged()
                        }
                    } catch (e: Exception) {
                        showFeedback(context, "雲端設定儲存失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onSyncNow = { enabled ->
                coroutineScope.launch {
                    try {
                        val current = syncPreferences.getSyncSettingsOnce()
                        syncPreferences.updateConfiguration(
                            cloudProvider = com.example.notepad.data.preferences.CloudBackendProvider.GOOGLE_DRIVE,
                            syncEnabled = enabled,
                            syncAccountId = current.syncAccountId
                        )
                        val result = cloudSyncManager.syncNow(isManual = true)
                        showFeedback(context, result.message)
                    } catch (e: Exception) {
                        showFeedback(context, "雲端同步失敗: ${e.localizedMessage ?: "發生錯誤"}")
                    }
                }
            },
            onDismiss = { showCloudSyncDialog = false }
        )
    }

    pendingRestoreTarget?.let { (sourceUri, preview) ->
        BackupRestoreConfirmDialog(
            preview = preview,
            isRestoring = isBackupBusy,
            onDismiss = { pendingRestoreTarget = null },
            onConfirm = { restoreMode ->
                val manager = localBackupManager ?: run {
                    pendingRestoreTarget = null
                    return@BackupRestoreConfirmDialog
                }
                coroutineScope.launch {
                    isBackupBusy = true
                    try {
                        val result = withContext(Dispatchers.IO) {
                            val stream = context.contentResolver.openInputStream(sourceUri)
                                ?: return@withContext null
                            stream.use { manager.restoreBackup(it, mode = restoreMode) }
                        }
                        if (result == null) {
                            showFeedback(context, "還原備份失敗：無法讀取所選檔案")
                        } else {
                            if (result.succeeded) {
                                withContext(Dispatchers.IO) {
                                    result.removedReminderIds.forEach { reminderId ->
                                        ReminderScheduler.cancelReminder(context, reminderId)
                                        ReminderScheduler.dismissNotification(context, reminderId)
                                    }
                                    ReminderScheduler.rescheduleUpcomingReminders(context)
                                    val latestNotif = notificationPreferences.getSettingsOnce()
                                    ReminderScheduler.syncDailyDigestSchedule(context, latestNotif)
                                    TimetableReminderScheduler.syncSchedule(context)
                                }
                                WidgetAppearanceHelper.refreshAllWidgets(context)
                                cloudSyncManager.requestSyncOnDataChanged()
                                pendingRestoreTarget = null
                            }
                            showFeedback(context, result.message)
                        }
                    } catch (e: Exception) {
                        showFeedback(context, "還原備份失敗：${e.localizedMessage ?: "發生錯誤"}")
                    } finally {
                        isBackupBusy = false
                    }
                }
            }
        )
    }

    if (showGlobalSearchDialog) {
        val searchNotes by noteRepository.allNotes.collectAsState(initial = emptyList())
        val searchToDos by taskRepository.allToDos.collectAsState(initial = emptyList())
        val searchReminders by taskRepository.allReminders.collectAsState(initial = emptyList())
        val searchTimeBlocks by taskRepository.allTimeBlocks.collectAsState(initial = emptyList())
        val searchTimetable by timetablePreferences.timetableFlow.collectAsState(initial = TimetableState())

        GlobalSearchDialog(
            notes = searchNotes,
            todos = searchToDos,
            reminders = searchReminders,
            timetableState = searchTimetable,
            timeBlocks = searchTimeBlocks,
            onDismiss = { showGlobalSearchDialog = false },
            onResultClick = { result ->
                showGlobalSearchDialog = false
                when (result.scope) {
                    GlobalSearchScope.NOTE -> result.noteId?.let { id ->
                        navigationState.topLevelRoute = NotesRoute
                        navigator.navigate(NoteEditorRoute(noteId = id))
                    }
                    GlobalSearchScope.TODO -> result.todoId?.let { id ->
                        navigationState.topLevelRoute = TaskRoute
                        navigator.navigate(TaskDetailRoute(taskId = id))
                    }
                    GlobalSearchScope.REMINDER -> {
                        navigationState.topLevelRoute = TaskRoute
                        initialTaskTrackFromWidget = 1
                    }
                    GlobalSearchScope.TIMETABLE -> {
                        navigationState.topLevelRoute = TimetableRoute
                    }
                    GlobalSearchScope.SCHEDULE,
                    GlobalSearchScope.ALL -> {
                        navigationState.topLevelRoute = ScheduleRoute
                        scheduleTabOnLaunch = 0
                    }
                }
            }
        )
    }
}
