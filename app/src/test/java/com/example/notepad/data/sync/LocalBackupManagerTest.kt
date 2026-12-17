package com.example.notepad.data.sync

import com.example.notepad.data.local.NoteAttachmentFileStore
import com.example.notepad.data.local.entity.Category
import com.example.notepad.data.local.entity.Note
import com.example.notepad.data.local.entity.PomodoroRecord
import com.example.notepad.data.local.entity.Priority
import com.example.notepad.data.local.entity.Reminder
import com.example.notepad.data.local.entity.Subtask
import com.example.notepad.data.local.entity.SyncEntityType
import com.example.notepad.data.local.entity.SyncStatus
import com.example.notepad.data.local.entity.SyncTombstone
import com.example.notepad.data.local.entity.TimeBlock
import com.example.notepad.data.local.entity.TimetableCourse
import com.example.notepad.data.local.entity.TimetableLogic
import com.example.notepad.data.local.entity.TimetableState
import com.example.notepad.data.local.entity.ToDo
import com.example.notepad.data.preferences.AppFontScale
import com.example.notepad.data.preferences.NotificationPreferences
import com.example.notepad.data.preferences.SyncPreferences
import com.example.notepad.data.preferences.TestPreferenceDataStore
import com.example.notepad.data.preferences.ThemeMode
import com.example.notepad.data.preferences.ThemePreferences
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * [LocalBackupManager] 與 [NoteAttachmentFileStore] 單元測試：
 * 驗證 ZIP 匯出／預覽、合併與完整覆蓋還原、孤兒圖檔與刪除墓碑處理、設定與課表還原及防 ZIP-Slip 安全檢核。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class BackupHarness(
        private val scope: CoroutineScope,
        val noteDao: InMemoryNoteDao,
        val categoryDao: InMemoryCategoryDao,
        val toDoDao: InMemoryToDoDao,
        val reminderDao: InMemoryReminderDao,
        val timeBlockDao: InMemoryTimeBlockDao,
        val pomodoroDao: InMemoryPomodoroDao,
        val tombstoneDao: InMemoryTombstoneDao,
        val syncPreferences: SyncPreferences,
        val themePreferences: ThemePreferences,
        val notificationPreferences: NotificationPreferences,
        val timetablePreferences: TimetablePreferences,
        val attachmentStore: NoteAttachmentFileStore
    ) {
        var widgetOpacityPercent: Int = 100
        val manager = LocalBackupManager(
            noteDao = noteDao,
            categoryDao = categoryDao,
            toDoDao = toDoDao,
            reminderDao = reminderDao,
            timeBlockDao = timeBlockDao,
            pomodoroDao = pomodoroDao,
            tombstoneDao = tombstoneDao,
            syncPreferences = syncPreferences,
            themePreferences = themePreferences,
            notificationPreferences = notificationPreferences,
            timetablePreferences = timetablePreferences,
            attachmentStore = attachmentStore,
            getGlobalWidgetOpacityPercent = { widgetOpacityPercent },
            onApplyGlobalWidgetOpacityPercent = { widgetOpacityPercent = it }
        )

        fun close() = scope.cancel()
    }

    private fun TestScope.createHarness(name: String): BackupHarness {
        val dir = tempFolder.newFolder(name)
        val scope = CoroutineScope(Job() + UnconfinedTestDispatcher(testScheduler))
        return BackupHarness(
            scope = scope,
            noteDao = InMemoryNoteDao(),
            categoryDao = InMemoryCategoryDao(),
            toDoDao = InMemoryToDoDao(),
            reminderDao = InMemoryReminderDao(),
            timeBlockDao = InMemoryTimeBlockDao(),
            pomodoroDao = InMemoryPomodoroDao(),
            tombstoneDao = InMemoryTombstoneDao(),
            syncPreferences = SyncPreferences(TestPreferenceDataStore.create(scope) { File(dir, "sync.preferences_pb") }),
            themePreferences = ThemePreferences(TestPreferenceDataStore.create(scope) { File(dir, "theme.preferences_pb") }),
            notificationPreferences = NotificationPreferences(TestPreferenceDataStore.create(scope) { File(dir, "notif.preferences_pb") }),
            timetablePreferences = TimetablePreferences(TestPreferenceDataStore.create(scope) { File(dir, "tt.preferences_pb") }),
            attachmentStore = NoteAttachmentFileStore(File(dir, "note_images"))
        )
    }

    @Test
    fun `exportAndInspect packs all entities images settings and widget opacity while skipping missing disk files`() = runTest {
        val src = createHarness("exportSrc")
        try {
            val fileName = LocalBackupManager.buildDefaultFileName(1_700_000_000_000L)
            assertTrue(fileName.startsWith("DayFlow_Backup_") && fileName.endsWith(".zip"))

            val catId = src.categoryDao.insertCategory(Category(name = "學習", color = 0xFF3B82F6L, syncId = "cat-1", updatedAt = 100L)).toInt()
            val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x55, 0x66)
            val existingPath = src.attachmentStore.writeBytesAtomically("note_img_ok.jpg", imgBytes)!!
            val missingPath = File(src.attachmentStore.ensureDirectory(), "note_img_missing.jpg").absolutePath

            src.noteDao.insertNote(
                Note(
                    title = "筆記一",
                    content = "- [ ] 複習",
                    categoryId = catId,
                    imagePaths = listOf(existingPath, missingPath),
                    syncId = "note-1",
                    updatedAt = 200L
                )
            )
            src.toDoDao.insertToDo(
                ToDo(
                    title = "交作業",
                    priority = Priority.HIGH,
                    subtasks = listOf(Subtask(id = "s1", title = "寫草稿", isCompleted = true)),
                    syncId = "todo-1",
                    updatedAt = 300L
                )
            )
            val todoId = src.toDoDao.getToDoBySyncIdOnce("todo-1")!!.id
            src.reminderDao.insertReminder(
                Reminder(title = "準時交", triggerAt = 9_999_999_999_000L, linkedToDoId = todoId, syncId = "rem-1", updatedAt = 400L)
            )
            src.timeBlockDao.insertTimeBlock(
                TimeBlock(date = 1000L, startTime = "09:00", endTime = "10:00", title = "讀書", syncId = "tb-1", updatedAt = 500L)
            )
            src.pomodoroDao.insertRecord(
                PomodoroRecord(timestamp = 600L, durationMinutes = 25, taskTitle = "讀書", date = 1000L, syncId = "pom-1", updatedAt = 600L)
            )
            src.themePreferences.setThemeMode(ThemeMode.DARK)
            src.themePreferences.setFontScale(AppFontScale.LARGE)
            src.widgetOpacityPercent = 45
            src.syncPreferences.markSettingsPending(updatedAt = 700L)

            val semester = TimetableLogic.defaultSemester(
                courses = mapOf(TimetableLogic.cellKey(0, 1) to TimetableCourse(periodIndex = 0, dayOfWeek = 1, courseName = "微積分", location = "A101"))
            )
            src.timetablePreferences.applyRemoteTimetableState(
                TimetableState(semesters = listOf(semester), activeSemesterId = semester.id),
                remoteUpdatedAt = 800L
            )

            val zipOut = ByteArrayOutputStream()
            val exportRes = src.manager.exportBackup(zipOut, nowMillis = 900L)
            assertTrue(exportRes.succeeded)
            assertEquals(6, exportRes.exportedRecordsCount)
            assertEquals(1, exportRes.exportedImagesCount)
            assertTrue(exportRes.message.contains("略過 1 張"))

            val preview = src.manager.inspectBackup(ByteArrayInputStream(zipOut.toByteArray())).getOrThrow()
            assertEquals(1, preview.manifest.notesCount)
            assertEquals(1, preview.manifest.categoriesCount)
            assertEquals(1, preview.manifest.todosCount)
            assertEquals(1, preview.manifest.remindersCount)
            assertEquals(1, preview.manifest.timeBlocksCount)
            assertEquals(1, preview.manifest.pomodorosCount)
            assertEquals(1, preview.manifest.imagesCount)
            assertTrue(preview.manifest.hasTimetable)
            assertTrue(preview.manifest.hasSettings)
            assertEquals(45, preview.manifest.widgetGlobalOpacityPercent)
            assertTrue(preview.missingImageNames.isEmpty())
        } finally {
            src.close()
        }
    }

    @Test
    fun `restoreMerge preserves newer local records avoids orphan images and adds missing items`() = runTest {
        val src = createHarness("mergeSrc")
        val dst = createHarness("mergeDst")
        try {
            val sharedBytes = byteArrayOf(1, 2, 3, 4)
            val addedBytes = byteArrayOf(5, 6, 7, 8)
            val oldUnusedBytes = byteArrayOf(9, 10, 11)

            val pShared = src.attachmentStore.writeBytesAtomically("note_img_shared.jpg", sharedBytes)!!
            val pOld = src.attachmentStore.writeBytesAtomically("note_img_old.jpg", oldUnusedBytes)!!
            val pAdded = src.attachmentStore.writeBytesAtomically("note_img_added.jpg", addedBytes)!!

            src.noteDao.insertNote(Note(title = "舊標題", content = "old", imagePaths = listOf(pOld, pShared), syncId = "n-keep-newer", updatedAt = 1000L))
            src.noteDao.insertNote(Note(title = "備份新增", content = "new", imagePaths = listOf(pAdded), syncId = "n-added", updatedAt = 1500L))
            src.widgetOpacityPercent = 30
            src.syncPreferences.markSettingsPending(updatedAt = 1000L)

            val zipOut = ByteArrayOutputStream()
            assertTrue(src.manager.exportBackup(zipOut, nowMillis = 1600L).succeeded)

            // 目標端：n-keep-newer 較新且已移除 note_img_old.jpg，但 note_img_shared.jpg 本機暫缺（應由備份補回）
            val dstSharedPath = dst.attachmentStore.resolveFile("note_img_shared.jpg")!!.absolutePath
            dst.noteDao.insertNote(Note(title = "本機較新", content = "newer", imagePaths = listOf(dstSharedPath), syncId = "n-keep-newer", updatedAt = 2000L))
            dst.tombstoneDao.upsertTombstone(SyncTombstone(entityType = SyncEntityType.NOTE, syncId = "n-added", deletedAt = 1200L))
            dst.widgetOpacityPercent = 80
            dst.syncPreferences.markSettingsPending(updatedAt = 3000L)

            val res = dst.manager.restoreBackup(ByteArrayInputStream(zipOut.toByteArray()), BackupRestoreMode.MERGE, nowMillis = 4000L)
            assertTrue(res.succeeded)
            assertEquals(1, res.restoredRecordsCount)
            assertEquals(1, res.skippedOlderCount)
            assertEquals(2, res.restoredImagesCount)

            assertEquals("本機較新", dst.noteDao.getNoteBySyncIdOnce("n-keep-newer")!!.title)
            assertNotNull(dst.noteDao.getNoteBySyncIdOnce("n-added"))
            assertEquals(SyncStatus.PENDING_UPLOAD, dst.noteDao.getNoteBySyncIdOnce("n-added")!!.syncStatus)
            assertTrue(dst.tombstoneDao.getAllTombstonesOnce().isEmpty())
            assertArrayEquals(sharedBytes, dst.attachmentStore.readBytes("note_img_shared.jpg"))
            assertArrayEquals(addedBytes, dst.attachmentStore.readBytes("note_img_added.jpg"))
            // 舊版備份獨有的 note_img_old.jpg 未被任何存活記事引用，應自動清除不留孤兒
            assertFalse(dst.attachmentStore.exists("note_img_old.jpg"))
            // 本機設定較新，維持 80%
            assertEquals(80, dst.widgetOpacityPercent)
        } finally {
            src.close()
            dst.close()
        }
    }

    @Test
    fun `restoreReplace clears old rows writes tombstones rebinds FKs and cleans old images`() = runTest {
        val src = createHarness("repSrc")
        val dst = createHarness("repDst")
        try {
            val catId = src.categoryDao.insertCategory(Category(name = "工作", syncId = "cat-keep", updatedAt = 100L)).toInt()
            val keepImg = src.attachmentStore.writeBytesAtomically("note_img_keep.jpg", byteArrayOf(7, 7, 7))!!
            src.noteDao.insertNote(Note(title = "保留記事", categoryId = catId, imagePaths = listOf(keepImg), syncId = "n-keep", updatedAt = 100L))
            src.toDoDao.insertToDo(ToDo(title = "保留待辦", syncId = "t-keep", updatedAt = 100L))
            val todoId = src.toDoDao.getToDoBySyncIdOnce("t-keep")!!.id
            src.reminderDao.insertReminder(Reminder(title = "保留提醒", triggerAt = 9_999_999_999_000L, linkedToDoId = todoId, syncId = "r-keep", updatedAt = 100L))
            src.widgetOpacityPercent = 55
            src.syncPreferences.markSettingsPending(updatedAt = 100L)

            val semester = TimetableLogic.defaultSemester(
                courses = mapOf(TimetableLogic.cellKey(1, 2) to TimetableCourse(periodIndex = 1, dayOfWeek = 2, courseName = "物理"))
            )
            src.timetablePreferences.applyRemoteTimetableState(
                TimetableState(semesters = listOf(semester), activeSemesterId = semester.id),
                remoteUpdatedAt = 100L
            )

            val zipOut = ByteArrayOutputStream()
            assertTrue(src.manager.exportBackup(zipOut, nowMillis = 200L).succeeded)

            // 目標端先放入即將被覆蓋清空的舊資料、舊圖檔與舊提醒
            val dropImg = dst.attachmentStore.writeBytesAtomically("note_img_drop.jpg", byteArrayOf(3, 3, 3))!!
            dst.noteDao.insertNote(Note(title = "待移除記事", imagePaths = listOf(dropImg), syncId = "n-drop", updatedAt = 9000L))
            val oldRemId = dst.reminderDao.insertReminder(Reminder(title = "舊提醒", triggerAt = 8_000_000_000_000L, syncId = "r-drop", updatedAt = 9000L)).toInt()
            dst.widgetOpacityPercent = 95
            dst.syncPreferences.markSettingsPending(updatedAt = 9000L)

            val res = dst.manager.restoreBackup(ByteArrayInputStream(zipOut.toByteArray()), BackupRestoreMode.REPLACE, nowMillis = 10_000L)
            assertTrue(res.succeeded)
            assertEquals(listOf(oldRemId), res.removedReminderIds)
            assertNull(dst.noteDao.getNoteBySyncIdOnce("n-drop"))
            assertFalse(dst.attachmentStore.exists("note_img_drop.jpg"))
            assertTrue(dst.attachmentStore.exists("note_img_keep.jpg"))

            // 驗證外鍵重新對應與 tombstones 紀錄
            val restoredCat = dst.categoryDao.getCategoryBySyncIdOnce("cat-keep")!!
            val restoredNote = dst.noteDao.getNoteBySyncIdOnce("n-keep")!!
            assertEquals(restoredCat.id, restoredNote.categoryId)
            assertEquals(SyncStatus.PENDING_UPLOAD, restoredNote.syncStatus)

            val restoredToDo = dst.toDoDao.getToDoBySyncIdOnce("t-keep")!!
            val restoredRem = dst.reminderDao.getReminderBySyncIdOnce("r-keep")!!
            assertEquals(restoredToDo.id, restoredRem.linkedToDoId)

            val tombstones = dst.tombstoneDao.getAllTombstonesOnce().map { it.entityType to it.syncId }.toSet()
            assertTrue((SyncEntityType.NOTE to "n-drop") in tombstones)
            assertTrue((SyncEntityType.REMINDER to "r-drop") in tombstones)
            assertEquals(55, dst.widgetOpacityPercent)
            val restoredTt = dst.timetablePreferences.getTimetableOnce()
            assertTrue(restoredTt.syncPending)
            assertEquals("物理", restoredTt.courses[TimetableLogic.cellKey(1, 2)]?.courseName)
        } finally {
            src.close()
            dst.close()
        }
    }

    @Test
    fun `restoreRejectsZipSlipAndInvalidArchivesWithoutTouchingLocalData`() = runTest {
        assertFalse(NoteAttachmentFileStore.isSafeFileName("../evil.jpg"))
        assertFalse(NoteAttachmentFileStore.isSafeFileName("a/b.jpg"))
        assertFalse(NoteAttachmentFileStore.isSafeFileName("a\\b.jpg"))
        assertFalse(NoteAttachmentFileStore.isSafeFileName(""))
        assertTrue(NoteAttachmentFileStore.isSafeFileName("note_img_abc-123.jpg"))

        val dst = createHarness("secDst")
        try {
            val safeImg = dst.attachmentStore.writeBytesAtomically("note_img_safe.jpg", byteArrayOf(42))!!
            dst.noteDao.insertNote(Note(title = "重要資料", imagePaths = listOf(safeImg), syncId = "n-safe", updatedAt = 500L))

            fun makeZip(vararg entries: Pair<String, ByteArray>): ByteArray {
                val out = ByteArrayOutputStream()
                ZipOutputStream(out).use { zos ->
                    entries.forEach { (name, data) ->
                        zos.putNextEntry(ZipEntry(name))
                        zos.write(data)
                        zos.closeEntry()
                    }
                }
                return out.toByteArray()
            }

            // 1. ZIP-Slip 路徑穿越
            val zipSlip = makeZip(
                "snapshot.json" to """{"version":1,"documents":[]}""".toByteArray(),
                "images/../escape.jpg" to byteArrayOf(1, 2, 3)
            )
            assertFalse(dst.manager.restoreBackup(ByteArrayInputStream(zipSlip), BackupRestoreMode.REPLACE).succeeded)

            // 2. 錯誤的 manifest format
            val wrongFormat = makeZip(
                "manifest.json" to """{"format":"other_app","version":1}""".toByteArray(),
                "snapshot.json" to """{"version":1,"documents":[]}""".toByteArray()
            )
            assertFalse(dst.manager.restoreBackup(ByteArrayInputStream(wrongFormat), BackupRestoreMode.REPLACE).succeeded)

            // 3. 非 ZIP 毀損檔案
            val garbage = "not-a-zip-file".toByteArray()
            assertTrue(dst.manager.inspectBackup(ByteArrayInputStream(garbage)).isFailure)
            assertFalse(dst.manager.restoreBackup(ByteArrayInputStream(garbage), BackupRestoreMode.REPLACE).succeeded)

            // 確認既有本機資料與圖檔絲毫未受影響
            assertNotNull(dst.noteDao.getNoteBySyncIdOnce("n-safe"))
            assertTrue(dst.attachmentStore.exists("note_img_safe.jpg"))
        } finally {
            dst.close()
        }
    }
}
