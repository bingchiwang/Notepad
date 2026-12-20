package com.example.notepad.data.local.entity

import java.util.UUID

/**
 * 課表單一節次列定義（第一欄「節數」與第二欄「時間」，皆可由使用者自由修改）
 *
 * @property index 節次索引（0..N-1，支援 1～15 列自由增減）
 * @property periodLabel 節數顯示文字（例如 "1"、"第1節"、"早自習"）
 * @property timeLabel 上課時間文字（例如 "08:10-09:00"）
 */
data class TimetablePeriod(
    val index: Int,
    val periodLabel: String,
    val timeLabel: String
)

/**
 * 課表單一時段座標（節次索引 0..N-1 × 星期 1..5）
 */
data class TimetableSlot(
    val periodIndex: Int,
    val dayOfWeek: Int
) {
    val key: String
        get() = TimetableLogic.cellKey(periodIndex, dayOfWeek)
}

/**
 * 課表單一課程格子資料（對應 N×7 表格中星期一至星期五的單一節次）
 *
 * @property periodIndex 節次索引（0..periods.lastIndex）
 * @property dayOfWeek 星期幾（1 = 星期一 .. 5 = 星期五）
 * @property courseName 課程名稱（必填）
 * @property location 教室或上課地點（選填）
 * @property note 授課教師或課程備註（選填）
 * @property color 課程格底色色碼（自動搭配 WCAG 高對比字色）
 * @property groupId 同門多節課程群組識別碼（空字串代表舊版單格資料，編輯時將自動依欄位比對升級）
 */
data class TimetableCourse(
    val periodIndex: Int,
    val dayOfWeek: Int,
    val courseName: String,
    val location: String = "",
    val note: String = "",
    val color: Long = TimetableLogic.DEFAULT_COURSE_COLOR,
    val groupId: String = ""
) {
    val key: String
        get() = TimetableLogic.cellKey(periodIndex, dayOfWeek)

    val slot: TimetableSlot
        get() = TimetableSlot(periodIndex = periodIndex, dayOfWeek = dayOfWeek)
}

/**
 * 單一學期課表資料（包含該學期獨立之名稱、1～15 列節次時間與週一至週五課程）
 */
data class TimetableSemester(
    val id: String = UUID.randomUUID().toString(),
    val name: String = TimetableLogic.DEFAULT_SEMESTER_NAME,
    val periods: List<TimetablePeriod> = TimetableLogic.defaultPeriods(),
    val courses: Map<String, TimetableCourse> = emptyMap(),
    val createdAt: Long = 0L,
    val includeWeekend: Boolean = false
) {
    /** 本學期實際顯示之天數（5 = 週一至週五，7 = 含週六、週日） */
    val dayCount: Int
        get() = if (includeWeekend) TimetableLogic.MAX_DAY_COUNT else TimetableLogic.DAY_COUNT
}

/**
 * 支援多學期切換與動態列數（1～15 列 × 7 欄）之每週課表完整狀態
 *
 * 保留 [periods]、[courses] 與 [getCourse] 存取目前作用中學期，確保小工具與既有呼叫端無縫相容。
 */
data class TimetableState(
    val semesters: List<TimetableSemester> = listOf(TimetableLogic.defaultSemester()),
    val activeSemesterId: String = TimetableLogic.DEFAULT_SEMESTER_ID,
    val updatedAt: Long = 0L,
    val syncPending: Boolean = false
) {
    /** 目前選取顯示中的學期課表 */
    val activeSemester: TimetableSemester
        get() = semesters.firstOrNull { it.id == activeSemesterId }
            ?: semesters.firstOrNull()
            ?: TimetableLogic.defaultSemester()

    /** 目前學期之 1～15 列節次與時間清單 */
    val periods: List<TimetablePeriod>
        get() = activeSemester.periods

    /** 目前學期是否顯示週六／週日欄位 */
    val includeWeekend: Boolean
        get() = activeSemester.includeWeekend

    /** 目前學期顯示天數（5 或 7） */
    val dayCount: Int
        get() = activeSemester.dayCount

    /** 目前學期之週一至週日課程對應表（含隱藏中的週末課程，避免切換開關誤刪） */
    val courses: Map<String, TimetableCourse>
        get() = activeSemester.courses

    /** 目前學期實際可見之課程（依 [includeWeekend] 過濾 1..5 或 1..7） */
    val visibleCourses: Map<String, TimetableCourse>
        get() = if (includeWeekend) {
            activeSemester.courses
        } else {
            activeSemester.courses.filterValues { it.dayOfWeek in 1..TimetableLogic.DAY_COUNT }
        }

    /**
     * 取得目前學期指定節次與星期的課程內容（無課程時回傳 null）
     */
    fun getCourse(periodIndex: Int, dayOfWeek: Int): TimetableCourse? {
        return activeSemester.courses[TimetableLogic.cellKey(periodIndex, dayOfWeek)]
    }
}

