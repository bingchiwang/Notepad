package com.example.notepad.ui.components

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notepad.data.preferences.AppFontScale
import com.example.notepad.data.preferences.CalendarStyle
import com.example.notepad.data.preferences.MainNavTab
import com.example.notepad.data.preferences.MainNavTabLogic
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.PERSONALIZATION_COLOR_PRESETS
import com.example.notepad.data.preferences.PersonalizationSettings
import com.example.notepad.data.preferences.QuietHoursBehavior
import com.example.notepad.data.preferences.ThemeMode
import com.example.notepad.data.sync.CloudSyncUiState
import com.example.notepad.reminder.NotificationChannelManager
import com.example.notepad.reminder.NotificationExperienceLogic
import com.example.notepad.reminder.ReminderScheduler
import com.example.notepad.ui.app.navIcon
import com.example.notepad.ui.theme.CalendarThemeResolver
import com.example.notepad.ui.theme.ColorContrastUtils
import com.example.notepad.ui.theme.LocalCustomButtonColors
import com.example.notepad.widget.CalendarWidgetDateFontSize
import com.example.notepad.widget.WidgetOpacityControlCard
import com.example.notepad.widget.WidgetOpacityLogic

/**
 * 設定管理中心的六大摺疊分類列舉（預設全數收合，點擊分類項目後才展開對應設定）
 */
private enum class SettingsCategory {
    THEME_AND_BUTTON,
    MAIN_NAV_BAR,
    CALENDAR_AND_WIDGET,
    FONT_SCALE,
    NOTIFICATIONS,
    CLOUD_SYNC
}

/**
 * 個人化設定管理中心對話框（採用分類摺疊架構，點擊分類後展開設定）
 *
 * 整合六大分類模組：
 * 1. 主題與按鍵外觀（淺／深／系統模式、自訂按鍵顏色與全域文字高對比自動防重色）
 * 2. 主介面導覽列（課表分頁自由顯示／移除、全部導覽分頁位置交換與排序）
 * 3. 月曆與桌面小工具（小工具月曆日期字體大小、App 月曆視覺樣式與選取底色）
 * 4. 全局字體大小（即時全局縮放與預覽）
 * 5. 提醒與系統通知（通知總開關與 Android 8.0+ / 13+ 權限狀態檢查）
 * 6. Google 雲端硬碟同步（連線狀態檢視、一鍵同步與連線設定入口）
 */
@Composable
fun AppSettingsDialog(
    personalization: PersonalizationSettings,
    notificationSettings: NotificationSettings,
    syncUiState: CloudSyncUiState,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onButtonColorSelected: (Long?) -> Unit,
    onCalendarStyleSelected: (CalendarStyle) -> Unit,
    onCalendarAccentColorSelected: (Long?) -> Unit,
    onFontScaleSelected: (AppFontScale) -> Unit,
    onResetPersonalization: () -> Unit,
    onNotificationsToggled: (Boolean) -> Unit,
    onDailyDigestChanged: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onQuietHoursChanged: (
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        behavior: QuietHoursBehavior
    ) -> Unit,
    onSyncNow: () -> Unit,
    onOpenCloudSyncSettings: () -> Unit,
    onDismiss: () -> Unit,
    widgetDateFontSize: CalendarWidgetDateFontSize = CalendarWidgetDateFontSize.MEDIUM,
    onWidgetDateFontSizeSelected: (CalendarWidgetDateFontSize) -> Unit = {},
    widgetOpacityPercent: Int = WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT,
    onWidgetOpacityPreviewChanged: (Int) -> Unit = {},
    onWidgetOpacityCommitted: (Int) -> Unit = {},
    onShowTimetableTabChanged: (Boolean) -> Unit = {},
    onNavTabOrderChanged: (List<MainNavTab>) -> Unit = {},
    onResetNavBarDefaults: () -> Unit = {},
    isBackupBusy: Boolean = false,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val notificationsEnabled = notificationSettings.notificationsEnabled
    var hasPermission by remember {
        mutableStateOf(ReminderScheduler.hasNotificationPermission(context))
    }
    var canScheduleExactAlarms by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }

    // 預設所有分類皆為收合狀態（null），使用者點擊任一分類後才展開設定內容
    var expandedCategory by remember { mutableStateOf<SettingsCategory?>(null) }

    fun toggleCategory(category: SettingsCategory) {
        expandedCategory = if (expandedCategory == category) null else category
    }

    // 自訂 Hex 色碼輸入狀態
    var hexColorInput by remember(personalization.buttonColorLong) {
        mutableStateOf(
            personalization.buttonColorLong?.let { ColorContrastUtils.formatHexColor(it) } ?: ""
        )
    }
    var hexInputError by remember { mutableStateOf<String?>(null) }

    // 從系統通知或精準鬧鐘設定返回 App 時，自動重新確認通知與精準鬧鐘權限狀態
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = ReminderScheduler.hasNotificationPermission(context)
                canScheduleExactAlarms = ReminderScheduler.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted && ReminderScheduler.hasNotificationPermission(context)
        if (hasPermission) {
            showFeedback(context, "已取得系統通知權限")
        } else {
            showFeedback(context, "通知權限尚未開啟，請至系統設定授權")
        }
    }

    val useDarkTheme = personalization.themeMode.shouldUseDarkTheme(isSystemInDarkTheme())
    val activeColorScheme = MaterialTheme.colorScheme
    val calendarPreviewPalette = remember(
        personalization.calendarStyle,
        personalization.calendarAccentColorLong,
        useDarkTheme,
        activeColorScheme
    ) {
        CalendarThemeResolver.resolvePalette(
            style = personalization.calendarStyle,
            customAccentColorLong = personalization.calendarAccentColorLong,
            darkTheme = useDarkTheme,
            themeColorScheme = activeColorScheme
        )
    }

    val normalizedNavOrder = remember(personalization.navTabOrder) {
        MainNavTabLogic.normalizeOrder(personalization.navTabOrder)
    }
    val visibleNavTabs = remember(normalizedNavOrder, personalization.showTimetableTab) {
        MainNavTabLogic.resolveVisibleTabs(
            order = normalizedNavOrder,
            showTimetableTab = personalization.showTimetableTab
        )
    }
    var selectedTabForSwap by remember { mutableStateOf<MainNavTab?>(null) }

    fun handleTabSwapTap(tab: MainNavTab) {
        val pending = selectedTabForSwap
        when {
            pending == null -> selectedTabForSwap = tab
            pending == tab -> selectedTabForSwap = null
            else -> {
                selectedTabForSwap = null
                onNavTabOrderChanged(
                    MainNavTabLogic.swapTabs(
                        order = normalizedNavOrder,
                        first = pending,
                        second = tab
                    )
                )
            }
        }
    }

    val hasCustomNavBar = !personalization.showTimetableTab ||
        normalizedNavOrder != MainNavTab.DEFAULT_ORDER

    val hasAnyCustomStyle = personalization.buttonColorLong != null ||
        personalization.calendarStyle != CalendarStyle.CLASSIC ||
        personalization.calendarAccentColorLong != null ||
        personalization.fontScale != AppFontScale.MEDIUM ||
        widgetDateFontSize != CalendarWidgetDateFontSize.MEDIUM ||
        widgetOpacityPercent != WidgetOpacityLogic.DEFAULT_OPACITY_PERCENT ||
        hasCustomNavBar

    // 各分類收合時的目前設定摘要文字
    val themeSummary = buildString {
        append(personalization.themeMode.label)
        append("・")
        if (personalization.buttonColorLong != null) {
            append("自訂按鍵色 (${ColorContrastUtils.formatHexColor(personalization.buttonColorLong)})")
        } else {
            append("預設按鍵色")
        }
    }
    val navBarSummary = MainNavTabLogic.buildSettingsSummary(
        order = normalizedNavOrder,
        showTimetableTab = personalization.showTimetableTab
    )
    val calendarAndWidgetSummary =
        "不透明度：${WidgetOpacityLogic.normalizePercent(widgetOpacityPercent)}%・字體：${widgetDateFontSize.label}・月曆：${personalization.calendarStyle.label}"
    val fontScaleSummary = "目前比例：${personalization.fontScale.label}"
    val notificationSummary = NotificationExperienceLogic.buildSettingsSummary(
        settings = notificationSettings,
        hasPermission = hasPermission,
        canScheduleExactAlarms = canScheduleExactAlarms
    )
    val cloudSyncSummary = when {
        syncUiState.isSyncing -> "正在同步資料..."
        syncUiState.isCloudConfigured -> {
            val pendingInfo = if (syncUiState.pendingCount > 0) {
                "待上傳 ${syncUiState.pendingCount} 筆"
            } else {
                "無待同步異動"
            }
            "已連結 Google 帳號・$pendingInfo"
        }
        else -> "尚未連結 Google 帳號"
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 頂部標題與一鍵重設
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "⚙️ 設定中心",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "請點選下方分類展開並調整設定",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (hasAnyCustomStyle) {
                        TextButton(onClick = onResetPersonalization) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "重設個人化設定",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("重設", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // === 分類 1：主題與按鍵外觀 ===
                SettingsCategorySection(
                    icon = Icons.Default.Palette,
                    title = "主題與按鍵外觀",
                    summary = themeSummary,
                    expanded = expandedCategory == SettingsCategory.THEME_AND_BUTTON,
                    onToggle = { toggleCategory(SettingsCategory.THEME_AND_BUTTON) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 1A. 淺色 / 深色 / 跟隨系統切換
                        ThemeMode.entries.forEach { mode ->
                            val isSelected = mode == personalization.themeMode
                            val icon = when (mode) {
                                ThemeMode.LIGHT -> Icons.Default.LightMode
                                ThemeMode.DARK -> Icons.Default.DarkMode
                                ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                            }
                            val description = when (mode) {
                                ThemeMode.LIGHT -> "固定使用明亮舒適的淺色介面"
                                ThemeMode.DARK -> "固定使用護眼省電的深色介面"
                                ThemeMode.SYSTEM -> "自動依據手機系統設定切換淺色或深色"
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onThemeModeSelected(mode) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = mode.label,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onThemeModeSelected(mode) }
                                    )
                                }
                            }
                        }

                        // 1B. 自訂按鍵顏色（含對比度自動防重色與 Hex 輸入）
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "自訂按鍵顏色",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (personalization.buttonColorLong != null) {
                                        TextButton(
                                            onClick = {
                                                hexInputError = null
                                                onButtonColorSelected(null)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("恢復主題預設", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                PresetSwatchRow(
                                    selectedColorLong = personalization.buttonColorLong,
                                    onColorSelected = {
                                        hexInputError = null
                                        onButtonColorSelected(it)
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = hexColorInput,
                                        onValueChange = {
                                            hexColorInput = it
                                            hexInputError = null
                                        },
                                        label = { Text("自訂色碼 (#RRGGBB)") },
                                        placeholder = { Text("#2196F3 或 #FFFFFF") },
                                        isError = hexInputError != null,
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val parsed = ColorContrastUtils.parseHexColorOrNull(hexColorInput)
                                            if (parsed == null) {
                                                hexInputError = "格式需為 6 碼十六進位（例如 #FFEB3B）"
                                                showFeedback(context, hexInputError!!)
                                            } else {
                                                hexInputError = null
                                                onButtonColorSelected(parsed)
                                            }
                                        }
                                    ) {
                                        Text("套用")
                                    }
                                }
                                hexInputError?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                val customBtnColors = LocalCustomButtonColors.current
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            showFeedback(context, "按鍵對比效果清晰可辨！")
                                        },
                                        colors = AppButtonThemeDefaults.filledColors(),
                                        border = AppButtonThemeDefaults.filledBorder(),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("按鍵效果預覽", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Text(
                                        text = if (customBtnColors.contentColor == ColorContrastUtils.DARK_INK) {
                                            "淺色按鍵已自動搭配深墨文字"
                                        } else {
                                            "深色按鍵已自動搭配亮白文字"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // === 分類 2：主介面導覽列（課表分頁顯示／移除與全部項目順序交換） ===
                SettingsCategorySection(
                    icon = Icons.Default.SwapHoriz,
                    title = "主介面導覽列",
                    summary = navBarSummary,
                    expanded = expandedCategory == SettingsCategory.MAIN_NAV_BAR,
                    onToggle = {
                        selectedTabForSwap = null
                        toggleCategory(SettingsCategory.MAIN_NAV_BAR)
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 2A. 課表分頁自由顯示／移除開關（其餘四項核心分頁不可移除）
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TableChart,
                                    contentDescription = null,
                                    tint = if (personalization.showTimetableTab) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "主介面顯示「課表」分頁",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "僅課表可自由移除或加回（隱藏後原課表資料仍完整保留），其餘 4 項核心分頁不可移除。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = personalization.showTimetableTab,
                                    onCheckedChange = { enabled ->
                                        selectedTabForSwap = null
                                        onShowTimetableTabChanged(enabled)
                                    }
                                )
                            }
                        }

                        // 2B. 即時底部導覽列預覽與順序交換操作
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "分頁順序與位置交換",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (hasCustomNavBar) {
                                        TextButton(
                                            onClick = {
                                                selectedTabForSwap = null
                                                onResetNavBarDefaults()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("恢復預設", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                // 底部導覽即時預覽列
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        visibleNavTabs.forEach { tab ->
                                            val isSelectedForSwap = selectedTabForSwap == tab
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (isSelectedForSwap) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                    )
                                                    .clickable { handleTabSwapTap(tab) }
                                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = tab.navIcon(),
                                                    contentDescription = tab.label,
                                                    tint = if (isSelectedForSwap) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = tab.label,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (isSelectedForSwap) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelectedForSwap) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                val swapHint = if (selectedTabForSwap != null) {
                                    "已選取「${selectedTabForSwap!!.label}」，點選另一分頁即可直接交換位置（再點一次取消）"
                                } else {
                                    "點選任兩個分頁可直接交換位置，或使用右側 ↑ ↓ 調整左右順序"
                                }
                                Text(
                                    text = swapHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selectedTabForSwap != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (selectedTabForSwap != null) FontWeight.SemiBold else FontWeight.Normal
                                )

                                // 可見分頁排序清單（點擊任兩列互換，或使用 ↑ / ↓ 微調）
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    visibleNavTabs.forEachIndexed { visibleIndex, tab ->
                                        val isPicked = selectedTabForSwap == tab
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPicked) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            border = BorderStroke(
                                                width = if (isPicked) 1.5.dp else 0.8.dp,
                                                color = if (isPicked) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { handleTabSwapTap(tab) }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isPicked) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.primaryContainer
                                                            }
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${visibleIndex + 1}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isPicked) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        }
                                                    )
                                                }

                                                Icon(
                                                    imageVector = tab.navIcon(),
                                                    contentDescription = tab.label,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = tab.label,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        if (!tab.isRemovable) {
                                                            Icon(
                                                                imageVector = Icons.Default.Lock,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(11.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = if (tab.isRemovable) {
                                                                "選用・可於上方開關移除"
                                                            } else {
                                                                "核心分頁・不可移除"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (tab.isRemovable) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            }
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = {
                                                        selectedTabForSwap = null
                                                        onNavTabOrderChanged(
                                                            MainNavTabLogic.moveVisibleTab(
                                                                order = normalizedNavOrder,
                                                                showTimetableTab = personalization.showTimetableTab,
                                                                tab = tab,
                                                                direction = -1
                                                            )
                                                        )
                                                    },
                                                    enabled = visibleIndex > 0,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.KeyboardArrowUp,
                                                        contentDescription = "往前移動「${tab.label}」",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        selectedTabForSwap = null
                                                        onNavTabOrderChanged(
                                                            MainNavTabLogic.moveVisibleTab(
                                                                order = normalizedNavOrder,
                                                                showTimetableTab = personalization.showTimetableTab,
                                                                tab = tab,
                                                                direction = 1
                                                            )
                                                        )
                                                    },
                                                    enabled = visibleIndex < visibleNavTabs.lastIndex,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.KeyboardArrowDown,
                                                        contentDescription = "往後移動「${tab.label}」",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 課表移除後仍清楚呈現於下方，方便隨時一鍵加回主介面
                                if (!personalization.showTimetableTab) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.TableChart,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "課表（已自底部導覽移除）",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "資料與桌面小工具皆已保留，可隨時加回並調整位置",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    selectedTabForSwap = null
                                                    onShowTimetableTabChanged(true)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("加回", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // === 分類 3：月曆與桌面小工具（含小工具月曆日期字體大小調整） ===
                SettingsCategorySection(
                    icon = Icons.Default.CalendarMonth,
                    title = "月曆與桌面小工具",
                    summary = calendarAndWidgetSummary,
                    expanded = expandedCategory == SettingsCategory.CALENDAR_AND_WIDGET,
                    onToggle = { toggleCategory(SettingsCategory.CALENDAR_AND_WIDGET) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 2A. 全部五大桌面小工具背景不透明度（全域調整，亦可長按單一小工具個別微調）
                        WidgetOpacityControlCard(
                            opacityPercent = widgetOpacityPercent,
                            onOpacityPreviewChanged = onWidgetOpacityPreviewChanged,
                            onOpacityCommitted = onWidgetOpacityCommitted,
                            description = "一次將全部五款桌面小工具背景設為霧面磨砂半透明（文字與按鈕保持不透明），亦可長按單一小工具個別微調；受 Android 系統限制，第三方小工具無法即時模糊後方桌布。"
                        )

                        // 2B. 桌面小工具月曆日期字體大小設定
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "小工具月曆日期字體大小",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${widgetDateFontSize.dayNumberSp}sp",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CalendarWidgetDateFontSize.entries.forEach { sizeOption ->
                                        val selected = sizeOption == widgetDateFontSize
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onWidgetDateFontSizeSelected(sizeOption) },
                                            label = {
                                                Text(
                                                    text = sizeOption.label,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    textAlign = TextAlign.Center,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                Text(
                                    text = "同步套用至桌面月曆小工具（國曆：${widgetDateFontSize.dayNumberSp}sp ／ 農曆：${widgetDateFontSize.lunarSp}sp）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // 小工具日期字級即時預覽列
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp, horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "14",
                                                fontSize = widgetDateFontSize.dayNumberSp.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFD32F2F)
                                            )
                                            Text(
                                                text = "初五",
                                                fontSize = widgetDateFontSize.lunarSp.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "15",
                                                fontSize = widgetDateFontSize.dayNumberSp.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "中秋節",
                                                fontSize = widgetDateFontSize.lunarSp.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "16",
                                                fontSize = widgetDateFontSize.dayNumberSp.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "十七",
                                                fontSize = widgetDateFontSize.lunarSp.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2B. App 內月曆視覺樣式與重點色
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "App 月曆視覺樣式",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(CalendarStyle.entries) { style ->
                                        val selected = style == personalization.calendarStyle
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onCalendarStyleSelected(style) },
                                            label = { Text(style.label) }
                                        )
                                    }
                                }
                                Text(
                                    text = personalization.calendarStyle.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "自訂月曆選取底色（可選）",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (personalization.calendarAccentColorLong != null) {
                                        TextButton(
                                            onClick = { onCalendarAccentColorSelected(null) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("依樣式預設", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                PresetSwatchRow(
                                    selectedColorLong = personalization.calendarAccentColorLong,
                                    onColorSelected = { onCalendarAccentColorSelected(it) }
                                )

                                // 迷你月曆即時預覽（驗證週日紅／節慶紅與選日底色防重色反差）
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = calendarPreviewPalette.cardBgColor,
                                    border = calendarPreviewPalette.cardBorderColor?.let { BorderStroke(1.dp, it) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(calendarPreviewPalette.cellShape)
                                                .background(calendarPreviewPalette.todayBgColor)
                                                .border(
                                                    1.dp,
                                                    calendarPreviewPalette.todayBorderColor,
                                                    calendarPreviewPalette.cellShape
                                                )
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "14",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = calendarPreviewPalette.resolveDayNumberColor(
                                                        isSelected = false,
                                                        dayOfWeekIndex = 0
                                                    )
                                                )
                                                Text(
                                                    text = "穀雨",
                                                    fontSize = 10.sp,
                                                    color = calendarPreviewPalette.resolveLunarLabelColor(
                                                        isSelected = false,
                                                        hasFestival = false,
                                                        hasSolarTerm = true
                                                    )
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(calendarPreviewPalette.cellShape)
                                                .background(calendarPreviewPalette.selectedBgColor)
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "15",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = calendarPreviewPalette.resolveDayNumberColor(
                                                        isSelected = true,
                                                        dayOfWeekIndex = 0
                                                    )
                                                )
                                                Text(
                                                    text = "端午節",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = calendarPreviewPalette.resolveLunarLabelColor(
                                                        isSelected = true,
                                                        hasFestival = true,
                                                        hasSolarTerm = false
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // === 分類 3：全局字體大小 ===
                SettingsCategorySection(
                    icon = Icons.Default.FormatSize,
                    title = "全局字體大小",
                    summary = fontScaleSummary,
                    expanded = expandedCategory == SettingsCategory.FONT_SCALE,
                    onToggle = { toggleCategory(SettingsCategory.FONT_SCALE) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(AppFontScale.entries) { fontScaleOption ->
                                FilterChip(
                                    selected = fontScaleOption == personalization.fontScale,
                                    onClick = { onFontScaleSelected(fontScaleOption) },
                                    label = { Text(fontScaleOption.label) }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "字體大小預覽標題（${personalization.fontScale.label}）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "所有記事內容、待辦清單、月曆與提醒字體皆已依此比例調整。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // === 分類 4：提醒與系統通知 ===
                SettingsCategorySection(
                    icon = if (notificationsEnabled) {
                        Icons.Default.Notifications
                    } else {
                        Icons.Default.NotificationsOff
                    },
                    iconTint = if (notificationsEnabled && hasPermission) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    title = "提醒與系統通知",
                    summary = notificationSummary,
                    expanded = expandedCategory == SettingsCategory.NOTIFICATIONS,
                    onToggle = { toggleCategory(SettingsCategory.NOTIFICATIONS) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "啟用提醒通知功能",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (notificationsEnabled) {
                                            "開啟中：將在預定時間準時發送提醒"
                                        } else {
                                            "已關閉：停止發送通知並暫停排程"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = onNotificationsToggled
                                )
                            }
                        }

                        if (!hasPermission) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "⚠️ 尚未授與系統通知權限，提醒時間到時將無法顯示通知。",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            Button(
                                                colors = AppButtonThemeDefaults.filledColors(),
                                                border = AppButtonThemeDefaults.filledBorder(),
                                                onClick = {
                                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            ) {
                                                Text("申請通知權限")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val settingsIntent =
                                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                                    }
                                                context.startActivity(settingsIntent)
                                            }
                                        ) {
                                            Text("開啟系統設定")
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "✅ Android 系統通知權限已就緒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        // Android 12+ 精準鬧鐘狀態檢查與引導
                        if (!canScheduleExactAlarms) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "⚠️ 尚未開啟「鬧鐘與提醒」精準權限，休眠時提醒可能會延遲數分鐘。",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val exactIntent = Intent(
                                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:${context.packageName}")
                                            ).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            runCatching { context.startActivity(exactIntent) }
                                                .onFailure {
                                                    showFeedback(context, "請至系統設定＞應用程式開啟鬧鐘與提醒權限")
                                                }
                                        }
                                    ) {
                                        Text("開啟精準鬧鐘權限")
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "✅ 精準鬧鐘已就緒（準時送達不延遲）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        // 每日摘要通知卡片
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "每日摘要通知",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (notificationSettings.dailyDigestEnabled) {
                                                val t = NotificationExperienceLogic.formatHourMinute(
                                                    notificationSettings.dailyDigestHour,
                                                    notificationSettings.dailyDigestMinute
                                                )
                                                "每日 $t 推送逾期、今日待辦與行程總覽"
                                            } else {
                                                "於固定時刻彙整當日待辦、逾期與行程"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = notificationSettings.dailyDigestEnabled,
                                        enabled = notificationsEnabled,
                                        onCheckedChange = { enabled ->
                                            onDailyDigestChanged(
                                                enabled,
                                                notificationSettings.dailyDigestHour,
                                                notificationSettings.dailyDigestMinute
                                            )
                                        }
                                    )
                                }

                                AnimatedVisibility(visible = notificationsEnabled && notificationSettings.dailyDigestEnabled) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val digestPresets = listOf(7 to 30, 8 to 30, 9 to 0, 21 to 0)
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            items(digestPresets) { (presetHour, presetMinute) ->
                                                val selected = notificationSettings.dailyDigestHour == presetHour &&
                                                    notificationSettings.dailyDigestMinute == presetMinute
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        onDailyDigestChanged(true, presetHour, presetMinute)
                                                    },
                                                    label = {
                                                        Text(
                                                            NotificationExperienceLogic.formatHourMinute(
                                                                presetHour,
                                                                presetMinute
                                                            )
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                TimePickerDialog(
                                                    context,
                                                    { _, pickedHour, pickedMinute ->
                                                        onDailyDigestChanged(true, pickedHour, pickedMinute)
                                                    },
                                                    notificationSettings.dailyDigestHour,
                                                    notificationSettings.dailyDigestMinute,
                                                    true
                                                ).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "自訂摘要時間（目前 ${
                                                    NotificationExperienceLogic.formatHourMinute(
                                                        notificationSettings.dailyDigestHour,
                                                        notificationSettings.dailyDigestMinute
                                                    )
                                                }）",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 勿擾時段卡片
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "勿擾時段",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (notificationSettings.quietHoursEnabled) {
                                                val range = NotificationExperienceLogic.formatQuietHoursRange(
                                                    notificationSettings
                                                )
                                                "$range・${notificationSettings.quietHoursBehavior.label}"
                                            } else {
                                                "設定夜間或休息時段靜音或順延提醒"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = notificationSettings.quietHoursEnabled,
                                        enabled = notificationsEnabled,
                                        onCheckedChange = { enabled ->
                                            onQuietHoursChanged(
                                                enabled,
                                                notificationSettings.quietHoursStartHour,
                                                notificationSettings.quietHoursStartMinute,
                                                notificationSettings.quietHoursEndHour,
                                                notificationSettings.quietHoursEndMinute,
                                                notificationSettings.quietHoursBehavior
                                            )
                                        }
                                    )
                                }

                                AnimatedVisibility(visible = notificationsEnabled && notificationSettings.quietHoursEnabled) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    TimePickerDialog(
                                                        context,
                                                        { _, pickedHour, pickedMinute ->
                                                            onQuietHoursChanged(
                                                                true,
                                                                pickedHour,
                                                                pickedMinute,
                                                                notificationSettings.quietHoursEndHour,
                                                                notificationSettings.quietHoursEndMinute,
                                                                notificationSettings.quietHoursBehavior
                                                            )
                                                        },
                                                        notificationSettings.quietHoursStartHour,
                                                        notificationSettings.quietHoursStartMinute,
                                                        true
                                                    ).show()
                                                },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "開始 ${
                                                        NotificationExperienceLogic.formatHourMinute(
                                                            notificationSettings.quietHoursStartHour,
                                                            notificationSettings.quietHoursStartMinute
                                                        )
                                                    }",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    TimePickerDialog(
                                                        context,
                                                        { _, pickedHour, pickedMinute ->
                                                            onQuietHoursChanged(
                                                                true,
                                                                notificationSettings.quietHoursStartHour,
                                                                notificationSettings.quietHoursStartMinute,
                                                                pickedHour,
                                                                pickedMinute,
                                                                notificationSettings.quietHoursBehavior
                                                            )
                                                        },
                                                        notificationSettings.quietHoursEndHour,
                                                        notificationSettings.quietHoursEndMinute,
                                                        true
                                                    ).show()
                                                },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "結束 ${
                                                        NotificationExperienceLogic.formatHourMinute(
                                                            notificationSettings.quietHoursEndHour,
                                                            notificationSettings.quietHoursEndMinute
                                                        )
                                                    }",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            QuietHoursBehavior.entries.forEach { behavior ->
                                                val selected = notificationSettings.quietHoursBehavior == behavior
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        onQuietHoursChanged(
                                                            true,
                                                            notificationSettings.quietHoursStartHour,
                                                            notificationSettings.quietHoursStartMinute,
                                                            notificationSettings.quietHoursEndHour,
                                                            notificationSettings.quietHoursEndMinute,
                                                            behavior
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = behavior.label,
                                                            modifier = Modifier.fillMaxWidth(),
                                                            textAlign = TextAlign.Center
                                                        )
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        Text(
                                            text = notificationSettings.quietHoursBehavior.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // 進階工具列：系統音效頻道直達 & 一鍵發送測試通知
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    NotificationChannelManager.ensureChannels(context)
                                    val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        putExtra(
                                            Settings.EXTRA_CHANNEL_ID,
                                            NotificationChannelManager.CHANNEL_REMINDER_DEFAULT
                                        )
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    runCatching { context.startActivity(channelIntent) }
                                        .onFailure {
                                            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            runCatching { context.startActivity(fallback) }
                                        }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("音效與頻道", style = MaterialTheme.typography.labelMedium)
                            }

                            Button(
                                onClick = {
                                    val sent = NotificationChannelManager.sendTestNotification(context)
                                    if (sent) {
                                        showFeedback(context, "已發送測試通知，請查看通知列")
                                    } else {
                                        showFeedback(context, "尚未授與通知權限，無法發送測試通知")
                                    }
                                },
                                enabled = notificationsEnabled,
                                colors = AppButtonThemeDefaults.filledColors(),
                                border = AppButtonThemeDefaults.filledBorder(),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("發送測試通知", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // === 分類 5：Google 雲端硬碟同步 ===
                SettingsCategorySection(
                    icon = when {
                        syncUiState.isSyncing -> Icons.Default.CloudSync
                        !syncUiState.isOnline ||
                            !syncUiState.syncSettings.syncEnabled ||
                            !syncUiState.isCloudConfigured -> Icons.Default.CloudOff
                        else -> Icons.Default.CloudDone
                    },
                    iconTint = if (syncUiState.isOnline && syncUiState.isCloudConfigured) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    title = "雲端同步與本機備份",
                    summary = cloudSyncSummary,
                    expanded = expandedCategory == SettingsCategory.CLOUD_SYNC,
                    onToggle = { toggleCategory(SettingsCategory.CLOUD_SYNC) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val networkStateText = if (syncUiState.isOnline) "已連線" else "離線中（已保留本機異動）"
                            val cloudStateText = if (syncUiState.isCloudConfigured) {
                                val accountLabel = syncUiState.syncSettings.googleAccountEmail.ifBlank { "Google 雲端硬碟" }
                                "Google 雲端硬碟（$accountLabel）"
                            } else {
                                "尚未連結 Google 帳號"
                            }
                            val pendingText = if (syncUiState.pendingCount > 0) {
                                "待上傳 ${syncUiState.pendingCount} 筆"
                            } else {
                                "無待同步異動"
                            }
                            val lastSyncText = syncUiState.syncSettings.lastSyncAt?.let {
                                DateFormatter.formatDateTime(it)
                            } ?: "尚未同步"

                            Text(
                                text = "🌐 網路：$networkStateText  ｜  ☁️ 雲端：$cloudStateText",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "⏳ 待同步：$pendingText  ｜  🕒 最後同步：$lastSyncText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "📝 ${syncUiState.lastRunSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !syncUiState.isSyncing && !isBackupBusy,
                                    colors = AppButtonThemeDefaults.filledColors(),
                                    border = AppButtonThemeDefaults.filledBorder(),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    if (syncUiState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = LocalCustomButtonColors.current.contentColor
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("同步中...", style = MaterialTheme.typography.labelMedium)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("立即同步", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                OutlinedButton(
                                    onClick = onOpenCloudSyncSettings,
                                    enabled = !isBackupBusy,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("連線設定", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // 本機離線 ZIP 備份與還原（零額外權限，透過系統 SAF 儲存與選取）
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "本機離線備份與還原（ZIP）",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "打包全部記事（含圖片附件）、待辦、提醒、課表、時間規劃、番茄鐘與外觀設定（含小工具透明度）；還原前會顯示摘要並可選擇合併或覆蓋。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onExportBackup,
                                    enabled = !isBackupBusy && !syncUiState.isSyncing,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    if (isBackupBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("處理中...", style = MaterialTheme.typography.labelMedium)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.SaveAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("匯出備份", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                OutlinedButton(
                                    onClick = onImportBackup,
                                    enabled = !isBackupBusy && !syncUiState.isSyncing,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("匯入還原", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder()
                    ) {
                        Text("完成")
                    }
                }
            }
        }
    }
}

/**
 * 可摺疊之設定分類卡片元件（點擊標題列後展開或收合該分類底下的細項設定）
 */
@Composable
private fun SettingsCategorySection(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        color = if (expanded) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收合分類" else "展開分類",
                    tint = if (expanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    content()
                }
            }
        }
    }
}

/**
 * 可共用之精選色票選擇列（含淺色與深色色塊，並自動計算打勾圖示清晰反色）
 */
@Composable
private fun PresetSwatchRow(
    selectedColorLong: Long?,
    onColorSelected: (Long) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        items(PERSONALIZATION_COLOR_PRESETS) { preset ->
            val swatchColor = Color(preset.colorLong)
            val isSelected = selectedColorLong == preset.colorLong
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
            val borderWidth = if (isSelected) 2.5.dp else 1.dp

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(borderWidth, borderColor, CircleShape)
                    .clickable { onColorSelected(preset.colorLong) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = preset.name,
                        tint = ColorContrastUtils.bestOnBackgroundColor(swatchColor),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
