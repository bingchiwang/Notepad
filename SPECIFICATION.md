# 專案規格書 (Project Specification)

## 1. 專案基本資訊
- **應用程式名稱**：DayFlow（農曆萬年曆與雙軌待辦提醒記事；保留原套件識別碼無縫升級）
- **套件識別碼 (`applicationId`)**：`com.example.notepad`
- **開發語言與框架**：Kotlin 2.2.10、Jetpack Compose（Material Design 3）、Jetpack Navigation 3、Compose Material Adaptive
- **SDK 支援範圍**：`minSdk = 31`（Android 12）、`compileSdk = 37`、`targetSdk = 37`
- **架構設計模式**：輕量手動 DI 容器（`DayFlowApplication` / `AppContainer`）+ Facade Pattern（`LunarCalendarFacade`）+ Repository Pattern（`TaskRepository`、`NoteRepository`）+ DataStore Preferences + Offline-First Google Drive Cloud Sync（`CloudSyncManager` / `GoogleDriveRemoteDataSource`）
- **目前應用版本**：`versionName = "1.40.1"`（`versionCode = 14001`，採 `major * 10000 + minor * 100 + patch` 遞增）／Room 資料庫版本：`version = 9`

---

## 2. 系統模組架構與資料模型

### 2.1 本機資料庫結構（Room Database v9 - `AppDatabase`）
| 資料表名稱 | 實體類別 | 主要欄位 | 索引與關聯規則 |
| :--- | :--- | :--- | :--- |
| `notes` | `Note` | `id` (PK), `title`, `content`, `isPinned`, `categoryId`, `color`, `createdAt`, `updatedAt`, `deletedAt`, `imagePaths`, `syncId`, `syncStatus` | 外鍵參照 `categories(id)`，`onDelete = ForeignKey.SET_NULL`；`deletedAt` 非空表示位於回收桶（30 天自動清除）；`imagePaths` 透過 `DatabaseConverters` 儲存本機壓縮圖檔路徑 JSON；索引 `index_notes_categoryId`、唯一索引 `syncId` |
| `categories` | `Category` | `id` (PK), `name`, `color`, `createdAt`, `syncId`, `updatedAt`, `syncStatus` | `index_categories_name` 與 `syncId` 唯一索引（`unique = true`） |
| `todos` | `ToDo` | `id` (PK), `title`, `description`, `isCompleted`, `dueDate`, `tag`, `color`, `createdAt`, `priority`, `recurrenceType`, `recurrenceDayOfWeek`, `recurrenceDayOfMonth`, `nextOccurrenceGenerated`, `subtasks`, `syncId`, `updatedAt`, `syncStatus` | `priority`、`recurrenceType` 與 `subtasks`（R8 安全顯式 JSON 編解碼）透過 `DatabaseConverters` 轉換；唯一索引 `syncId` |
| `reminders` | `Reminder` | `id` (PK), `title`, `message`, `triggerAt`, `tag`, `color`, `isFired`, `createdAt`, `linkedToDoId`, `recurrenceType`, `lunarMonth`, `lunarDay`, `lunarIsLeapMonth`, `syncId`, `updatedAt`, `syncStatus` | `linkedToDoId` 用於待辦完成時連動取消未觸發通知；`recurrenceType` 支援 `NONE`／`DAILY`／`WEEKLY`／`MONTHLY`／`YEARLY`／`LUNAR_YEARLY` 並搭配農曆錨點欄位；唯一索引 `syncId` |
| `time_blocks` | `TimeBlock` | `id` (PK), `date`, `startTime`, `endTime`, `title`, `description`, `isCompleted`, `tag`, `color`, `syncId`, `updatedAt`, `syncStatus` | 依日期儲存每日時間規劃區塊；唯一索引 `syncId` |
| `pomodoro_records` | `PomodoroRecord` | `id` (PK), `timestamp`, `durationMinutes`, `taskTitle`, `date`, `syncId`, `updatedAt`, `syncStatus` | 記錄每日專注完成次數與歷史紀錄；唯一索引 `syncId` |
| `sync_tombstones` | `SyncTombstone` | `id` (PK), `entityType`, `syncId`, `deletedAt` | 複合唯一索引 `(entityType, syncId)`，記錄離線刪除動作供連網後推播刪除與衝突比對 |

* **資料庫無損版本遷移（`MIGRATION_3_4`、`MIGRATION_4_5`、`MIGRATION_5_6`、`MIGRATION_6_7`、`MIGRATION_7_8` & `MIGRATION_8_9`）**：
  * `MIGRATION_3_4`：自 v3 無損升級至 v4，建立 `notes`、`categories` 資料表與 `todos.priority`、`reminders.linkedToDoId` 欄位。
  * `MIGRATION_4_5`：自 v4 無損升級至 v5，為上述 6 張資料表補齊 `syncId`（為舊資料自動產生唯一識別字串）、`updatedAt`、`syncStatus` 欄位與唯一索引，並建立 `sync_tombstones` 離線刪除墓碑表。
  * `MIGRATION_5_6`：自 v5 無損升級至 v6，為 `todos` 補齊自動化重複任務欄位（`recurrenceType`、`recurrenceDayOfWeek`、`recurrenceDayOfMonth`、`nextOccurrenceGenerated`）。
  * `MIGRATION_6_7`：自 v6 無損升級至 v7，為 `notes` 新增回收桶軟刪除時間戳欄位 `deletedAt`，並為 `todos` 新增子任務拆解 JSON 欄位 `subtasks`。
  * `MIGRATION_7_8`：自 v7 無損升級至 v8，為 `notes` 新增圖片附件路徑清單 JSON 欄位 `imagePaths`。
  * `MIGRATION_8_9`：自 v8 無損升級至 v9，為 `reminders` 新增獨立重複規則與農曆錨點欄位（`recurrenceType`、`lunarMonth`、`lunarDay`、`lunarIsLeapMonth`）。
  * **Schema 匯出與防破壞性重置**：`AppDatabase` 啟用 `exportSchema = true`（由 KSP 匯出至 `app/schemas/com.example.notepad.data.local.AppDatabase/9.json` 並納入版控），並已移除 `fallbackToDestructiveMigration(dropAllTables = true)`，改由 `ALL_MIGRATIONS`（`3→4→5→6→7→8→9`）嚴格驗證升級。

### 2.2 偏好設定持久化（DataStore Preferences）
| 類別 | DataStore 檔名 | 儲存資料結構與預設狀態 | 功能說明 |
| :--- | :--- | :--- | :--- |
| `ThemePreferences` | `theme_preferences` | `PersonalizationSettings`（`themeMode = SYSTEM`, `buttonColorLong = null`, `calendarStyle = CLASSIC`, `calendarAccentColorLong = null`, `fontScale = MEDIUM`, `showTimetableTab = true`, `navTabOrder = MainNavTab.DEFAULT_ORDER`, `dynamicColorEnabled = false`, `colorPalette = AppColorPalette.DAYFLOW_PAPER`；另含本機不觸發雲端同步之 `notesGridLayoutFlow`） | 支援淺／深／系統模式、5 套內建深／淺 M3 多層表面色主題配色、Android 12+ 系統桌布動態色彩（Material You）、自訂按鍵顏色、6 款月曆樣式／選色、全局字體大小倍率（`0.85x ~ 1.30x`）及主介面底部導覽列自訂（僅課表可移除／加回、全部 5 分頁皆可交換順序），跨頁面一致且重開 App 維持有效 |
| `NotificationPreferences` | `notification_preferences` | `NotificationSettings`（`notificationsEnabled = true`, `dailyDigestEnabled = false`, `dailyDigestHour = 8`, `dailyDigestMinute = 30`, `quietHoursEnabled = false`, `quietHoursStart = 22:00`, `quietHoursEnd = 07:00`, `quietHoursBehavior = SILENT`） | 全域通知總開關、每日摘要排程時刻與勿擾時段設定；關閉總開關時取消所有待觸發鬧鐘與每日摘要排程，並納入雲端雙向同步 |
| `NoteDraftPreferences` | `note_draft_preferences` | `NoteDraft`（`hasActiveDraft`, `editingNoteId`, `title`, `content`, `categoryId`, `color`, `isPinned`, `imagePaths`） | 即時保存尚未儲存之記事編輯內容與圖片附件清單，避免切換分頁或系統回收遺失草稿 |
| `TimetablePreferences` | `timetable_preferences` | `TimetableState`（多學期 `semesters`、`activeSemesterId`；各學期獨立保存 1～15 列可動態增減與自訂 `TimetablePeriod`、預設 12 列及週一至週五 `TimetableCourse`、`updatedAt`, `syncPending`） | 保存多學期可動態增減（1～15 列 × 7 欄）每週課表之自訂節數／時間與各節課程（名稱、地點、備註、底色），向下相容舊單學期資料，支援離線優先、桌面課表小工具即時刷新與 Google 雲端硬碟雙向同步 |
| `SyncPreferences` | `cloud_sync_preferences` | `SyncSettings`（`cloudProvider = GOOGLE_DRIVE`, `syncEnabled`, `syncAccountId`, `googleAccountEmail`, `googleDisplayName`, `googleDriveSpaceKey`, `googleDriveAccessToken`, `lastSyncAt`, `lastSyncMessage`, `settingsUpdatedAt`, `settingsSyncPending`；保留歷史相容欄位鍵位） | 保存 Google 雲端硬碟同步開關、授權帳號資訊、備份檔區別代號、待同步設定時間戳與最後同步時間 (`lastSyncAt`) |

---

## 3. 核心功能與規範規格

### 3.1 記事管理與分類搜尋（`NotesScreen` / `NoteEditorScreen` / `NoteRepository`）
- **記事生命週期**：
  - 每篇記事具唯一識別碼 `id`（Room 自動遞增主鍵）與 `syncId`（UUID）。
  - 標題與內文皆允許為空白，支援無阻礙快速記錄。
  - 修改記事時自動更新 `updatedAt` 時間戳記並標記 `SyncStatus.PENDING_UPLOAD`。
  - 支援「釘選置頂」切換，列表依 `isPinned DESC, updatedAt DESC` 排序，並支援於搜尋列右側一鍵切換「清單檢視 ↔ 雙欄交錯網格檢視」（`LazyVerticalStaggeredGrid`＋`NoteGridCard`，狀態持久化於本機 `ThemePreferences.notesGridLayoutFlow` 不觸發雲端同步，且兩模式皆支援長按批次多選與 `animateItem()` 動畫）。
  - 刪除記事前必須經由 `ConfirmDeleteDialog` 二次確認並先移至「記事回收桶」（`deletedAt != null`、自動取消釘選且不顯示於主清單／搜尋／月曆與桌面小工具），保留 30 天後於啟動時自動永久清除；回收桶內支援一鍵還原、單篇永久刪除（寫入 `SyncTombstone`）與一鍵清空回收桶。
  - 編輯器自動保存未儲存變更至 `NoteDraftPreferences`，離開未儲存時於記事列表頂部顯示草稿恢復橫幅。
  - 支援 Markdown 風格內嵌核取方塊清單（`- [ ]` / `- [x]`）即時互動勾選、Enter 自動延續與結束清單，以及選取文字或清單項目一鍵「轉換為待辦事項 (`ToDo`)」或「排入今日時間規劃 (`TimeBlock`)」。
  - 支援 Android 12+ 原生 Photo Picker（`PickMultipleVisualMedia`）附加圖片（單篇最多 9 張、透過 `NoteImageStorage` 以 `ImageDecoder` 自動縮放至最長邊 `1600px` JPEG 保存於 `filesDir/note_images/`、縮圖牆與全螢幕預覽、移除或永久刪除時自動清理圖檔）與系統語音轉文字快記（`VoiceInputHelper` 預設 `zh-TW`，支援編輯器游標插入與列表頁一鍵語音建立新記事）。
- **分類管理**：
  - 每個分類具有唯一 `id`，新增與編輯時透過資料庫唯一索引及忽略大小寫／前後空白比對（`CategoryDao.getCategoryByName`）防止名稱重複。
  - 刪除分類時提供確認對話框，讓使用者選擇將該分類下記事轉移至「未分類（`categoryId = null`）」或移轉至其他既有分類。
- **全文搜尋**：
  - 支援同時模糊比對標題（`title`）與內文（`content`）。
  - 搜尋結果依最新修改時間（`updatedAt DESC`）排列。
  - 無搜尋結果時顯示明確的 Empty State 圖示、提示文字與一鍵清除搜尋按鈕。

### 3.2 雙軌待辦事項、優先級、子任務拆解與自動化重複任務（`TaskScreen` / `TaskDetailScreen` / `TaskRepository` / `Subtask` / `RecurringTaskLogic`）
- **任務檢核與優先級**：
  - 強制檢核任務名稱不可為空白（UI 行內錯誤提示 + `TaskRepository.requireValidTitle` 前置防禦）。
  - 優先級分為 **高（`HIGH`, level=3）**、**中（`MEDIUM`, level=2）**、**低（`LOW`, level=1）**，提供選取器與高對比色彩徽章（`PrioritySelectorRow` / `PriorityBadge`），列表預設依未完成、高優先級與到期日排序。
  - 進行中（`activeToDos`）與已完成（`completedToDos`）清單明確隔離，已完成任務不會繼續顯示於未完成列表；並透過 `ToDoFilterAndSortLogic` 支援頁內空白多關鍵字搜尋（標題／描述／標籤／子任務標題）、標籤篩選（依使用次數與名稱排序）與排序切換（優先級／到期日／建立時間，未設到期日與已完成置後），條件皆以 `rememberSaveable` 保留並提供無結果一鍵清除篩選。
  - `ToDo.dueDate`（截止日期）與 `Reminder.triggerAt`（通知排程）分離管理，新增與編輯待辦共用 `ToDoDueDateSection`（`ToDoDueDateLogic`）與獨立 `ToDoDatePickerDialog`：提供含中文星期與相對倒數／逾期狀態之可點擊日期摘要卡（附一鍵清除）、自動去重之快捷日期標籤列（今天／明天／後天／本週六／下週一／7 天後／自訂日期，正確高亮並支援再點取消），以及瀏覽月份與已選日期分離之寬敞月曆彈窗（支援左右滑動換月、點擊年月展開 3×4 月份／年份跳轉、點選日期或「選今天／清除日期」即時更新暫存預覽並須按下「確定」鍵才套用，旋轉保留暫存狀態）；另可透過 `linkedToDoId` 綁定提醒，於 `TaskDetailScreen` 內直接新增、編輯或經二次確認刪除關聯提醒。
  - 次日到期且未完成之任務同步於清單與月曆觸發橘紅呼吸虛線外框與跳動「`⚠️ 明日到期！`」徽章。
- **任務拆解能力（Subtasks）**：
  - 支援於新增／編輯待辦對話框（`SubtasksEditorSection`）與任務詳情頁（`TaskDetailScreen`）新增、勾選、上下調整順序與移除子任務步驟，並透過 R8 安全的 `SubtaskCodec` 持久化及跨裝置雲端同步。
  - 待辦卡片（`DeadlineAlertCard`）顯示即時完成進度條與「步驟 X/Y」徽章，點擊可於列表與月曆頁直接展開勾選子步驟；桌面待辦與今日行程小工具亦同步顯示 `☑ X/Y` 進度摘要。
  - 全部子任務勾選完成時，僅更新進度條至 100%，保留使用者手動勾選主待辦結案以避免誤觸。
- **自動化重複任務（Recurring Tasks）**：
  - 支援 **不重複（`NONE`）**、**每天（`DAILY`）**、**每週（`WEEKLY`，自選週一至週日）** 與 **每月（`MONTHLY`，自選每月 1–31 日且於短月自動截斷、次期恢復原日期）**。
  - 無論從主應用待辦列表、任務詳情頁、農曆萬年曆或桌面小工具勾選完成當期重複任務，皆經由 `TaskRepository.completeToDoWithRecurrence` 自動建立下一期待辦項目（自動沿用子任務步驟並全數重置為未完成）並標記 `nextOccurrenceGenerated = true` 防止重複產生。

### 3.3 提醒通知排程、每日摘要、勿擾時段與通知列快捷互動（`ReminderScheduler` / `ReminderReceiver` / `ReminderActionReceiver` / `DailyDigestReceiver` / `NotificationChannelManager` / `NotificationExperienceLogic` / `BootCompletedReceiver`）
- 支援自選任意未來年份與月份的多日提醒（`AddMultiDayReminderDialog`）及日期時間編輯（`EditReminderDialog`），並透過 `ReminderRecurrenceLogic` 支援提醒獨立重複規則（`NONE` 不重複、`DAILY` 每天、`WEEKLY` 每週、`MONTHLY` 每月含月底截斷、`YEARLY` 每年含 2/29 截斷、`LUNAR_YEARLY` 農曆每年重用離線 `LunarCalendarFacade`，具閏月→平月與三十→二十九回退）；觸發後由 `ReminderReceiver` 推進並重排同一提醒，`SyncDocumentMapper` 同步往返並向下相容舊版快照預設值，`ReminderCard` 顯示重複規則徽章。
- 嚴格攔截過去時間（`triggerAt > System.currentTimeMillis()`），不安排已過期的系統鬧鐘。
- 整合通知設定（`NotificationPreferences`）：關閉總開關時立即取消待觸發鬧鐘與每日摘要排程，廣播端不再發出通知；重新開啟時自動補排尚未過期之未來提醒與每日摘要。
- 當關聯之待辦任務完成時，透過 `ReminderScheduler.updateToDoCompletionAndSyncReminders` 自動取消所有尚未觸發之關聯提醒排程、清除通知列卡片並標記已處理。
- **通知列免開 App 快捷動作、豐富內文、群組折疊與深層連結**：`ReminderReceiver` 發送通知時透過 `NotificationExperienceLogic.buildRichReminderText` 自動附加關聯待辦優先級（🔴 高／🟠 中／🟢 低）與子步驟進度（`子步驟 X/Y`），內建三顆動作按鈕（`✓ 標記完成`、`延後 15 分`、`延後 1 小時`），並以 `NotificationChannelManager` 納入 `GROUP_KEY_REMINDERS` 群組折疊摘要（無子通知時自動清理摘要）；點擊通知本體直達對應 `TaskDetailScreen` 或「提醒事項」分頁。App 內所有 `ReminderCard` 亦提供「快速延後（15 分鐘／1 小時／明早 09:00）」下拉選單。
- **每日摘要通知（Daily Digest）**：透過 `DailyDigestReceiver` 與 `NotificationExperienceLogic.buildDailyDigestContent` 於每日自訂時刻推送 `InboxStyle` 摘要（彙整逾期任務、今日到期任務與今日時間規劃，附點擊直達待辦與「查看今日行程」動作鈕），觸發後自動排定次日鬧鐘。
- **勿擾時段（Quiet Hours）**：支援跨午夜或同日時段區間，於勿擾期間可選擇「靜音送達」（轉送至低干擾無聲無震動頻道 `CHANNEL_REMINDER_SILENT`）或「順延至結束」（自動改排至本次勿擾結束時刻並保持未觸發狀態）。
- 修改或延後提醒時間時先取消舊 `PendingIntent`，再以最新時間重新排程並重置 `isFired = false`。
- **重開機與 App 更新自動復原排程**：透過已註冊於 `AndroidManifest.xml` 之 `BootCompletedReceiver` 監聽 `ACTION_BOOT_COMPLETED`、`ACTION_MY_PACKAGE_REPLACED` 與快速開機事件，於開機或更新完成後非同步呼叫 `ReminderScheduler.rescheduleUpcomingReminders`，從 Room 資料庫重新排程所有未觸發、未過期且關聯待辦未完成之提醒與每日摘要，並同步刷新桌面小工具。
- 完整處理 Android 12+（`minSdk = 31`）三大通知頻道與權限：Android 13+ 動態申請 `POST_NOTIFICATIONS`，於 `AppSettingsDialog` 結合 `ON_RESUME` 即時檢查系統通知與 Android 12+ 精準鬧鐘（`canScheduleExactAlarms`）狀態，並提供系統音效頻道直達與一鍵發送測試通知。

### 3.4 多學期每週課表（1～15 列動態增減與編輯模式鎖定）、離線農曆萬年曆、每日排程與番茄鐘
- **多學期可動態增減列數每週課表（`TimetableScreen` / `TimetablePreferences` / `TimetableModels` / `TimetableLogic` / `TimetableCodec`）**：位於底部導覽「待辦」與「月曆」之間，支援**多學期課表管理**（不刪除當學期即可新增下學期或多個學期課表，自動建議下學期名稱並可選沿用目前節數／時間，支援即時切換、重新命名與二次確認刪除且至少保留 1 學期）；介面預設為**唯讀檢視模式**（直接點擊節數、時間或空白格不會誤改，點擊既有課程僅顯示唯讀詳情視窗），須按下頂部「`編輯`」鍵解鎖後（切換為「`✓ 完成`」）方開放編輯節數／時間、課程與 1～15 列動態增減；採固定表頭一屏完整顯示 7 欄（第 1 欄「節數」、第 2 欄「時間」、第 3–7 欄「星期一～星期五」，自動淡色標註今日星期；「時間」欄支援於檢視與編輯模式下透過頂部時鐘鈕或點擊「時間 ‹／節數 ›」表頭折疊展開以擴寬課程格，折疊狀態採本機 DataStore 持久化且即時同步桌面課表小工具整週模式，不觸發雲端同步；各學期另可於學期選單切換 `includeWeekend` 開啟週六／週日欄，關閉時保留既有週末課程不誤刪）搭配 **1～15 列（預設 12 列）** 垂直捲動（編輯模式且未達上限時於最上方與各列之間提供「＋插入」列，保留既有節數／時間並將後續課程連同 `groupId` 自動下移一格）；課程編輯支援**一門課一次選擇多節課（同日與跨星期自由多選）**、編輯自動帶出同門課全部節次（透過 `groupId` 綁定並向下相容舊資料）同步修改／增減、覆蓋衝突即時警示、單格或整門課二次確認清除與課程彩色邊框上色（中性底色搭配 `2.dp` 課程主題色邊框與淺／深色主題自動高對比文字），並透過 `SyncEntityType.TIMETABLE` 將全部學期與切換狀態納入 Google 雲端硬碟雙向同步及即時刷新桌面課表小工具；學期下拉選單另提供「匯出課表 (.ics)」，先透過 `ExportTimetableIcsDialog` 自訂開學起始日（含今天／下週一預設）與重複週數（`1..52`，預設 `18` 週，附日期區間預覽），再透過 `IcsCalendarExporter`（純 JVM RFC 5545，自動合併同日連堂、支援 `TZID`／`RRULE` `MO`–`SU`、CRLF 與 75-octet UTF-8 折行）與 SAF `CreateDocument("text/calendar")` 零權限匯出。
- **離線農曆萬年曆（`LunarCalendarFacade` / `LunarCalendarEngine` / `SolarTermAstronomy` / `CalendarScreen`）**：支援 1900–2100 年全表校驗之農曆日、閏月（「閏X月」標示）、干支生肖、VSOP87D 高精度天文二十四節氣（對齊台灣中央氣象署 UTC+8）與台灣節慶演算，月曆日期格透過 `CalendarWidgetLogic.resolveDayBarMarkers` 將當日任何事件（未完成待辦、待觸發提醒、非回收桶記事及弱化顯示之已完成／已觸發項）統一以日期下方最多 3 條圓角長條色帶標記（含 WCAG 低對比細邊框保護），並連動當日記事、待辦與提醒項目。
- **每日時間規畫與內嵌番茄鐘（`ScheduleScreen` / `PomodoroScreen` / `PomodoroController` / `PomodoroTimerService` / `WeeklyStatsLogic`）**：於「時間規畫表」內整合「`⏰ 時間規畫`」與「`🍅 番茄鐘`」雙分頁，以日期切換檢視時間區塊、計算當日完成率進度條，支援 `SchedulePlanningLogic`「複製前一天」與「套用範本」（標準工作日／專注讀書日／輕鬆週末日，採附加寫入不覆蓋既有行程）及半開區間 `[start, end)` 時段重疊警示（`TimeBlockCard`「時段重疊」徽章與編輯對話框非阻擋警示橫幅，並阻擋結束時間早於或等於開始時間），並可一鍵將排程或待辦任務帶入番茄鐘。番茄鐘以 `SharedPreferences` 持久化 `endAtWallMillis` 與 `sessionId`（切頁、旋轉、背景與 Doze 不漂移不重置，且透過 `lastCompletedSessionId` 冪等防重），搭配 `foregroundServiceType="specialUse"` 前景服務（系統原生倒數 Chronometer 通知與暫停／繼續／停止動作）、`AlarmManager.RTC_WAKEUP` 喚醒、開機／啟動補結算與 `OpenPomodoroTab` 通知深層連結；支援自訂專注（`1..120` 分）／短休（`1..60` 分）／長休（`1..60` 分）時長與獨立音效／震動開關（4 組專用通知頻道＋`VibratorManager`），完成後自動寫入 `PomodoroRecord` 並依實際 `durationMinutes` 加總今日專注時長，另提供「近 7 日專注與完成」迷你長條圖與近 7 日完成／待完成待辦統計卡。
- **課表課前自動提醒（`TimetableReminderLogic` / `TimetableReminderScheduler` / `TimetableReminderReceiver`）**：於課表頁頂部提供鈴鐺設定按鈕（預設關閉，可選 `5 / 10 / 15 / 30` 分鐘前並即時預覽下一堂排程），採單一滾動 `AlarmManager.RTC_WAKEUP`（觸發後自動排定下一堂）並合併同日連續多節同課（僅於首節前提醒一次）；沿用全域通知總開關（關閉即取消）與勿擾時段（勿擾期間以靜音頻道送達），並隨課表異動、雲端同步、備份還原與裝置重開機自動重排，點擊通知直達課表分頁。
- **記事編輯進階功能、跨模組全域搜尋與系統入口（`NoteEditorLogic` / `NoteMarkdownPreviewCard` / `GlobalSearchLogic` / `shortcuts.xml`）**：記事編輯器支援 500ms 合併快照復原／重做（上限 50 層）、即時字數／行數／核取進度／閱讀時間統計、Markdown 標題／粗體／斜體快捷鍵與互動核取閱讀預覽，以及「純文字／Markdown」系統分享；頂部工具列新增跨模組全域搜尋（支援空白多關鍵字、排除回收桶、比對待辦子任務與去重多節課程）；`MainActivity` 支援接收系統分享 `ACTION_SEND`（純文字與單張圖片）與靜態 App Shortcuts（新增記事、語音快記、新增待辦）。

### 3.5 全局導航、現代化設計系統、系統欄安全防護與操作規範
- **導航架構（`AppNavigation` / `MainNavTabLogic`）**：採用 Jetpack Navigation 3 與 `NavigationSuiteScaffold`，預設提供 5 項底部導覽（`記事`、`待辦`、`課表`、`月曆`、`時間規畫表`；番茄鐘內嵌於「時間規畫表」內部切換分頁），並支援於設定中心「主介面導覽列」自由決定是否顯示或移除「`課表`」分頁（其餘四項核心分頁不可移除；隱藏期間保留原課表資料與桌面小工具，且若正停留於課表頁會自動安全切換至首個可見分頁）以及將全部分頁（含課表）以「點選兩項互換」或 `↑`／`↓` 調整順序；頂部工具列統一呈現「圓角向量圖示徽章＋粗體頁面標題」及三項職責明確的快捷按鈕（雲端同步狀態與待同步徽章、一鍵循環切換淺／深／系統外觀模式、設定中心含通知關閉紅點提示）。
- **現代化設計系統與共用元件（`Color.kt` / `Shapes.kt` / `Theme.kt` / `Type.kt` / `NotepadComponents.kt`）**：預設採呼應品牌圖示之「DayFlow 暖紙（米白柔紙底 × 深靛墨主色 × 暖金點綴）」與完整 M3 多層表面色（`surfaceContainerLowest`～`surfaceContainerHighest`），並內建 5 套深／淺主題配色（DayFlow 暖紙、晨曦靛藍、森境抹茶、暮色琥珀、極簡石墨）、統一圓角層級（`AppShapes`／`AppRadii`）與繁體中文優化字級行高；頂部列整合暖金點綴徽章、今日國曆／農曆副標、`AnimatedContent` 分頁轉場與膠囊操作群，底部導覽套用一致表面與選中膠囊配色；共用 `AppSegmentedTabBar`（平滑顏色轉場）、`DeadlineAlertCard`／`ReminderCard`／`TimeBlockCard`（左側色條、動態進度條、列表 `animateItem()`）、`AppEmptyStateCard`、`ConfirmDeleteDialog`（M3 警示圖示與 `24.dp` 圓角）以及 `ModalBottomSheet` 設定中心／雲端同步抽屜。
- **系統欄、挖孔防護與預測性返回**：外層容器套用 `statusBarsPadding()`、`navigationBarsPadding()`、`displayCutoutPadding()`，編輯器套用 `imePadding()`，防止手機系統導覽列、狀態欄、鏡頭挖孔或鍵盤遮擋介面；`AndroidManifest.xml` 啟用 `android:enableOnBackInvokedCallback="true"`（搭配 `tools:targetApi="33"`）支援 Android 14+ 系統預測性返回手勢。
- **操作反饋、手勢互動與二次確認**：所有新增、更新、刪除、狀態勾選、設定變更與雲端同步結果皆透過 `showFeedback` 提供清楚即時反饋，並於記事單筆／批次移至回收桶、待辦完成切換（含撤銷剛衍生的下期重複任務與提示已取消之關聯提醒）與排程區塊完成切換提供 `SnackbarHost`「復原」操作；共用 `SwipeActionContainer`（封裝 M3 `SwipeToDismissBox` 並於觸發後自動回彈）掛載於記事卡（右滑釘選、左滑移至回收桶確認）與待辦卡（右滑切換完成、左滑刪除確認）；`NotesScreen` 支援長按（`combinedClickable`）批次多選（`BackHandler` 退出，提供全選／清除、批次釘選、批次移分類與批次移至回收桶）；所有刪除操作皆維持經由 `ConfirmDeleteDialog` 二次確認防護；各主要畫面與 `AppSettingsDialog` 關鍵 UI 狀態皆改採 `rememberSaveable` 保留。

### 3.6 Google 雲端硬碟雙向同步與衝突解決（`CloudSyncManager` / `CloudSyncEntityMerger` / `GoogleDriveRemoteDataSource` / `SyncConflictResolver`）
1. **本地優先寫入（Local-First）**：新增、修改或刪除記事、分類、待辦、提醒、時間規劃、番茄鐘與偏好設定時，一律優先寫入本機 Room 資料庫或 DataStore，確保零網路延遲與離線可用性。
2. **Google 雲端硬碟（`appDataFolder`）單一入口同步**：透過 Google Play Services `Identity.getAuthorizationClient` 申請 `https://www.googleapis.com/auth/drive.appdata` 權限，將全資料類型封裝為跨裝置共用 JSON 快照檔（`lunar_notepad_sync_v1.json`）並透過 Google Drive REST v3 雙向同步；增量上傳時自動讀取並合併既有遠端未變動文件；介面精簡為僅透過 Google 帳號連結與雙向同步。
3. **離線異動與刪除墓碑保留**：無網路期間，本機異動維持 `SyncStatus.PENDING_UPLOAD`，刪除資料則即時寫入 `sync_tombstones`（`SyncTombstone`），避免唯一索引（如同名分類重建）衝突同時完整保存待同步刪除操作。
4. **網路恢復自動上傳**：透過 `AndroidNetworkMonitor`（`ConnectivityManager.NetworkCallback`）偵測網路連線恢復，自動節流觸發 `CloudSyncManager.syncNow` 上傳排隊異動；雲端拉回提醒異動時透過 `onReminderSyncedFromCloud` 同步重整 `ReminderScheduler` 鬧鐘排程。
5. **最後同步時間記錄**：同步成功後立即寫入 `SyncPreferences.lastSyncAt` 與狀態摘要，並將本機狀態重設為 `SYNCED` 與清除已推播的墓碑；若離線或發生錯誤，保留既有的成功同步時間不覆寫。
6. **智慧合併與最新修改優先衝突解決（`SyncConflictResolver`）**：雙向比對 `updatedAt` 時間戳記（與刪除時間 `deletedAt`），以最新修改時間勝出（Last-Write-Wins）；若離線雙邊修改同一資料且本機於雲端刪除後仍有更新編輯，智慧保留本機修改並復原雲端版本。
7. **記事圖片附件增量同步與小工具全域透明度同步（`NoteAttachmentFileStore` / `SyncDocumentMapper` / `GoogleDriveRemoteDataSource`）**：維持 Room v8 不變動 Schema；`NOTE` 文件以安全單層檔名 `imageFileNames` 同步，圖片原始位元組以 `okio.Buffer` 位元組安全 `multipart/related` 上傳至 `appDataFolder`（前綴 `dayflow_att_` 並隨 `spaceKey` 區隔，支援分頁列舉與帳號隔離 `fileId` 快取），上傳快照前先補傳缺失圖檔、寫入資料庫前先下載缺失圖檔；僅清理本機與本次同步明確移除且無其他存活記事引用之孤兒圖檔。`SETTINGS_global` 同步 `widgetGlobalOpacityPercent`（單一 `appWidgetId` 覆寫維持本機），向下相容缺欄之舊版快照並於 `NO_OP` 自動補傳既有本機圖片。
8. **本機離線 ZIP 全機備份與還原（`LocalBackupManager` / `BackupRestoreConfirmDialog`）**：零新增第三方套件，透過系統 SAF 匯出與選取 `DayFlow_Backup_YYYYMMDD_HHmm.zip`（含 `manifest.json`、`snapshot.json` 與 `images/*`），執行期間與 `CloudSyncManager.withSyncLock` 互斥並以 Room `withTransaction` 保護；還原前以串流上限（`600` 筆／`200 MB`／單圖 `20 MB`）與路徑檢核防範 ZIP-Slip 與 ZIP 炸彈，顯示實際解析摘要後供選擇「合併還原（LWW，推薦）」或「完整覆蓋還原（寫入刪除墓碑防止雲端誤復原，需二次確認）」，完成後自動重排提醒與每日摘要、清理未引用舊圖檔並刷新全部小工具。
9. **Android 系統自動備份與裝置移轉白名單（`data_extraction_rules.xml` / `backup_rules.xml`）**：`cloud-backup`（啟用 `disableIfNoEncryptionCapabilities="true"`）、`device-transfer` 與 `full-backup-content` 維持一致的嚴格白名單（僅含 `database/.`、`file/note_images`、`theme`/`notification`/`note_draft`/`timetable` 四份 DataStore 與 `dayflow_timetable_reminder_prefs.xml`），排除 `cloud_sync_preferences.preferences_pb`、`dayflow_pomodoro_prefs.xml`、4 份綁定 `appWidgetId` 的小工具 `SharedPreferences` 及第三方 SDK 內部偏好；另由 `BackupRulesContractTest` 鎖定契約。

### 3.7 個人化設定管理與 WCAG 防重色演算法（`AppSettingsDialog` / `ColorContrastUtils` / `CalendarThemeResolver`）
- **摺疊式六大設定分類架構（M3 `ModalBottomSheet` 底部抽屜）**：`AppSettingsDialog` 與 `CloudSyncDialog` 採 `28.dp` 頂部圓角 M3 `ModalBottomSheet`（附拖曳手把與平滑箭頭／邊框轉場），將所有設定歸納為六大摺疊分類卡片（`主題與按鍵外觀`、`主介面導覽列`、`月曆與桌面小工具`、`全局字體大小`、`提醒與系統通知`、`雲端同步與本機備份`），預設全數收合並於標題列下方顯示目前設定摘要，點擊分類後才透過 `AnimatedVisibility` 展開細部選項。
- **WCAG 2.1 相對明度與對比度公式**：
  - 對任意 RGB 色彩通道進行伽瑪線性化後計算相對明度 $L = 0.2126 R + 0.7152 G + 0.0722 B$，並以 $CR = \frac{\max(L_1, L_2) + 0.05}{\min(L_1, L_2) + 0.05}$ 計算對比度。
  - 當前景文字與背景色之對比度 $CR < 4.5$ 時，`ColorContrastUtils.ensureReadableTextColor` 自動將文字切換為高對比深墨色（`#121316`）或純白色（`#FFFFFF`）；當按鍵底色與卡片表面對比度 $CR < 1.6$ 時，自動啟用細邊框保護（`needsSubtleBorder`）。
- **主題設定、5 套配色方案、Material You 動態色彩與按鍵顏色自訂**：支援淺色／深色／跟隨系統模式、5 套內建整套主題配色（透過 `ColorPalettePreviewRow` 迷你紙卡預覽選取）、Android 12+ 系統桌布動態色彩開關（`dynamicColorEnabled`，未設自訂按鍵色時套用，已設自訂按鍵色時顯示覆蓋提示並同步套用至主頁與小工具設定頁），以及自訂全應用按鍵顏色（12 款色票或 `#RRGGBB` 色碼，亦可恢復主題預設）。
- **月曆樣式自訂**：支援 `CalendarStyle` 6 款視覺風格（`CLASSIC`, `INK_WASH`, `FOREST_ZEN`, `OCEAN_NIGHT`, `SUNSET_WARM`, `HIGH_CONTRAST`）與可選自訂選日底色，透過 `CalendarThemeResolver` 自動保護日期數字、週末標頭、節慶與節氣文字之可讀性。
- **字體大小**：透過 `AppFontScale` 提供 `0.85x`、`1.0x`、`1.15x`、`1.30x` 四段即時縮放倍率，於 `NotepadTheme` 注入 `LocalDensity.fontScale` 一致生效至全頁面。
- **通知開關與同步狀態統整**：於同一設定中心內直接切換全域通知總開關並檢視／觸發雲端同步，所有個人化偏好皆持久化至 `ThemePreferences` 並納入 `CloudSyncManager` 跨裝置同步。

### 3.8 快速記事桌面小工具（`QuickNoteWidgetProvider` / `QuickNoteWidgetConfigureActivity`）
- **最近記事顯示**：全面採用 Android 12+（`minSdk = 31`）`RemoteViews.RemoteCollectionItems`，由 `QuickNoteWidgetProvider` 於單次協程查詢本機 Room `Note` 與 `Category`（無 `RemoteViewsService` 與 `runBlocking`），依 `isPinned DESC, updatedAt DESC` 排序並顯示最多 12 筆最近記事之釘選徽章、左側色條、分類標籤、更新時間與標題／摘要預覽；支援淺色與深色桌面主題切換（`values/` + `values-night/`）與 `horizontal|vertical` 縮放。
- **一鍵新增與編輯導航**：透過 `QuickNoteWidgetContract` 建立明確指向 `MainActivity` 之深層連結，配合 `AppNavigation` 的 `LaunchedEffect(pendingWidgetDeepLink)` 與 `NoteEditorRoute(noteId, initialCategoryId)`：
  - 點擊小工具「+ 新增」按鈕或空狀態提示時，直接開啟空白記事編輯器，並於綁定特定分類時自動預帶 `initialCategoryId`。
  - 點擊小工具內任一記事卡片時（以 `PendingIntent.FLAG_IMMUTABLE` 直接綁定 `buildEditNoteIntent`），直接開啟該 `noteId` 對應之記事編輯畫面。
- **可選擇顯示指定分類**：透過 `QuickNoteWidgetConfigureActivity`（`reconfigurable`）與 `QuickNoteWidgetPreferences` 為每個 `appWidgetId` 獨立保存 `WidgetCategoryFilter`（`All`、`Uncategorized`、`CategoryFilter(id)`）；若綁定分類已遭刪除，`QuickNoteWidgetLogic.resolveWidgetState` 自動退回顯示「全部記事」避免空白卡死。
- **自動即時更新**：`NoteRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 皆連動 `QuickNoteWidgetUpdater.notifyDataChanged`，於本機變更或雲端拉取完成後立即重整所有桌面小工具實例。

### 3.9 待辦事項桌面小工具（`ToDoWidgetProvider` / `ToDoWidgetRowBinder` / `ToDoWidgetLogic`）
- **僅顯示尚未完成任務**：透過 `ToDoWidgetLogic.resolveActiveTasks` 嚴格過濾 `isCompleted = false` 之待辦事項，依 `priority.level` 降冪、`dueDate` 升冪與 `createdAt` 降冪排序，並於頂部膠囊即時顯示待辦總數。
- **直接勾選完成並連動提醒取消**：點擊任務核取方塊透過 `ToDoWidgetProvider` 發送廣播動作呼叫 `ReminderScheduler.updateToDoCompletionAndSyncReminders`，將任務設為已完成、標記 `SyncStatus.PENDING_UPLOAD` 並自動取消所有尚未觸發的關聯系統鬧鐘；全面採用 Android 12+（`minSdk = 31`）`RemoteViews.RemoteCollectionItems` 與共用 `ToDoWidgetRowBinder`，確保零 BAL 例外與簡潔架構。
- **截止日期緊急度標示**：依據本地時區午夜邊界計算 `DueDateUrgency`（`OVERDUE` 已逾期、`TODAY` 今天到期、`TOMORROW` 明天到期、`UPCOMING` 未來日期、`NONE` 未設截止日），套用對應提醒字色。
- **高、中、低優先級識別與深度連結**：每筆任務同時顯示左側優先級色條（紅／橘／綠）與「`高優先`／`中優先`／`低優先`」高對比色彩徽章（支援淺／深色主題）；點擊頂部「+ 新增」直接進入 `TaskRoute` 並開啟 `AddToDoDialog`，點擊任務內容列直接進入 `TaskDetailRoute`。
- **即時自動重新整理**：`TaskRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 皆連動 `ToDoWidgetUpdater.notifyDataChanged`，確保主應用異動與雲端拉回後即時刷新桌面小工具。

### 3.10 今日行程桌面小工具（`TodayScheduleWidgetProvider` / `TodayScheduleWidgetRowBinder` / `TodayScheduleWidgetLogic`）
- **今日完成進度統計**：透過 `TodayScheduleWidgetLogic.resolveTodaySchedule` 彙整今日所有 `TimeBlock`（`date` 落於當日）與今天到期的 `ToDo`（`dueDate` 落於當日），計算已完成項數／總項數與百分比，以頂部進度條（`ProgressBar`）與摘要文字即時呈現；全面採用 Android 12+（`minSdk = 31`）`RemoteViews.RemoteCollectionItems` 與 `TodayScheduleWidgetRowBinder`，點擊進度卡片或日期膠囊直接開啟 `ScheduleRoute`。
- **今天到期的待辦**：重用 `ToDoWidgetLogic` 與 `ToDoWidgetRowBinder` 呈現今天到期且未完成的任務清單，並透過共用 `WidgetTaskActions.completeToDo` 支援直接在桌面勾選完成、取消關聯提醒並同步重整「待辦事項小工具」、「今日行程小工具」與「月曆小工具」；當今日到期任務全數完成時顯示「今日到期任務已全數完成 ✓」。
- **即將到來的提醒**：過濾尚未觸發且未過期的 `Reminder`（`!isFired && triggerAt > now`），依觸發時間升冪排序並依距離呈現「`今天 HH:mm`」、「`明天 HH:mm`」或「`MM/dd HH:mm`」；點擊可直達 `TaskRoute` 之「提醒事項」分軌。
- **即時聯動刷新**：`ReminderReceiver`、`TaskRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced` 皆即時觸發 `TodayScheduleWidgetUpdater.notifyDataChanged`。

### 3.11 月曆桌面小工具與全小工具圖示系統（`CalendarWidgetProvider` / `CalendarWidgetLogic` / `CalendarWidgetPreferences` / `CalendarWidgetConfigureActivity`）
- **動態週數、每週橫線區隔、可調日期字體大小與大字體年月標題（同步 App 月曆）**：透過 `CalendarWidgetLogic.resolveMonthGrid` 依當月實際週數動態產生 4～6 週 × 7 天（28／35／42 格，週日為首日）月曆列與放大版 `18sp`「`YYYY年 M月`」標題，星期日標題「日」與星期日日期數字均為紅色，每週之間以橫線區隔（不畫每日獨立方框），今天日期以藍色底色與外框（`widget_cal_today_bg.xml`）標示；格內國曆日號採「置中靠上（`top|center_horizontal`）」對齊，支援透過 `CalendarWidgetDateFontSize` 調整 **小（`9.5sp`）／標準（`11sp`）／大（`13.5sp`）／特大（`16sp`）** 四段日期字體大小（農曆副標同步縮放 `7sp`～`10sp`，可於 App 設定中心「月曆與桌面小工具」分類、桌面小工具設定頁或點擊小工具左上角月曆圖示即時調整），農曆欄位採繁體中文與台灣節慶，並於 App 切換年月或異動資料時即時同步桌面小工具。
- **直接顯示雙行完整標題標籤與多筆截斷規則（涵蓋記事／待辦／提醒）**：
  - 將該日建立的 `Note`（依 `createdAt` 歸屬當日）、該日到期的 `ToDo`（依 `dueDate` 歸屬當日）與該日排定的 `Reminder`（依 `triggerAt` 歸屬當日）直接以雙行緊湊文字膠囊（`maxLines = 2, textSize = 8sp, ellipsize = end`，移除前綴小圖示並縮減水平留白以最大化完整標題顯示）呈現於日期格內，並以不同底色區分記事（暖琥珀底色）、待辦事項（湛藍底色／已完成翠綠底色）與提醒事項（玫紅底色／已觸發柔灰玫底色）。
  - 每個日期格最多直接顯示 2 筆事項（`MAX_VISIBLE_EVENTS = 2`，排序為未完成待辦 → 待觸發提醒 → 記事 → 已完成待辦 → 已觸發提醒）；當同一天超過 2 筆事項時，自動計算剩餘筆數並顯示「`＋N 項`」標籤（例如共 5 筆時顯示前 2 筆及「`＋3 項`」）。
- **五大桌面小工具擬真預覽版面與選單圖示（Widget Preview Layouts & Picker Icons）**：
  - 於 `res/xml/*_widget_info.xml` 同時配置 Android 12+ 擬真即時預覽版面 `android:previewLayout`（`widget_preview_layout_quick_note`、`widget_preview_layout_todo`、`widget_preview_layout_today_schedule`、`widget_preview_layout_calendar`、`widget_preview_layout_timetable`，全面採純 `@RemoteView` 白名單 `<LinearLayout>` 實作且節點數 `<= 80`，由 `WidgetLayoutRemoteViewsContractTest` 鎖定防回歸，自動隨系統淺／深色切換並還原實際排版）及靜態備援預覽圖 `android:previewImage`（`widget_preview_*`，向量寬高維持原比例縮放至 `200dp` 以內以消除 `VectorRaster` 警告）；並於 `AndroidManifest.xml` 配置貼近實際小工具外觀之迷你卡片選單圖示（`ic_widget_picker_*`）。
- **點擊互動與深層連結**：
  - 點擊日期格、格內提醒膠囊或「`＋N 項`」：透過 `WidgetDeepLink.OpenCalendarDay(dateMillis, openQuickAdd = false)` 開啟 `CalendarRoute` 並跳轉至該日期，同時顯示該日記事清單、待辦清單與提醒清單。
  - 點擊格內記事膠囊：透過 `WidgetDeepLink.EditNote(noteId)` 直接開啟 `NoteEditorRoute` 編輯該篇記事。
  - 點擊格內待辦膠囊：透過 `WidgetDeepLink.OpenToDoDetail(taskId)` 直接開啟 `TaskDetailRoute` 查看或修改該筆待辦事項。
  - 點擊左右箭頭：發送廣播 `ACTION_PREV_MONTH` / `ACTION_NEXT_MONTH` 切換顯示月份。
  - 點擊「`+ 新增`」按鈕：透過 `WidgetDeepLink.OpenCalendarDay(dateMillis, openQuickAdd = true)` 開啟月曆快速建立對話框，一鍵選擇建立該日記事（帶入 `initialCreatedAtMillis`）或建立該日待辦事項。
- **即時聯動刷新**：`NoteRepository.onLocalDataChanged`、`TaskRepository.onLocalDataChanged`、`ReminderReceiver`、`ReminderActionReceiver`、`WidgetTaskActions.completeToDo`、`CalendarScreen` 年月切換與 `CloudSyncManager.onRemoteDataSynced` 皆連動 `CalendarWidgetUpdater`。

### 3.12 雙模式每週課表桌面小工具（`TimetableWidgetProvider` / `TimetableWidgetLogic` / `TimetableWidgetPreferences`）
- **頂部一鍵雙模式切換、無外框靜態完整格網與多學期標示**：透過 `TimetableWidgetPreferences` 依 `appWidgetId` 保存模式，預設呈現 **無外框靜態完整 N×7 課表格網**（仿月曆小工具以 15 組均分高度靜態列槽直接繪製，一屏完整顯示全部節次並隨小工具尺寸自動縮放、無 `ListView` 捲動延遲；不繪製表格外框，僅以清晰 `1dp` 縱橫線條分隔表頭「`節數`｜`時間`｜`週一`～`週五`〔含週末切為單字 `一`～`日`〕」與所有欄列；透過 `TimetableWidgetLogic.resolveGridDensity` 依實際節數與天數動態縮放字級與副標策略，搭配 `includeFontPadding="false"` 與 `1dp` 內嵌 `1.5dp` 課程主題色細圓角框線呈現粗體主色課名與較小次要色教室／備註副標，自動隨時間欄折疊、週末開關與霧面透明度聯動；存在多個學期時標題自動顯示目前學期名稱）；點擊右上模式鈕可即時切換為 **今日課表清單**（採獨立 `widget_tt_day_list` 卡片清單，含星期一～週五／日切換箭頭與週末自動預覽週一，顯示節數、時間、課名、教室與備註）。
- **五大桌面小工具霧面背景透明度調整（`WidgetAppearance` / `WidgetOpacityControl` / `WidgetAppearanceConfigureActivity` / `widget_frosted_background`）**：全部五款桌面小工具均支援調整背景不透明度（`0%` 完全透明～`100%` 完全不透明，每 `5%` 一階並提供 `0% / 25% / 50% / 75% / 100%` 快捷鍵與模擬桌布即時三層霧面預覽，等級標示為 `輕霧高透明`／`柔霧半透明`／`濃霧微透明`）；`1%..99%` 區間由共用 `widget_frosted_background.xml` 疊合柔霧漸層底板、1:1 無縫平鋪細緻霧紋（`widget_frost_noise.png`，`clipToOutline` 裁切 `20dp` 圓角）與雙層高光邊框呈現霧面磨砂質感（`0%` 完全隱藏、`100%` 切回實色 `widget_bg`），內層卡片採 API 31 `setColorStateList(notNight, night)`（淺色乳白 `#FFFFFF`／深色冷煙 `#363E4F`，`0.85x` 分層倍率），確保文字、圖示與按鈕保持 100% 清晰不透明且即時相容系統淺／深色模式（註：受 Android 系統 `RemoteViews` 限制，第三方小工具無法對後方即時桌布執行高斯模糊）。支援於 App 設定中心「月曆與桌面小工具」全域套用至全部小工具，或於桌面長按／設定個別小工具實例覆寫（本機 `SharedPreferences` 儲存，刪除小工具時於 `onDeleted` 自動清理）。
- **深層連結與自動刷新**：點擊標題區、統計膠囊或任一課程列皆透過 `WidgetDeepLink.OpenTimetableTab` 直達主程式「課表」分頁；App 內課表異動、Google 雲端硬碟同步與裝置重開機皆即時呼叫 `TimetableWidgetUpdater.notifyDataChanged` 刷新所有課表小工具。

---

## 4. 單元測試與驗證矩陣

全專案共計 **39 個單元測試類別、194 項單元測試**（另含 `4` 份 `androidTest`：Room 遷移與 Compose UI 測試 `CoreDialogsComposeUiTest`、`TimetableAndNotesComposeUiTest`），每次異動均透過 `./gradlew build compileDebugAndroidTestKotlin` 驗證通過：

1. `LunarCalendarFacadeTest`（7 項）：驗證繁體中文農曆日期換算、2024–2028 年全部 120 個 VSOP87D 天文二十四節氣（對齊台灣中央氣象署 UTC+8）、2026 全年農曆初一、閏月初一「閏」字顯示、2060 年位元表修正、範圍邊界防護、台灣節慶與明日判定。
2. `PriorityAndConvertersTest`（5 項）：驗證優先級權重與 Room 型別轉換器（含 `RecurrenceType`）。
3. `NoteRepositoryTest`（13 項）：驗證記事 CRUD、釘選排序、回收桶軟刪除／一鍵還原／30 天過期自動清除／清空回收桶、圖檔保留與永久刪除清理鉤子、分類防重、分類刪除記事重歸類、全文搜尋與離線墓碑。
4. `NoteChecklistLogicTest`（5 項）：驗證 Markdown 核取方塊（`- [ ]` / `- [x]`）解析、切換、游標插入、換行延續與選字轉待辦標題萃取。
5. `NoteAttachmentLogicTest`（5 項）：驗證圖片等比縮放（不放大）、路徑正規化與上限、孤兒圖檔比對、`DatabaseConverters` JSON 編解碼與繁中／英文語音文字游標插入。
6. `TaskRepositoryTest`（6 項）：驗證待辦非空檢核、完成狀態分離、優先級排序、子任務勾選保留手動結案與重複任務下期重置子任務、截止日與提醒分離及離線墓碑。
7. `RecurringTaskLogicTest`（5 項）：驗證每天／每週／每月（含月底 31 日保留）下期計算、標籤格式與防重複衍生。
8. `SubtaskAndTrashLogicTest`（4 項）：驗證 30 天回收桶到期計算與剩餘天數標籤、子任務增刪改排序進度與下期重置、`SubtaskCodec` R8 安全編解碼與小工具排除回收桶／顯示子任務進度。
9. `ReminderSchedulerLogicTest`（8 項）：驗證過期時間攔截、通知總開關、開機／更新後重排篩選、系統廣播動作白名單、延後 15 分／1 小時／明早 09:00 時間計算、`buildSnoozedReminder` 狀態重置與無碰撞通知動作 requestCode。
10. `NotificationExperienceLogicTest`（8 項）：驗證跨午夜與同日勿擾時段邊界、勿擾順延至結束時間計算、每日摘要下次排程時間與逾期／今日／行程彙整（含子步驟進度）、關聯待辦優先級與子步驟豐富內文及設定摘要格式化。
11. `ThemePreferencesTest`（10 項）：驗證主題模式、5 套整套主題配色（`AppColorPalette`）、本機記事雙欄網格偏好（不隨個人化重設）、Material You 動態色彩（預設關閉、持久化、`resetNavBarDefaults` 不誤重設、`resetPersonalizationDefaults` 重設）、按鍵色、月曆樣式、字體大小、主介面課表分頁顯示開關（僅課表可移除約束）與全部分頁位置交換／排序持久化及重設預設值。
12. `NotificationPreferencesTest`（1 項）：驗證通知總開關 DataStore 持久化。
13. `NoteDraftPreferencesTest`（1 項）：驗證未儲存記事草稿（含 `imagePaths`）保存、讀取與清除。
14. `SyncConflictResolverTest`（8 項）：驗證 LWW 雙向合併與刪除墓碑衝突決策。
15. `CloudSyncManagerTest`（8 項）：驗證本地優先上傳、雲端下載合併、離線恢復補傳、回收桶狀態／子任務與多學期課表跨裝置雙向同步、個人化設定與小工具全域透明度同步、記事圖片附件跨裝置增量同步、舊版快照相容自動補傳與孤兒圖檔清理。
16. `TimetableLogicAndCodecTest`（12 項）：驗證預設 12 節課表、1～15 列動態增減／最上方與列間插入（`insertPeriod` 保留原標籤、空缺序號回補、課程與 `groupId` 自動下移、多學期隔離與上限越界保護）及刪列課程遞補、一門課同日／跨日多選節次與群組同步編輯／衝突偵測／批次清除、多學期新增保留原學期／切換／重新命名／刪除保護與舊版單學期無損升級、自訂節數／時間編輯、課程新增檢核／清空／重設隔離、時間兩行拆行與星期索引、R8 安全 JSON／雲端 Payload 編解碼、`TimetablePreferences` 持久化與時間欄折疊偏好不觸發雲端 `syncPending`。
17. `GoogleDriveSyncPayloadSerializerTest`（2 項）：驗證 Google 雲端硬碟快照 JSON 之 64 位元整數、空值、各實體與墓碑來回序列化與異常防護。
18. `GoogleDriveRemoteDataSourceTest`（3 項）：驗證 Google Drive `appDataFolder` 建立與增量更新合併保留未異動文件、HTTP 401 提示，以及二進位圖片附件分頁列舉、非 UTF-8 原始位元組無損讀寫、`spaceKey` 前綴隔離與 404 安全刪除。
19. `ColorContrastUtilsTest`（6 項）：驗證 WCAG 對比度計算、同色防隱形文字翻轉、Hex 解析、6 款月曆樣式對比度與星期日紅字保持，以及全 5 套 `AppColorPalette` 深／淺共 10 組主題配色之 WCAG AA（`>= 4.5`）對比度檢查。
20. `ExampleUnitTest`（1 項）：驗證基礎測試框架運作。
21. `QuickNoteWidgetLogicTest`（7 項）：驗證桌面記事小工具分類篩選編解碼、釘選與更新時間排序、分類遺失安全退回、空白標題／多行摘要格式化與新增／編輯深度連結解析。
22. `ToDoWidgetLogicTest`（5 項）：驗證待辦小工具未完成任務過濾、高中低優先級與截止日排序、徽章與標籤格式、逾期／今日／明日／未來截止日判別與深度連結解析。
23. `TodayScheduleWidgetLogicTest`（5 項）：驗證今日行程小工具今天到期待辦過濾、今日完成進度統計（含時間規劃與到期任務）、即將到來提醒篩選與時間格式及深度連結解析。
24. `CalendarWidgetLogicTest`（11 項）：驗證月曆小工具跨年月份進退位、4／5／6 週動態週數列與週日紅字標記、四段日期字體大小解析與傳遞、非當月快速新增預設日、記事／待辦／提醒同日歸類排序（含已觸發 `✓ ` 與空白標題回退）、超過 2 筆截斷與「`＋3 項`」顯示規則、台灣節慶與農曆顯示切換、App 內月曆全事件長條標記彙整（`resolveDayBarMarkers` 排除回收桶記事與正規化到期日）及深度連結解析。
25. `TimetableWidgetLogicTest`（5 項）：驗證雙模式課表小工具整週 15 列網格與邊框色／WCAG 對比字色、5 天／7 天表頭標籤與課程副標回退備註、`resolveGridDensity` 自適應字級與副標策略、今日課表篩選／週末預覽／空狀態、週一至週五循環切換及 `OpenTimetableTab` 深度連結解析。
26. `ToDoDueDateLogicTest`（4 項）：驗證待辦截止日快捷選項平日／週末自動去重、不同時分正規化比對、含星期與相對倒數／明日警示／逾期狀態格式化及跨年年月邊界位移。
27. `WidgetOpacityLogicTest`（3 項）：驗證桌面小工具不透明度 `0..100` 正規化與 `5%` 刻度對齊、外層與內層卡片 Alpha 分層換算、霧面磨砂紋理與高光邊框包絡曲線（`0%`/`100%` 歸零、端點淡入淡出、中段達峰值）、ARGB 替換與繁體中文等級摘要格式化。
28. `LocalBackupManagerTest`（4 項）：驗證本機 ZIP 備份匯出與預覽（含略過遺失圖檔）、合併還原（LWW 與清除較舊未採用備份圖檔）、完整覆蓋還原（外鍵重建、寫入刪除墓碑、課表／設定與舊圖檔清理），以及防 ZIP-Slip、錯誤 `manifest` 與毀損檔拒絕還原且不改動本機資料。
29. `PomodoroTimerLogicTest`（4 項）：驗證番茄鐘牆上時間開始／暫停／恢復／重設／跳過轉換、系統時間回撥夾限與無條件進位秒數、跨午夜歸日與 `sessionId` 冪等防重結算、自訂時長邊界與 `OpenPomodoroTab` 深層連結解析。
30. `AppDatabaseSchemaAndMigrationTest`（3 項）：驗證 KSP 匯出之 `9.json`（`version = 9`、`identityHash`）與 `ALL_MIGRATIONS` 連續鏈（`3→9`），以真實 SQLite 執行 `MIGRATION_3_4`～`MIGRATION_8_9` 確認舊資料保留／預設值回填並逐表比對欄位、索引與外鍵，以及驗證全新 `9.json` 建表 SQL（另於 `androidTest` 提供 `AppDatabaseMigrationTest` 供裝置端原生 `onValidateSchema` 驗證）。
31. `NoteEditorLogicTest`（6 項）：驗證記事 Undo／Redo 連續輸入合併與強制快照／分支清除、即時字數／行數／核取進度統計、粗體／斜體智慧切換與疊加反套用（含防星號碰撞、巢狀拆分合併與游標移出）、CommonMark 游程堆疊解析（粗斜體／巢狀／緊鄰／中文標點／行內程式碼／`## - [ ]` 複合行）、預覽核取切換及純文字／Markdown 分享輸出。
32. `GlobalSearchLogicTest`（2 項）：驗證跨五大模組全域搜尋（排除回收桶、命中待辦子任務、依 `groupId` 去重多節課程、多關鍵字與範圍篩選）及語音快記捷徑深層連結解析。
33. `TimetableReminderAndStatsLogicTest`（2 項）：驗證課表起始時間解析（含全形冒號）、連堂同課去重與跨週末排程，以及近 7 日專注時長與待辦完成統計彙總。
34. `IcsCalendarExporterTest`（3 項）：驗證課表同日連堂合併（`groupId` 與忽略大小寫課名）、首個對應星期對齊、`RRULE` 週數夾限（`1..52`）、RFC 5545 跳脫／CRLF／75-octet UTF-8 安全折行、無結束時間預設 `+50` 分鐘回退、空學期處理與預設檔名淨化。
35. `BackupRulesContractTest`（2 項）：驗證 `data_extraction_rules.xml`（`cloud-backup`／`device-transfer`）與 `backup_rules.xml` 維持一致的嚴格白名單、`disableIfNoEncryptionCapabilities="true"`，且不含 `file/.`／`sharedpref/.`／`root/.` 萬用規則與敏感／裝置專屬檔案。
36. `P1TimetableScheduleAndReminderTest`（4 項）：驗證課表週末切換隱藏並保留既有課程與 JSON／雲端／小工具／課前提醒／ICS（`SA`／`SU`）連動、排程半開區間重疊偵測／複製前一天／3 組內建範本與時間區間檢核、提醒獨立重複規則（含月底／閏日與農曆每年及閏月／小月回退）以及 `SyncDocumentMapper` 重複欄位往返與舊版快照預設回退。
37. `P2ToDoFilterSortAndSyncTest`（3 項）：驗證 `ToDoFilterAndSortLogic` 標籤萃取去重排序、多關鍵字跨欄位搜尋／標籤與優先級篩選／三種排序（優先級／到期日／建立時間，未設到期日與已完成置後）以及 `SyncDocumentMapper` `dynamicColorEnabled` 與 `colorPalette` 往返與舊版快照預設回退。
38. `WidgetLayoutRemoteViewsContractTest`（3 項）：驗證全部 20 份 `res/layout*/widget_*.xml` 與 5 份 `*_widget_info.xml` 宣告之 `initialLayout`／`previewLayout` 僅使用 Android `@RemoteView` 白名單元件且預覽 XML 節點數 `<= 80`，並鎖定課表桌面小工具與預覽之 15 組靜態列槽、無外框純 `1dp` 縱橫分隔線與內嵌課程框線契約。
39. `UiTestTagsContractTest`（3 項）：驗證集中化 `UiTestTags`（31 組標記）唯一非空且全數掛載於主程式 UI 並含無障礙 `semantics`、核心模組拆分結構與單檔 `<= 1,400` 行上限，以及 `androidTest` Compose UI 測試檔案完整性。

---

## 5. 變更管理規範（Change Management）
凡新增或修改功能，須嚴格依序完成以下五個步驟：
1. **確認修改目的**：釐清需求目標與使用情境。
2. **確認是否影響其他功能**：檢查資料結構、Repository、UI 與導覽相依性。
3. **更新相關程式碼**：遵循程式碼管理規範與操作規範實作，並補齊繁體中文註解。
4. **執行必要測試**：執行 `./gradlew test` 與 `./gradlew build` 確保 100% 通過且無 Lint 錯誤。
5. **更新專案規格書及版本紀錄**：同步更新 [`SPECIFICATION.md`](SPECIFICATION.md)、[`CHANGELOG.md`](CHANGELOG.md)、[`README.md`](README.md) 與 [`.agent/plan.md`](.agent/plan.md)，並執行 Commit 推送至 GitHub。
