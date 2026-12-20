package com.example.notepad.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.notepad.data.sync.BackupPreview
import com.example.notepad.data.sync.BackupRestoreMode
import com.example.notepad.data.sync.CloudSyncUiState
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.ui.theme.AppRadii
import com.example.notepad.ui.theme.LocalCustomButtonColors

/**
 * Google 雲端硬碟同步設定與狀態管理對話框
 *
 * 顯示網路連線狀態、Google 帳號綁定狀態、待同步異動筆數與最後同步時間，
 * 提供連結／切換／中斷 Google 帳號、自動同步開關、儲存設定與「立即雙向同步」操作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncDialog(
    uiState: CloudSyncUiState,
    onAuthorizeGoogleDrive: () -> Unit,
    onDisconnectGoogleDrive: () -> Unit,
    isAuthorizingGoogle: Boolean = false,
    googleAuthError: String? = null,
    onSaveConfig: (syncEnabled: Boolean) -> Unit,
    onSyncNow: (syncEnabled: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val initialSettings = uiState.syncSettings
    var syncEnabled by remember { mutableStateOf(initialSettings.syncEnabled) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadii.sheet, topEnd = AppRadii.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
                // 標題列
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            uiState.isSyncing -> Icons.Default.CloudSync
                            !uiState.isOnline ||
                                !uiState.syncSettings.syncEnabled ||
                                !uiState.isCloudConfigured -> Icons.Default.CloudOff
                            else -> Icons.Default.CloudDone
                        },
                        contentDescription = null,
                        tint = if (uiState.isOnline && uiState.isCloudConfigured) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Text(
                        text = "Google 雲端硬碟同步",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 同步狀態摘要卡片
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val networkLabel = if (uiState.isOnline) {
                            "🌐 網路狀態：已連線"
                        } else {
                            "📡 網路狀態：離線中（已保留本機異動）"
                        }
                        Text(
                            text = networkLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (uiState.isOnline) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )

                        val engineReady = initialSettings.googleAccountEmail.isNotBlank() || uiState.isCloudConfigured
                        val engineLabel = if (initialSettings.googleAccountEmail.isNotBlank()) {
                            "☁️ 雲端服務：Google 雲端硬碟（${initialSettings.googleAccountEmail}）"
                        } else {
                            "⚠️ 雲端服務：尚未連結 Google 帳號"
                        }
                        Text(
                            text = engineLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (engineReady) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )

                        val pendingLabel = if (uiState.pendingCount > 0) {
                            "⏳ 待同步異動：${uiState.pendingCount} 筆（含記事/任務/刪除/設定）"
                        } else {
                            "✅ 待同步異動：無待上傳資料"
                        }
                        Text(
                            text = pendingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (uiState.pendingCount > 0) FontWeight.Bold else FontWeight.Normal
                        )

                        val lastSyncText = uiState.syncSettings.lastSyncAt?.let {
                            DateFormatter.formatDateTime(it)
                        } ?: "尚未成功同步"
                        Text(
                            text = "🕒 最後同步時間：$lastSyncText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "📝 同步狀態：${uiState.lastRunSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 雲端同步總開關
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "啟用自動與手動雲端同步",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "本地優先儲存，網路恢復後自動上傳，衝突採最新修改時間優先智慧合併。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = syncEnabled,
                            onCheckedChange = { syncEnabled = it }
                        )
                    }
                }

                // Google 帳號綁定操作區
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val linkedEmail = initialSettings.googleAccountEmail
                                val linkedName = initialSettings.googleDisplayName
                                Text(
                                    text = when {
                                        linkedName.isNotBlank() && linkedEmail.isNotBlank() ->
                                            "$linkedName（$linkedEmail）"
                                        linkedEmail.isNotBlank() -> linkedEmail
                                        else -> "尚未連結 Google 帳號"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "資料（含記事圖片附件與小工具全域透明度）將安全儲存在 Google 雲端硬碟專用隱藏空間（appDataFolder），登入同一帳號即可跨手機同步。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onAuthorizeGoogleDrive,
                                enabled = !isAuthorizingGoogle && !uiState.isSyncing,
                                colors = AppButtonThemeDefaults.filledColors(),
                                border = AppButtonThemeDefaults.filledBorder(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isAuthorizingGoogle) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = LocalCustomButtonColors.current.contentColor
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("授權連結中...")
                                } else {
                                    Text(
                                        if (initialSettings.googleAccountEmail.isNotBlank()) {
                                            "重新授權 / 切換帳號"
                                        } else {
                                            "連結 Google 帳號"
                                        }
                                    )
                                }
                            }

                            if (initialSettings.hasGoogleDriveConfig()) {
                                OutlinedButton(
                                    onClick = onDisconnectGoogleDrive,
                                    enabled = !isAuthorizingGoogle && !uiState.isSyncing,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LinkOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("中斷")
                                }
                            }
                        }
                    }
                }

                googleAuthError?.let { authErr ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authErr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 操作按鈕列
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSyncNow(syncEnabled) },
                        enabled = !uiState.isSyncing && !isAuthorizingGoogle,
                        colors = AppButtonThemeDefaults.filledColors(),
                        border = AppButtonThemeDefaults.filledBorder(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LocalCustomButtonColors.current.contentColor
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在雙向同步...")
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("立即雙向同步全部資料")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("關閉")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { onSaveConfig(syncEnabled) },
                            shape = RoundedCornerShape(AppRadii.control)
                        ) {
                            Text("儲存設定")
                        }
                    }
                }
        }
    }
}

/**
 * 本機 ZIP 備份還原二次確認對話框（顯示備份實際筆數並提供「合併還原」與「完整覆蓋還原」選項）
 */
@Composable
fun BackupRestoreConfirmDialog(
    preview: BackupPreview,
    isRestoring: Boolean,
    onConfirm: (BackupRestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
    val manifest = preview.manifest
    val createdText = if (manifest.createdAt > 0L) {
        DateFormatter.formatDateTime(manifest.createdAt)
    } else {
        "未知時間"
    }

    AlertDialog(
        onDismissRequest = { if (!isRestoring) onDismiss() },
        shape = RoundedCornerShape(AppRadii.dialog),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "確認還原本機備份",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(UiTestTags.BACKUP_RESTORE_SUMMARY)
                        .semantics(mergeDescendants = true) {}
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "備份時間：$createdText",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "記事 ${manifest.notesCount} 篇（分類 ${manifest.categoriesCount}）｜圖片 ${manifest.imagesCount} 張",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "待辦 ${manifest.todosCount} 筆｜提醒 ${manifest.remindersCount} 筆｜行程 ${manifest.timeBlocksCount} 筆｜番茄鐘 ${manifest.pomodorosCount} 筆",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val extraFlags = buildList {
                            if (manifest.hasTimetable) add("多學期課表")
                            if (manifest.hasSettings) add("外觀與通知設定")
                            manifest.widgetGlobalOpacityPercent?.let { add("小工具不透明度 $it%") }
                        }
                        if (extraFlags.isNotEmpty()) {
                            Text(
                                text = "包含：${extraFlags.joinToString("、")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (preview.missingImageNames.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "提醒：此備份檔有 ${preview.missingImageNames.size} 張記事參考圖片未附於 ZIP 內，還原後將自動略過該缺失路徑。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                BackupRestoreModeOption(
                    title = "合併還原（推薦）",
                    subtitle = "保留目前不重複資料；相同項目以較新修改時間為準。",
                    selected = selectedMode == BackupRestoreMode.MERGE,
                    enabled = !isRestoring,
                    onClick = { selectedMode = BackupRestoreMode.MERGE },
                    modifier = Modifier.testTag(UiTestTags.BACKUP_RESTORE_MODE_MERGE)
                )

                BackupRestoreModeOption(
                    title = "完整覆蓋還原",
                    subtitle = "清空目前本機所有資料與舊圖檔後，完全還原為此備份內容。",
                    selected = selectedMode == BackupRestoreMode.REPLACE,
                    isDestructive = true,
                    enabled = !isRestoring,
                    onClick = { selectedMode = BackupRestoreMode.REPLACE },
                    modifier = Modifier.testTag(UiTestTags.BACKUP_RESTORE_MODE_REPLACE)
                )

                if (selectedMode == BackupRestoreMode.REPLACE) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(UiTestTags.BACKUP_RESTORE_REPLACE_WARNING)
                    ) {
                        Text(
                            text = "警告：完整覆蓋將刪除未包含於此備份中的本機資料，且下次雲端同步亦會將刪除結果套用至 Google 雲端硬碟。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMode) },
                enabled = !isRestoring,
                modifier = Modifier.testTag(UiTestTags.BACKUP_RESTORE_CONFIRM_BUTTON),
                colors = if (selectedMode == BackupRestoreMode.REPLACE) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    AppButtonThemeDefaults.filledColors()
                }
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("還原中...")
                } else {
                    Text(if (selectedMode == BackupRestoreMode.REPLACE) "確認覆蓋還原" else "確認合併還原")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isRestoring,
                modifier = Modifier.testTag(UiTestTags.BACKUP_RESTORE_CANCEL_BUTTON)
            ) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun BackupRestoreModeOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false
) {
    val accent = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.8.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                stateDescription = if (selected) "已選取" else "未選取"
            }
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = if (enabled) onClick else null
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected && isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
