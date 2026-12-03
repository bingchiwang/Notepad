package com.example.notepad.data.local.entity

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer
import java.util.UUID

/**
 * 待辦事項之單一子任務步驟
 */
data class Subtask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val isCompleted: Boolean = false
)

/**
 * 待辦子任務完成進度統計
 */
data class SubtaskProgress(
    val completedCount: Int,
    val totalCount: Int
) {
    /** 完成比例（0f ~ 1f） */
    val fraction: Float
        get() = if (totalCount <= 0) 0f else completedCount.toFloat() / totalCount.toFloat()

    /** 是否已存在子任務且全數勾選完成 */
    val isAllCompleted: Boolean
        get() = totalCount > 0 && completedCount == totalCount

    /** 簡潔進度文字（例如「2/5」） */
    val summaryLabel: String
        get() = "$completedCount/$totalCount"
}

/**
 * 子任務清單純業務邏輯（進度計算、增刪、切換、排序與重複任務下期重置）
 */
object SubtaskLogic {

    /**
     * 計算子任務完成統計
     */
    fun computeProgress(subtasks: List<Subtask>): SubtaskProgress {
        return SubtaskProgress(
            completedCount = subtasks.count { it.isCompleted },
            totalCount = subtasks.size
        )
    }

    /**
     * 新增子任務（自動去除前後空白；空白標題不新增）
     */
    fun addSubtask(
        subtasks: List<Subtask>,
        rawTitle: String,
        id: String = UUID.randomUUID().toString()
    ): List<Subtask> {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isEmpty()) return subtasks
        return subtasks + Subtask(id = id, title = cleanTitle, isCompleted = false)
    }

    /**
     * 切換指定子任務的勾選完成狀態
     */
    fun toggleSubtask(subtasks: List<Subtask>, subtaskId: String): List<Subtask> {
        return subtasks.map { item ->
            if (item.id == subtaskId) item.copy(isCompleted = !item.isCompleted) else item
        }
    }

    /**
     * 更新指定子任務標題（空白標題則維持原樣）
     */
    fun renameSubtask(subtasks: List<Subtask>, subtaskId: String, rawTitle: String): List<Subtask> {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isEmpty()) return subtasks
        return subtasks.map { item ->
            if (item.id == subtaskId) item.copy(title = cleanTitle) else item
        }
    }

    /**
     * 移除指定子任務
     */
    fun removeSubtask(subtasks: List<Subtask>, subtaskId: String): List<Subtask> {
        return subtasks.filterNot { it.id == subtaskId }
    }

    /**
     * 調整子任務順序（超出索引範圍時安全回傳原清單）
     */
    fun moveSubtask(subtasks: List<Subtask>, fromIndex: Int, toIndex: Int): List<Subtask> {
        if (fromIndex !in subtasks.indices || toIndex !in subtasks.indices || fromIndex == toIndex) {
            return subtasks
        }
        val mutable = subtasks.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    /**
     * 供自動化重複任務產生下一期使用：保留相同步驟標題與順序，產生新識別碼並全數重置為未完成
     */
    fun resetForNextOccurrence(subtasks: List<Subtask>): List<Subtask> {
        return subtasks.map { item ->
            Subtask(
                id = UUID.randomUUID().toString(),
                title = item.title,
                isCompleted = false
            )
        }
    }
}

/**
 * 子任務清單 R8 安全顯式 JSON／雲端 Payload 編解碼器
 *
 * 使用 Moshi 顯式 [JsonReader] 與 [JsonWriter] 避開反射與 R8 混淆風險。
 */
object SubtaskCodec {

    /**
     * 將子任務清單序列化為 JSON 字串供 Room 儲存
     */
    fun encodeToJson(subtasks: List<Subtask>): String {
        if (subtasks.isEmpty()) return "[]"
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginArray()
            subtasks.forEach { item ->
                writer.beginObject()
                writer.name("id").value(item.id)
                writer.name("title").value(item.title)
                writer.name("isCompleted").value(item.isCompleted)
                writer.endObject()
            }
            writer.endArray()
        }
        return buffer.readUtf8()
    }

    /**
     * 從 JSON 字串反序列化為子任務清單；格式異常或空白時安全回傳空清單
     */
    fun decodeFromJson(rawJson: String?): List<Subtask> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        return try {
            val result = mutableListOf<Subtask>()
            val buffer = Buffer().writeUtf8(rawJson)
            JsonReader.of(buffer).use { reader ->
                if (reader.peek() != JsonReader.Token.BEGIN_ARRAY) return emptyList()
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                        reader.skipValue()
                        continue
                    }
                    var id: String? = null
                    var title: String? = null
                    var isCompleted = false
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "id" -> id = if (reader.peek() == JsonReader.Token.NULL) {
                                reader.nextNull<Any>()
                                null
                            } else {
                                reader.nextString()
                            }

                            "title" -> title = if (reader.peek() == JsonReader.Token.NULL) {
                                reader.nextNull<Any>()
                                null
                            } else {
                                reader.nextString()
                            }

                            "isCompleted" -> isCompleted = if (reader.peek() == JsonReader.Token.BOOLEAN) {
                                reader.nextBoolean()
                            } else {
                                reader.skipValue()
                                false
                            }

                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

                    val cleanTitle = title?.trim().orEmpty()
                    if (cleanTitle.isNotEmpty()) {
                        result.add(
                            Subtask(
                                id = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                                title = cleanTitle,
                                isCompleted = isCompleted
                            )
                        )
                    }
                }
                reader.endArray()
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 轉為雲端同步文件 payload 結構
     */
    fun toPayloadList(subtasks: List<Subtask>): List<Map<String, Any?>> {
        return subtasks.map { item ->
            mapOf(
                "id" to item.id,
                "title" to item.title,
                "isCompleted" to item.isCompleted
            )
        }
    }

    /**
     * 從雲端同步文件 payload 還原子任務清單（同時相容 List<Map> 與 JSON 字串）
     */
    fun fromPayload(raw: Any?): List<Subtask> {
        return when (raw) {
            is String -> decodeFromJson(raw)
            is Iterable<*> -> raw.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val title = (map["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                val isCompleted = (map["isCompleted"] as? Boolean) ?: false
                Subtask(id = id, title = title, isCompleted = isCompleted)
            }

            else -> emptyList()
        }
    }
}
