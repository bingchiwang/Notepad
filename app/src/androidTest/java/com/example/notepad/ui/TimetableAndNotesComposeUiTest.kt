package com.example.notepad.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.notepad.data.local.AppDatabase
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.preferences.NoteDraftPreferences
import com.example.notepad.data.preferences.TimetablePreferences
import com.example.notepad.data.repository.NoteRepository
import com.example.notepad.ui.screens.NoteEditorScreen
import com.example.notepad.ui.screens.NotesScreen
import com.example.notepad.ui.screens.TimetableScreen
import com.example.notepad.ui.testing.UiTestTags
import com.example.notepad.ui.theme.NotepadTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * 核心主畫面（課表與記事）互動 Compose UI 測試：
 * 1. 課表時間欄折疊／展開與編輯模式解鎖插入新列
 * 2. 記事編輯器儲存寫入本機資料庫
 * 3. 記事列表全文搜尋篩選與清單／雙欄網格切換
 */
@RunWith(AndroidJUnit4::class)
class TimetableAndNotesComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun timetableScreen_togglesTimeColumn_andInsertsRowInEditMode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dsFile = File(context.cacheDir, "test_tt_${UUID.randomUUID()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = dsScope) { dsFile }
        val timetablePrefs = TimetablePreferences(dataStore)

        try {
            composeRule.setContent {
                NotepadTheme {
                    TimetableScreen(timetablePreferences = timetablePrefs)
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_SEMESTER_BUTTON).assertIsDisplayed()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_TIME_HEADER).assertIsDisplayed()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_INSERT_TOP_ROW).assertDoesNotExist()

            // 折疊時間欄後表頭時間格消失；再次點擊後重新展開
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_TOGGLE_TIME_COLUMN).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_TIME_HEADER).assertDoesNotExist()

            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_TOGGLE_TIME_COLUMN).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_TIME_HEADER).assertIsDisplayed()

            // 進入編輯模式並於最上方插入一列（12 列 -> 13 列）
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_EDIT_TOGGLE).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_EDIT_STATUS_BANNER).assertIsDisplayed()
            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_INSERT_TOP_ROW).assertIsDisplayed()

            composeRule.onNodeWithTag(UiTestTags.TIMETABLE_INSERT_TOP_ROW).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("編輯中・13/15 列・已排 0 堂").assertIsDisplayed()
        } finally {
            dsScope.cancel()
            dsFile.delete()
        }
    }

    @Test
    fun noteEditorScreen_savesNewNoteToRepository() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dsFile = File(context.cacheDir, "test_draft_${UUID.randomUUID()}.preferences_pb")
        val draftPrefs = NoteDraftPreferences(
            PreferenceDataStoreFactory.create(scope = dsScope) { dsFile }
        )
        val repository = NoteRepository(
            noteDao = db.noteDao(),
            categoryDao = db.categoryDao(),
            syncTombstoneDao = db.syncTombstoneDao()
        )
        var navigatedBack = false

        try {
            composeRule.setContent {
                NotepadTheme {
                    NoteEditorScreen(
                        noteId = null,
                        noteRepository = repository,
                        noteDraftPreferences = draftPrefs,
                        onNavigateBack = { navigatedBack = true }
                    )
                }
            }

            composeRule.onNodeWithTag(UiTestTags.NOTE_EDITOR_TITLE_INPUT).performTextInput("UI 測試記事")
            composeRule.onNodeWithTag(UiTestTags.NOTE_EDITOR_CONTENT_INPUT).performTextInput("驗證儲存與資料庫寫入")
            composeRule.onNodeWithTag(UiTestTags.NOTE_EDITOR_SAVE_BUTTON).performClick()

            composeRule.waitUntil(timeoutMillis = 3_000L) { navigatedBack }
            val savedNotes = runBlocking { db.noteDao().getAllNotesOnce() }
            assertEquals(1, savedNotes.size)
            assertEquals("UI 測試記事", savedNotes.first().title)
            assertEquals("驗證儲存與資料庫寫入", savedNotes.first().content)
        } finally {
            dsScope.cancel()
            dsFile.delete()
            db.close()
        }
    }

    @Test
    fun notesScreen_searchesAndTogglesGridView() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dsFile = File(context.cacheDir, "test_notes_draft_${UUID.randomUUID()}.preferences_pb")
        val draftPrefs = NoteDraftPreferences(
            PreferenceDataStoreFactory.create(scope = dsScope) { dsFile }
        )
        val repository = NoteRepository(
            noteDao = db.noteDao(),
            categoryDao = db.categoryDao(),
            syncTombstoneDao = db.syncTombstoneDao()
        )
        runBlocking {
            repository.insertNote(Note(title = "晨間待辦摘要", content = "整理課表與提醒"))
            repository.insertNote(Note(title = "週末採買清單", content = "牛奶與水果"))
        }

        var isGridView by mutableStateOf(false)
        var addClicked = false

        try {
            composeRule.setContent {
                NotepadTheme {
                    NotesScreen(
                        noteRepository = repository,
                        noteDraftPreferences = draftPrefs,
                        onAddNoteClick = { addClicked = true },
                        onNoteClick = {},
                        isGridView = isGridView,
                        onToggleGridView = { isGridView = !isGridView }
                    )
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithText("晨間待辦摘要").assertIsDisplayed()
            composeRule.onNodeWithText("週末採買清單").assertIsDisplayed()

            // 切換清單與雙欄網格檢視
            composeRule.onNodeWithTag(UiTestTags.NOTES_VIEW_MODE_TOGGLE).performClick()
            composeRule.waitForIdle()
            assertTrue(isGridView)

            // 輸入關鍵字即時篩選記事
            composeRule.onNodeWithTag(UiTestTags.NOTES_SEARCH_INPUT).performTextInput("採買")
            composeRule.waitForIdle()
            composeRule.onNodeWithText("週末採買清單").assertIsDisplayed()
            composeRule.onNodeWithText("晨間待辦摘要").assertDoesNotExist()

            // 點擊新增記事 FAB
            composeRule.onNodeWithTag(UiTestTags.NOTES_ADD_FAB).performClick()
            assertTrue(addClicked)
        } finally {
            dsScope.cancel()
            dsFile.delete()
            db.close()
        }
    }
}
