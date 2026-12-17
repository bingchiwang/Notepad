package com.example.notepad.data.local.entity

import com.example.notepad.data.preferences.TestPreferenceDataStore
import com.example.notepad.data.preferences.TimetablePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Calendar

/**
 * 12×7 課表純邏輯、R8 安全 JSON／雲端編解碼與 DataStore 持久化單元測試
 */
class TimetableLogicAndCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default timetable provides 12 periods and allows custom period label and time edits`() {
        val initial = TimetableLogic.defaultState()
        assertEquals(12, initial.periods.size)
        assertEquals("1", initial.periods.first().periodLabel)
        assertEquals("08:10-09:00", initial.periods.first().timeLabel)
        assertEquals("12", initial.periods.last().periodLabel)

        val edited = TimetableLogic.updatePeriod(
            state = initial,
            periodIndex = 0,
            newPeriodLabel = "早自習",
            newTimeLabel = "07:30-08:00",
            nowMillis = 1234L
        )
        assertEquals("早自習", edited.periods[0].periodLabel)
        assertEquals("07:30-08:00", edited.periods[0].timeLabel)
        assertEquals("2", edited.periods[1].periodLabel)
        assertTrue(edited.syncPending)
        assertEquals(1234L, edited.updatedAt)
    }

    @Test
    fun `course upsert validates name and coordinates, and clear or reset preserve the other half`() {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.updatePeriod(state, 2, "第三節", "10:20-11:10", nowMillis = 100L)
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 2,
            dayOfWeek = 1,
            courseName = "  微積分  ",
            location = "  工館 201 ",
            note = " 王教授 ",
            color = 0xFF4CAF50L,
            nowMillis = 200L
        )
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 5,
            dayOfWeek = 5,
            courseName = "體育",
            nowMillis = 300L
        )

        val mondayCourse = state.getCourse(2, 1)!!
        assertEquals("微積分", mondayCourse.courseName)
        assertEquals("工館 201", mondayCourse.location)
        assertEquals("王教授", mondayCourse.note)
        assertEquals(0xFF4CAF50L, mondayCourse.color)
        assertEquals(2, state.courses.size)

        // 清空全部課程應保留自訂節次與時間
        val clearedCourses = TimetableLogic.clearAllCourses(state, nowMillis = 400L)
        assertTrue(clearedCourses.courses.isEmpty())
        assertEquals("第三節", clearedCourses.periods[2].periodLabel)
        assertEquals("10:20-11:10", clearedCourses.periods[2].timeLabel)

        // 重設節次與時間應保留既有課程
        val resetPeriods = TimetableLogic.resetPeriodsToDefault(state, nowMillis = 500L)
        assertEquals("3", resetPeriods.periods[2].periodLabel)
        assertEquals("10:10-11:00", resetPeriods.periods[2].timeLabel)
        assertEquals(2, resetPeriods.courses.size)

        // 移除單一課程
        val removed = TimetableLogic.removeCourse(state, 2, 1, nowMillis = 600L)
        assertNull(removed.getCourse(2, 1))
        assertEquals(1, removed.courses.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `upsertCourse rejects blank course name`() {
        TimetableLogic.upsertCourse(
            state = TimetableLogic.defaultState(),
            periodIndex = 0,
            dayOfWeek = 1,
            courseName = "   "
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `upsertCourse rejects weekend dayOfWeek outside Monday to Friday`() {
        TimetableLogic.upsertCourse(
            state = TimetableLogic.defaultState(),
            periodIndex = 0,
            dayOfWeek = 6,
            courseName = "週末補課"
        )
    }

    @Test
    fun `formatTimeDisplayLines splits range strings cleanly and currentWeekdayIndex maps Mon to Fri`() {
        assertEquals("08:10" to "09:00", TimetableLogic.formatTimeDisplayLines("08:10-09:00"))
        assertEquals("08:10" to "09:00", TimetableLogic.formatTimeDisplayLines("08:10 ~ 09:00"))
        assertEquals("13:10" to "14:00", TimetableLogic.formatTimeDisplayLines("13:10–14:00"))
        assertEquals("午休" to null, TimetableLogic.formatTimeDisplayLines("午休"))
        assertEquals("" to null, TimetableLogic.formatTimeDisplayLines("   "))

        val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14) }
        val friday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18) }
        val saturday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 19) }
        assertEquals(1, TimetableLogic.currentWeekdayIndex(monday))
        assertEquals(5, TimetableLogic.currentWeekdayIndex(friday))
        assertNull(TimetableLogic.currentWeekdayIndex(saturday))
    }

    @Test
    fun `codec roundtrips JSON and cloud payload accurately and degrades gracefully on malformed input`() {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.updatePeriod(state, 0, "A", "07:50-08:40", nowMillis = 10L)
        state = TimetableLogic.upsertCourse(
            state = state,
            periodIndex = 0,
            dayOfWeek = 3,
            courseName = "資料結構",
            location = "資電館 305",
            note = "帶筆電",
            color = 0xFF9C27B0L,
            nowMillis = 20L
        )

        val json = TimetableCodec.encodeToJson(state.periods, state.courses)
        val (decodedPeriods, decodedCourses) = TimetableCodec.decodeFromJson(json)
        assertEquals(12, decodedPeriods.size)
        assertEquals("A", decodedPeriods[0].periodLabel)
        assertEquals("07:50-08:40", decodedPeriods[0].timeLabel)
        val decodedCourse = decodedCourses[TimetableLogic.cellKey(0, 3)]!!
        assertEquals("資料結構", decodedCourse.courseName)
        assertEquals("資電館 305", decodedCourse.location)
        assertEquals("帶筆電", decodedCourse.note)
        assertEquals(0xFF9C27B0L, decodedCourse.color)

        val payload = TimetableCodec.toCloudPayload(state)
        val (cloudPeriods, cloudCourses) = TimetableCodec.fromCloudPayload(payload)
        assertEquals(decodedPeriods, cloudPeriods)
        assertEquals(decodedCourses, cloudCourses)

        val (fallbackPeriods, fallbackCourses) = TimetableCodec.decodeFromJson("{broken json")
        assertEquals(12, fallbackPeriods.size)
        assertTrue(fallbackCourses.isEmpty())
    }

    @Test
    fun `TimetablePreferences persists custom periods, courses, and syncPending state`() = runTest {
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_test.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)

        val initial = prefs.getTimetableOnce()
        assertEquals(12, initial.periods.size)
        assertFalse(initial.syncPending)

        prefs.updatePeriod(1, "第2節", "09:15-10:05", updatedAt = 1000L)
        prefs.upsertCourse(
            periodIndex = 1,
            dayOfWeek = 2,
            courseName = "演算法",
            location = "理學院 102",
            note = "李教授",
            color = 0xFFFF9800L,
            updatedAt = 2000L
        )

        val loaded = prefs.getTimetableOnce()
        assertEquals("第2節", loaded.periods[1].periodLabel)
        assertEquals("09:15-10:05", loaded.periods[1].timeLabel)
        assertEquals("演算法", loaded.getCourse(1, 2)?.courseName)
        assertEquals(2000L, loaded.updatedAt)
        assertTrue(loaded.syncPending)

        prefs.markSynced(2000L)
        assertFalse(prefs.getTimetableOnce().syncPending)
    }

    @Test
    fun `dynamic row add and remove enforces 1 to 15 bounds and shifts courses cleanly`() = runTest {
        var state = TimetableLogic.defaultState()
        assertEquals(12, state.periods.size)

        // 連加 5 次只會擴增到上限 15 列
        repeat(5) { i ->
            state = TimetableLogic.addPeriod(state, nowMillis = 100L + i)
        }
        assertEquals(15, state.periods.size)
        assertEquals("15", state.periods.last().periodLabel)
        assertEquals("22:10-23:00", state.periods.last().timeLabel)

        // 在第 1 列（index 0）、第 2 列（index 1）、第 15 列（index 14）排入課程
        state = TimetableLogic.upsertCourse(state, 0, 1, "國文", nowMillis = 200L)
        state = TimetableLogic.upsertCourse(state, 1, 1, "將被刪除的課", nowMillis = 201L)
        state = TimetableLogic.upsertCourse(state, 14, 5, "夜間專題", nowMillis = 202L)

        // 刪除中間第 2 列（index 1）：該列課程消失，原第 15 列（index 14）自動遞補至 index 13
        state = TimetableLogic.removePeriod(state, periodIndex = 1, nowMillis = 300L)
        assertEquals(14, state.periods.size)
        assertEquals("國文", state.getCourse(0, 1)?.courseName)
        assertNull(state.getCourse(1, 1))
        assertEquals("夜間專題", state.getCourse(13, 5)?.courseName)
        assertNull(state.getCourse(14, 5))

        // JSON 與雲端 Payload 皆完整保留 14 列動態長度
        val json = TimetableCodec.encodeToJson(state.periods, state.courses)
        val (decodedPeriods, decodedCourses) = TimetableCodec.decodeFromJson(json)
        assertEquals(14, decodedPeriods.size)
        assertEquals("夜間專題", decodedCourses[TimetableLogic.cellKey(13, 5)]?.courseName)

        val (cloudPeriods, cloudCourses) = TimetableCodec.fromCloudPayload(TimetableCodec.toCloudPayload(state))
        assertEquals(14, cloudPeriods.size)
        assertEquals("夜間專題", cloudCourses[TimetableLogic.cellKey(13, 5)]?.courseName)

        // 不斷刪除至最低下限 1 列，再刪不變
        repeat(20) {
            state = TimetableLogic.removeLastPeriod(state, nowMillis = 400L)
        }
        assertEquals(1, state.periods.size)

        // 驗證 DataStore addPeriod / removePeriod
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_rows.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)
        assertTrue(prefs.addPeriod(1000L))
        assertEquals(13, prefs.getTimetableOnce().periods.size)
        assertTrue(prefs.removePeriod(12, 2000L))
        assertEquals(12, prefs.getTimetableOnce().periods.size)
    }

    @Test
    fun `multi-slot course supports same-day and cross-day selection, group sync edits, conflict detection, and batch removal`() = runTest {
        var state = TimetableLogic.defaultState()

        // 先放一門既有其他課程於週三第 4 節
        state = TimetableLogic.upsertCourse(state, 3, 3, "英文", location = "文館 101", nowMillis = 50L)

        // 一門「微積分」一次選週一 1、2 節 + 週三 3 節
        val initialSlots = setOf(
            TimetableSlot(0, 1),
            TimetableSlot(1, 1),
            TimetableSlot(2, 3)
        )
        state = TimetableLogic.upsertCourseSlots(
            state = state,
            selectedSlots = initialSlots,
            courseName = "微積分",
            location = "工館 201",
            note = "王教授",
            color = 0xFF2196F3L,
            nowMillis = 100L
        )

        val anchor = state.getCourse(0, 1)!!
        assertTrue(anchor.groupId.isNotBlank())
        assertEquals(anchor.groupId, state.getCourse(1, 1)?.groupId)
        assertEquals(anchor.groupId, state.getCourse(2, 3)?.groupId)
        assertEquals(initialSlots, TimetableLogic.findRelatedSlots(state, anchor))
        assertEquals("週一 1、2 節 · 週三 3 節", TimetableLogic.formatSelectedSlotsSummary(state.periods, initialSlots))

        // 衝突檢查：改選包含週三第 4 節（已有「英文」）時應偵測出 1 筆衝突，但不把原本自己的格子當衝突
        val editedSlots = setOf(
            TimetableSlot(0, 1),
            TimetableSlot(2, 3),
            TimetableSlot(3, 3)
        )
        val conflicts = TimetableLogic.findConflictingCourses(
            state = state,
            selectedSlots = editedSlots,
            excludedSlots = initialSlots
        )
        assertEquals(1, conflicts.size)
        assertEquals("英文", conflicts[0].courseName)

        // 同步編輯：取消週一第 2 節、新增週三第 4 節並修改教室
        state = TimetableLogic.upsertCourseSlots(
            state = state,
            selectedSlots = editedSlots,
            originalSlots = initialSlots,
            courseName = "微積分（上）",
            location = "工館 305",
            note = "王教授",
            color = 0xFF4CAF50L,
            groupId = anchor.groupId,
            nowMillis = 200L
        )
        assertNull(state.getCourse(1, 1))
        assertEquals("微積分（上）", state.getCourse(0, 1)?.courseName)
        assertEquals("工館 305", state.getCourse(3, 3)?.location)
        assertEquals(anchor.groupId, state.getCourse(3, 3)?.groupId)

        // JSON 與雲端 Payload 皆保留 groupId
        val json = TimetableCodec.encodeToJson(state.periods, state.courses)
        val (_, jsonCourses) = TimetableCodec.decodeFromJson(json)
        assertEquals(anchor.groupId, jsonCourses[TimetableLogic.cellKey(3, 3)]?.groupId)

        val (_, cloudCourses) = TimetableCodec.fromCloudPayload(TimetableCodec.toCloudPayload(state))
        assertEquals(anchor.groupId, cloudCourses[TimetableLogic.cellKey(0, 1)]?.groupId)

        // 舊版無 groupId 之相同課程仍可自動歸納全部節次
        val legacyState = TimetableLogic.upsertCourse(
            TimetableLogic.upsertCourse(TimetableLogic.defaultState(), 4, 2, "體育", "操場", "", 0xFFFF9800L),
            5, 2, "體育", "操場", "", 0xFFFF9800L
        )
        assertEquals(
            setOf(TimetableSlot(4, 2), TimetableSlot(5, 2)),
            TimetableLogic.findRelatedSlots(legacyState, legacyState.getCourse(4, 2)!!)
        )

        // 驗證 DataStore 多節原子寫入與批次刪除
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_multislot.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)
        prefs.upsertCourseSlots(
            selectedSlots = setOf(TimetableSlot(0, 2), TimetableSlot(1, 2), TimetableSlot(0, 4)),
            courseName = "物理實驗",
            location = "物理館 B1",
            updatedAt = 3000L
        )
        val saved = prefs.getTimetableOnce()
        assertEquals(3, saved.courses.size)
        prefs.removeCourseSlots(setOf(TimetableSlot(0, 2), TimetableSlot(1, 2), TimetableSlot(0, 4)), updatedAt = 4000L)
        assertTrue(prefs.getTimetableOnce().courses.isEmpty())
    }

    @Test
    fun `multi-semester keeps current semester intact when adding next semester, supports rename delete legacy migration and persistence`() = runTest {
        var state = TimetableLogic.defaultState()
        assertEquals(1, state.semesters.size)
        assertEquals(TimetableLogic.DEFAULT_SEMESTER_NAME, state.activeSemester.name)

        // 在第 1 學期自訂節次並排入課程
        state = TimetableLogic.updatePeriod(state, 0, "早自習", "07:40-08:10", nowMillis = 100L)
        state = TimetableLogic.upsertCourse(state, 0, 1, "微積分（上）", location = "工館 201", nowMillis = 101L)
        val firstSemesterId = state.activeSemesterId

        // 新增下學期（沿用節次與時間，課程全新空白，不刪除第 1 學期）
        state = TimetableLogic.addSemester(
            state = state,
            rawName = "115-2 學期",
            copyPeriodsFromActive = true,
            newId = "sem-2",
            nowMillis = 200L
        )
        assertEquals(2, state.semesters.size)
        assertEquals("sem-2", state.activeSemesterId)
        assertEquals("115-2 學期", state.activeSemester.name)
        assertEquals("早自習", state.periods[0].periodLabel)
        assertTrue(state.courses.isEmpty())

        // 在下學期排課不影響第 1 學期
        state = TimetableLogic.upsertCourse(state, 0, 1, "微積分（下）", location = "工館 305", nowMillis = 201L)
        assertEquals("微積分（下）", state.getCourse(0, 1)?.courseName)

        // 切回第 1 學期確認資料完整保留
        state = TimetableLogic.selectSemester(state, firstSemesterId, nowMillis = 300L)
        assertEquals("微積分（上）", state.getCourse(0, 1)?.courseName)

        // 重新命名第 1 學期並驗證不允許與既有學期重名
        state = TimetableLogic.renameSemester(state, firstSemesterId, "115-1 學期", nowMillis = 350L)
        assertEquals("115-1 學期", state.activeSemester.name)
        assertTrue(
            runCatching {
                TimetableLogic.addSemester(state, "115-2 學期", nowMillis = 360L)
            }.isFailure
        )

        // JSON 與雲端 Payload 完整保留多學期與 activeSemesterId
        val encodedJson = TimetableCodec.encodeStateToJson(state)
        val decodedState = TimetableCodec.decodeStateFromJson(encodedJson)
        assertEquals(2, decodedState.semesters.size)
        assertEquals(firstSemesterId, decodedState.activeSemesterId)
        assertEquals("微積分（上）", decodedState.getCourse(0, 1)?.courseName)
        assertEquals(
            "微積分（下）",
            TimetableLogic.selectSemester(decodedState, "sem-2").getCourse(0, 1)?.courseName
        )

        val cloudRestored = TimetableCodec.stateFromCloudPayload(TimetableCodec.toCloudPayload(state))
        assertEquals(2, cloudRestored.semesters.size)
        assertEquals("115-1 學期", cloudRestored.activeSemester.name)

        // 驗證舊版單學期 JSON 無損自動遷移
        val legacyJson = """{"periods":[{"index":0,"periodLabel":"1","timeLabel":"08:10-09:00"}],"courses":[{"periodIndex":0,"dayOfWeek":1,"courseName":"舊版課程","location":"","note":"","color":2196}]}"""
        val migrated = TimetableCodec.decodeStateFromJson(legacyJson)
        assertEquals(1, migrated.semesters.size)
        assertEquals("舊版課程", migrated.getCourse(0, 1)?.courseName)

        // 刪除學期：刪除目前學期會自動切換至剩餘學期，且不可刪除最後 1 個學期
        val afterDelete = TimetableLogic.deleteSemester(state, firstSemesterId, nowMillis = 400L)
        assertEquals(1, afterDelete.semesters.size)
        assertEquals("sem-2", afterDelete.activeSemesterId)
        val afterDeleteLast = TimetableLogic.deleteSemester(afterDelete, "sem-2", nowMillis = 401L)
        assertEquals(1, afterDeleteLast.semesters.size)

        // DataStore 持久化多學期操作驗證
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_semesters.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)
        prefs.upsertCourse(0, 1, "上學期課", updatedAt = 1000L)
        val second = prefs.addSemester("下學期", copyPeriodsFromActive = false, updatedAt = 2000L)
        prefs.upsertCourse(0, 1, "下學期課", updatedAt = 2001L)
        assertEquals(2, prefs.getTimetableOnce().semesters.size)
        assertEquals("下學期課", prefs.getTimetableOnce().getCourse(0, 1)?.courseName)
        prefs.selectSemester(TimetableLogic.DEFAULT_SEMESTER_ID, updatedAt = 3000L)
        assertEquals("上學期課", prefs.getTimetableOnce().getCourse(0, 1)?.courseName)
        assertTrue(prefs.deleteSemester(second.id, updatedAt = 4000L))
        assertEquals(1, prefs.getTimetableOnce().semesters.size)
    }

    @Test
    fun `insertPeriod inserts at top middle and end, shifts courses with groupId, and enforces bounds`() = runTest {
        var state = TimetableLogic.defaultState()
        state = TimetableLogic.addSemester(state, "下學期", copyPeriodsFromActive = true, nowMillis = 10L)
        state = TimetableLogic.upsertCourse(state, 5, 1, "他學期課程", nowMillis = 11L)
        val secondSemesterId = state.activeSemester.id
        state = TimetableLogic.selectSemester(state, TimetableLogic.DEFAULT_SEMESTER_ID, nowMillis = 12L)

        // 在第 1 列（index 0）與第 2–3 列（index 1–2，同 groupId）排課
        state = TimetableLogic.upsertCourse(state, 0, 1, "國文", nowMillis = 100L)
        state = TimetableLogic.upsertCourseSlots(
            state = state,
            selectedSlots = setOf(TimetableSlot(1, 2), TimetableSlot(2, 2)),
            courseName = "數學",
            location = "A201",
            groupId = "math-g1",
            nowMillis = 101L
        ).copy(syncPending = false)

        // 在 index 1（第 1 與第 2 列之間）插入新列：保留原節數與時間，重複序號改標「新增」且時間留空
        state = TimetableLogic.insertPeriod(state, insertIndex = 1, nowMillis = 200L)
        assertEquals(13, state.periods.size)
        assertEquals("1", state.periods[0].periodLabel)
        assertEquals("新增", state.periods[1].periodLabel)
        assertEquals("", state.periods[1].timeLabel)
        assertEquals("2", state.periods[2].periodLabel)
        assertEquals("09:10-10:00", state.periods[2].timeLabel)
        assertEquals("國文", state.getCourse(0, 1)?.courseName)
        assertNull(state.getCourse(1, 2))
        assertEquals("數學", state.getCourse(2, 2)?.courseName)
        assertEquals("math-g1", state.getCourse(2, 2)?.groupId)
        assertEquals("數學", state.getCourse(3, 2)?.courseName)
        assertEquals("math-g1", state.getCourse(3, 2)?.groupId)
        assertTrue(state.syncPending)
        assertEquals(200L, state.updatedAt)

        // 其他學期維持不受影響
        val otherSemester = TimetableLogic.selectSemester(state, secondSemesterId)
        assertEquals(12, otherSemester.periods.size)
        assertEquals("他學期課程", otherSemester.getCourse(5, 1)?.courseName)

        // 在最上方（index 0）插入自訂節數與時間，所有課程下移一格
        state = TimetableLogic.insertPeriod(
            state = state,
            insertIndex = 0,
            periodLabel = "早自習",
            timeLabel = "07:30-08:00",
            nowMillis = 300L
        )
        assertEquals(14, state.periods.size)
        assertEquals("早自習", state.periods[0].periodLabel)
        assertEquals("07:30-08:00", state.periods[0].timeLabel)
        assertEquals("國文", state.getCourse(1, 1)?.courseName)
        assertEquals("數學", state.getCourse(3, 2)?.courseName)

        // 若候選序號「4」已被後續列佔用仍標「新增」；若刪除「2」造成空缺則於 index 1 自動回補「2」
        val withoutSecond = TimetableLogic.removePeriod(state, periodIndex = 3, nowMillis = 350L)
        assertEquals(13, withoutSecond.periods.size)
        val reinserted = TimetableLogic.insertPeriod(withoutSecond, insertIndex = 3, nowMillis = 360L)
        assertEquals(14, reinserted.periods.size)
        assertEquals("新增", reinserted.periods[3].periodLabel)

        val trimmed = TimetableLogic.removePeriod(TimetableLogic.defaultState(), periodIndex = 1, nowMillis = 370L)
        val restoredGap = TimetableLogic.insertPeriod(trimmed, insertIndex = 1, nowMillis = 380L)
        assertEquals("2", restoredGap.periods[1].periodLabel)
        assertEquals("", restoredGap.periods[1].timeLabel)

        // 尾端插入（14 -> 15）帶入預設序號與時間；達上限 15 與越界索引皆不改動狀態
        val atCap = TimetableLogic.insertPeriod(state, insertIndex = state.periods.size, nowMillis = 400L)
            .copy(syncPending = false)
        assertEquals(15, atCap.periods.size)
        assertEquals("15", atCap.periods[14].periodLabel)
        assertEquals("22:10-23:00", atCap.periods[14].timeLabel)
        assertEquals(atCap, TimetableLogic.insertPeriod(atCap, insertIndex = 2, nowMillis = 401L))
        assertEquals(atCap, TimetableLogic.insertPeriod(atCap, insertIndex = -1, nowMillis = 402L))

        val cleanState = TimetableLogic.defaultState()
        assertEquals(cleanState, TimetableLogic.insertPeriod(cleanState, insertIndex = -1, nowMillis = 403L))
        assertEquals(cleanState, TimetableLogic.insertPeriod(cleanState, insertIndex = 13, nowMillis = 404L))

        // DataStore 持久化 insertPeriod 與 15 列上限回傳值
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_insert.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)
        assertTrue(prefs.insertPeriod(2, updatedAt = 500L))
        assertEquals(13, prefs.getTimetableOnce().periods.size)
        assertEquals("新增", prefs.getTimetableOnce().periods[2].periodLabel)
        assertTrue(prefs.insertPeriod(0, updatedAt = 501L))
        assertTrue(prefs.insertPeriod(14, updatedAt = 502L))
        assertFalse(prefs.insertPeriod(3, updatedAt = 503L))
        assertEquals(15, prefs.getTimetableOnce().periods.size)
    }

    @Test
    fun `time column collapsed preference persists locally without marking cloud sync pending`() = runTest {
        val dataStore = TestPreferenceDataStore.create { File(tempFolder.root, "timetable_collapse.preferences_pb") }
        val prefs = TimetablePreferences(dataStore)

        assertFalse(prefs.isTimeColumnCollapsedFlow.first())
        assertFalse(prefs.getTimetableOnce().syncPending)

        prefs.setTimeColumnCollapsed(true)
        assertTrue(prefs.isTimeColumnCollapsedFlow.first())
        assertFalse(prefs.getTimetableOnce().syncPending)

        // 課表內容更新不應覆寫時間欄折疊狀態
        prefs.insertPeriod(1, updatedAt = 1000L)
        assertTrue(prefs.isTimeColumnCollapsedFlow.first())
        assertTrue(prefs.getTimetableOnce().syncPending)

        prefs.markSynced(1000L)
        prefs.setTimeColumnCollapsed(false)
        assertFalse(prefs.isTimeColumnCollapsedFlow.first())
        assertFalse(prefs.getTimetableOnce().syncPending)
    }
}
