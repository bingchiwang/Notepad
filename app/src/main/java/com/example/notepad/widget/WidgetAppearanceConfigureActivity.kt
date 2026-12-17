package com.example.notepad.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.ui.components.AppButtonThemeDefaults
import com.example.notepad.ui.components.showFeedback
import com.example.notepad.ui.theme.NotepadTheme
import kotlinx.coroutines.launch

/**
 * 通用桌面小工具透明度設定頁面（供待辦事項、今日行程與每週課表小工具長按「設定」時使用）
 *
 * 搭配 `widgetFeatures="reconfigurable|configuration_optional"`：
 * 首次拖放至桌面可直接加入不中斷，後續長按小工具即可針對單一實例或全部小工具調整背景透明度。
 */
class WidgetAppearanceConfigureActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val appWidgetManager = AppWidgetManager.getInstance(this)
        val providerClassName = appWidgetManager?.getAppWidgetInfo(appWidgetId)?.provider?.className
        val (widgetDisplayName, previewLine) = when (providerClassName) {
            ToDoWidgetProvider::class.java.name -> "待辦事項小工具" to "☑ 準備簡報・高優先・明天到期"
            TodayScheduleWidgetProvider::class.java.name -> "今日行程小工具" to "今日完成進度 3 / 5 · 60%"
            TimetableWidgetProvider::class.java.name -> "每週課表小工具" to "第 1 節 08:10-09:00 · 微積分"
            CalendarWidgetProvider::class.java.name -> "月曆桌面小工具" to "15 初六 · 週日家庭聚餐"
            QuickNoteWidgetProvider::class.java.name -> "快速記事小工具" to "讀書筆記摘要與待辦清單"
            else -> "桌面小工具" to "完成今日待辦與行程檢視"
        }

        val themePreferences = ThemePreferences(this)
        val appearancePrefs = WidgetAppearancePreferences(this)
        val initialOpacity = appearancePrefs.getOpacityPercent(appWidgetId)

        setContent {
            val personalization by themePreferences.personalizationFlow.collectAsState(
                initial = PersonalizationSettings()
            )
            val useDarkTheme = personalization.themeMode.shouldUseDarkTheme(isSystemInDarkTheme())
            var selectedOpacity by remember { mutableIntStateOf(initialOpacity) }

            LaunchedEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT
                    ) { useDarkTheme }
                )
            }

            fun saveAndFinish(applyToAll: Boolean) {
                lifecycleScope.launch {
                    val normalized = WidgetOpacityLogic.normalizePercent(selectedOpacity)
                    if (applyToAll) {
                        WidgetAppearanceHelper.updateAllWidgetsOpacity(
                            context = this@WidgetAppearanceConfigureActivity,
                            opacityPercent = normalized
                        )
                        com.example.notepad.data.preferences.SyncPreferences(
                            this@WidgetAppearanceConfigureActivity
                        ).markSettingsPending()
                    } else {
                        appearancePrefs.setInstanceOpacityPercent(appWidgetId, normalized)
                        refreshSingleWidget(appWidgetManager, providerClassName, appWidgetId)
                    }
                    val resultValue = Intent().apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    }
                    setResult(RESULT_OK, resultValue)
                    val scopeLabel = if (applyToAll) "全部桌面小工具" else widgetDisplayName
                    showFeedback(
                        this@WidgetAppearanceConfigureActivity,
                        "已將${scopeLabel}背景不透明度設為 ${WidgetOpacityLogic.formatSummary(normalized)}"
                    )
                    finish()
                }
            }

            NotepadTheme(
                darkTheme = useDarkTheme,
                personalization = personalization
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = { finish() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "取消"
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Opacity,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "設定$widgetDisplayName",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "自由調整此桌面小工具的背景透明度以搭配手機桌布；亦可選擇一次套用至所有 DayFlow 桌面小工具。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            WidgetOpacityControlCard(
                                opacityPercent = selectedOpacity,
                                onOpacityPreviewChanged = { selectedOpacity = it },
                                onOpacityCommitted = { selectedOpacity = it },
                                previewTitle = widgetDisplayName,
                                previewLine = previewLine
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { saveAndFinish(applyToAll = false) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = AppButtonThemeDefaults.filledColors(),
                                border = AppButtonThemeDefaults.filledBorder(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "套用至此小工具",
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = { saveAndFinish(applyToAll = true) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "同步套用至全部小工具",
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun refreshSingleWidget(
        manager: AppWidgetManager?,
        providerClassName: String?,
        widgetId: Int
    ) {
        if (manager == null) return
        val ids = intArrayOf(widgetId)
        when (providerClassName) {
            ToDoWidgetProvider::class.java.name ->
                ToDoWidgetProvider.updateWidgetsInternal(this, manager, ids)
            TodayScheduleWidgetProvider::class.java.name ->
                TodayScheduleWidgetProvider.updateWidgetsInternal(this, manager, ids)
            TimetableWidgetProvider::class.java.name ->
                TimetableWidgetProvider.updateWidgetsInternal(this, manager, ids)
            CalendarWidgetProvider::class.java.name ->
                CalendarWidgetProvider.updateWidgetsInternal(this, manager, ids)
            QuickNoteWidgetProvider::class.java.name ->
                QuickNoteWidgetProvider.updateWidgetsInternal(this, manager, ids)
            else -> WidgetAppearanceHelper.refreshAllWidgets(this)
        }
    }
}
