package com.example.notepad.data.local.entity

import java.util.UUID

/**
 * 單筆預設時間規劃範本項目
 */
data class ScheduleTemplateItem(
    val startTime: String,
    val endTime: String,
    val title: String,
    val tag: String,
    val color: Long,
    val description: String = ""
)

/**
 * 內建每日時間規劃範本定義
 */
data class ScheduleTemplate(
    val id: String,
    val name: String,
    val summary: String,
    val items: List<ScheduleTemplateItem>
)

/**
 * 每日時間規劃純業務邏輯（無 Android 依賴）：
 * - 時段格式解析與起訖順序驗證
 * - 半開區間 `[start, end)` 重疊偵測（相鄰 `09:00-10:00` 與 `10:00-11:00` 不視為重疊）
 * - 複製前一日行程與套用內建日常範本
 */
object SchedulePlanningLogic {

    private val TIME_REGEX = Regex("^(\\d{1,2})\\s*[:：]\\s*(\\d{2})$")

    val BUILT_IN_TEMPLATES: List<ScheduleTemplate> = listOf(
        ScheduleTemplate(
            id = "standard_workday",
            name = "標準工作日",
            summary = "晨間規劃、上下午深度工作、午休與收尾回顧（5 項）",
            items = listOf(
                ScheduleTemplateItem("09:00", "09:30", "晨間檢視與收信", "工作", 0xFF2196F3L),
                ScheduleTemplateItem("09:30", "12:00", "上午深度專注", "工作", 0xFF4CAF50L),
                ScheduleTemplateItem("12:00", "13:00", "午餐與休息", "休息", 0xFFFF9800L),
                ScheduleTemplateItem("13:30", "16:30", "下午任務推進", "工作", 0xFF4CAF50L),
                ScheduleTemplateItem("17:00", "17:30", "今日回顧與明日整理", "工作", 0xFF9C27B0L)
            )
        ),
        ScheduleTemplate(
            id = "focused_study",
            name = "專注讀書日",
            summary = "三段核心學習、午休與晚間複習（5 項）",
            items = listOf(
                ScheduleTemplateItem("09:00", "11:30", "上午核心科目", "學習", 0xFF2196F3L),
                ScheduleTemplateItem("12:00", "13:30", "午餐與小憩", "休息", 0xFFFF9800L),
                ScheduleTemplateItem("13:30", "16:00", "題目演練與筆記整理", "學習", 0xFF009688L),
                ScheduleTemplateItem("16:30", "17:30", "伸展與運動", "運動", 0xFF4CAF50L),
                ScheduleTemplateItem("19:30", "21:30", "晚間複習與錯題檢討", "閱讀", 0xFF9C27B0L)
            )
        ),
        ScheduleTemplate(
            id = "relaxed_weekend",
            name = "輕鬆週末日",
            summary = "閱讀、運動、生活採買與下週預覽（4 項）",
            items = listOf(
                ScheduleTemplateItem("10:00", "11:30", "閱讀與個人興趣", "閱讀", 0xFF009688L),
                ScheduleTemplateItem("14:00", "15:30", "戶外運動／散步", "運動", 0xFF4CAF50L),
                ScheduleTemplateItem("16:00", "17:30", "整理環境與採買", "生活", 0xFFFF9800L),
                ScheduleTemplateItem("20:30", "21:00", "預覽下週待辦與課表", "生活", 0xFF2196F3L)
            )
        )
    )

    /**
     * 將 `HH:mm`（支援全形冒號與單位數小時）轉為當日 00:00 起算分鐘數；無效時回傳 `null`
     */
    fun parseMinutes(raw: String): Int? {
        val match = TIME_REGEX.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /**
     * 檢查起訖時間是否皆可解析且結束晚於開始
     */
    fun isValidTimeRange(startTime: String, endTime: String): Boolean {
        val start = parseMinutes(startTime) ?: return false
        val end = parseMinutes(endTime) ?: return false
        return end > start
    }

    /**
     * 找出與候選時段 `[candidateStart, candidateEnd)` 重疊之既有行程清單（可排除正在編輯之行程）
     */
    fun findOverlappingBlocks(
        candidateStart: String,
        candidateEnd: String,
        existingBlocks: List<TimeBlock>,
        excludeBlockId: Int? = null
    ): List<TimeBlock> {
        val startA = parseMinutes(candidateStart) ?: return emptyList()
        val endA = parseMinutes(candidateEnd) ?: return emptyList()
        if (endA <= startA) return emptyList()
        return existingBlocks.filter { block ->
            if (excludeBlockId != null && block.id == excludeBlockId) return@filter false
            val startB = parseMinutes(block.startTime) ?: return@filter false
            val endB = parseMinutes(block.endTime) ?: return@filter false
            endB > startB && startA < endB && startB < endA
        }
    }

    /**
     * 找出同一天所有彼此時段重疊之行程 ID 集合（供卡片顯示重疊徽章）
     */
    fun findOverlappingIds(blocks: List<TimeBlock>): Set<Int> {
        if (blocks.size < 2) return emptySet()
        val parsed = blocks.mapNotNull { block ->
            val s = parseMinutes(block.startTime) ?: return@mapNotNull null
            val e = parseMinutes(block.endTime) ?: return@mapNotNull null
            if (e <= s) return@mapNotNull null
            Triple(block.id, s, e)
        }
        val overlapping = linkedSetOf<Int>()
        for (i in parsed.indices) {
            val (idA, sA, eA) = parsed[i]
            for (j in i + 1 until parsed.size) {
                val (idB, sB, eB) = parsed[j]
                if (sA < eB && sB < eA) {
                    overlapping.add(idA)
                    overlapping.add(idB)
                }
            }
        }
        return overlapping
    }

    /**
     * 將來源日期之行程複製至目標日期（重置 `id`、產生新 `syncId` 與 `isCompleted = false`）
     */
    fun buildCopiedBlocksForDate(
        sourceBlocks: List<TimeBlock>,
        targetDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TimeBlock> {
        return sourceBlocks
            .sortedBy { parseMinutes(it.startTime) ?: Int.MAX_VALUE }
            .map { block ->
                block.copy(
                    id = 0,
                    date = targetDateMillis,
                    isCompleted = false,
                    syncId = UUID.randomUUID().toString(),
                    updatedAt = nowMillis,
                    syncStatus = SyncStatus.PENDING_UPLOAD
                )
            }
    }

    /**
     * 依指定範本為目標日期建立行程清單
     */
    fun buildBlocksFromTemplate(
        template: ScheduleTemplate,
        targetDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TimeBlock> {
        return template.items.map { item ->
            TimeBlock(
                date = targetDateMillis,
                startTime = item.startTime,
                endTime = item.endTime,
                title = item.title,
                description = item.description,
                isCompleted = false,
                tag = item.tag,
                color = item.color,
                syncId = UUID.randomUUID().toString(),
                updatedAt = nowMillis,
                syncStatus = SyncStatus.PENDING_UPLOAD
            )
        }
    }
}
