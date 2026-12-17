package com.example.notepad.data.local

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 裝置／模擬器端 [AppDatabase] 實機遷移驗證測試（透過 Room 原生 `onValidateSchema` 驗證 `v3 → v8`）
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    private val testDbName = "migration-test-v3-to-v9.db"

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(testDbName)
    }

    @Test
    fun exportedSchemaAssetExistsInAndroidTest() {
        val assetPath = "com.example.notepad.data.local.AppDatabase/9.json"
        InstrumentationRegistry.getInstrumentation().context.assets.open(assetPath).use { stream ->
            val text = stream.bufferedReader().readText()
            assertTrue(text.contains("\"version\": 9"))
        }
    }

    @Test
    fun migrateAll_3_To_8_validatesSchemaAndPreservesRows() = runBlocking {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        targetContext.deleteDatabase(testDbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(targetContext)
            .name(testDbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE `todos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `dueDate` INTEGER, `tag` TEXT NOT NULL, `color` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL, `triggerAt` INTEGER NOT NULL, `tag` TEXT NOT NULL, `color` INTEGER NOT NULL, `isFired` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE `time_blocks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `tag` TEXT NOT NULL, `color` INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE `pomodoro_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `taskTitle` TEXT NOT NULL, `date` INTEGER NOT NULL)")
                    db.execSQL("INSERT INTO `todos` VALUES (1,'實機舊待辦','desc',0,NULL,'日常',123,1000)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase.close()
        }

        val upgraded = Room.databaseBuilder(targetContext, AppDatabase::class.java, testDbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .build()
        try {
            val todos = upgraded.toDoDao().getAllToDosOnce()
            assertEquals(1, todos.size)
            assertEquals("實機舊待辦", todos.first().title)
            assertEquals("v4-todo-1", todos.first().syncId)
        } finally {
            upgraded.close()
        }
    }
}
