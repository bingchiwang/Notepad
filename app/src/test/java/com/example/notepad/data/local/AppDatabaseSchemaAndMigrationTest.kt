package com.example.notepad.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.squareup.moshi.JsonReader
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager

/**
 * [AppDatabase] Schema 匯出契約與 `v3 → v8` 完整真實 SQLite 遷移測試（JVM 執行，每次 `./gradlew test` 與 CI 皆實跑）
 *
 * 1. 驗證 `@Database(version = 8, exportSchema = true)` 與 KSP 匯出之 `schemas/.../8.json` 存在且可解析
 * 2. 以真實 SQLite 引擎依序執行 `MIGRATION_3_4` ～ `MIGRATION_7_8`，確認舊資料完整保留、回填 `syncId` 與預設值正確
 * 3. 將遷移後之所有資料表欄位（名稱、型別、NOT NULL）、索引與外鍵逐一比對 KSP 匯出之 `8.json`
 */
class AppDatabaseSchemaAndMigrationTest {

    private data class SchemaColumn(val name: String, val affinity: String, val notNull: Boolean)
    private data class SchemaIndex(val name: String, val unique: Boolean, val columns: List<String>)
    private data class SchemaForeignKey(val table: String, val from: String, val to: String, val onDelete: String)
    private data class SchemaTable(
        val tableName: String,
        val createSql: String,
        val columns: Map<String, SchemaColumn>,
        val indices: Map<String, SchemaIndex>,
        val indexCreateSqls: List<String>,
        val foreignKeys: Set<SchemaForeignKey>
    )

    private fun locateSchemaFile(version: Int): File {
        val candidates = listOf(
            File("schemas/com.example.notepad.data.local.AppDatabase/$version.json"),
            File("app/schemas/com.example.notepad.data.local.AppDatabase/$version.json")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
            ?: error("找不到 Room 匯出之 Schema 檔案（$version.json），請確認 exportSchema=true 與 ksp room.schemaLocation 設定")
    }

    private fun wrapConnectionAsSupportDb(connection: Connection): SupportSQLiteDatabase {
        return Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            when {
                method.name == "execSQL" && args != null && args.size == 1 && args[0] is String -> {
                    connection.createStatement().use { stmt -> stmt.execute(args[0] as String) }
                    null
                }

                method.name == "execSQL" && args != null && args.size == 2 && args[0] is String -> {
                    connection.prepareStatement(args[0] as String).use { ps ->
                        val bindArgs = args[1] as? Array<*> ?: emptyArray<Any?>()
                        bindArgs.forEachIndexed { idx, value -> ps.setObject(idx + 1, value) }
                        ps.execute()
                    }
                    null
                }

                else -> throw UnsupportedOperationException("測試 Proxy 未實作 SupportSQLiteDatabase.${method.name}")
            }
        } as SupportSQLiteDatabase
    }

    @Test
    fun `exported v9 schema exists with identityHash and ALL_MIGRATIONS forms contiguous chain 3 to 9`() {
        // Room @Database 為 BINARY retention，改由 KSP 實際匯出之 9.json（版本與 identityHash）驗證 exportSchema = true
        val schemaJson = locateSchemaFile(9).readText(Charsets.UTF_8)
        var version = 0
        var identityHash = ""
        JsonReader.of(Buffer().writeUtf8(schemaJson)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "database") {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "version" -> version = reader.nextInt()
                            "identityHash" -> identityHash = reader.nextString()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
        assertEquals(9, version)
        assertTrue("9.json 應包含非空 identityHash", identityHash.isNotBlank())

        val chain = AppDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals(
            listOf(3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9),
            chain
        )
    }

    @Test
    fun `migrate 3 through 9 preserves data backfills defaults and matches exported v9 schema`() {
        val schemaJson = locateSchemaFile(9).readText(Charsets.UTF_8)
        val expectedTables = parseSchemaTables(schemaJson)
        assertEquals(
            setOf("todos", "reminders", "time_blocks", "pomodoro_records", "categories", "notes", "sync_tombstones"),
            expectedTables.keys
        )

        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            val supportDb = wrapConnectionAsSupportDb(conn)
            conn.createStatement().use { stmt ->
                stmt.execute("PRAGMA foreign_keys = ON")
                // 建立 v3 原始資料表結構
                stmt.execute(
                    """
                    CREATE TABLE `todos` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `dueDate` INTEGER,
                        `tag` TEXT NOT NULL,
                        `color` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                stmt.execute(
                    """
                    CREATE TABLE `reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `triggerAt` INTEGER NOT NULL,
                        `tag` TEXT NOT NULL,
                        `color` INTEGER NOT NULL,
                        `isFired` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                stmt.execute(
                    """
                    CREATE TABLE `time_blocks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `tag` TEXT NOT NULL,
                        `color` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                stmt.execute(
                    """
                    CREATE TABLE `pomodoro_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `taskTitle` TEXT NOT NULL,
                        `date` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                // 插入 v3 測試資料
                stmt.execute("INSERT INTO `todos` (`id`,`title`,`description`,`isCompleted`,`dueDate`,`tag`,`color`,`createdAt`) VALUES (1,'舊待辦','desc',0,NULL,'日常',123,1000)")
                stmt.execute("INSERT INTO `reminders` (`id`,`title`,`message`,`triggerAt`,`tag`,`color`,`isFired`,`createdAt`) VALUES (1,'舊提醒','msg',5000,'提醒',456,0,1001)")
                stmt.execute("INSERT INTO `time_blocks` (`id`,`date`,`startTime`,`endTime`,`title`,`description`,`isCompleted`,`tag`,`color`) VALUES (1,2000,'09:00','10:00','舊行程','',0,'工作',789)")
                stmt.execute("INSERT INTO `pomodoro_records` (`id`,`timestamp`,`durationMinutes`,`taskTitle`,`date`) VALUES (1,3000,25,'舊專注',2000)")
            }

            // 3 -> 4
            AppDatabase.MIGRATION_3_4.migrate(supportDb)
            conn.createStatement().use { stmt ->
                stmt.execute("INSERT INTO `categories` (`id`,`name`,`color`,`createdAt`) VALUES (1,'工作',111,4000)")
                stmt.execute("INSERT INTO `notes` (`id`,`title`,`content`,`isPinned`,`categoryId`,`color`,`createdAt`,`updatedAt`) VALUES (1,'舊記事','內文',1,1,222,4001,4002)")
            }

            // 4 -> 5 -> 6 -> 7 -> 8 -> 9
            AppDatabase.MIGRATION_4_5.migrate(supportDb)
            AppDatabase.MIGRATION_5_6.migrate(supportDb)
            AppDatabase.MIGRATION_6_7.migrate(supportDb)
            AppDatabase.MIGRATION_7_8.migrate(supportDb)
            AppDatabase.MIGRATION_8_9.migrate(supportDb)

            // 驗證舊資料完整保留與各版本預設值／回填正確
            conn.createStatement().executeQuery("SELECT title, priority, syncId, updatedAt, syncStatus, recurrenceType, nextOccurrenceGenerated, subtasks FROM todos WHERE id = 1").use { rs ->
                assertTrue(rs.next())
                assertEquals("舊待辦", rs.getString("title"))
                assertEquals(2, rs.getInt("priority"))
                assertEquals("v4-todo-1", rs.getString("syncId"))
                assertEquals(1000L, rs.getLong("updatedAt"))
                assertEquals(1, rs.getInt("syncStatus"))
                assertEquals(0, rs.getInt("recurrenceType"))
                assertEquals(0, rs.getInt("nextOccurrenceGenerated"))
                assertEquals("[]", rs.getString("subtasks"))
            }
            conn.createStatement().executeQuery("SELECT title, syncId, syncStatus, deletedAt, imagePaths FROM notes WHERE id = 1").use { rs ->
                assertTrue(rs.next())
                assertEquals("舊記事", rs.getString("title"))
                assertEquals("v4-note-1", rs.getString("syncId"))
                assertEquals(1, rs.getInt("syncStatus"))
                assertNull(rs.getObject("deletedAt"))
                assertEquals("[]", rs.getString("imagePaths"))
            }
            conn.createStatement().executeQuery("SELECT syncId, updatedAt FROM pomodoro_records WHERE id = 1").use { rs ->
                assertTrue(rs.next())
                assertEquals("v4-pomodoro-1", rs.getString("syncId"))
                assertEquals(3000L, rs.getLong("updatedAt"))
            }

            conn.createStatement().executeQuery("SELECT title, recurrenceType, lunarMonth, lunarDay, lunarIsLeapMonth FROM reminders WHERE id = 1").use { rs ->
                assertTrue(rs.next())
                assertEquals("舊提醒", rs.getString("title"))
                assertEquals(0, rs.getInt("recurrenceType"))
                assertNull(rs.getObject("lunarMonth"))
                assertNull(rs.getObject("lunarDay"))
                assertEquals(0, rs.getInt("lunarIsLeapMonth"))
            }

            // 逐表比對遷移後之欄位、索引與外鍵是否與 KSP 匯出之 9.json 完全一致
            expectedTables.forEach { (tableName, expected) ->
                val actualColumns = linkedMapOf<String, SchemaColumn>()
                conn.createStatement().executeQuery("PRAGMA table_info(`$tableName`)").use { rs ->
                    while (rs.next()) {
                        val name = rs.getString("name")
                        val type = rs.getString("type").uppercase()
                        val notNull = rs.getInt("notnull") == 1
                        actualColumns[name] = SchemaColumn(name, type, notNull)
                    }
                }
                assertEquals("資料表 $tableName 欄位清單與 8.json 不一致", expected.columns, actualColumns)

                val actualIndices = linkedMapOf<String, SchemaIndex>()
                conn.createStatement().executeQuery("PRAGMA index_list(`$tableName`)").use { rs ->
                    while (rs.next()) {
                        val indexName = rs.getString("name")
                        if (indexName.startsWith("sqlite_autoindex_")) continue
                        val unique = rs.getInt("unique") == 1
                        val cols = mutableListOf<String>()
                        conn.createStatement().executeQuery("PRAGMA index_info(`$indexName`)").use { irs ->
                            while (irs.next()) cols += irs.getString("name")
                        }
                        actualIndices[indexName] = SchemaIndex(indexName, unique, cols)
                    }
                }
                assertEquals("資料表 $tableName 索引與 8.json 不一致", expected.indices, actualIndices)

                val actualFks = linkedSetOf<SchemaForeignKey>()
                conn.createStatement().executeQuery("PRAGMA foreign_key_list(`$tableName`)").use { rs ->
                    while (rs.next()) {
                        actualFks += SchemaForeignKey(
                            table = rs.getString("table"),
                            from = rs.getString("from"),
                            to = rs.getString("to"),
                            onDelete = rs.getString("on_delete").uppercase()
                        )
                    }
                }
                assertEquals("資料表 $tableName 外鍵與 8.json 不一致", expected.foreignKeys, actualFks)
            }
        }
    }

    @Test
    fun `fresh creation from exported v9 schema SQL succeeds cleanly`() {
        val expectedTables = parseSchemaTables(locateSchemaFile(9).readText(Charsets.UTF_8))
        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            conn.createStatement().use { stmt ->
                expectedTables.values.forEach { table ->
                    assertFalse(table.createSql.isBlank())
                    stmt.execute(table.createSql.replace("\${TABLE_NAME}", table.tableName))
                    table.indexCreateSqls.forEach { idxSql ->
                        stmt.execute(idxSql.replace("\${TABLE_NAME}", table.tableName))
                    }
                }
            }
        }
    }

    private fun parseSchemaTables(json: String): Map<String, SchemaTable> {
        val result = linkedMapOf<String, SchemaTable>()
        JsonReader.of(Buffer().writeUtf8(json)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "database") {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        if (reader.nextName() == "entities") {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val table = readEntity(reader)
                                result[table.tableName] = table
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    reader.endObject()
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
        return result
    }

    private fun readEntity(reader: JsonReader): SchemaTable {
        var tableName = ""
        var createSql = ""
        val columns = linkedMapOf<String, SchemaColumn>()
        val indices = linkedMapOf<String, SchemaIndex>()
        val indexSqls = mutableListOf<String>()
        val fks = linkedSetOf<SchemaForeignKey>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "tableName" -> tableName = reader.nextString()
                "createSql" -> createSql = reader.nextString()
                "fields" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var colName = ""
                        var affinity = ""
                        var notNull = false
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "columnName" -> colName = reader.nextString()
                                "affinity" -> affinity = reader.nextString().uppercase()
                                "notNull" -> notNull = reader.nextBoolean()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        columns[colName] = SchemaColumn(colName, affinity, notNull)
                    }
                    reader.endArray()
                }

                "indices" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var idxName = ""
                        var unique = false
                        val cols = mutableListOf<String>()
                        var idxSql = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "name" -> idxName = reader.nextString()
                                "unique" -> unique = reader.nextBoolean()
                                "columnNames" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) cols += reader.nextString()
                                    reader.endArray()
                                }
                                "createSql" -> idxSql = reader.nextString()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        indices[idxName] = SchemaIndex(idxName, unique, cols)
                        if (idxSql.isNotBlank()) indexSqls += idxSql
                    }
                    reader.endArray()
                }

                "foreignKeys" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var refTable = ""
                        var onDelete = ""
                        val fromCols = mutableListOf<String>()
                        val toCols = mutableListOf<String>()
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "table" -> refTable = reader.nextString()
                                "onDelete" -> onDelete = reader.nextString().uppercase()
                                "columns" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) fromCols += reader.nextString()
                                    reader.endArray()
                                }
                                "referencedColumns" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) toCols += reader.nextString()
                                    reader.endArray()
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        fromCols.indices.forEach { i ->
                            fks += SchemaForeignKey(refTable, fromCols[i], toCols[i], onDelete)
                        }
                    }
                    reader.endArray()
                }

                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return SchemaTable(tableName, createSql, columns, indices, indexSqls, fks)
    }
}
