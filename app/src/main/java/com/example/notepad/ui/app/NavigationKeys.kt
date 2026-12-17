package com.example.notepad.ui.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import com.example.notepad.data.preferences.MainNavTab
import kotlinx.serialization.Serializable

/**
 * 應用程式全局導覽路由鍵值定義（採用 Navigation 3 型別安全路由，遵循操作規範 6）
 */
@Serializable
data object NotesRoute : NavKey

@Serializable
data class NoteEditorRoute(
    val noteId: Int? = null,
    val initialCategoryId: Int? = null,
    val initialCreatedAtMillis: Long? = null,
    val initialTitle: String? = null,
    val initialContent: String? = null,
    val initialImagePaths: List<String> = emptyList(),
    val autoLaunchVoice: Boolean = false
) : NavKey

@Serializable
data object TaskRoute : NavKey

@Serializable
data class TaskDetailRoute(val taskId: Int) : NavKey

@Serializable
data object TimetableRoute : NavKey

@Serializable
data object CalendarRoute : NavKey

@Serializable
data object ScheduleRoute : NavKey

@Serializable
data object PomodoroRoute : NavKey

/**
 * 將主介面導覽分頁列舉對應至 Navigation 3 頂層路由（DRY 共用轉換）
 */
fun MainNavTab.toNavRoute(): NavKey = when (this) {
    MainNavTab.NOTES -> NotesRoute
    MainNavTab.TASK -> TaskRoute
    MainNavTab.TIMETABLE -> TimetableRoute
    MainNavTab.CALENDAR -> CalendarRoute
    MainNavTab.SCHEDULE -> ScheduleRoute
}

/**
 * 將主介面導覽分頁列舉對應至標準圖示（供主介面導覽列與設定中心共用）
 */
fun MainNavTab.navIcon(): ImageVector = when (this) {
    MainNavTab.NOTES -> Icons.Default.EditNote
    MainNavTab.TASK -> Icons.AutoMirrored.Filled.List
    MainNavTab.TIMETABLE -> Icons.Default.TableChart
    MainNavTab.CALENDAR -> Icons.Default.DateRange
    MainNavTab.SCHEDULE -> Icons.Default.Schedule
}
