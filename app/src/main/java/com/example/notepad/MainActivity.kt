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
import com.example.notepad.data.local.NoteImageStorage
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.ui.app.AppNavigation
import com.example.notepad.ui.theme.NotepadTheme
import com.example.notepad.widget.QuickNoteWidgetContract
import com.example.notepad.widget.WidgetDeepLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * 應用程式主 Activity：僅負責系統列 Edge-to-Edge、深層連結／外部 `ACTION_SEND` 分派與掛載 [AppNavigation]，
 * 所有長生命週期相依實例皆委派 [DayFlowApplication.container] 管理。
 */
class MainActivity : ComponentActivity() {

    private val widgetDeepLinkFlow = MutableStateFlow<WidgetDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val container = (application as DayFlowApplication).container
        container.runStartupMaintenance()

        setContent {
            val personalization by container.themePreferences.personalizationFlow.collectAsState(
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
                        taskRepository = container.taskRepository,
                        noteRepository = container.noteRepository,
                        calendarFacade = container.calendarFacade,
                        themePreferences = container.themePreferences,
                        notificationPreferences = container.notificationPreferences,
                        noteDraftPreferences = container.noteDraftPreferences,
                        timetablePreferences = container.timetablePreferences,
                        syncPreferences = container.syncPreferences,
                        cloudSyncManager = container.cloudSyncManager,
                        googleDriveAuthHelper = container.googleDriveAuthHelper,
                        localBackupManager = container.localBackupManager,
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
}
