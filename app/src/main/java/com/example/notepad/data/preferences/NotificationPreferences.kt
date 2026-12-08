package com.example.notepad.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notificationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "notification_preferences"
)

/**
 * 勿擾時段內觸發提醒之處理策略
 */
enum class QuietHoursBehavior(
    val label: String,
    val description: String
) {
    /** 改以低干擾靜音頻道顯示通知，不響鈴、不震動 */
    SILENT(
        label = "靜音送達",
        description = "勿擾期間仍顯示通知，但不響鈴、不震動"
    ),

    /** 暫不彈出提醒，自動順延至本次勿擾時段結束後再響鈴通知 */
    DEFER(
        label = "順延至結束",
        description = "勿擾期間暫緩彈出，自動改排至勿擾結束時提醒"
    );

    companion object {
        fun fromString(value: String?): QuietHoursBehavior {
            if (value.isNullOrBlank()) return SILENT
            return entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: SILENT
        }
    }
}

/**
 * 通知體驗進階偏好設定（整合總開關、每日摘要與勿擾時段）
 */
data class NotificationSettings(
    val notificationsEnabled: Boolean = true,
    val dailyDigestEnabled: Boolean = false,
    val dailyDigestHour: Int = 8,
    val dailyDigestMinute: Int = 30,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursStartMinute: Int = 0,
    val quietHoursEndHour: Int = 7,
    val quietHoursEndMinute: Int = 0,
    val quietHoursBehavior: QuietHoursBehavior = QuietHoursBehavior.SILENT
)

/**
 * DataStore 通知設定持久化管理（規範 3.4 / 4.4）
 *
 * - 關閉通知總開關後，系統不再安排或觸發任何提醒與每日摘要通知
 * - 支援每日摘要排程時刻與勿擾時段起迄／行為設定持久化
 */
class NotificationPreferences(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.notificationDataStore)

    companion object {
        private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_DAILY_DIGEST_ENABLED = booleanPreferencesKey("daily_digest_enabled")
        private val KEY_DAILY_DIGEST_HOUR = intPreferencesKey("daily_digest_hour")
        private val KEY_DAILY_DIGEST_MINUTE = intPreferencesKey("daily_digest_minute")
        private val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_QUIET_HOURS_START_HOUR = intPreferencesKey("quiet_hours_start_hour")
        private val KEY_QUIET_HOURS_START_MINUTE = intPreferencesKey("quiet_hours_start_minute")
        private val KEY_QUIET_HOURS_END_HOUR = intPreferencesKey("quiet_hours_end_hour")
        private val KEY_QUIET_HOURS_END_MINUTE = intPreferencesKey("quiet_hours_end_minute")
        private val KEY_QUIET_HOURS_BEHAVIOR = stringPreferencesKey("quiet_hours_behavior")
    }

    /**
     * 響應式取得完整通知設定
     */
    val settingsFlow: Flow<NotificationSettings> = dataStore.data.map { preferences ->
        NotificationSettings(
            notificationsEnabled = preferences[KEY_NOTIFICATIONS_ENABLED] ?: true,
            dailyDigestEnabled = preferences[KEY_DAILY_DIGEST_ENABLED] ?: false,
            dailyDigestHour = (preferences[KEY_DAILY_DIGEST_HOUR] ?: 8).coerceIn(0, 23),
            dailyDigestMinute = (preferences[KEY_DAILY_DIGEST_MINUTE] ?: 30).coerceIn(0, 59),
            quietHoursEnabled = preferences[KEY_QUIET_HOURS_ENABLED] ?: false,
            quietHoursStartHour = (preferences[KEY_QUIET_HOURS_START_HOUR] ?: 22).coerceIn(0, 23),
            quietHoursStartMinute = (preferences[KEY_QUIET_HOURS_START_MINUTE] ?: 0).coerceIn(0, 59),
            quietHoursEndHour = (preferences[KEY_QUIET_HOURS_END_HOUR] ?: 7).coerceIn(0, 23),
            quietHoursEndMinute = (preferences[KEY_QUIET_HOURS_END_MINUTE] ?: 0).coerceIn(0, 59),
            quietHoursBehavior = QuietHoursBehavior.fromString(preferences[KEY_QUIET_HOURS_BEHAVIOR])
        )
    }

    /**
     * 響應式取得通知總開關狀態（預設開啟）
     */
    val notificationsEnabledFlow: Flow<Boolean> = settingsFlow.map { it.notificationsEnabled }

    /**
     * 單次讀取完整通知設定
     */
    suspend fun getSettingsOnce(): NotificationSettings {
        return settingsFlow.first()
    }

    /**
     * 單次讀取通知總開關狀態
     */
    suspend fun isNotificationsEnabled(): Boolean {
        return notificationsEnabledFlow.first()
    }

    /**
     * 更新並儲存通知總開關狀態
     */
    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    /**
     * 更新並儲存每日摘要通知設定
     */
    suspend fun setDailyDigest(
        enabled: Boolean,
        hour: Int,
        minute: Int
    ) {
        dataStore.edit { preferences ->
            preferences[KEY_DAILY_DIGEST_ENABLED] = enabled
            preferences[KEY_DAILY_DIGEST_HOUR] = hour.coerceIn(0, 23)
            preferences[KEY_DAILY_DIGEST_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    /**
     * 更新並儲存勿擾時段設定
     */
    suspend fun setQuietHours(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        behavior: QuietHoursBehavior
    ) {
        dataStore.edit { preferences ->
            preferences[KEY_QUIET_HOURS_ENABLED] = enabled
            preferences[KEY_QUIET_HOURS_START_HOUR] = startHour.coerceIn(0, 23)
            preferences[KEY_QUIET_HOURS_START_MINUTE] = startMinute.coerceIn(0, 59)
            preferences[KEY_QUIET_HOURS_END_HOUR] = endHour.coerceIn(0, 23)
            preferences[KEY_QUIET_HOURS_END_MINUTE] = endMinute.coerceIn(0, 59)
            preferences[KEY_QUIET_HOURS_BEHAVIOR] = behavior.name
        }
    }

    /**
     * 批次套用完整通知設定（供雲端同步還原）
     */
    suspend fun applySettings(settings: NotificationSettings) {
        dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATIONS_ENABLED] = settings.notificationsEnabled
            preferences[KEY_DAILY_DIGEST_ENABLED] = settings.dailyDigestEnabled
            preferences[KEY_DAILY_DIGEST_HOUR] = settings.dailyDigestHour.coerceIn(0, 23)
            preferences[KEY_DAILY_DIGEST_MINUTE] = settings.dailyDigestMinute.coerceIn(0, 59)
            preferences[KEY_QUIET_HOURS_ENABLED] = settings.quietHoursEnabled
            preferences[KEY_QUIET_HOURS_START_HOUR] = settings.quietHoursStartHour.coerceIn(0, 23)
            preferences[KEY_QUIET_HOURS_START_MINUTE] = settings.quietHoursStartMinute.coerceIn(0, 59)
            preferences[KEY_QUIET_HOURS_END_HOUR] = settings.quietHoursEndHour.coerceIn(0, 23)
            preferences[KEY_QUIET_HOURS_END_MINUTE] = settings.quietHoursEndMinute.coerceIn(0, 59)
            preferences[KEY_QUIET_HOURS_BEHAVIOR] = settings.quietHoursBehavior.name
        }
    }
}
