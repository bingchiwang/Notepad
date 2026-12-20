package com.example.notepad.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.sync.BackupManifest
import com.example.notepad.data.sync.BackupPreview
import com.example.notepad.data.sync.BackupRestoreMode
import com.example.notepad.ui.components.AddToDoDialog
import com.example.notepad.ui.components.BackupRestoreConfirmDialog
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.ui.theme.NotepadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 核心對話框互動與無障礙標記 Compose UI 測試：
 * 1. 新增待辦非空驗證與截止日期選擇器「確定」確認流程
 * 2. 本機 ZIP 備份還原確認對話框（合併還原／完整覆蓋警告與確認）
 */
@RunWith(AndroidJUnit4::class)
class CoreDialogsComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addToDoDialog_blocksBlankTitle_andRequiresConfirmInDatePicker() {
        var savedToDo: ToDo? = null

        composeRule.setContent {
            NotepadTheme {
                AddToDoDialog(
                    initialDueDateMillis = null,
                    onDismiss = {},
                    onSave = { savedToDo = it }
                )
            }
        }

        // 未輸入名稱直接儲存應顯示行內錯誤且不觸發 onSave
        composeRule.onNodeWithTag(UiTestTags.TODO_SAVE_BUTTON).performClick()
        composeRule.onNodeWithText("任務名稱不得為空白").assertIsDisplayed()
        assertNull(savedToDo)

        // 輸入待辦標題並點開獨立月曆日期選擇彈窗
        composeRule.onNodeWithTag(UiTestTags.TODO_TITLE_INPUT).performTextInput("撰寫架構維護文件")
        composeRule.onNodeWithTag(UiTestTags.TODO_DUE_DATE_CARD).performClick()

        // 尚未選日期且原無日期時，「確定」鈕應停用
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_PREVIEW).assertIsDisplayed()
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON).assertIsNotEnabled()

        // 點「選今天」僅更新暫存預覽不誤關彈窗，且啟用「確定」鈕
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_TODAY_BUTTON).performClick()
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON).assertIsEnabled()

        // 按下「確定」後才關閉月曆並套用日期，接著儲存待辦
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON).performClick()
        composeRule.onNodeWithTag(UiTestTags.TODO_DATE_PICKER_CONFIRM_BUTTON).assertDoesNotExist()

        composeRule.onNodeWithTag(UiTestTags.TODO_SAVE_BUTTON).performClick()
        assertNotNull(savedToDo)
        assertEquals("撰寫架構維護文件", savedToDo?.title)
        assertNotNull(savedToDo?.dueDate)
    }

    @Test
    fun backupRestoreConfirmDialog_defaultsToMergeMode() {
        var confirmedMode: BackupRestoreMode? = null
        val preview = BackupPreview(
            manifest = BackupManifest(
                createdAt = 1_760_000_000_000L,
                notesCount = 5,
                categoriesCount = 2,
                todosCount = 4,
                remindersCount = 2,
                hasTimetable = true,
                hasSettings = true
            )
        )

        composeRule.setContent {
            NotepadTheme {
                BackupRestoreConfirmDialog(
                    preview = preview,
                    isRestoring = false,
                    onConfirm = { confirmedMode = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_REPLACE_WARNING).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_CONFIRM_BUTTON).performClick()

        assertEquals(BackupRestoreMode.MERGE, confirmedMode)
    }

    @Test
    fun backupRestoreConfirmDialog_switchesToReplaceModeWithWarning() {
        var confirmedMode: BackupRestoreMode? = null
        val preview = BackupPreview(
            manifest = BackupManifest(
                createdAt = 1_760_000_000_000L,
                notesCount = 3,
                todosCount = 2
            ),
            missingImageNames = listOf("missing_sample.jpg")
        )

        composeRule.setContent {
            NotepadTheme {
                BackupRestoreConfirmDialog(
                    preview = preview,
                    isRestoring = false,
                    onConfirm = { confirmedMode = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_MODE_REPLACE).performClick()
        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_REPLACE_WARNING).assertIsDisplayed()
        composeRule.onNodeWithTag(UiTestTags.BACKUP_RESTORE_CONFIRM_BUTTON).performClick()

        assertEquals(BackupRestoreMode.REPLACE, confirmedMode)
    }
}
