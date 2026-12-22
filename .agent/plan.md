# 專案開發計劃 (Project Plan)

## 專案簡介：農曆萬年曆與雙軌待辦提醒記事 App (Lunar To-Do & Notepad App)

### 專案願景與核心目標 (Project Vision & Goals)
- **記事與分類全文搜尋**：提供支援草稿自動保存、釘選置頂、Markdown 核取方塊清單（`- [ ]`）一鍵轉待辦／排程、分類防重管理與標題／內文即時搜尋的記事系統。
- **雙軌任務、重複規則與提醒管理**：獨立劃分 📋 **待做事件**（高／中／低優先級、每天／每週／每月自動重複任務、截止日設定、進行中與已完成分離）與 🔔 **提醒事項**（跨年月自由多選提醒日期、精確系統通知、開機／更新後自動復原排程、任務完成自動取消關聯提醒）。
- **離線農曆月曆與高精度天文節氣**：完整離線演算 1900–2100 年農曆日、天干地支生肖、VSOP87D 高精度天文二十四節氣（對齊台灣中央氣象署 UTC+8）、週日紅字與台灣節慶，支援 6 款自訂月曆樣式。
- **即將到期特殊邊框警示**：針對明日到期的待辦事項，於卡片與月曆同步觸發橘紅呼吸動態發光虛線外框與 `⚠️ 明日到期！` 跳動徽章。
- **現代化設計系統、個人化設定與 WCAG 防重色保護**：採用專屬靛藍冷灰 Material 3 設計系統、頂部一鍵主題切換與五大摺疊分類設定中心；支援淺色／深色／系統主題、自訂按鍵顏色、月曆樣式、4 段字體大小、通知開關與同步狀態管理；當文字與背景顏色相近或一致時自動切換高對比文字顏色。
- **本地優先 Google 雲端硬碟雙向同步**：離線優先寫入本機 Room v8，連網時自動與 Google 雲端硬碟 `appDataFolder` 雙向同步並採最新修改時間優先（LWW）智慧合併。
- **四大生產力桌面小工具與自動化交付**：支援 **Android 12（API 31）** 至 **Android API 37**，全面啟用原生 `RemoteCollectionItems` 與擬真 `previewLayout` 預覽；採用 Facade 與 Repository 模式，每次修改檔案後通過測試並同步推送至 GitHub。

---

## 核心功能模組 (Core Feature Modules)
1. **記事管理與分類搜尋 (`NotesScreen` / `NoteEditorScreen` / `NoteChecklistLogic`)**：唯一識別碼、空白標題／內文支援、釘選置頂、DataStore 草稿防遺失、Markdown 核取方塊清單與一鍵轉待辦／今日規劃、分類防重與刪除轉移、標題與內文全文檢索。
2. **雙軌任務與多日提醒 (`TaskScreen` / `TaskDetailScreen` / `RecurringTaskLogic` / `ReminderScheduler` / `BootCompletedReceiver`)**：待辦非空驗證、高／中／低優先級、每天／每週／每月自動化重複任務、進行中與已完成分離、截止日與提醒日分離管理、完成任務連動取消未觸發提醒、跨年月多日提醒排程與開機／更新自動復原。
3. **離線農曆月曆 (`LunarCalendarFacade` / `LunarCalendarEngine` / `SolarTermAstronomy` / `CalendarScreen`)**：1900–2100 年農曆日期、干支生肖、VSOP87D 二十四節氣與台灣節慶離線換算，週日紅字標示，連動當日記事、待辦與提醒。
4. **即將到期 UI 警示 (`breathingDashedBorder` / `BouncingBadge`)**：針對次日到期未完成項目觸發橘紅呼吸發光虛線外框與彈跳徽章。
5. **每日時間規劃表與內嵌番茄鐘 (`ScheduleScreen` / `PomodoroScreen`)**：透過膠囊分段分頁整合每日時間規劃（時間軸排程、「回到今天」快捷鍵、完成率進度條）與番茄鐘（25m／5m／15m 環狀動態倒數、目標任務綁定與今日統計）。
6. **Google 雲端硬碟雙向同步 (`CloudSyncManager` / `GoogleDriveRemoteDataSource` / `GoogleDriveAuthHelper`)**：Offline-First 本地優先儲存、離線刪除墓碑（`SyncTombstone`）、網路恢復自動上傳、`lastSyncAt` 記錄與 `SyncConflictResolver` 最新修改優先合併。
7. **個人化設定管理中心與現代化元件 (`AppSettingsDialog` / `ColorContrastUtils` / `CalendarThemeResolver` / `NotepadComponents`)**：摺疊式五大分類設定、自訂按鍵顏色、6 款月曆樣式、WCAG 自動文字對比防重色、4 段字體大小、通知開關、雲端同步儀表板及共用 `AppSegmentedTabBar`／`AppEmptyStateCard`。
8. **四大桌面小工具 (`widget/`)**：快速記事（分類篩選與直達編輯）、待辦事項（直接勾選完成與重複任務衍生）、今日行程（今日完成進度條與即將到來提醒）與月曆（動態週數列、每週橫線、可調四段日期字體大小、格內直接顯示圖示＋文字與 `＋N 項` 摺疊），全數支援 Android 12+ 擬真即時預覽版面。

---

## 核心技術棧 (High-Level Tech Stack)
* **開發語言 (Language)**：Kotlin `2.2.10` (Coroutines / Flow)
* **系統版本支援 (SDK Support)**：`minSdk = 31` (Android 12) ~ `targetSdk = 37`
* **UI 框架 (UI Framework)**：Jetpack Compose (Material Design 3)
* **導航與自適應策略 (Navigation & Adaptive Strategy)**：**Jetpack Navigation 3** 與 **Compose Material Adaptive** (`NavigationSuiteScaffold`，5 項底部導覽：`記事`、`待辦`、`課表`、`月曆`、`時間規畫表`)
* **架構設計 (Architecture)**：**外觀模式 (Facade Pattern)** + **倉儲模式 (Repository Pattern)** + **Offline-First Cloud Sync**
* **資料持久化 (Persistence)**：
  * **Room Database v8 (`2.8.4`)**：包含 `Note`（含回收桶 `deletedAt` 與圖片附件 `imagePaths`）、`Category`、`ToDo`（含子任務 `subtasks`）、`Reminder`、`TimeBlock`、`PomodoroRecord`、`SyncTombstone` 共 7 個實體與對應 DAO（含 `MIGRATION_3_4`、`MIGRATION_4_5`、`MIGRATION_5_6`、`MIGRATION_6_7` 與 `MIGRATION_7_8`）。
  * **DataStore Preferences (`1.2.1`)**：包含 `ThemePreferences`、`NotificationPreferences`、`NoteDraftPreferences`、`TimetablePreferences`、`SyncPreferences`。
* **雲端服務 (Cloud Backend)**：Google Play Services Auth (`21.3.0`) + OkHttp (`5.3.2`) + Moshi (`1.15.2`) + Google Drive REST v3 (`appDataFolder`)
* **品質驗證與 CI/CD**：27 個單元測試套件（146 項測試）、Android Lint 靜態檢查（`NewApi = 0`、`ObsoleteSdkInt = 0`、`UnusedResources = 0`）、GitHub Actions (`.github/workflows/android.yml`)

---

## 實作階段與任務紀錄 (Implementation Tasks)

### Task_1_DataLayer: 設定 Room 資料庫，包含 ToDo、Reminder、TimeBlock、PomodoroRecord 實體、DAO，並為雙軌任務與日程實作 Repository 模式。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):** 建立 Room Database，包含 `ToDo`、`Reminder`、`TimeBlock`、`PomodoroRecord`，並完成 `TaskRepository` 抽象化封裝。
- **驗收標準 (Acceptance Criteria):**
  - Room 資料庫設定完成且支援 migration
  - 各模組實體與 DAO 完整支援 CRUD 與響應式 Flow
  - Repository 統一提供存取操作

### Task_2_LunarCalendar: 實作離線農曆萬年曆引擎，並透過 Facade 模式封裝對外提供服務。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):** 離線農曆萬年曆引擎實作完成，支援 1900–2100 年農曆換算、天干地支生肖年份、二十四節氣與節慶。提供 `LunarCalendarFacade` 與日曆標籤文字提取接口。單元測試全數通過。
- **驗收標準 (Acceptance Criteria):**
  - 支援 1900–2100 年農曆日期、節氣與節慶之離線運算
  - Facade 封裝完整運算複雜度

### Task_3_UIComponents: 建立 Jetpack Compose 元件：高對比度色彩標籤、色彩選盤、即將到期之呼吸虛線與彈跳徽章動態卡片。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):** 完成 `ColorTag`、`ColorPickerRow`（8 款經典色票）、`breathingDashedBorder`、`BouncingBadge`、`DeadlineAlertCard`（支援打勾完成、刪除、明日到期發光動態）。
- **驗收標準 (Acceptance Criteria):**
  - 色彩標籤自動計算文字對比
  - 明日到期項目觸發橘紅呼吸虛線邊框與彈跳徽章動畫

### Task_4_ScreensNav: 實作畫面與導航：待辦清單、農曆月曆、每日時間規劃表、番茄鐘。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 待辦清單 (`TaskScreen`)：支援篩選狀態、新增待辦（設定到期日、色彩標籤、明日到期警示）。
  - 農曆月曆 (`CalendarScreen`)：月曆月份切換、日期網格、農曆/節氣/節慶顯示、當日待辦事項連動與打勾。
  - 每日時間規劃表 (`ScheduleScreen`)：日期切換、進度百分比、時間區塊清單、新增區塊、一鍵開啟番茄鐘。
  - 番茄鐘 (`PomodoroScreen`)：25/5/15 分鐘三模式、環狀進度倒數、任務連動、今日番茄數統計與歷史紀錄。
  - 導航系統 (`AppNavigation`)：使用 Navigation 3 + `NavigationSuiteScaffold`，支援自適應排版。
- **驗收標準 (Acceptance Criteria):**
  - 月曆完整展示該月日曆與當日/當月待做事項
  - 每日時間規劃表與番茄鐘正常運作
  - 測試與除錯建置通過

### Task_5_GitHubVerify: 執行與驗證：設定 GitHub Actions CI/CD 工作流，驗證應用程式穩定性並確保自動推送至 GitHub。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):** 遠端儲存庫已綁定至 `https://github.com/bingchiwang/Notepad`，每次檔案異動皆自動執行 commit 並 push。測試與 APK 建置皆通過。
- **驗收標準 (Acceptance Criteria):**
  - GitHub Actions 工作流設定完成
  - 所有單元測試與 APK 建置通過
  - 專案檔案自動同步至 GitHub

### Task_6_RemindersAndEditConfirm: 實作多日精確提醒系統、事件內容與日期編輯功能、刪除前二次確認對話框。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 多日提醒與時間設定：支援跨年月自由多選日期，結合自訂通知時/分與快速預設時段，透過 `AlarmManager` 與 `ReminderReceiver` 實現精確系統通知。
  - 事件編輯功能：支援待做事項（`ToDo`）、提醒事項（`Reminder`）與排程（`TimeBlock`）隨時編輯標題、備註、到期日期/時間、分類標籤與色彩標記。
  - 刪除前二次確認：所有待做、提醒與行程刪除按鈕皆綁定 `ConfirmDeleteDialog`，防範誤觸刪除。
- **驗收標準 (Acceptance Criteria):**
  - 提醒事項支援多天多選與自訂時間
  - 到期觸發 Android 系統通知
  - 支援編輯事件內容與日期
  - 刪除前跳出確認對話框

### Task_7_DataLayerExpansion: 第一階段資料層擴充（Note / Category / ToDo 優先級 / ThemePreferences）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `Note` 與 `Category` 資料實體、DAO (`NoteDao`, `CategoryDao`) 與 `NoteRepository`，支援空白標題/內文、釘選優先排序、修改時間自動更新、分類唯一索引防重與刪除分類連動處理、標題與內文全文搜尋排序。
  - 新增 `Priority`（高、中、低）列舉與 `DatabaseConverters`，於 `ToDo` 加入 `priority` 欄位並於 `AppDatabase` 升級為 v4（含 `MIGRATION_3_4` 遷移邏輯）。
  - 於 `Reminder` 加入可選欄位 `linkedToDoId`，為任務完成取消關聯提醒提供資料結構基礎。
  - 建立 `ThemePreferences`（DataStore Preferences 持久化 `ThemeMode`: 淺色、深色、跟隨系統）並串接至 `MainActivity`。
- **驗收標準 (Acceptance Criteria):**
  - Room v4 Schema 與遷移編譯成功
  - `NoteRepository`、`TaskRepository`、`PriorityAndConverters`、`ThemePreferences` 單元測試全數通過
  - `./gradlew build` 與 `./gradlew test` 驗證通過

### Task_8_Phase2UIAndUXIntegration: 第二階段介面與操作連動（記事管理／草稿不遺失／分類搜尋／To-Do優先級／通知總開關／主題切換／導覽列防遮擋）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立記事管理畫面（`NotesScreen`）與草稿不遺失編輯器（`NoteEditorScreen` + `NoteDraftPreferences` DataStore 持久化），支援空白標題內文、一鍵釘選置頂、標題與內文全文搜尋（依修改時間排序、無結果提示）、分類增修防重與刪除分類連動歸類記事。
  - 建立待辦優先級（高、中、低）選取器與色彩徽章（`PrioritySelectorRow` / `PriorityBadge`），預設隔離進行中與已完成任務，並確保新增與編輯對話框均驗證任務名稱不得為空白。
  - 建立通知總開關持久化（`NotificationPreferences`）與系統權限管理（`AppSettingsDialog`），於 `ReminderScheduler` 與 `ReminderReceiver` 雙重攔截過期與關閉狀態通知，並在待辦任務完成時自動取消關聯之尚未觸發提醒。
  - 透過全局頂部工具列整合 `AppSettingsDialog` 支援淺色、深色與跟隨系統三模式即時同步所有畫面並持久化，搭配 `MainActivity` 動態更新系統狀態欄與導覽列對比色。
  - 於 `AppNavigation` 外層套用 `statusBarsPadding()`、`navigationBarsPadding()`、`displayCutoutPadding()` 與編輯器 `imePadding()`，全面防止手機系統導覽列、狀態欄、挖孔與鍵盤遮擋 APP 介面。
- **驗收標準 (Acceptance Criteria):**
  - 所有主要功能皆可由統一底部導覽及頂部快捷列即時存取
  - 31 項單元測試與 `./gradlew build`（95 項任務）全部執行通過

### Task_9_FirebaseCloudSync: 新增 Firebase 雲端資料同步功能（本地優先 + 離線恢復自動上傳 + 最新修改優先衝突合併）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 Room Database 至 v5（`MIGRATION_4_5`）：為 `Note`、`Category`、`ToDo`、`Reminder`、`TimeBlock`、`PomodoroRecord` 加入 `syncId`、`updatedAt`、`syncStatus` 欄位，並新增 `SyncTombstone`（`sync_tombstones`）記錄離線刪除動作。
  - 建立 `SyncPreferences`（保存同步空間代碼、`lastSyncAt` 與手動 Firebase 設定）、`AndroidNetworkMonitor`（網路恢復自動偵測）、`FirebaseFirestoreDataSource`（支援 `google-services.json` 或 UI 手動填入 `Project ID / App ID / API Key`）與 `CloudSyncManager`（雙向同步全部資料與設定、離線保留待上傳狀態、連網自動上傳及雲端提醒排程連動）。
  - 實作 `SyncConflictResolver` 採智慧合併與最新修改時間優先（`updatedAt` LWW）處理衝突，並建立 `CloudSyncDialog` 與頂部狀態徽章供檢視同步摘要、修改設定與一鍵手動同步。
  - 更新 `NoteRepositoryTest`、`TaskRepositoryTest` 假物件相容新 DAO 接口，新增 `SyncConflictResolverTest`（8 項）與 `CloudSyncManagerTest`（4 項），共計 43 項單元測試全數通過。
- **驗收標準 (Acceptance Criteria):**
  - 新增／修改／刪除優先寫入本機並保留待同步狀態，有網即時同步至 Firebase Firestore，離線恢復後自動上傳
  - 成功同步後更新 `lastSyncAt` 且衝突時依最新修改時間優先智慧合併
  - 43 項單元測試與 `./gradlew build`（含 `lint` 與 `assembleRelease` R8）全部執行通過

### Task_10_Android8Compatibility: 向下支援 Android 8.0（API 26）並驗證相容性與通知授權行為。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 將 `app/build.gradle.kts` 之 `minSdk` 由 `30` 調整為 `26`（Android 8.0 Oreo），確認所有依賴套件清單合併與執行期相容性無礙。
  - 移除 `ReminderReceiver` 過時的 `SDK_INT >= O` 判斷（消除 `ObsoleteSdkInt` Lint 警告），並於 `ReminderScheduler.hasNotificationPermission` 整合 `NotificationManagerCompat.areNotificationsEnabled()` 以涵蓋 Android 8.0–12 系統通知開關檢測。
  - 於 `AppSettingsDialog` 加入 `ON_RESUME` 生命週期刷新通知授權狀態，提升從系統設定返回時的使用體驗。
- **驗收標準 (Acceptance Criteria):**
  - Android Lint SARIF 報告之 `NewApi` 與 `ObsoleteSdkInt` 問題數為 `0`
  - 43 項單元測試與 `./gradlew build`（Debug / Release APK + R8 + Lint）全數通過

### Task_11_PersonalizationSettings: 實作個人化設定管理（自訂按鍵顏色／月曆樣式＋自動文字對比防護／字體大小／通知開關／同步狀態）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立 `ColorContrastUtils` 與 `CalendarThemeResolver`，提供 WCAG 相對亮度對比偵測：無論使用者選擇明亮黃、純白、深靛或曜石黑作為按鍵或月曆底色，文字、圖示、優先級徽章與農曆／節慶／節氣標籤皆自動維持高對比清晰可見。
  - 擴充 `ThemePreferences` 與 `NotepadTheme`，持久化並全域套用 `PersonalizationSettings`（自訂按鍵顏色、`CalendarStyle` 6 款月曆樣式與可選底色、`AppFontScale` 4 段字體縮放倍率 `0.85x ~ 1.30x`）。
  - 升級 `AppSettingsDialog` 為整合「主題設定（按鍵色／月曆樣式即時預覽）」、「字體大小」、「通知開關」與「同步狀態（含一鍵立即同步與連線設定入口）」之個人化設定管理中心，並將個人化欄位納入 `CloudSyncManager` 雲端雙向同步。
  - 更新 `NoteRepositoryTest`、`ThemePreferencesTest`、`CloudSyncManagerTest` 並新增 `ColorContrastUtilsTest`（5 項），全專案 12 個測試套件共 50 項單元測試與 `./gradlew build` 皆通過。
- **驗收標準 (Acceptance Criteria):**
  - 按鍵顏色與月曆樣式切換即時套用全應用且任何同色文字皆自動轉為清晰可讀高對比色
  - 字體大小、通知開關與同步狀態集中管理並支援 DataStore 持久化與雲端同步
  - 50 項單元測試與 `./gradlew build` 全數通過

### Task_12_RuleAuditAndMarkdownOptimization: 全專案規則合規性檢查、程式碼註解與操作回饋強化、以及全部 Markdown 文件優化。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 逐一檢視全專案 Kotlin 原始碼，補齊 `LunarCalendarEngine`、`LunarCalendarFacade`、`LunarDate`、實體、DAO、導覽與共用 UI 元件之繁體中文 KDoc 註解並移除多餘匯入。
  - 於 `TaskDetailScreen` 補齊關聯提醒之直接編輯與刪除二次確認對話框，並強化 `ScheduleScreen`、`CalendarScreen`、`PomodoroScreen` 狀態變更即時 `showFeedback` 回饋。
  - 全面翻新與優化 `AGENTS.md`、`README.md`、`SPECIFICATION.md`、`CHANGELOG.md` 與 `.agent/plan.md`，確保所有規範、架構圖、資料模型與 50 項測試矩陣同步一致。
- **驗收標準 (Acceptance Criteria):**
  - 全專案原始碼與 `.md` 文件 100% 符合 `AGENTS.md` 所有規範
  - 50 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_13_QuickNoteDesktopWidget: 實作快速記事桌面小工具（顯示最近記事、一鍵新增、點擊記事編輯與指定分類篩選）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立 `widget/` 套件（`QuickNoteWidgetProvider`、`QuickNoteWidgetService`、`QuickNoteWidgetConfigureActivity`、`QuickNoteWidgetPreferences`、`QuickNoteWidgetLogic`、`QuickNoteWidgetContract`）與淺／深色自適應佈局及 `appwidget-provider` 中繼定義（`quick_note_widget_info.xml`）。
  - 擴充 `NoteEditorRoute`、`NoteEditorScreen`、`AppNavigation`、`MainActivity` 與 `CloudSyncManager.onRemoteDataSynced`，支援小工具「一鍵新增（自動預帶篩選分類）」、「點擊記事直達編輯」與「本機／雲端同步自動重整小工具」。
  - 新增 `QuickNoteWidgetLogicTest` 7 項單元測試並同步更新技術規格書、版本紀錄與 README。
- **驗收標準 (Acceptance Criteria):**
  - 支援 Android 8.0+（`minSdk = 26`）與 Android 12+/14+ `PendingIntent` 規範，Android Lint `NewApi` 與測試錯誤均為 0
  - 全專案 57 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_14_ToDoDesktopWidget: 實作待辦事項桌面小工具（顯示未完成任務、直接勾選完成、顯示截止日期與標示高／中／低優先級）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立 `ToDoWidgetLogic`、`ToDoWidgetRowBinder`、`ToDoWidgetService`、`ToDoWidgetProvider`（含 `ToDoWidgetUpdater`）與淺／深色雙主題優先級／截止日佈局資源（`widget_todo.xml`、`widget_todo_item.xml`、`todo_widget_info.xml`、`ic_widget_checklist.xml`、`ic_widget_checkbox_unchecked.xml`、`widget_priority_*_bg.xml`）。
  - 擴充 `QuickNoteWidgetContract`（`OpenToDoTab`、`OpenToDoDetail`）、`TaskScreen`（支援 `openAddToDoOnLaunch` 自動彈出新增對話框）、`AppNavigation` 與 `MainActivity`（連動 `taskRepository.onLocalDataChanged` 與 `CloudSyncManager.onRemoteDataSynced`）。
  - 支援直接於桌面點擊核取方塊完成任務，同步呼叫 `ReminderScheduler.updateToDoCompletionAndSyncReminders` 取消尚未觸發的關聯提醒並立即更新桌面列表。
  - 新增 `ToDoWidgetLogicTest` 5 項單元測試並同步更新 `SPECIFICATION.md`、`CHANGELOG.md` 與 `README.md`。
- **驗收標準 (Acceptance Criteria):**
  - 支援 Android 8.0–16（`minSdk = 26`、`targetSdk = 37`；API 31+ `RemoteCollectionItems` 與 API <31 `RemoteViewsService` 雙軌支援），Android Lint `NewApi` 與測試錯誤均為 0
  - 全專案 62 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_15_TodayScheduleDesktopWidget: 實作今日行程桌面小工具（顯示今天到期的待辦、今日完成進度與即將到來的提醒）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立 `TodayScheduleWidgetLogic`、`TodayScheduleWidgetRowBinder`、`TodayScheduleWidgetService`、`TodayScheduleWidgetProvider`（含 `TodayScheduleWidgetUpdater`）、共用 `WidgetTaskActions` 及對應佈局／進度條資源（`widget_today_schedule.xml`、`widget_today_section_header.xml`、`widget_today_reminder_item.xml`、`widget_today_empty_row.xml`、`widget_progress_drawable.xml`、`today_schedule_widget_info.xml`）。
  - 擴充 `QuickNoteWidgetContract`（`OpenScheduleTab`、`OpenRemindersTrack`）、`TaskScreen`（支援 `initialTrackOnLaunch` 直接切換提醒事項分軌）、`AppNavigation`、`ReminderReceiver` 與 `MainActivity` 同步刷新所有桌面小工具。
  - 新增 `TodayScheduleWidgetLogicTest` 5 項單元測試並同步更新技術規格書、版本紀錄與 README。
- **驗收標準 (Acceptance Criteria):**
  - 支援 Android 8.0–16（`minSdk = 26`、`targetSdk = 37`），Android Lint 錯誤為 0
  - 全專案 67 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_16_CalendarDesktopWidget: 實作月曆桌面小工具（完整月份與星期、今日藍色標示、格內直接顯示記事與待辦文字、超過 2 筆顯示「＋N 項」、上下月切換與五項點擊互動）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 建立 `CalendarWidgetLogic`、`CalendarWidgetPreferences`、`CalendarWidgetProvider`（含 `CalendarWidgetUpdater`）與淺／深色自適應月曆格網佈局（`widget_calendar.xml`、`widget_calendar_day_cell.xml`、`calendar_widget_info.xml`、`widget_cal_today_bg.xml`、`widget_cal_note_pill_bg.xml`、`widget_cal_todo_pill_bg.xml`、`widget_cal_todo_done_pill_bg.xml`、`widget_cal_more_pill_bg.xml`）。
  - 廢除小圓點標示，改於每日格子內直接顯示最多 2 筆附帶類型小圖示（`ic_widget_cal_event_*`）之單行省略文字標籤並以不同底色區分記事與待辦；超過 2 筆時自動顯示「`＋N 項`」（如 5 筆顯示前 2 筆與「`＋3 項`」）。
  - 為四大桌面小工具補齊桌面選單專屬圖示（`ic_widget_picker_*`）、預覽插圖（`widget_preview_*`）及小工具內部語意圖示（分類、文件、時鐘、截止日曆、標籤、進度圖示）。
  - 擴充 `QuickNoteWidgetContract`（`OpenCalendarDay`、`buildEditNoteIntent`）、`NoteEditorRoute`（`initialCreatedAtMillis`）、`NoteEditorScreen`、`CalendarScreen`（整合「📝 該日記事」區塊、點擊記事編輯、點擊待辦詳情與快速建立記事／待辦對話框）、`AppNavigation`、`WidgetTaskActions` 與 `MainActivity` 雙向即時刷新。
  - 將日期格內國曆日號調整為「置中靠上（`top|center_horizontal`）」對齊，並擴充 `CalendarWidgetLogic`、`CalendarWidgetPreferences`、`CalendarWidgetProvider`（頂部一鍵切換 `ACTION_TOGGLE_LUNAR`）與 `CalendarWidgetConfigureActivity`（`reconfigurable` 即時預覽設定頁），支援依個別小工具選擇是否於日號下方顯示農曆日期、節慶與二十四節氣。
  - 新增 `CalendarWidgetLogicTest` 7 項單元測試並同步更新 `SPECIFICATION.md`、`CHANGELOG.md` 與 `README.md`。
- **驗收標準 (Acceptance Criteria):**
  - 支援 Android 8.0–16（`minSdk = 26`、`targetSdk = 37`），Android Lint 錯誤為 0
  - 全專案 74 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_17_UnifiedSchedulePomodoroTab: 將底部導覽之「番茄鐘」與「排程」整併改為「時間規畫表」，並將番茄鐘整合內嵌於時間規畫表分頁中。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 調整 `AppNavigation` 之頂層導覽為四大分頁（`記事`、`待辦`、`月曆`、`時間規畫表`），移除底部導覽列獨立之「番茄鐘」欄位。
  - 擴充 `ScheduleScreen` 加入 `⏰ 時間規畫` 與 `🍅 番茄鐘` 雙分頁切換（`PrimaryTabRow`），並將所有任務／時間段「一鍵進入番茄鐘」連動導向 `ScheduleRoute` 之番茄鐘分頁。
- **驗收標準 (Acceptance Criteria):**
  - 底部導覽列維持 4 項一致入口，且「時間規畫表」內可流暢切換時間規畫與番茄鐘功能
  - 全專案 74 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_18_SolarTermTimezoneFix: 修復農曆二十四節氣於 UTC／跨時區環境之計算一致性（修復 GitHub Actions CI）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 調整 `LunarCalendarEngine.getSolarTerm` 統一採用 `GMT+8`（東亞標準時間）比對二十四節氣日期，並於 `getLunarDate` 統一以 UTC 計算跨日整數天數差以消除夏令時間／時區偏移造成的誤判。
  - 於 `UTC` 時區模擬 GitHub Actions Runner 驗證全專案 74 項單元測試與 `./gradlew build` 全數通過。
- **驗收標準 (Acceptance Criteria):**
  - 全專案 74 項單元測試於 UTC 與 GMT+8 環境均 100% 通過
  - GitHub Actions `Android CI / build` 執行成功

### Task_19_ReleaseR8AndApkVerification: 修復 Release R8 混淆設定並完成 Debug／Release APK 簽章與模擬器實機執行驗證。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 修正 `app/build.gradle.kts` 移除造成 Room 初始化 `IllegalAccessError` 的實驗性 `packageScope` R8 設定，改為標準 `isMinifyEnabled = true`、`isShrinkResources = true` 搭配 `app/proguard-rules.pro`。
  - 透過 `zipalign` 與 `apksigner` 簽署產生可直接安裝執行的 `app-release-signed.apk`（4.01 MB）與 `app-debug.apk`（30.51 MB），並於 `Pixel_6a` 模擬器完成實機安裝、冷啟動與多頁深層連結測試（0 閃退）。
- **驗收標準 (Acceptance Criteria):**
  - Debug 與 Release APK 皆通過 `apksigner` 驗證且於 Android 模擬器實測正常啟動執行
  - 全專案 74 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_20_WidgetIconPolish: 優化四大桌面小工具選單圖示、頂部徽章圖示與預覽插圖。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 升級 `ic_widget_picker_*` 四款桌面小工具選單圖示為漸層圓角方塊搭配微陰影多層次向量插畫，明確區隔快速記事、待辦事項、今日行程與月曆小工具。
  - 將 `ic_widget_note`、`ic_widget_checklist`、`ic_widget_today`、`ic_widget_calendar` 升級為與選單視覺一致的圓角雙色識別徽章。
  - 全面將 `widget_preview_*` 預覽圖從直角矩形升級為圓角現代化排版示意圖。
- **驗收標準 (Acceptance Criteria):**
  - 所有向量 XML 與漸層屬性於 Android 8.0–16（`minSdk = 26`、`targetSdk = 37`）無任何 AAPT2 或 Lint 錯誤
  - 全專案 74 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_21_BootAndPackageUpdateReminderRecovery: 補齊並驗證開機／App 更新後自動從 Room 資料庫恢復未過期提醒排程（`BootCompletedReceiver`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 檢查發現專案雖已於 `AndroidManifest.xml` 宣告 `RECEIVE_BOOT_COMPLETED` 權限，但尚未建立對應的系統開機與更新廣播接收器。
  - 新增 `BootCompletedReceiver`（監聽 `ACTION_BOOT_COMPLETED`、`ACTION_MY_PACKAGE_REPLACED`、`QUICKBOOT_POWERON`）並註冊於 `AndroidManifest.xml`；擴充 `ReminderDao.getUpcomingUnfiredRemindersOnce` 與 `ReminderScheduler.rescheduleUpcomingReminders`／`filterRemindersToReschedule`，確保通知總開關開啟時於背景撈取 Room 中所有未觸發、未過期且關聯待辦未完成之提醒重新排程。
  - 擴充 `ReminderSchedulerLogicTest`（共 5 項）並更新技術規格書、版本紀錄與 README，全專案達 76 項單元測試。
- **驗收標準 (Acceptance Criteria):**
  - `AndroidManifest.xml` 完整註冊 `BOOT_COMPLETED` 與 `MY_PACKAGE_REPLACED` 接收器並符合 Android 12+ `exported` 與安全檢核
  - 全專案 76 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_22_GoogleDriveCloudSync: 將雲端同步改為以 Google 雲端硬碟（Google Drive `appDataFolder`）為主，並完整保留離線優先、刪除墓碑與 LWW 衝突解決架構。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 導入 `com.google.android.gms:play-services-auth:21.3.0`，實作 `GoogleDriveAuthHelper`（以 `Identity.getAuthorizationClient` 申請 `drive.appdata` 權限並讀取授權帳號信箱）、`GoogleDriveSyncPayloadSerializer`（顯式 Moshi `JsonReader`/`JsonWriter` 確保 R8 安全與數值精準度）、`GoogleDriveRemoteDataSource`（於增量上傳時先合併遠端既有未異動文件再寫入 `appDataFolder` JSON 快照）與 `RoutingCloudRemoteDataSource`。
  - 擴充 `SyncPreferences`（新增 `CloudBackendProvider`、`googleAccountEmail`、`googleDisplayName`、`googleDriveSpaceKey`、`googleDriveAccessToken`），並改版 `CloudSyncDialog`、`AppSettingsDialog`、`AppNavigation` 與 `MainActivity` 為主動呈現 Google 雲端硬碟綁定與同步狀態（保留進階手動權杖或切換 Firebase 備援選項）。
  - 新增 `GoogleDriveSyncPayloadSerializerTest`（2 項）與 `GoogleDriveRemoteDataSourceTest`（3 項），全專案單元測試擴充至 81 項（18 個測試套件），`./gradlew.bat test build`、R8 Release 編譯與 Android Lint 皆 0 錯誤通過。
- **驗收標準 (Acceptance Criteria):**
  - 保留離線優先、刪除墓碑（`SyncTombstone`）與最新修改時間優先（LWW）智慧合併邏輯
  - 全專案 81 項單元測試、R8 Release 壓縮與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_23_GoogleDriveOnlySyncUI: 移除連結 Google 帳號底下的其他同步方式，精簡雲端同步對話框為純 Google 雲端硬碟操作。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 精簡 `CloudSyncDialog`、`AppNavigation`、`AppSettingsDialog` 與 `MainActivity`，移除 Firebase 切換、手動 Token、同步空間代碼及區別代號輸入框，統一由 `GoogleDriveRemoteDataSource` 提供服務。
  - 於 `GoogleDriveAuthHelper` 補齊 `Context.findActivity()` 解包機制，全專案 81 項單元測試、R8 Release 壓縮與 Android Lint 皆 0 錯誤通過，並產出最新簽章 `app-release-signed.apk`。
- **驗收標準 (Acceptance Criteria):**
  - 雲端同步對話框僅保留 Google 帳號連結與雙向同步功能
  - 全專案 81 項單元測試與 `./gradlew build` 驗證通過並推送至 GitHub

### Task_24_RecurringTasks: 實作自動化重複任務（每天／每週／每月重複規則與完成時自動產生下一期待辦）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `RecurrenceRule.kt`（`RecurrenceType` 與 `RecurringTaskLogic`）、擴充 `ToDo` 與 `DatabaseConverters`，並完成 `AppDatabase` 無損升級至 **Room v6（`MIGRATION_5_6`）**。
  - 擴充 `TaskRepository.completeToDoWithRecurrence`、`ReminderScheduler`、`WidgetTaskActions` 與 `CloudSyncManager`，確保於 App 內或桌面小工具完成例行任務時自動生成下期項目並防止重勾重複生成。
  - 抽取共用元件 `RecurrenceSelectorSection` 整合至新增／編輯待辦對話框，並於任務卡片與詳情頁顯示週期徽章；擴充測試至 **19 套件、88 項單元測試** 全部通過且 0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 支援不重複／每天／每週（一～日）／每月（1～31 日含月底保護）設定與完成後自動建立下期待辦
  - Room v5→v6 無損 Migration、`./gradlew test build`（88 項測試）、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_25_NoteChecklistAndQuickConvert: 實作記事內嵌 Markdown 核取方塊清單（`- [ ]`）與選取文字一鍵轉待辦／排入今日時間規劃。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `NoteChecklistLogic` 提供 `- [ ]`／`- [x]` 解析、點擊切換狀態、游標與跨行插入、Enter 自動延續／結束清單與選取文字清理萃取標題。
  - 改版 `NoteEditorScreen` 加入工具列「插入核取項目」、選取文字一鍵轉待辦／排入今日規劃快捷條、下拉選單與可即時勾選轉換之互動核取清單卡片，並於 `ItemDialogs` 抽取共用 `AddTimeBlockDialog` 與擴充 `AddToDoDialog.initialTitle`。
  - 新增 `NoteChecklistLogicTest`（5 項），全專案單元測試擴充至 **20 套件、93 項單元測試** 全部通過且 0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 支援記事 Markdown 核取清單即時互動勾選、Enter 延續與選字轉換待辦／時間規劃
  - 全專案 93 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_26_CalendarAndWidgetRefinement: 月曆標題改為「月曆」、週日「日」與數字改紅色、農曆繁體中文與台灣節慶、小工具月曆同步／放大年月字體／動態週數列／每週橫線區隔。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 將 `AppNavigation` 月曆頁標題由「📅 農曆萬年曆」改為「📅 月曆」，並於 `CalendarThemeResolver`、`CalendarWidgetProvider` 與 `widget_calendar.xml` 將星期日「日」及星期日日期數字統一設為紅色。
  - 更新 `LunarCalendarEngine` 與 `LunarCalendarFacade` 為台灣繁體中文二十四節氣與台灣節慶（元旦、二二八和平紀念日、兒童節、母親節、端午節、父親節、中元節、教師節、中秋節、雙十國慶日、台灣光復節、除夕、春節、尾牙、行憲紀念日等），並修正閏月年份月份推進邏輯。
  - 更新 `CalendarWidgetLogic`、`CalendarWidgetProvider` 與 `widget_calendar.xml`：放大年月標題至 `18sp`、依當月實際週數（4~6 週）動態增減列數、取消每日方框改以每週橫線區隔，並與 App 月曆同步顯示月份與資料。
- **驗收標準 (Acceptance Criteria):**
  - App 月曆與小工具月曆之週日紅字、台灣節慶、動態週數與每週橫線區隔一致生效
  - 全專案 94 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_27_WidgetDateFontSizeAndCategorizedSettings: 小工具月曆日期字體大小四段調整與 App 設定中心摺疊式分類選單重構。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 於 `CalendarWidgetLogic` 新增 `CalendarWidgetDateFontSize`（`小 9.5sp`、`標準 11sp`、`大 13.5sp`、`特大 16sp`，農曆副標同步縮放 `7sp`～`10sp`），整合 `CalendarWidgetPreferences`、`CalendarWidgetProvider`（`setTextViewTextSize` + 左上角圖示直達設定）與 `CalendarWidgetConfigureActivity` 即時預覽。
  - 重構 `AppSettingsDialog` 為五大摺疊分類（「主題與按鍵外觀」、「月曆與桌面小工具」、「全局字體大小」、「提醒與系統通知」、「Google 雲端硬碟同步」），預設收合顯示摘要、點擊分類後展開設定，並於「月曆與桌面小工具」分類內建小工具月曆日期字體大小調整。
  - 擴充 `CalendarWidgetLogicTest`（共 9 項），全專案達 **20 套件、95 項單元測試** 全部通過且 0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 小工具月曆日期字體可於設定中心與小工具設定頁自由調整大小並即時生效
  - App 設定中心完成分類摺疊設計，點擊分類後才展開對應設定項目
  - 全專案 95 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_28_AstronomicalSolarTermsAndCalendarAudit: 全面稽核並修復二十四節氣演算法（VSOP87D 高精度天文太陽黃經）、2060 年農曆表誤差與閏月初一顯示。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 稽核查出舊版 `getSolarTerm` 線性公式加 UTC+8 偏移造成 2026 年 10 個節氣錯日（含立冬誤判為 11/8）；新增 `SolarTermAstronomy.kt` 導入 Jean Meeus / VSOP87D `L0–L5` 視太陽黃經、章動、光行差與 $\Delta T$ 演算法，與台灣中央氣象署 2024–2028 年全部 120 個節氣完全吻合（誤差小於 1 分鐘、0 錯日）。
  - 全表檢核 1900–2100 年 2,485 個天文朔日，修正 `LunarCalendarEngine.lunarInfo` 2060 年位元表誤差（`0x0a2e0` → `0x092e0`）並補齊邊界安全防護；修復 `LunarCalendarFacade.CalendarInfo.displayLabel` 閏月初一漏顯示「閏」字問題。
  - 擴充 `LunarCalendarFacadeTest`（共 7 項），全專案達 **20 套件、98 項單元測試** 全部通過且 0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 2024–2028 年全部 120 個二十四節氣（含 2026-11-07 立冬）與 2026 全年農曆初一 100% 精準匹配
  - 全專案 98 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_29_RealisticWidgetPickerPreviewsAndIcons: 改善四大桌面小工具於「新增小工具」選單的預覽版面與圖示，使其貼近實際小工具外觀。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增四款 Android 12+ 擬真即時預覽 XML 版面（`widget_preview_layout_quick_note`、`widget_preview_layout_todo`、`widget_preview_layout_today_schedule`、`widget_preview_layout_calendar`），直接沿用實際小工具色彩與版型並支援淺／深色主題切換，並於 `res/xml/*_widget_info.xml` 綁定 `android:previewLayout`。
  - 重繪四款 `ic_widget_picker_*.xml` 為迷你小工具卡片外觀，並將 Android 8–11 備援圖 `widget_preview_calendar.xml` 升級為 7 欄星期、週日紅字與 5 週橫線排版。
- **驗收標準 (Acceptance Criteria):**
  - 新增小工具選單於 Android 12+ 呈現真實小工具即時預覽、於 Android 8–11 呈現 7 欄擬真備援圖，且 0 Lint／`NewApi` 錯誤
  - 全專案 98 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_30_UpgradeMinSdkTo31: 將最低支援 Android 版本調整為 `minSdk = 31`（Android 12）並清理 API 31 以下冗餘相容程式碼。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 更新 `app/build.gradle.kts` 之 `minSdk = 31`，並移除 `ReminderScheduler`、`Theme`、`QuickNoteWidgetProvider`、`ToDoWidgetProvider`、`TodayScheduleWidgetProvider` 與四份 `*_widget_info.xml` 中所有 API 31 以下之冗餘相容判斷與 `tools:targetApi="s"`。
  - 移除已不再使用之舊版 `ToDoWidgetService`、`TodayScheduleWidgetService` 及其 `AndroidManifest.xml` 宣告，同步更新 `AGENTS.md`、`SPECIFICATION.md`、`README.md` 與 `CHANGELOG.md`。
- **驗收標準 (Acceptance Criteria):**
  - `minSdk = 31` 生效且 Android Lint 0 `NewApi`／`ObsoleteSdkInt` 錯誤
  - 全專案 98 項單元測試、`./gradlew test build`、R8 Release 與 APK 簽章驗證通過並推送至 GitHub

### Task_31_PruneUnusedFilesAndDependencies: 全面清除未使用之依賴套件、遺留原始碼、未使用資源檔與延遲初始化 `OkHttpClient`。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 清除 12 個未使用依賴與外掛（`CameraX`、`Firebase Firestore`、`Coil`、`Retrofit`、`converter-moshi`、`logging-interceptor`、`play-services-location`、`accompanist-permissions`、`moshi-kotlin-codegen`、`google-services`），移除 `FirebaseFirestoreDataSource.kt`、`RoutingCloudRemoteDataSource.kt`、`placeholder.png` 與 11 筆未使用色票，使 Android Lint `UnusedResources` 由 12 降至 0。
  - 將 `GoogleDriveAuthHelper` 與 `GoogleDriveRemoteDataSource` 之 `OkHttpClient` 改為 `by lazy` 延遲初始化，減少冷啟動記憶體配置。
- **驗收標準 (Acceptance Criteria):**
  - Android Lint `UnusedResources = 0`、`NewApi = 0`、`ObsoleteSdkInt = 0`，APK 原生庫與資源體積大幅瘦身
  - 全專案 97 項單元測試、`./gradlew test build`、R8 Release、模擬器啟動記憶體實測與 APK 簽章驗證通過並推送至 GitHub

---

### Task_32_UIPolishAndDesignSystem: 全面優化 App 視覺設計系統與三大主畫面介面，提升現代感、視覺層次、排版可讀性與操作流暢度。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 升級 `Color.kt`、`Theme.kt`、`Type.kt` 為專屬「靛藍主色 × 柔和冷灰畫布 × 純白／深色立體卡片」配色系統與繁體中文優化排版字級。
  - 重構 `AppNavigation.kt` 頂部工具列：以圓角主色向量圖示徽章取代 Emoji 標題，並將頂部按鈕精簡為「雲端同步」、「一鍵循環切換外觀模式」、「設定中心（通知關閉紅點提示）」三項獨立功能。
  - 於 `NotepadComponents.kt` 新增共用 `AppSegmentedTabBar` 與 `AppEmptyStateCard`，升級 `ColorTag`、`DeadlineAlertCard` 與 `ReminderCard` 為圓角立體微邊框卡片。
  - 升級 `NotesScreen.kt`（膠囊搜尋列、立體 `NoteCard`）、`TaskScreen.kt`（膠囊分段分頁、空狀態卡片）與 `ScheduleScreen.kt`（膠囊分段分頁、「回到今天」按鈕、立體 `TimeBlockCard` 搭配向量計時圖示）。
- **驗收標準 (Acceptance Criteria):**
  - 全專案 97 項單元測試（20 套件）0 失敗、Android Lint `NewApi = 0`、`ObsoleteSdkInt = 0`、`UnusedResources = 0`
  - 完整建置與重新簽署 Release APK 並同步更新規格書、變更紀錄與推送至 GitHub

### Task_33_SyncAllMarkdownDocs: 全面稽核並同步修正專案中全部五份不符合目前專案實況之 Markdown 文件。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 盤點現行程式碼、`libs.versions.toml`、`AppDatabase`（Room v6）與 20 個測試套件（97 項單元測試），全面同步 `AGENTS.md`、`README.md`、`SPECIFICATION.md`、`CHANGELOG.md` 與 `.agent/plan.md`。
  - 清除所有殘留之 `minSdk = 26`／Android 8.0、Room v5、Firebase Firestore 備援、5 項底部導覽及已刪除檔案（`FirebaseFirestoreDataSource`、`RoutingCloudRemoteDataSource`、`ToDoWidgetService`、`TodayScheduleWidgetService`）過時敘述，並修復失效相對連結。
- **驗收標準 (Acceptance Criteria):**
  - 全專案 5 份 `.md` 文件 0 失效相對連結，版本號、架構圖、目錄樹與測試數據 100% 吻合現行程式碼並推送至 GitHub

### Task_34_NoteTrashAndTaskSubtasks: 實作記事回收桶（30 天自動清除＋一鍵還原）與待辦任務拆解能力（子任務進度條、卡片展開勾選、詳情／對話框管理與重複任務重置）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 升級 `AppDatabase` 至 **Room v7（`MIGRATION_6_7`）**，新增 `Note.deletedAt`、`NoteTrashLogic`（30 天保留與啟動自動清理）、`ToDo.subtasks`、`Subtask`、`SubtaskLogic` 與 R8 安全 `SubtaskCodec`。
  - 擴充 `NoteDao`、`NoteRepository`（移至回收桶／還原／永久刪除／清空回收桶／逾期自動清除）、`TaskRepository`（子任務勾選／新增／移除／排序）、`RecurringTaskLogic`（下期自動重置子任務）、`CloudSyncManager`（跨裝置雙向同步）與小工具（排除回收桶記事＋待辦小工具顯示 `☑ X/Y`）。
  - 升級 `NotesScreen`／`NoteEditorScreen`（回收桶分頁、剩餘天數卡片、還原與雙重永久刪除確認）、`DeadlineAlertCard`（進度條與可展開直勾清單）、`ItemDialogs`（共用 `SubtasksEditorSection`）與 `TaskDetailScreen`（可捲動子步驟管理卡）。
  - 新增 `SubtaskAndTrashLogicTest`（4 項）並擴充 `NoteRepositoryTest`（+3）、`TaskRepositoryTest`（+1）與 `CloudSyncManagerTest`（+1），達 **21 套件、106 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 記事刪除移入回收桶保留 30 天可還原／永久刪除／清空；子任務可於卡片與詳情頁操作且維持手動結案主待辦、重複任務自動重置子任務
  - `./gradlew test build`（106 項測試）、R8 Release、APK 簽章驗證通過並同步更新全部文件推送 GitHub

### Task_35_NotePhotoPickerAndVoiceQuickNote: 實作記事圖片附件（Photo Picker＋本機壓縮儲存＋縮圖／全螢幕預覽＋自動清理）與系統繁中語音快記。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 升級 `AppDatabase` 至 **Room v8（`MIGRATION_7_8`）** 新增 `notes.imagePaths`，新增 `NoteAttachmentLogic`（等比縮放、路徑正規化、孤兒檔比對、JSON 編解碼、語音游標插入）與 `NoteImageStorage`（Android 12+ `ImageDecoder` 最長邊 1600px JPEG 壓縮與路徑防穿越清理）。
  - 新增 `VoiceInputHelper`（系統原生 `RecognizerIntent`，預設 `zh-TW`、無語音服務安全降級）與共用 `NoteAttachmentImage`（非同步縮圖＋全螢幕預覽對話框）。
  - 擴充 `NoteDraftPreferences`、`NavigationKeys`（`NoteEditorRoute.initialContent`）、`AppNavigation`、`CloudSyncManager`（雲端更新文字時保留本機圖片路徑）、`NoteEditorScreen`（工具列整合語音輸入＋Photo Picker 附加圖片、縮圖牆、全螢幕預覽、移除二次確認與存檔／捨棄自動清理）及 `NotesScreen`（列表語音快記按鈕＋卡片縮圖預覽）。
  - 新增 `NoteAttachmentLogicTest`（5 項）並擴充 `NoteRepositoryTest`（+1）與 `NoteDraftPreferencesTest`，全專案達 **22 套件、112 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 零新增第三方套件與權限，圖片自動壓縮保存於 App 專屬空間且於永久刪除／清空回收桶／移除時自動清理；編輯器與列表頁皆支援繁體中文語音轉文字
  - `./gradlew test build`（112 項測試）、R8 Release、APK 簽章驗證通過並同步更新全部文件與提交 Git

### Task_36_NotificationActionsAndQuickSnooze: 升級提醒通知體驗（通知列免開 App「標記完成／延後 15 分／延後 1 小時」、點擊直達與 App 內提醒卡片快速延後）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `ReminderActionLogic`（`SnoozeOption`、延後時間計算、狀態重置與無碰撞 `PendingIntent` requestCode）與 `ReminderActionReceiver`（註冊於 `AndroidManifest.xml`），並擴充 `ReminderDao.getReminderByIdOnce` 與 `ReminderScheduler`（`dismissNotification`、`snoozeReminder`）。
  - 升級 `ReminderReceiver` 通知：內建「`✓ 標記完成`」（連動完成關聯待辦、重複任務自動建下期並刷新桌面小工具）、「`延後 15 分`」、「`延後 1 小時`」三顆動作按鈕，且點擊通知本體直達 `TaskDetailScreen`（有關聯待辦時）或「提醒事項」分頁。
  - 升級 `ReminderCard`（串接至 `TaskScreen`、`TaskDetailScreen`、`CalendarScreen`）加入「快速延後（15 分鐘／1 小時／明早 09:00）」下拉選單。
  - 擴充 `ReminderSchedulerLogicTest`（+3 項，達 8 項），全專案達 **22 套件、115 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 通知列三按鈕可於背景直接標記完成或延後重排，點擊通知直達對應頁面，App 內提醒卡片皆支援一鍵快速延後
  - `./gradlew test build`（115 項測試）、R8 Release、APK 簽章驗證通過並同步更新文件透過 SSH 自動推送至 GitHub

### Task_37_NotificationExperiencePhase2: 第二階段通知體驗升級（每日摘要通知、勿擾時段、群組折疊＋關聯待辦豐富內文、精準鬧鐘診斷與測試通知）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 `NotificationPreferences`（`NotificationSettings`、`QuietHoursBehavior`）與 `CloudSyncManager` 支援每日摘要與勿擾設定持久化及跨裝置雙向同步（無需升級資料庫，維持 Room v8）。
  - 新增 `NotificationExperienceLogic`（跨午夜／同日勿擾判斷、勿擾順延計算、每日摘要 `InboxStyle` 彙整、關聯待辦優先級與子步驟進度豐富內文、設定摘要組裝）、`NotificationChannelManager`（三大通知頻道、多則提醒群組折疊摘要自動清理與一鍵測試通知）與 `DailyDigestReceiver`（註冊於 `AndroidManifest.xml`，每日推播並自動排定次日鬧鐘）。
  - 升級 `ReminderReceiver`、`ReminderScheduler`（`canScheduleExactAlarms`、`scheduleDailyDigest`/`cancelDailyDigest`/`syncDailyDigestSchedule`，總開關與開機重排自動同步）、`MainActivity`（啟動與雲端同步後同步每日摘要排程）、`AppSettingsDialog` 與 `AppNavigation`（新增精準鬧鐘狀態檢查、每日摘要與勿擾時段設定卡、系統音效頻道直達與發送測試通知）。
  - 新增 `NotificationExperienceLogicTest`（8 項），全專案達 **23 套件、123 項單元測試** 0 失敗、0 Lint `NewApi`/`ObsoleteSdkInt`/`UnusedResources`。
- **驗收標準 (Acceptance Criteria):**
  - 每日摘要、勿擾（靜音／順延）、多通知群組折疊、優先級與子步驟豐富內文、精準鬧鐘檢查、音效頻道直達與測試通知均完整串接且測試通過
  - `./gradlew test build`（123 項測試）、R8 Release、APK 簽章驗證通過並同步更新全部五份文件透過 SSH 推送至 GitHub

### Task_38_WeeklyTimetable12x7: 新增 12×7 每週課表模組（置於底部導覽「待辦」與「月曆」中間，支援自由編輯節數／時間、週一至週五課程與雲端同步）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `TimetableModels.kt`（12 列 × 7 欄資料模型、預設 12 節與時間、兩行時間智慧拆行、R8 安全顯式 Moshi JSON／雲端 Payload 編解碼）與 `TimetablePreferences.kt`（DataStore 持久化，維持 Room v8 無需升級資料庫）。
  - 新增 `TimetableScreen.kt`：固定表頭一屏完整顯示 7 欄（節數／時間／週一～週五，今日自動淡色標註）與 12 列垂直捲動，點擊第 1、2 欄自由編輯節數與時間（附 `TimePickerDialog` 快捷填寫），點擊週一～週五課程格編輯名稱、地點、備註與 WCAG 高對比色彩（附二次確認防誤刪與清空／重設選單）。
  - 擴充 `NavigationKeys.kt`（`TimetableRoute`）、`AppNavigation.kt`（於待辦與月曆中間加入「課表」分頁）、`SyncMetadata.kt`（`SyncEntityType.TIMETABLE`）、`CloudSyncManager.kt` 與 `MainActivity.kt` 完整支援跨裝置雙向同步。
  - 新增 `TimetableLogicAndCodecTest`（7 項）並於 `CloudSyncManagerTest` 新增課表跨裝置同步測試（+1 項），全專案達 **24 套件、131 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 底部導覽「待辦」與「月曆」中間呈現「課表」入口；12×7 表格一屏完整顯示且節數、時間與課程格均可自由編輯保存並同步雲端
  - `./gradlew test build`（131 項測試）、R8 Release、APK 簽章驗證通過並同步更新全部五份文件透過 SSH 推送至 GitHub

### Task_39_DynamicTimetableRowsAndWidget: 升級課表支援 1～15 列自由增減並新增雙模式每週課表桌面小工具。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 `TimetableModels.kt`（`MIN_PERIOD_COUNT = 1`、`DEFAULT_PERIOD_COUNT = 12`、`MAX_PERIOD_COUNT = 15`，新增 `addPeriod`、`removePeriod`、`removeLastPeriod`、`countCoursesInPeriod`，刪列時自動遞補下方節次與課程索引）與 `TimetablePreferences.kt`。
  - 升級 `TimetableScreen.kt` 加入頂部「`N/15 列`」、「`-` 減列／`+ 加列`」按鈕、底部快捷新增列及編輯節次對話框「`刪除此列`」（附二次確認防誤刪）。
  - 新增第五款桌面小工具 `TimetableWidgetProvider`、`TimetableWidgetLogic`、`TimetableWidgetPreferences`、`TimetableWidgetUpdater` 與完整 XML 版面／Android 12+ 擬真預覽／選單圖示資源，支援頂部一鍵切換「整週 N×7 課表網格」與「今日課表清單（含星期一～五切換與週末預覽）」，點擊直達 `TimetableRoute` 並於課表異動、雲端同步與重開機後自動刷新。
  - 擴充 `TimetableLogicAndCodecTest`（+1 項）並新增 `TimetableWidgetLogicTest`（3 項），全專案達 **25 套件、135 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 課表支援 1～15 列自由增減與刪列遞補，桌面課表小工具支援整週／今日雙模式切換、擬真預覽與即時刷新
  - `./gradlew test build`（135 項測試）、R8 Release、APK 簽章驗證通過並同步更新全部五份文件透過 SSH 推送至 GitHub

### Task_40_MultiSlotTimetableCourseSelection: 實作課表一門課一次選擇多節課（支援同日與跨星期多選、編輯自動帶出同門課全部節次與衝突警示）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 `TimetableModels.kt` 新增 `TimetableSlot` 與選填欄位 `TimetableCourse.groupId`（JSON 與雲端 Payload 完整向下相容），實作 `findRelatedSlots`、`findConflictingCourses`、`upsertCourseSlots`、`removeCourseSlots` 與 `formatSelectedSlotsSummary`。
  - 擴充 `TimetablePreferences.kt` 新增多節原子寫入 `upsertCourseSlots` 與批次清除 `removeCourseSlots`。
  - 升級 `TimetableScreen.kt` 之 `EditTimetableCourseDialog` 加入「週一～週五切換列（顯示每日已選節數）＋當日 1～N 節多選網格」、既有課程自動帶出全節次同步編輯、覆蓋衝突即時警示與「僅清除此格／清除整門課」二次確認選單。
  - 擴充 `TimetableLogicAndCodecTest`（+1 項，達 9 項），全專案達 **25 套件、136 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 一門課可於單一對話框內一次勾選同日或跨星期多節課，編輯已有課程自動帶出全部節次並支援衝突警示與單格／整門清除
  - `./gradlew test build`（136 項測試）、R8 Release、APK 簽章驗證通過並同步更新文件透過 SSH 推送至 GitHub

### Task_41_MultiSemesterAndEditLockTimetable: 實作課表多學期管理（保留當學期並新增下學期課表）與「檢視／編輯模式」防誤觸鎖定。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 `TimetableModels.kt` 新增 `TimetableSemester`，升級 `TimetableState` 保存 `semesters` 與 `activeSemesterId`（維持 `periods`/`courses` 相容屬性），實作 `suggestNextSemesterName`、`addSemester`（支援沿用目前節數時間或預設 12 節）、`selectSemester`、`renameSemester`、`deleteSemester`（保留至少 1 學期）與 `TimetableCodec` 舊單學期無損自動升級。
  - 擴充 `TimetablePreferences.kt`、`CloudSyncManager.kt` 與 `TimetableWidgetLogic.kt`，將多學期課表與目前學期完整持久化、納入 Google 雲端硬碟雙向同步並於多學期時在桌面小工具標題顯示目前學期名稱。
  - 升級 `TimetableScreen.kt` 加入頂部學期切換／新增／更名／刪除選單，以及預設唯讀鎖定（`isEditMode = false`，點擊既有課程僅開啟唯讀詳情視窗 `CourseDetailReadOnlyDialog`，隱藏增減列與底部加列，點擊節數／時間／空格不觸發編輯）與頂部「`編輯`／`✓ 完成`」切換鍵。
  - 擴充 `TimetableLogicAndCodecTest`（+1 項，達 10 項）、`TimetableWidgetLogicTest` 與 `CloudSyncManagerTest`，全專案達 **25 套件、137 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 可在不刪除當學期的前提下新增下學期課表並自由切換／更名／刪除；預設無法直接點擊課表修改，需按頂部「編輯」鍵才可變更
  - `./gradlew test build`（137 項測試）、R8 Release、APK 簽章驗證通過並同步更新文件透過 SSH 推送至 GitHub

### Task_42_CustomizableMainNavBar: 實作主介面底部導覽列自訂（課表分頁可自由移除／加回、其餘四項核心分頁不可移除、全部分頁含課表皆可交換順序）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 擴充 `ThemePreferences.kt` 新增 `MainNavTab`（僅 `TIMETABLE` 可移除，`NOTES`/`TASK`/`CALENDAR`/`SCHEDULE` 不可移除）與 `MainNavTabLogic`（順序正規化、可見分頁解析、任意兩分頁直接互換 `swapTabs`、隱藏課表時越過隱藏項之相鄰移動 `moveVisibleTab`、安全編解碼與摘要格式化），並將 `showTimetableTab` 與 `navTabOrder` 整合進 `PersonalizationSettings` DataStore 持久化與 `CloudSyncManager` 雙向雲端同步（維持 Room v8 無需遷移）。
  - 擴充 `NavigationKeys.kt` 新增共用 `toNavRoute()` 與 `navIcon()`，並升級 `AppSettingsDialog.kt` 新增「`主介面導覽列`」摺疊分類（課表開關與隱藏後一鍵加回、即時底部導覽預覽、點選任兩項直接交換位置、`↑`／`↓` 調整與恢復預設）。
  - 升級 `AppNavigation.kt` 依使用者自訂順序與課表顯示設定動態渲染 `NavigationSuiteScaffold`，並於課表分頁關閉時若正停留在課表頁自動安全切回首個可見分頁。
  - 擴充 `ThemePreferencesTest`（+2 項，達 8 項）與 `CloudSyncManagerTest`，全專案達 **25 套件、139 項單元測試** 0 失敗、0 Lint 錯誤。
- **驗收標準 (Acceptance Criteria):**
  - 主介面僅「課表」分頁可自由移除或加回，其餘四項不可移除；全部分頁（含課表）皆可自由交換順序並持久化及同步雲端
  - `./gradlew test build`（139 項測試）、R8 Release、APK 簽章驗證通過並同步更新五份專案文件透過 SSH 推送至 GitHub

### Task_43_DayFlowRebrandAndAdaptiveIcon: 將 App 品牌名稱更新為 DayFlow 並全面升級向量自適應圖示與 Android 13+ 單色主題圖示。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 更新 `strings.xml` 之 `app_name` 為 `DayFlow`（維持 `applicationId = com.example.notepad` 不變，確保覆蓋安裝資料不遺失）。
  - 打造品牌靛藍漸層底、柔白圓角筆記頁（右上平滑負空間缺口嵌暖金漸層彎月，呼應農曆與提醒；紙面極簡橫線與品牌藍俐落打勾）之向量自適應圖示（`ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`ic_launcher_monochrome.xml`），並註冊於 `mipmap-anydpi/ic_launcher.xml` 與 `ic_launcher_round.xml`。
  - 重新輸出一致的 `mipmap-mdpi`～`xxxhdpi` 圓角／圓形備援圖示並移除舊版點陣前景圖，消除全部 `MonochromeLauncherIcon` 與 `IconLauncherShape` Lint 告警。
- **驗收標準 (Acceptance Criteria):**
  - 桌面顯示名稱為 `DayFlow`，圓形／方圓／圓角方形與 Material You 單色圖示皆置中清晰不裁切
  - `./gradlew test build`（25 套件、139 項測試）、Lint 檢查、APK 簽章驗證通過並同步更新文件推送至 GitHub

### Task_44_TimetableCourseBorderColoring: 將課表與桌面課表小工具之課程格由實心底色調整為彩色邊框上色。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 更新 `TimetableScreen.kt` 之 `TimetableCourseCell` 採用中性卡片底色（`surface`）搭配 `2.dp` 課程主題色邊框及自動適配淺／深色高對比文字（`onSurface`／`onSurfaceVariant`），同步更新編輯對話框標籤為「`課程邊框顏色`」。
  - 同步更新桌面課表小工具 `widget_timetable_cell_bg.xml`（透明底＋`1.5dp` 圓角外框）、`TimetableWidgetLogic.kt`（`borderColorInt`）、`TimetableWidgetProvider.kt`（改用主題主文字色並對外框套用 `backgroundTint`）、預覽版面與 `TimetableWidgetLogicTest.kt`。
- **驗收標準 (Acceptance Criteria):**
  - App 課表與桌面課表小工具之課程格皆以彩色邊框標示且於淺／深色模式清晰易讀
  - `./gradlew test build`（25 套件、139 項測試）、Lint 檢查、APK 簽章驗證通過並同步更新文件推送至 GitHub

### Task_45_ToDoDueDatePickerUX: 優化待辦事項截止日期選擇體驗（統一摘要卡、自動去重快捷標籤與獨立寬敞月曆選擇彈窗）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `ToDoDueDateLogic.kt`（午夜正規化、平日／週末自動去重快捷日期、DST 安全天數差、中文星期與相對倒數／明日警示／逾期狀態格式化、`1900–2100` 年月位移）與 `ToDoDueDateLogicTest.kt`（4 項）。
  - 於 `ItemDialogs.kt` 實作共用 `ToDoDueDateSection`（可點擊日期摘要卡＋一鍵清除＋正確高亮選取狀態之快捷標籤列＋再點取消）與獨立 `ToDoDatePickerDialog`（瀏覽月份與已選日期分離、左右滑動換月、點擊年月展開 3×4 月份與年份跳轉、點選日期一鍵套用並沿用 `CalendarStyle`），全面取代 `AddToDoDialog` 與 `EditToDoDialog` 舊版狹窄年／月／日步進列。
  - 全專案達 **26 套件、143 項單元測試** 0 失敗、0 Lint Error。
- **驗收標準 (Acceptance Criteria):**
  - 新增與編輯待辦皆擁有一致且流暢的日期選擇體驗，翻閱月份不誤改原日期，快捷標籤正確高亮且無重複日期
  - `./gradlew test build`（143 項測試）、Lint 檢查、APK 簽章驗證通過並同步更新文件推送至 GitHub

### Task_46_WidgetTransparencyControl: 升級五大桌面小工具支援 `0%`～`100%` 背景透明度調整（全域設定＋個別小工具覆寫）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `WidgetAppearance.kt`（`WidgetOpacityLogic`、`WidgetAppearancePreferences`、`WidgetAppearanceHelper`）、`WidgetOpacityControl.kt`（模擬漸層桌布即時預覽、5% 刻度滑桿與 `0%/25%/50%/75%/100%` 快捷鍵）與 `WidgetOpacityLogicTest.kt`（3 項）。
  - 五款小工具根版面新增獨立 `widget_bg_image` 以 `setImageAlpha` 控制外層底板透明度，內層卡片（`widget_card_bg`）以 API 31 `setColorStateList(notNight, night)`（`0.85x` 分層倍率）同步半透明化，確保文字與按鈕維持 100% 不透明且即時支援淺／深色模式；五組 `AppWidgetProvider` 皆於 `onDeleted` 自動清理實例設定。
  - 串接 `AppSettingsDialog`（`月曆與桌面小工具` 全域調整與重設）、`CalendarWidgetConfigureActivity`、`QuickNoteWidgetConfigureActivity`，並新增 `WidgetAppearanceConfigureActivity` 供待辦／今日行程／課表小工具透過 `reconfigurable|configuration_optional` 長按個別或同步調整。
  - 全專案達 **27 套件、146 項單元測試** 0 失敗、0 Lint Error。
- **驗收標準 (Acceptance Criteria):**
  - 全部五款小工具皆可自設定中心全域調整或於桌面個別調整背景透明度，文字與按鈕保持清晰且刪除小工具不殘留設定
  - `./gradlew test build`（146 項測試）、Lint 檢查、APK 簽章驗證通過並同步更新文件推送至 GitHub

### Task_47_FrostedGlassWidgetBackground: 升級五大桌面小工具半透明背景為三層霧面磨砂玻璃質感（`v1.28.1`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增共用版面 `widget_frosted_background.xml` 與 8 項淺／深色資源（`widget_frost_noise.png` `128×128` 無縫霧紋、`widget_frost_noise_tile.xml`〔深色 `alpha="0.58"`〕、`widget_bg_clip_mask.xml`、`widget_bg_frosted_base.xml`、`widget_bg_frosted_rim.xml`），由五大桌面小工具根版面透過 `<include>` 統一引入並以 `clipToOutline` 裁切至 `20dp` 圓角。
  - 更新 `WidgetAppearance.kt`：新增 `toFrostNoiseAlphaInt`（峰值 `217`）與 `toFrostRimAlphaInt`（峰值 `235`）包絡換算，將等級標籤更新為 `輕霧高透明`／`柔霧半透明`／`濃霧微透明`；`applySurfaceOpacity` 於 `100%` 切回實色 `widget_bg`、`0%` 完全隱藏、`1%..99%` 疊合三層霧面效果；`applyCardBackgroundOpacity` 改以乳白（`#FFFFFF`）與冷煙灰（`#363E4F`）柔霧著色並維持既有方法簽章相容。
  - 更新 `WidgetOpacityControl.kt` 與 `AppSettingsDialog.kt`：即時預覽改採相同三層漸層＋`ShaderBrush` 平鋪霧紋＋雙層亮邊（不套用假桌布高斯模糊），並明確註記受 Android 系統限制，第三方小工具無法即時模糊後方桌布。
  - 擴充 `WidgetOpacityLogicTest.kt` 霧紋與高光邊框邊界／峰值斷言與新摘要標籤驗證；全專案 **27 套件、146 項單元測試** 0 失敗、0 Lint Error（新增檔案無額外 Lint 警告）。
- **驗收標準 (Acceptance Criteria):**
  - 五大桌面小工具於 `1%..99%` 皆呈現一致的淺／深色三層霧面磨砂質感，`0%` 全透明、`100%` 全不透明，文字與按鈕維持 100% 不透明，且誠實標示 Android 平台無即時桌布模糊限制
  - `./gradlew test build`（146 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_48_BackupAndAttachmentSync: 升級同步與備份（本機 ZIP 全機備份還原、Google Drive 記事圖片增量同步、小工具全域透明度同步，`v1.29.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `NoteAttachmentFileStore.kt`（純 JVM 單層安全檔名檢核、原子寫入、安全刪除，開放 `NoteImageStorage.resolveImageDir`）與共用 `SyncDocumentMapper.kt`（供雲端同步與本機備份共用全部實體／設定映射，維持 Room v8 無需 Migration）。
  - 擴充 `CloudRemoteDataSource.kt`（預設相容之二進位附件介面）、`SyncPreferences.kt`（`resolveGoogleDriveAttachmentPrefix`）與 `GoogleDriveRemoteDataSource.kt`（分頁列舉、位元組安全 `okio.Buffer` `multipart/related` 上傳、下載、刪除與帳號隔離 `fileId` 快取）。
  - 升級 `CloudSyncManager.kt`：以 `imageFileNames` 同步記事圖片（先傳圖再寫快照、先載圖再寫 DB）、向下相容舊版快照並於 `NO_OP` 自動補傳、僅清理本次同步明確移除且無其他記事引用的本機／遠端孤兒圖檔；於 `SETTINGS_global` 同步 `widgetGlobalOpacityPercent`（並串接 `MainActivity`、`AppNavigation` 與 `WidgetAppearanceConfigureActivity`）。
  - 新增 `LocalBackupManager.kt` 與 `BackupRestoreConfirmDialog`（整合至 `AppSettingsDialog`「`雲端同步與本機備份`」與 `AppNavigation` SAF 啟動器）：支援匯出 `DayFlow_Backup_YYYYMMDD_HHmm.zip`（`manifest.json`、`snapshot.json`、`images/*`）、防 ZIP-Slip 與大小上限驗證、摘要預覽與「合併還原（LWW，推薦）」／「完整覆蓋還原（寫入刪除墓碑防雲端誤復原）」；還原後自動重排鬧鐘／每日摘要、清理未引用舊圖檔並刷新全部小工具。
  - 新增 `LocalBackupManagerTest.kt`（4 項）並擴充 `CloudSyncManagerTest.kt`（6 → 8 項）與 `GoogleDriveRemoteDataSourceTest.kt`（2 → 3 項）；全專案達 **28 套件、153 項單元測試** 0 失敗、0 Lint Error（新增檔案 0 Lint 警告）。
- **驗收標準 (Acceptance Criteria):**
  - 記事圖片與小工具全域透明度可跨裝置同步（舊版快照向下相容且不殘留孤兒圖檔），本機 ZIP 備份可安全匯出並透過二次確認完成合併或覆蓋還原
  - `./gradlew test build`（153 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_49_PomodoroPersistenceAndRoomSafety: 升級番茄鐘背景持久計時／通知／自訂設定，並啟用 Room Schema 匯出、移除破壞性重置與補齊 `v3→v8` 遷移測試（`v1.30.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **番茄鐘背景持久計時**：新增 `PomodoroTimerLogic.kt`（牆上時間 `endAtWallMillis`、回撥夾限、進位秒數、跨午夜歸日、`sessionId` 冪等防重）、`PomodoroStore.kt`（`SharedPreferences` 互斥鎖＋`StateFlow`）、`PomodoroController.kt`、`PomodoroTimerService.kt`（`foregroundServiceType="specialUse"`＋系統原生倒數 Chronometer 通知）與 `PomodoroAlarmReceiver.kt`（到期鬧鐘＋通知列暫停／繼續／停止快捷動作）。
  - **通知、深層連結與介面**：`NotificationChannelManager.kt` 新增 4 組番茄鐘頻道（搭配 `VibratorManager` 支援獨立音效／震動）；`QuickNoteWidgetContract.kt` 與 `AppNavigation.kt` 新增 `OpenPomodoroTab`；`MainActivity.kt` 與 `BootCompletedReceiver.kt` 補齊啟動補結算與重開機鬧鐘恢復；`PomodoroScreen.kt` 改綁持久化狀態、新增自訂時長（`1..120`／`1..60`／`1..60` 分）與音效／震動設定對話框、權限缺失提示，並修正今日總專注時長改為實際加總 `durationMinutes`。
  - **Room 資料安全**：`AppDatabase.kt` 啟用 `exportSchema = true`、宣告 `ALL_MIGRATIONS` 並移除 `fallbackToDestructiveMigration(dropAllTables = true)`；透過 KSP 匯出並版控 `app/schemas/com.example.notepad.data.local.AppDatabase/8.json`；於 `libs.versions.toml` 與 `app/build.gradle.kts` 加入測試用 `sqlite-jdbc` 與 `room-testing` 並註冊 `androidTest` schema assets。
  - **測試驗證**：新增 `PomodoroTimerLogicTest.kt`（4 項）、`AppDatabaseSchemaAndMigrationTest.kt`（3 項，真實 SQLite `v3→v8` 遷移逐表比對 `8.json`）與 `androidTest` `AppDatabaseMigrationTest.kt`（通過 `compileDebugAndroidTestKotlin`）；全專案 JVM 單元測試達 **30 套件、160 項測試** 0 失敗、0 Lint Error。
- **驗收標準 (Acceptance Criteria):**
  - 番茄鐘於切頁／旋轉／背景／Doze／重開機不重置不漂移且到期冪等記帳通知，支援自訂時長與音效／震動；Room 匯出 `8.json` 且無破壞性重置，`v3→v8` 真實遷移逐表相符
  - `./gradlew test build compileDebugAndroidTestKotlin`（160 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_50_EditorGlobalSearchAndCrossModuleLinks: 完成三項 P1 升級（記事編輯器強化、跨模組全域搜尋／分享接收／App Shortcuts、課表課前提醒與近 7 日統計，`v1.31.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **記事編輯**：新增 `NoteEditorLogic.kt`（500ms 合併快照 Undo／Redo 上限 50 層、字數／行數／核取／閱讀時間統計、Markdown 格式與純文字／Markdown 分享）與 `NoteMarkdownPreview.kt`（互動核取預覽）；整合至 `NoteEditorScreen.kt` 並支援 `initialTitle`／`initialImagePaths`／`autoLaunchVoice`。
  - **跨模組入口**：新增 `GlobalSearchLogic.kt` 與 `GlobalSearchDialog.kt`（串接 `AppNavigation` 頂部搜尋鈕，排除回收桶、比對子任務、去重多節課程）；`MainActivity` 與 `AndroidManifest.xml` 支援接收 `ACTION_SEND`（純文字與單張圖片，消費後清除 `action`）；新增靜態 `res/xml/shortcuts.xml`（新增記事、語音快記、新增待辦）與 `strings.xml` 資源。
  - **模組連動**：新增 `TimetableReminderLogic.kt`、`TimetableReminderScheduler.kt`、`TimetableReminderReceiver.kt`（單一滾動 `AlarmManager`、連堂同課僅首節前提醒、沿用總開關與勿擾靜音、串接 `TimetableScreen`／`ReminderScheduler`／`BootCompletedReceiver`／`MainActivity`／備份還原）；新增 `WeeklyStatsLogic.kt` 與 `TaskRepository.getAllPomodoroRecordsOnce()`，於 `PomodoroScreen.kt` 呈現近 7 日專注與待辦完成統計卡。
  - **測試驗證**：新增 `NoteEditorLogicTest.kt`（3 項）、`GlobalSearchLogicTest.kt`（2 項）、`TimetableReminderAndStatsLogicTest.kt`（2 項）；全專案達 **33 套件、167 項單元測試** 0 失敗、0 Lint Error（新增檔案 0 筆 Lint 警告）。
- **驗收標準 (Acceptance Criteria):**
  - 記事編輯支援復原／重做、分享、字數與 Markdown 預覽；頂部全域搜尋、外部 `ACTION_SEND` 與長按 App Shortcuts 可直達對應畫面；課表課前提醒隨異動／總開關／重開機同步且番茄鐘頁顯示近 7 日統計
  - `./gradlew test build`（167 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_51_ArchitectureAndModernization: 完成兩項 P2 升級（架構維護與系統現代化，`v1.32.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **架構維護**：新增 `DayFlowApplication.kt`（182 行，`AppContainer` 行程級輕量手動 DI）並註冊於 `AndroidManifest.xml`，將 `MainActivity.kt` 自 `288` 行瘦身至 `146` 行；同套件拆分三大超大單檔並保留既有 `public` 簽章：`ItemDialogs.kt`（`2,586 → 664`，拆出 `ItemDatePickerComponents.kt` 977 / `ReminderAndScheduleDialogs.kt` 983）、`TimetableScreen.kt`（`2,240 → 1,079`，拆出 `TimetableGridComponents.kt` 274 / `TimetableDialogs.kt` 1,001，並將 `Icons.Default.Notes` 改為 `Icons.AutoMirrored.Filled.Notes` 達成 0 編譯警告）、`AppSettingsDialog.kt`（`2,026 → 1,225`，拆出 `AppSettingsComponents.kt` 899）。
  - **系統現代化與 Lint 清理**：啟用 `android:enableOnBackInvokedCallback="true"`（搭配 `tools:targetApi="33"`）並移除 `MainActivity` 重複 `label`（`RedundantLabel: 1 → 0`）；遷移 10 檔 55 筆 `UseKtx`（`55 → 0`）；將 `widget_preview_layout_calendar.xml` 與 `widget_preview_layout_timetable.xml` 改為 `TableLayout`／`TableRow` 消除 `DisableBaselineAlignment`（`5 → 0`）與 `NestedWeights`（`8 → 0`）；`widget_timetable_day_item.xml` 加註 `tools:ignore="UselessParent"`（`1 → 0`）保留外層間距與霧面卡片獨立著色；整體 Lint 警告自 `395` 降至 `325`（`-70`，0 錯誤、`NewApi = 0`、`ObsoleteSdkInt = 0`、`UnusedAttribute = 0`、`UnusedResources = 0`）。
  - **RFC 5545 `.ics` 課表匯出**：新增純 JVM `IcsCalendarExporter.kt`（303 行，重用 `TimetableReminderLogic.parseStartHourMinute`、連堂合併、`TZID`／`RRULE` 18 週、CRLF 與 75-octet UTF-8 折行），並透過 SAF `CreateDocument("text/calendar")` 串接至 `TimetableScreen.kt` 學期下拉選單。
  - **測試驗證**：新增 `IcsCalendarExporterTest.kt`（3 項）；全專案達 **34 套件、170 項單元測試** 0 失敗、0 編譯警告、0 Lint Error。
- **驗收標準 (Acceptance Criteria):**
  - 旋轉或設定變更不重建長生命週期相依實例；三大超大單檔拆分後零呼叫端破壞與零編譯警告；目標 Lint 項目全數歸零；課表支援 `.ics` 匯出
  - `./gradlew test build`（170 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_52_TimetableCollapseAndInsertRow: 課表時間欄折疊展開與列間／最上方插入新列（`v1.33.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **時間欄折疊**：`TimetablePreferences.kt` 新增本機鍵 `timetable_time_column_collapsed`（`isTimeColumnCollapsedFlow`、`setTimeColumnCollapsed`，預設展開、不觸發 `syncPending`）；`TimetableScreen.kt` 與 `TimetableGridComponents.kt` 新增頂部時鐘切換鈕與表頭「時間 ‹／節數 ›」點擊折疊展開（共用單一 `animateDpAsState` `50.dp ↔ 0.dp` 搭配 `requiredWidth`＋`clipToBounds`＋漸變，釋放寬度予週一至週五課程格，並加上學期選單 `weight(1f, fill = false)` 防擠壓）。
  - **列間插入新列**：`TimetableModels.kt` 新增 `TimetableLogic.insertPeriod`（`addPeriod` 委派之，支援 `0..periods.size`、維持 `1..15` 上限、保留既有標籤與時間、課程與 `groupId` 下移、列間插入優先取未重複序號否則標「新增」且時間留空）；`TimetablePreferences.kt` 新增 `insertPeriod`；`TimetableGridComponents.kt` 新增 `TimetableInsertRowDivider` 並於 `TimetableScreen.kt` 編輯模式且未達上限時顯示於最上方與各列之間。
  - **測試驗證**：`TimetableLogicAndCodecTest.kt` 新增 2 項測試（`10 → 12`）；全專案達 **34 套件、172 項單元測試** 0 失敗、0 編譯警告、0 Lint Error（維持 325 筆警告、本次異動檔案 0 筆警告）。
- **驗收標準 (Acceptance Criteria):**
  - 檢視與編輯模式皆可一鍵折疊／展開時間欄並於本機記憶狀態（不影響雲端同步與小工具）；編輯模式可於列間與最上方一鍵插入新列並正確下移課程與 `groupId`
  - `./gradlew test build`（172 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_53_ReleaseGateAndBackupRules: 完成兩項 P0 升級（發佈與 CI 守門、嚴格白名單系統備份規則，`v1.34.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **發佈與 CI 守門**：`app/build.gradle.kts` 升版 `versionName = "1.34.0"` / `versionCode = 13400`（`major * 10000 + minor * 100 + patch`），加入 Configuration Cache 安全的 `signingConfigs.release`（讀取環境變數或 `local.properties` 四鍵，未填齊維持產出未簽署 APK、部分填寫印出警告），並開啟 `lint { abortOnError = true; checkReleaseBuilds = true }`；`.gitignore` 補上 `/keystore.properties`、`*.jks`、`*.keystore`、`*.p12`；`.github/workflows/android.yml` 移除重複 `./gradlew test`、改跑 `./gradlew build compileDebugAndroidTestKotlin --stacktrace`，補齊 `permissions: contents: read`、`concurrency` 與 Lint 報告 artifact 上傳。
  - **系統備份規則**：`data_extraction_rules.xml`（`cloud-backup` 啟用 `disableIfNoEncryptionCapabilities="true"` 與 `device-transfer`）與 `backup_rules.xml` 改為一致的嚴格白名單（僅含 `database/.`、`file/note_images`、`theme`/`notification`/`note_draft`/`timetable` 四份 DataStore 與 `dayflow_timetable_reminder_prefs.xml`），排除 `cloud_sync_preferences.preferences_pb`、`dayflow_pomodoro_prefs.xml` 與 4 份綁定 `appWidgetId` 的小工具 `SharedPreferences`。
  - **測試驗證**：新增 `BackupRulesContractTest.kt`（2 項）；全專案達 **35 套件、174 項單元測試** 0 失敗、`compileDebugAndroidTestKotlin` 通過、Configuration Cache 儲存成功、0 筆 Lint Error（維持 325 筆警告、本次異動檔案 0 筆警告）。
- **驗收標準 (Acceptance Criteria):**
  - 版本號、簽章設定與 Lint／CI 守門就緒；系統備份規則採嚴格白名單且排除敏感憑證／進行中計時／小工具 ID
  - `./gradlew build compileDebugAndroidTestKotlin`（174 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_54_TimetableScheduleAndUxPolish: 完成兩項 P1 升級（課表與排程深化、操作體驗與狀態保留，`v1.35.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **課表與小工具擴充**：`TimetableSemester` 新增 `includeWeekend`（預設 `false`，關閉保留隱藏週末課、納入 JSON／雲端同步）；`TimetableScreen`／`TimetableGridComponents`／`TimetableDialogs` 新增週末開關與 `ExportTimetableIcsDialog`（自訂起始日與 `1..52` 週）；`TimetableReminderLogic` 與 `IcsCalendarExporter` 擴充至週六／週日；桌面課表小工具整週模式同步 App 時間欄折疊（不觸發雲端同步）並動態顯示週六／週日，今日模式支援 7 天循環。
  - **排程深化**：新增純 JVM `SchedulePlanningLogic.kt`（時段解析、半開區間重疊偵測、複製前一日、3 套內建範本），串接至 `ScheduleScreen.kt` 與 `ReminderAndScheduleDialogs.kt`。
  - **提醒獨立重複與 Room v9**：新增 `ReminderRecurrence.kt`（含 `LUNAR_YEARLY` 農曆每年與閏月／小月回退）；擴充 `Reminder.kt`、`DatabaseConverters.kt`、`AppDatabase.kt`（`v8 → v9` `MIGRATION_8_9`、`9.json` 納入版控）、`SyncDocumentMapper.kt`、`ReminderReceiver.kt`（觸發後推進重排）、`ReminderAndScheduleDialogs.kt` 與 `ReminderCard`。
  - **操作體驗與狀態保留**：新增共用 `SwipeActionContainer`；`NotesScreen`、`TaskScreen`、`ScheduleScreen` 補齊 `SnackbarHost` 一鍵復原與左右滑動手勢（仍經 `ConfirmDeleteDialog` 確認）；`NotesScreen` 新增長按批次多選（`BackHandler`、全選、釘選、移分類、移至回收桶）；6 個畫面／設定框關鍵狀態改用 `rememberSaveable`。
  - **測試與版本**：升版 `1.35.0`（`13500`）；升級 `AppDatabaseSchemaAndMigrationTest`／`AppDatabaseMigrationTest` 至 `v9`；新增 `P1TimetableScheduleAndReminderTest.kt`（4 項）；全專案達 **36 套件、178 項單元測試** 0 失敗、0 編譯警告、0 Lint Error（Kotlin 檔 0 筆警告）。
- **驗收標準 (Acceptance Criteria):**
  - 課表週末開關、小工具時間欄折疊同步、`.ics` 自訂匯出、排程複製／範本／重疊警示、提醒獨立重複（含農曆每年）與 Room `v3 → v9` 遷移完整運作；`Snackbar` 復原、滑動手勢、記事批次多選與 `rememberSaveable` 生效
  - `./gradlew build compileDebugAndroidTestKotlin`（178 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_55_DependencySlimmingAndUxPolish: 完成兩項 P2 升級（依賴瘦身與品質、低成本外觀與待辦強化，`v1.36.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **依賴瘦身與品質**：`app/build.gradle.kts` 升版 `1.36.0`（`13600`）並將 `compileOptions` 升級為 `JavaVersion.VERSION_17`；`libs.versions.toml` 將 `moshi-kotlin` 降為純 `moshi`（`1.15.2`），移除未用 `lifecycle-viewmodel-compose`／`lifecycle-viewmodel-navigation3`（含 `2.11.+` 動態版本）；刪除 10 張重複舊版 `ic_launcher*.png`（`74,943` bytes），將 5 張 `widget_preview_*.xml` 依原比例縮至 `200dp` 內；消除 `app/src/main` 全數 12 處 `!!`；將 `QuickNoteWidgetProvider` 遷移至 API 31+ `RemoteCollectionItems` 並刪除 `QuickNoteWidgetService.kt`、Manifest `<service>` 與 `proguard-rules.pro` 過時 `RemoteViewsService` 規則（消除 `runBlocking` 與雙重查詢）。
  - **外觀與待辦強化**：`ThemePreferences`／`PersonalizationSettings` 新增 `dynamicColorEnabled`（預設 `false`，納入 `SyncDocumentMapper` 同步往返），`NotepadTheme` 預設串接並於 `AppSettingsDialog`／`AppNavigation` 暴露 Material You 動態色彩開關與自訂按鍵色覆蓋提示；新增純 JVM `ToDoFilterAndSortLogic.kt`，於 `TaskScreen.kt` 補上膠囊關鍵字搜尋列、標籤篩選晶片、優先級／到期日／建立時間排序切換（皆採 `rememberSaveable`）與無結果一鍵清除篩選。
  - **測試與驗證**：`ThemePreferencesTest` 新增 1 項、新增 `P2ToDoFilterSortAndSyncTest.kt`（3 項）；全專案達 **37 套件、182 項單元測試** 0 失敗、0 Kotlin 編譯警告、0 Lint Error（Lint 警告 `331 → 323`，`.kt` 檔 0 筆，`IconXmlAndPng` 與 `VectorRaster` 歸零）、`compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 依賴與重複資源精簡、`!!` 與 `runBlocking` 歸零、記事小工具改為 `RemoteCollectionItems`、Material You 開關與待辦搜尋／標籤／排序正常運作
  - `./gradlew build compileDebugAndroidTestKotlin`（182 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_56_DayFlowVisualAndUiUpgrade: 全面升級外觀與介面（DayFlow 暖紙設計系統、5 套主題配色、頂部／底部導覽與微動效、記事雙欄網格與核心卡片精修、`ModalBottomSheet` 彈窗，`v1.37.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **設計系統與 5 套主題配色**：新增 `AppColorPalette`（`DAYFLOW_PAPER` 預設、`MORNING_INDIGO`、`MATCHA_FOREST`、`AMBER_DUSK`、`MINIMAL_GRAPHITE`）完整深／淺色 M3 多層表面色（`surfaceContainerLowest`～`surfaceContainerHighest`）、`Shapes.kt`（`AppShapes`／`AppRadii`）與精修 `Type.kt`，納入 `ThemePreferences` 持久化與 `SyncDocumentMapper` 雲端同步往返（舊快照安全回退）。
  - **頂部列、底部導覽與微動效**：`AppNavigation` 升級 DayFlow 暖金圓點品牌徽章、今日國曆／農曆副標、`AnimatedContent` 分頁轉場、膠囊快捷操作群與 `NavigationSuiteDefaults` 統一樣式；`AppSegmentedTabBar`、`DeadlineAlertCard`、`ReminderCard`、`ConfirmDeleteDialog`、`AppEmptyStateCard` 補齊顏色／進度動畫、左側色條與統一圓角層次。
  - **核心頁排版與現代抽屜彈窗**：`NotesScreen` 新增清單／雙欄交錯網格切換（`LazyVerticalStaggeredGrid`＋`NoteGridCard`，本機 `notesGridLayoutFlow` 持久化）；`ScheduleScreen` 升級暖紙漸層摘要卡、動態進度條與時段膠囊卡片；`TaskScreen`／`CalendarScreen` 補齊 `animateItem()` 與選日轉場；`AppSettingsDialog`（含 5 款主題迷你紙卡預覽列）與 `CloudSyncDialog` 升級 M3 `ModalBottomSheet`，`GlobalSearchDialog` 與 `BackupRestoreConfirmDialog` 統一 `24.dp` 圓角與表面層次。
  - **測試與版本**：升版 `1.37.0`（`13700`）；擴充 `ColorContrastUtilsTest`（全 5 套深淺 10 組 100 對 WCAG AA 檢查）、`ThemePreferencesTest`（配色與本機網格持久化）與 `P2ToDoFilterSortAndSyncTest`（配色同步往返）；全專案達 **37 套件、184 項單元測試** 0 失敗、0 Kotlin 編譯警告、0 Lint 錯誤（`.kt` 檔 0 筆警告）、`compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 5 套深淺主題皆達 WCAG AA 對比度，頂部／底部導覽、記事雙欄網格、核心卡片微動效與 `ModalBottomSheet` 彈窗完整運作且向下相容舊資料
  - `./gradlew build compileDebugAndroidTestKotlin`（184 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_57_ToDoDatePickerConfirmButton: 調整待辦截止日期月曆彈窗，須按下「確定」鍵確認套用（`v1.37.1`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 於 `ItemDatePickerComponents.kt` 之 `ToDoDatePickerDialog` 加入 `rememberSaveable` 暫存選取狀態 `pendingDateMillis`；點選日期格、「選今天」或「清除日期」僅更新暫存與頂部日期預覽，底部新增「取消」／「確定」操作列（未選取且原無日期時停用「確定」），並對齊 `24.dp` 圓角與 `surfaceContainerHigh` 底色。
  - `app/build.gradle.kts` 升版 `1.37.1`（`13701`）；完整驗證 `37` 套件 / `184` 項單元測試、0 Kotlin 編譯警告、0 Lint 錯誤（`.kt` 檔 0 筆）與 `compileDebugAndroidTestKotlin`。
- **驗收標準 (Acceptance Criteria):**
  - 點選日期不會誤觸關閉彈窗，按下「確定」才套用選取／清除結果，按「取消」不異動原日期
  - `./gradlew build compileDebugAndroidTestKotlin`（184 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_58_WidgetFixAndCalendarBars: 修復月曆與課表桌面小工具預覽載入失敗、月曆小工具納入提醒並顯示更完整標題，以及 APP 內月曆全事件改為長條狀標記（`v1.38.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **修復小工具預覽（「無法新增小工具。」）**：重寫 `widget_preview_layout_calendar.xml`（`141 → 71` 節點，消除 `TooManyViews` 警告）與 `widget_preview_layout_timetable.xml`（`38` 節點），以純 `@RemoteView` `<LinearLayout>` 取代非法 `<TableLayout>`／`<TableRow>`；新增 `WidgetLayoutRemoteViewsContractTest.kt` 鎖定全專案 20 份 `widget_*.xml` 與 5 份 `*_widget_info.xml` 契約。
  - **月曆桌面小工具納入提醒與雙行完整標題**：擴充 `CalendarEventType.REMINDER`、`CalendarWidgetLogic.resolveMonthGrid`（向下相容 `reminders = emptyList()`）、`CalendarWidgetProvider`（載入 `reminderDao().getAllRemindersOnce()`、玫紅／灰玫膠囊背景與色票、點擊開該日清單）與 `ReminderReceiver`／`ReminderActionReceiver`（觸發／順延／延後連動刷新 `CalendarWidgetUpdater`）；縮減 `widget_calendar.xml` 與 `widget_calendar_day_cell.xml` 邊距、移除前綴圖示並刪除 3 個未用 `ic_widget_cal_event_*.xml`，標籤改為雙行 `8sp` 緊湊行距（`maxLines="2"`）顯示更完整標題。
  - **APP 內月曆全事件長條狀標記**：`CalendarWidgetLogic.resolveDayBarMarkers` 彙整每日待辦、提醒與非回收桶記事；`CalendarScreen.kt` 將原 `4.dp` 圓點（先前遺漏記事）改為日期下方最多 `3` 條圓角長條色帶（`height = 3.dp`，WCAG 對比度 `< 1.8` 時補上高對比細邊框），並統一以本地午夜正規化比對日期。
  - **測試與版本**：`app/build.gradle.kts` 升版 `1.38.0`（`13800`）；新增 `WidgetLayoutRemoteViewsContractTest.kt`（2 項）並擴充 `CalendarWidgetLogicTest.kt`（+2 項，共 11 項）；全專案達 **38 套件、188 項單元測試** 0 失敗、0 Kotlin 編譯警告、0 Lint 錯誤（`TooManyViews = 0`、`UnusedResources = 0`、`.kt` 檔 0 筆警告）與 `compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 月曆與課表桌面小工具預覽與實例皆嚴格遵守 `@RemoteView` 白名單，無「無法新增小工具。」；月曆小工具含提醒並以雙行顯示更完整標題；APP 內月曆以長條狀標記所有記事／待辦／提醒事件
  - `./gradlew build compileDebugAndroidTestKotlin`（188 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_59_TestingAndArchitectureMaintenance: 完成 P2 測試與架構維護（巨型單檔 SRP 拆分、集中化 `UiTestTags` 與無障礙語意、Compose UI `androidTest`、JVM 架構契約與建置警告歸零，`v1.39.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **巨型單檔 SRP 拆分（100% 維持既有套件與公開 API 向下相容）**：將 `TimetableModels.kt`（`1,414` 行）拆分為 `TimetableModels.kt`（`120` 行）、`TimetableLogic.kt`（`777` 行）與 `TimetableCodec.kt`（`524` 行）；將 `CloudSyncManager.kt`（`1,155` 行）8 類實體合併邏輯抽出為 `internal class CloudSyncEntityMerger`（`CloudSyncEntityMerger.kt` `757` 行，`CloudSyncManager.kt` 降至 `455` 行）；將 `NotesScreen.kt`（`1,766` 行）卡片與分類對話框抽出為 `NotesScreenComponents.kt`（`841` 行，`NotesScreen.kt` 降至 `975` 行）。全專案主程式碼不再有超過 `1,400` 行之單檔。
  - **測試標記與無障礙語意**：新增 `UiTestTags.kt`（31 組常數），於 7 個核心畫面／對話框檔補齊 `35` 處 `testTag` 與 `12` 處 TalkBack `semantics`（`stateDescription`、`heading()`、`mergeDescendants`）。
  - **Compose UI 與架構契約測試**：新增 `CoreDialogsComposeUiTest.kt`（3 項）與 `TimetableAndNotesComposeUiTest.kt`（3 項，採 `v2.createComposeRule` 無警告）並新增純 JVM `UiTestTagsContractTest.kt`（3 項）鎖定測試標記掛載與大檔拆分上限；同步修復 `app/build.gradle.kts` `assets.srcDir` 過時警告（改用 `directories.add(...)`）並升版 `1.39.0`（`13900`）。
  - **驗證結果**：全專案達 **39 套件、191 項單元測試** 0 失敗、0 Gradle 與 Kotlin 編譯警告、0 Lint 錯誤（`.kt` 檔 0 筆警告）與 `compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 三大核心模組單檔均拆分至健康上限內且零破壞既有呼叫端；核心 UI 流程補齊 `UiTestTags`、TalkBack 語意與 Compose UI 測試
  - `./gradlew build compileDebugAndroidTestKotlin`（191 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_60_TimetableWidgetSquareGrid: 將課表桌面小工具與預覽升級為完整方格課表（外框＋縱橫格線＋直角方格樣式，`v1.39.1`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 新增 `1dp` 縱橫格線、外框與直角表頭資源（`widget_timetable_grid_vdivider.xml`、`widget_timetable_grid_hdivider.xml`、`widget_timetable_grid_frame_bg.xml`、`widget_timetable_header_fill.xml`、`widget_timetable_today_header_bg.xml`）與淺／深色格線色票，並將 `widget_timetable_cell_bg.xml`（`2dp` 外框）與 `widget_timetable_today_empty_bg.xml` 改為 `0dp` 直角方格。
  - 更新 `widget_timetable.xml`（`<RelativeLayout>` 外框容器，消除額外 `NestedWeights`）、`widget_timetable_week_row.xml`（`showDividers="middle"` 縱向格線對齊表頭，含空白格完整方格）、`widget_preview_layout_timetable.xml` 與 `TimetableWidgetProvider.kt`（整週／今日模式動態切換外框與表頭橫線，相容時間欄折疊、週末開關與霧面透明度）。
  - `app/build.gradle.kts` 升版 `1.39.1`（`13901`）；於 `WidgetLayoutRemoteViewsContractTest.kt` 新增課表方格格線與直角樣式契約測試，全專案達 **39 套件、192 項單元測試** 0 失敗、0 編譯警告、0 Lint 錯誤（Lint 警告 `306 → 305`，`.kt` 檔 0 筆）與 `compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 課表桌面小工具整週模式與選單預覽皆呈現完整外框與對齊縱橫方格，今日清單模式不受外框影響，且符合 `@RemoteView` 白名單
  - `./gradlew build compileDebugAndroidTestKotlin`（192 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_61_TimetableWidgetInAppStyleParity: 將課表桌面小工具與選單預覽完整對齊 APP 內課表樣式（圓角外框、縱橫方格格線、節數／時間淡底與內嵌圓角課程邊框卡，`v1.39.2`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - 更新 `widget_timetable_grid_frame_bg.xml`（`12dp` 圓角＋`1dp` 細框）、`widget_timetable_header_fill.xml`（頂部 `11dp` 圓角）、`widget_timetable_cell_bg.xml`（`6dp` 圓角＋`2dp` 彩色框線）、`widget_timetable_today_empty_bg.xml`（淡主色滿格底），新增 `widget_timetable_cell_surface_bg.xml`（`6dp` 圓角表面底）與 `widget_timetable_period_bg`／`widget_timetable_time_bg`／`widget_timetable_today_col_bg` 淺／深色半透明色票。
  - 更新 `widget_timetable.xml`、`widget_timetable_week_row.xml`、`widget_preview_layout_timetable.xml`、`TimetableWidgetLogic.kt`（`headerDayLabels`、`subtitle` 回退備註）與 `TimetableWidgetProvider.kt`（表頭「節數｜時間｜週一～週五」／週末「一～日」、方格內 `2dp` 留白圓角課程卡隨霧面透明度調節，以及 `SpannableStringBuilder` 粗體主色課名＋較小次要色副標）。
  - `app/build.gradle.kts` 升版 `1.39.2`（`13902`）；更新 `WidgetLayoutRemoteViewsContractTest.kt` 並於 `TimetableWidgetLogicTest.kt` 新增 1 項測試，全專案達 **39 套件、193 項單元測試** 0 失敗、0 Gradle 與 Kotlin 編譯警告、0 Lint 錯誤（`KT_HITS = 0`、`UnusedResources = 0`、`TooManyViews = 0`）與 `compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 課表桌面小工具與選單預覽呈現與 APP 內課表一致之圓角外框、縱橫方格格線、節數／時間／今日底色階層、內嵌圓角課程邊框卡與粗體／次要副標排版，並相容時間欄折疊、週末開關與霧面透明度
  - `./gradlew build compileDebugAndroidTestKotlin`（193 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_62_RebuildTimetableWidgetStaticGrid: 全面重新製作課表桌面小工具（無外框靜態完整格網、純 `1dp` 縱橫分隔線與自適應字級密度，`v1.40.0`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **靜態完整格網架構**：重寫 `widget_timetable.xml`（內建 15 組均分高度靜態列槽 `widget_tt_row_0..14` 與獨立今日清單 `widget_tt_day_list`，共 `40` 節點）、`widget_timetable_week_row.xml`（精簡至僅 `10` 個 View）與 `TimetableWidgetProvider.kt`（`bindStaticWeekGrid`／`bindTodayList` 分離），整週模式不依賴 `ListView`，一屏完整顯示全部節次並隨尺寸自動縮放，保留「整週 ↔ 今日」雙模式切換。
  - **無外框純分隔線與內嵌課程框**：刪除不再需要之 `widget_timetable_grid_frame_bg.xml`、`widget_timetable_header_fill.xml`、`widget_timetable_cell_surface_bg.xml` 與未用底色色票，改以純 `1dp` 縱橫線條分隔欄與列；更新 `widget_timetable_cell_bg.xml`（`1dp` 內嵌 `1.5dp` 課程主題色細圓角框線）與 `widget_preview_layout_timetable.xml`（`47` 節點）。
  - **自適應字級密度與測試**：於 `TimetableWidgetLogic.kt` 新增 `TimetableWidgetGridDensity`／`resolveGridDensity` 依節數（`<= 8`、`9..12`、`13..15`）與天數（5／7 天）自動縮放字級與副標顯示策略並開啟 `includeFontPadding="false"`；升版 `1.40.0`（`14000`），更新 `WidgetLayoutRemoteViewsContractTest.kt` 並擴充 `TimetableWidgetLogicTest.kt`（共 5 項），全專案達 **39 套件、194 項單元測試** 0 失敗、0 Gradle 與 Kotlin 編譯警告、0 Lint 錯誤（`KT_HITS = 0`、`UnusedResources = 0`、`TooManyViews = 0`）與 `compileDebugAndroidTestKotlin` 通過。
- **驗收標準 (Acceptance Criteria):**
  - 課表桌面小工具與預覽呈現無外框純縱橫分隔線之靜態完整格網，一屏顯示所有節次並自動縮放字級，同時完整保留「整週 ↔ 今日」切換、時間欄折疊、週末顯示與霧面透明度
  - `./gradlew build compileDebugAndroidTestKotlin`（194 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

### Task_63_NoteBoldItalicMarkdownFix: 修復記事粗體／斜體切換碰撞、巢狀 Markdown 解析、編輯器即時樣式與全站記事卡片渲染（`v1.40.1`）。
- **狀態 (Status):** COMPLETED (已完成)
- **更新記錄 (Updates):**
  - **CommonMark 游程堆疊解析器**：新增 `NoteMarkdownParser.kt`，完整支援 `*斜體*`、`**粗體**`、`***粗斜體***`、巢狀（`**555*AAA*SSS**`、`*555**AAA**SSS*`）、緊鄰（`**555***AAA*`、`*AAA***555**`）、中文標點包夾、行內程式碼防誤拆與 `## - [ ]` 複合行解析。
  - **智慧粗體／斜體切換與即時編輯樣式**：升級 `NoteEditorLogic.kt`（`toggleBold`、`toggleItalic`、`detectActiveFormats`、智慧 `wrapSelection` 與相鄰／巢狀拆分合併防碰撞），於 `NoteMarkdownPreview.kt` 實作無損 1:1 `MarkdownVisualTransformation` 與 `buildNotePreviewAnnotatedString`，並套用至 `NoteEditorScreen.kt`（即時編輯樣式、工具列格式高亮與核取清單卡片）、`NotesScreenComponents.kt`（列表／雙欄網格／回收桶卡片）、`CalendarScreen.kt`、`NotesScreen.kt`（草稿橫幅）、`GlobalSearchLogic.kt`、`NoteChecklistLogic.kt` 與 `QuickNoteWidgetLogic.kt`。
  - **測試與建置驗證**：`app/build.gradle.kts` 升版至 `1.40.1`（`14001`）；於 `NoteEditorLogicTest.kt` 新增 3 項測試（共 6 項），全專案達 **39 套件、197 項單元測試** 0 失敗、0 Kotlin 編譯警告、0 Lint 錯誤（`KT_HITS = 0`、`UnusedResources = 0`）、`compileDebugAndroidTestKotlin` 通過並完成 Release APK 對齊與簽章。
- **驗收標準 (Acceptance Criteria):**
  - 編輯器點選粗體／斜體可正確開關、疊加粗斜體、拆分合併與游標移出，且輸入當下即時呈現粗體／斜體樣式並淡化星號標記
  - 預覽卡片、記事列表／網格／回收桶卡片、月曆記事、全域搜尋與記事小工具皆正確渲染或清理 Markdown 粗體／斜體／核取／標題，不再暴露原始 `**`／`*`／`##` 符號
  - `./gradlew build compileDebugAndroidTestKotlin`（197 項測試）、Lint 檢查、Release APK 對齊簽署驗證通過並同步更新文件推送至 GitHub

---

## 專案規範索引 (Guidelines Reference)

本專案之完整規範請參閱根目錄 [`AGENTS.md`](../AGENTS.md)：
- **一、程式碼管理規範**：單一職責、DRY 共用封裝、繁體中文註解、具語意命名、相依性保護、測試驗證、每次修改必上傳 GitHub。
- **二、操作規範**：主要功能易找、明顯新增按鈕、刪除前二次確認、儲存成功即時提示、錯誤清楚提示、統一底部導覽、減少點擊步驟。
- **三、功能操作規範**：涵蓋記事管理、待辦事項、分類搜尋、提醒通知、個人化設定與防重色、Google 雲端硬碟雙向資料同步、Android 12（API 31）以上系統相容性。
- **四、功能異動與變更管理規範**：1. 確認修改目的 → 2. 確認是否影響其他功能 → 3. 更新相關程式碼 → 4. 執行必要測試 → 5. 更新專案規格書及版本紀錄並推送 GitHub。
