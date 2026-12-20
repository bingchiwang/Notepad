package com.example.notepad.ui.testing

/**
 * 核心 UI 互動流程之集中化 Compose `testTag` 常數定義
 *
 * 供 `androidTest` Compose UI 測試與純 JVM 契約測試（`UiTestTagsContractTest`）共用，
 * 確保測試標記命名唯一且不與畫面實作漂移。
 */
object UiTestTags {

    // === 記事列表（NotesScreen） ===
    const val NOTES_SEARCH_INPUT = "notes_search_input"
    const val NOTES_VIEW_MODE_TOGGLE = "notes_view_mode_toggle"
    const val NOTES_ADD_FAB = "notes_add_fab"
    const val NOTES_TRASH_CHIP = "notes_trash_chip"
    const val NOTES_BATCH_BAR = "notes_batch_bar"

    // === 記事編輯器（NoteEditorScreen） ===
    const val NOTE_EDITOR_TITLE_INPUT = "note_editor_title_input"
    const val NOTE_EDITOR_CONTENT_INPUT = "note_editor_content_input"
    const val NOTE_EDITOR_SAVE_BUTTON = "note_editor_save_button"
    const val NOTE_EDITOR_PREVIEW_TOGGLE = "note_editor_preview_toggle"

    // === 待辦新增與截止日期選擇彈窗（ItemDialogs / ItemDatePickerComponents） ===
    const val TODO_TITLE_INPUT = "todo_title_input"
    const val TODO_SAVE_BUTTON = "todo_save_button"
    const val TODO_CANCEL_BUTTON = "todo_cancel_button"
    const val TODO_DUE_DATE_CARD = "todo_due_date_card"
    const val TODO_DATE_PICKER_PREVIEW = "todo_date_picker_preview"
    const val TODO_DATE_PICKER_TODAY_BUTTON = "todo_date_picker_today_button"
    const val TODO_DATE_PICKER_CLEAR_BUTTON = "todo_date_picker_clear_button"
    const val TODO_DATE_PICKER_CONFIRM_BUTTON = "todo_date_picker_confirm_button"
    const val TODO_DATE_PICKER_CANCEL_BUTTON = "todo_date_picker_cancel_button"

    // === 多學期課表（TimetableScreen / TimetableGridComponents） ===
    const val TIMETABLE_SEMESTER_BUTTON = "timetable_semester_button"
    const val TIMETABLE_TOGGLE_TIME_COLUMN = "timetable_toggle_time_column"
    const val TIMETABLE_EDIT_TOGGLE = "timetable_edit_toggle"
    const val TIMETABLE_EDIT_STATUS_BANNER = "timetable_edit_status_banner"
    const val TIMETABLE_ADD_ROW_BUTTON = "timetable_add_row_button"
    const val TIMETABLE_INSERT_TOP_ROW = "timetable_insert_top_row"
    const val TIMETABLE_TIME_HEADER = "timetable_time_header"

    // === 本機備份還原確認對話框（CloudSyncDialog） ===
    const val BACKUP_RESTORE_SUMMARY = "backup_restore_summary"
    const val BACKUP_RESTORE_MODE_MERGE = "backup_restore_mode_merge"
    const val BACKUP_RESTORE_MODE_REPLACE = "backup_restore_mode_replace"
    const val BACKUP_RESTORE_REPLACE_WARNING = "backup_restore_replace_warning"
    const val BACKUP_RESTORE_CONFIRM_BUTTON = "backup_restore_confirm_button"
    const val BACKUP_RESTORE_CANCEL_BUTTON = "backup_restore_cancel_button"

    /**
     * 供契約測試檢核全部已宣告之測試標記（確保唯一、非空且皆已掛載於主程式 UI）
     */
    val ALL_TAGS: List<String> = listOf(
        NOTES_SEARCH_INPUT,
        NOTES_VIEW_MODE_TOGGLE,
        NOTES_ADD_FAB,
        NOTES_TRASH_CHIP,
        NOTES_BATCH_BAR,
        NOTE_EDITOR_TITLE_INPUT,
        NOTE_EDITOR_CONTENT_INPUT,
        NOTE_EDITOR_SAVE_BUTTON,
        NOTE_EDITOR_PREVIEW_TOGGLE,
        TODO_TITLE_INPUT,
        TODO_SAVE_BUTTON,
        TODO_CANCEL_BUTTON,
        TODO_DUE_DATE_CARD,
        TODO_DATE_PICKER_PREVIEW,
        TODO_DATE_PICKER_TODAY_BUTTON,
        TODO_DATE_PICKER_CLEAR_BUTTON,
        TODO_DATE_PICKER_CONFIRM_BUTTON,
        TODO_DATE_PICKER_CANCEL_BUTTON,
        TIMETABLE_SEMESTER_BUTTON,
        TIMETABLE_TOGGLE_TIME_COLUMN,
        TIMETABLE_EDIT_TOGGLE,
        TIMETABLE_EDIT_STATUS_BANNER,
        TIMETABLE_ADD_ROW_BUTTON,
        TIMETABLE_INSERT_TOP_ROW,
        TIMETABLE_TIME_HEADER,
        BACKUP_RESTORE_SUMMARY,
        BACKUP_RESTORE_MODE_MERGE,
        BACKUP_RESTORE_MODE_REPLACE,
        BACKUP_RESTORE_REPLACE_WARNING,
        BACKUP_RESTORE_CONFIRM_BUTTON,
        BACKUP_RESTORE_CANCEL_BUTTON
    )
}
