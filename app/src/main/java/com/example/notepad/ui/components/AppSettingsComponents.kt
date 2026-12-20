package com.example.notepad.ui.components

import android.app.TimePickerDialog
import android.content.Intent
import androidx.core.net.toUri
import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notepad.data.preferences.AppColorPalette
import com.example.notepad.data.preferences.NotificationSettings
import com.example.notepad.data.preferences.PERSONALIZATION_COLOR_PRESETS
import com.example.notepad.data.preferences.QuietHoursBehavior
import com.example.notepad.data.sync.CloudSyncUiState
import com.example.notepad.reminder.NotificationChannelManager
import com.example.notepad.reminder.NotificationExperienceLogic
import com.example.notepad.ui.theme.AppRadii
import com.example.notepad.ui.theme.ColorContrastUtils
import com.example.notepad.ui.theme.LocalCustomButtonColors

/**
 * 提醒與系統通知設定分類區塊（含總開關、權限檢查、每日摘要、勿擾時段與測試通知）
 */
@Composable
internal fun SettingsNotificationSection(
    notificationSettings: NotificationSettings,
    hasPermission: Boolean,
    canScheduleExactAlarms: Boolean,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onNotificationsToggled: (Boolean) -> Unit,
    onRequestNotificationPermission: (String) -> Unit,
    onDailyDigestChanged: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onQuietHoursChanged: (
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        behavior: QuietHoursBehavior
    ) -> Unit
) {
    val context = LocalContext.current
    val notificationsEnabled = notificationSettings.notificationsEnabled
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
        summary = summary,
        expanded = expanded,
        onToggle = onToggle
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
                                        onRequestNotificationPermission(Manifest.permission.POST_NOTIFICATIONS)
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
                                    "package:${context.packageName}".toUri()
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
}

/**
 * 雲端同步與本機 ZIP 備份設定分類區塊
 */
@Composable
internal fun SettingsCloudSyncSection(
    syncUiState: CloudSyncUiState,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    isBackupBusy: Boolean,
    onSyncNow: () -> Unit,
    onOpenCloudSyncSettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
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
        summary = summary,
        expanded = expanded,
        onToggle = onToggle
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
}

/**
 * 可摺疊之設定分類卡片元件（點擊標題列後展開或收合該分類底下的細項設定）
 */
@Composable
internal fun SettingsCategorySection(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "settings_section_border"
    )
    val containerColor by animateColorAsState(
        targetValue = if (expanded) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(durationMillis = 180),
        label = "settings_section_bg"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "settings_chevron_rotation"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadii.card),
        border = BorderStroke(
            width = if (expanded) 1.4.dp else 0.9.dp,
            color = borderColor
        ),
        color = containerColor
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收合分類" else "展開分類",
                    tint = if (expanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.rotate(chevronRotation)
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
 * 5 款整套主題配色視覺預覽選取列（以迷你紙卡預覽背景、浮卡、主色與點綴色）
 */
@Composable
internal fun ColorPalettePreviewRow(
    selectedPalette: AppColorPalette,
    onPaletteSelected: (AppColorPalette) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(AppColorPalette.entries, key = { it.name }) { palette ->
            val isSelected = palette == selectedPalette
            val primaryColor = Color(palette.previewPrimaryLong)
            val canvasColor = Color(palette.previewCanvasLong)
            val cardColor = Color(palette.previewSurfaceLong)
            val accentColor = Color(palette.previewAccentLong)

            Surface(
                modifier = Modifier
                    .width(96.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPaletteSelected(palette) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                },
                border = BorderStroke(
                    width = if (isSelected) 1.8.dp else 0.9.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(canvasColor)
                            .border(0.6.dp, Color(0x22000000), RoundedCornerShape(9.dp))
                            .padding(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(primaryColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(cardColor)
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(primaryColor.copy(alpha = 0.55f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                            }
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "已選取",
                                    tint = ColorContrastUtils.bestOnBackgroundColor(primaryColor),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = palette.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

/**
 * 可共用之精選色票選擇列（含淺色與深色色塊，並自動計算打勾圖示清晰反色）
 */
@Composable
internal fun PresetSwatchRow(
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
