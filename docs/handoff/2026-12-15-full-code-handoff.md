# 完整程式交接包（2026-12-15，main 在 PR #11 合併之後）

這份是「冷啟動」用的總交接：新的討論串、或 Claude Duet，沒有任何前情提要，也能從這裡接手。
各次改動的細節還是寫在同資料夾的單篇交接檔，這裡只做總覽、把散在各處的待辦和實機檢查收在一起。

> 寫法約定：**已驗證** = 這次真的看過程式碼、跑過指令或查過 GitHub；**推測** = 根據程式或文件推論，沒實際跑過。

---

## 0. 先看這裡（接手的人五分鐘版）

| 項目 | 內容 |
| --- | --- |
| 這是什麼 | 手機上一眼看清楚各家 AI 額度的 Android app，另外有一隻（兩隻）會跑跳的「額度貓」 |
| 正式紀錄 | `erwin0528/CodexMeter`（唯一）。上游是 `KyoMio/CodexMeter`（MIT 授權，作者標示要保留） |
| 套件名稱（package name） | `com.kmnexus.codexmeter`（debug 版多 `.debug`） |
| 最低版本 | Android 12（minSdk 31），目標 targetSdk 36 |
| 目前版本 | 最後一個發佈的版本是 v0.9.8；PR #11 合併後的自動發版正在跑（已驗證，2026-12-14 23:00 UTC 查的） |
| 改程式的規矩 | 一律開 branch + PR，阿蝕自己 merge，**不准直接推 main** |
| 阿蝕實際在用的 AI | Claude、Gemini（其他 provider 是上游帶來的，程式還在，沒在用） |

接手第一步：
1. 讀這份。
2. 讀 repo 根目錄的 `AGENTS.md`（上游寫的代理人守則，裡面的「不准做」清單很重要）、`RULES.md`。
3. 要動哪一塊，再去讀 `docs/ARCHITECTURE.md`、`docs/SPEC.md` 對應章節。

---

## 1. 專案歷史（為什麼程式長這樣）

- 2026-11 以前：上游 KyoMio 做的 CodexMeter，原本只看 Codex，後來擴到 12 家 AI。
- 2026-11-18 起：阿蝕 fork 過來，改成台灣繁中、加小工具改版、Gemini 額度（Gemini 是阿蝕自己加的，上游沒有這家的這種做法）。
- 2026-11-27：合併上游（上游 0.3.0 → 我們發 0.4.0）。
- 2026-12-21：再合上游到 0.3.2（PR #13），細節見 `2026-12-21-muse-alignment.md`。
- 2026-11-27 ～ 12-05：阿蝕直接推 main，加了一大堆額度貓功能（陽台、雙貓、商店、紀念品、四季…）。
- 2026-12-06 起：改成 branch + PR 流程。PR 列表：

| PR | 狀態 | 內容 | 單篇交接檔 |
| --- | --- | --- | --- |
| #1 | 已合併 | 胖胖貓畫風、貓動畫掉幀修正、PR 自動檢查 | `2026-12-06-chubby-cat.md` |
| #2 | 已合併（12-15） | 換串流程 ADR（合併上游時改號為 0006，見 `docs/adr/`） | — |
| #3～#7 | 已合併 | 介面美化：重置倒數、桌面捷徑、Vico 長條圖、官方狀態提醒、Android 16 進度條通知、波浪用量條、彩紙、骨架閃光 | `2026-12-14-ui-polish.md` |
| #8 | 已合併 | 上面那批的交接檔＋`THIRD_PARTY_NOTICES.md` | 同上 |
| #9 | 已合併 | Gemini 額度抓取修復（Google 2026-12 改版） | `2026-12-14-gemini-usage-fix.md` |
| #10 | 已合併 | 黑貓備用姿勢、換姿勢淡化、小魚和羽毛玩具 | `2026-12-15-cat-alt-poses-toys.md` |
| #11 | 已合併 | #10 漏掉的 detekt 修正（`PlayToy.kt` 檔名） | 同上 |

PR #10 合併時 detekt 還沒過，所以那次自動發版失敗（已驗證），PR #11 補好。**教訓：PR 的檢查打勾（綠色）之後再 merge。**

---

## 2. 架構總覽

整個 app 是**單一模組**（single module，全部程式在 `app/` 底下），沒有用 Hilt 這類自動注入框架，而是手寫一個 `AppContainer`（依賴容器，dependency container）把所有東西接起來。

程式在 `app/src/main/java/com/kmnexus/codexmeter/`，分層如下（數字是 2026-12-15 的檔案數，已驗證）：

| 資料夾 | 檔案數 | 負責什麼 |
| --- | --- | --- |
| `app/` | 20 | `AppContainer`（接線總表）、App 更新下載安裝、桌面捷徑、啟動維護 |
| `core/` | 4 | 共用小工具：網路（`ProviderHttpClient`）、多語系、同步鎖 |
| `domain/` | 47 | 純邏輯，不碰 Android：額度模型、刷新規則、主題、**貓的所有規則**（`domain/cat/`） |
| `data/` | 33 | 存資料：Room 資料庫（歷史紀錄）、DataStore（設定）、加密的登入資料、狀態頁讀取 |
| `providers/` | 95 | **每家 AI 一個資料夾**，見第 3 節 |
| `refresh/` | 6 | 背景刷新：`RefreshCoordinator`、WorkManager 的 `QuotaRefreshWorker` |
| `notification/` | 11 | 常駐通知、額度警示、更新通知 |
| `widget/` | 23 | 桌面小工具（用 Jetpack Glance 做） |
| `update/` | 4 | 定期檢查 GitHub 有沒有新版 |
| `ui/` | 84 | 畫面（Jetpack Compose）：首頁 `home/`、帳號 `account/`、設定 `settings/`、登入 `auth/` |

單元測試在 `app/src/test/`（197 個檔案）。

### 資料怎麼流（一次刷新）

1. WorkManager（Android 的背景排程工具）大約每 15 分鐘叫醒 `QuotaRefreshWorker`；或使用者在首頁下拉刷新。
2. `RefreshCoordinator` 對每個帳號呼叫 `CompositeRefreshProvider`。
3. `CompositeRefreshProvider` 照帳號的 provider id 找到那家的 `XxxRefreshProvider`，呼叫它的 `refresh()`。
4. 那家的程式自己去官方 API 拿資料，轉成共用的 `QuotaSnapshot`（額度快照）回傳；失敗就回傳 `QuotaError`。
5. 快照存進 Room，接著首頁、小工具、通知都從同一份「目前額度狀態」讀，不各自重算。

### 登入資料怎麼存（安全）

- 各家的 token、cookie 用 Android Keystore（手機硬體保護的金鑰庫）產生的金鑰，以 AES-GCM 加密後存在 app 私有資料夾（`data/secure/FileSecureSessionStore.kt`）。
- 規矩：token、cookie、完整 API 回應**不准**寫進 repo、log、對話、診斷資訊。上游的 `AGENTS.md` 也有同樣規定。

---

## 3. 可插拔的 provider（各家 AI 模組）

### 一家 AI 由哪些東西組成

以 Claude 為例，`providers/claude/` 底下：

| 檔案 | 作用 |
| --- | --- |
| `ClaudeRefreshProvider.kt` | 對外的唯一入口：`refresh(帳號) → 成功快照 / 失敗原因` |
| `network/ClaudeUsageClient.kt` | 打官方 API（Claude 用 `api.anthropic.com/api/oauth/usage`） |
| `dto/` | DTO（Data Transfer Object，官方回傳的原始格式），只在這家內部用 |
| `mapper/` | 把 DTO 轉成共用的 `QuotaSnapshot` |
| `session/` | 這家要存的登入資料長什麼樣 |
| `auth/ClaudeSessionImporter.kt` | 登入完成後把登入資料存起來 |

### 「一家壞掉不拖垮全部」目前做到哪（已驗證）

- `CompositeRefreshProvider`：找不到某家的程式時，只回傳那個帳號「要重新登入」，不會當掉。
- 每家的錯誤都轉成 `QuotaError`，只顯示在那張卡片上（例如 Gemini 改版時只有 Gemini 卡片顯示 `error_provider_changed`）。

### 跟「可插拔」原則還有落差的地方（已驗證，還沒改）

新增或移除一家 AI，目前**不只動那家的資料夾**，還要改這些共用檔案：

1. `providers/ProviderRegistry.kt`：登記 id、顯示名稱、圖示、登入方式、狀態頁網址。
2. `app/AppContainer.kt`：建立那家的 RefreshProvider 和 SessionImporter，放進兩張對照表（`providers = mapOf(...)`、`importers = mapOf(...)`）。
3. `ui/navigation/CodexMeterNavHost.kt`：用 WebView 登入的那幾家，登入網址寫在這裡（例如 `"gemini" -> WebViewAuthConfig.Cookie(...)`）。
4. 字串（`res/values*/strings.xml`）、品牌圖示（`res/drawable/ic_brand_*`）。

另外有幾處是「寫死 Gemini」的特例（推測不會壞，只是不夠通用）：
- `refresh/QuotaRefreshWorker.kt`：Gemini 多帳號錯開送出（`DEFAULT_STAGGERED_PROVIDER_IDS`）。
- `widget/overview/OverviewRow.kt`：小工具底部的「Gemini 合計」。
- `ui/account/AccountViewModel.kt`：模型分組名稱。

另一個要注意的（推測）：`ProviderRegistry.configFor()` 用 `first`，找不到 id 會丟例外。目前只在「新增帳號」流程用到，所以平常不會觸發；但如果將來**刪掉某家的登記、手機裡卻還有那家的帳號**，要先檢查這幾個呼叫點。依專案原則，停用的 provider 程式碼先保留，不刪。

「零個 AI 也能正常開」：程式上沒有看到會因為沒帳號而當掉的地方，首頁會顯示新增帳號（推測，沒在乾淨手機上實測）。

### Gemini 特別說明（阿蝕自己加的）

- 用 WebView 登入 Google，取出 `gemini.google.com` 的整組 Cookie（加密存起來），再打 Gemini 網頁的用量查詢。
- Google 會偷偷改格式。壞掉時先對照 steipete/CodexBar 的 `Sources/CodexBarCore/Resources/Plugins/gemini-web.ts` 和 `docs/gemini.md`（MIT 授權），2026-12 那次就是照這個修的（PR #9）。
- Cookie 會輪替：回應裡的 Set-Cookie 會寫回去（有防同時寫入撞車的鎖）。

### 官方狀態頁

`ProviderConfig.statusPageUrl`：目前只有 Claude 有填（`status.claude.com`）。其他家要加之前先確認網址回傳的是 Atlassian Statuspage 格式（有 `status.indicator`）。

---

## 4. 額度貓（佔了一大半的畫面程式）

### 規則和畫法分開放

- **規則**（純計算、有單元測試）：`domain/cat/`
  - `FreeRoam` / `PerchRoam`：貓在畫面裡亂跑、跳上卡片上緣
  - `CatPlay`：搖手機、毛線球、鬼抓人、一起呼嚕
  - `PlayToys`：毛線球、小魚、羽毛（羽毛會飄）
  - `PairPlay` / `CatBond`：兩隻貓的感情三階段（剛同居 → 默契搭檔 → 最佳拍檔）
  - `CatMemory`：本機記憶（只進不退、零懲罰，不上傳）
  - `CatShop`：陽台小舖，用虛擬「小魚乾」買擺飾（沒有真錢、沒有廣告）
  - `CatProgress`：8 枚紀念品
  - `CatQuotaEvents`：從刷新結果找值得貓開心的事
  - `Season`：台灣四季
  - `CatHeadMood`：小工具、通知用的靜態貓頭表情
- **畫法**：`ui/home/`（`StyledCat`、`SpriteCatArt`、`RoundCatArt`、`CatWalker`、`RoamingCats`、`BalconyScene`、`PoseBlend`、`PlayToyViews`…）

### 四種畫風（`domain/theme/CatStyle.kt`，全部保留）

| 畫風 | 存值 | 怎麼畫 |
| --- | --- | --- |
| 麻糬圓貓（預設） | `round` | 程式用 Canvas 畫 |
| 流線貓 | `sleek` | 套圖，1 列 13 格 |
| 胖胖貓 | `chubby` | 套圖，1 列 12 格；深色模式黑貓 18 格（多 6 個備用姿勢） |
| Q 版直立 | `classic` | 站在陽台，不跑 |

舊值 `ink`（試做過的水墨貓）會自動換成流線貓。

### 美術素材和工具

- 原始圖：`art/gemini/`（說明在 `art/gemini/README.md`）
- 切圖工具：`tools/cutsprites.py`（流線貓、陽台擺飾）、`tools/cutchubby.py`（胖胖貓）
- App 實際用的圖：`app/src/main/res/drawable-nodpi/*.webp`
- 重切指令寫在 `art/gemini/README.md`，用 `python3 -I` 跑。

### 效能設定

- 設定 → 貓咪特效有四段：全開 `full`、輕量 `light`、靜止 `static`、隱藏 `hidden`。
- 動畫一律用 `graphicsLayer` 的位移，不用 `Modifier.offset`（offset 會讓整頁重畫，PR #1 修過的掉幀問題）。
- App 退到背景就停止所有散步迴圈。

---

## 5. 其他畫面功能

- **首頁**：帳號比較列、額度池（同一家多帳號合計）、額度卡（倒數、小圓環、波浪用量條、重置彩紙）、用量趨勢圖（點開是 Vico 每小時長條圖）、12 週熱力圖、週預測與用量節奏、官方狀態提醒。
- **帳號頁**：新增／刪除帳號、各帳號警示開關、每週浪費排行、亂跑的貓和玩具。
- **設定頁**：六種配色（含動態取色、OLED 純黑）、貓咪畫風、特效等級、刷新間隔、電池最佳化白名單捷徑、通知、檢查更新、貓家族、陽台小舖、紀念品。
- **桌面小工具**：單帳號小工具＋總覽小工具（有 2x2 精簡版、貓頭、點一下餵食）。
- **通知**：常駐狀態通知（Android 16 上是進度條樣式）、額度警示、要重新登入提醒。
- **桌面捷徑**：長按 App 圖示有「新增帳號」「看全部帳號」。

---

## 6. 建置、發版、App 內更新

### 流程圖（文字版）

```
開 branch → 推上去 → 開 PR
   → PR check 自動跑：detekt（程式風格檢查）＋單元測試＋lint（Android 相容性檢查）＋貓截圖
   → 全部綠色 → 阿蝕 merge
   → main 有新 commit → Release 自動跑：
        再跑一次 detekt＋測試＋lint（沒過就不發版）
        → 版本號 patch +1（commit 訊息有 #minor 就跳次版號）
        → 用 GitHub Secrets 裡的金鑰簽章 → 發 GitHub Release（附 APK）
   → 手機上的 App 定期查 GitHub Releases → 有新版就通知 → 下載後用 PackageInstaller 安裝
```

- 只改 `docs/**` 或 `*.md` 不會發版（這份交接檔合併後也不會發版）。
- 設定檔：`.github/workflows/pr-check.yml`、`.github/workflows/release.yml`。
- App 檢查更新的對象：build 時由 GitHub Actions 自動帶入 `GITHUB_REPOSITORY`，所以在阿蝕的 repo 上 build 的 App 只會看阿蝕的 Releases（`app/build.gradle.kts`，`UPDATE_REPOSITORY`）。

### 簽章（最重要，不能出錯）

- release 簽章金鑰（keystore）**只放在 GitHub Secrets**，不在 repo 裡。
- 換金鑰 = 手機上的舊版認不得新版的簽名 = 不能直接更新，只能移除重裝（設定、貓的記憶都會不見）。
- **動到 `release.yml` 的簽章步驟、`app/build.gradle.kts` 的 `signingConfigs` 之前，一定先停下來問阿蝕。**

### 版本與套件（已驗證，`gradle/libs.versions.toml`）

- Kotlin 2.3.21、AGP 9.2.1、Compose BOM 2026.05.01、Room 2.8.4、Glance 1.1.1
- 固定在舊版的：Vico 3.2.3、Konfetti 2.0.5（新版需要 Kotlin 2.4）
- material3 的 Expressive 元件（例如波浪進度條）在這版 BOM 還是 internal，不能直接用，波浪條是自己畫的。

### 雲端沙盒的限制

- Claude 的雲端沙盒**不能編譯 Android**（`dl.google.com` 被擋），所以**PR 的 CI 是唯一的完整建置檢查**。
- 沙盒裡可以做的局部檢查：
  - detekt：從 GitHub Releases 下載 `detekt-cli-1.23.8-all.jar`，配 `config/detekt/` 的設定和 baseline 跑。
  - 單一檔案的純邏輯：用 GitHub Releases 的 kotlinc ＋ Maven Central 的 kotlinx-serialization jar 編譯測試。

### CI 常踩的雷

- **detekt baseline 綁整個函式簽名**：改到 `CodexMeterNavHost`、`HomeScreen`、`HomeRoute`、`AppContainer`、`MotionQuotaRail` 的參數或在它們前面加註解，CI 會一次冒出一堆舊問題。要傳新資料用 CompositionLocal；要加 `@OptIn` 用檔案層級 `@file:OptIn`。
- detekt `ReturnCount`：一個函式最多 2 個 `return`。
- detekt `MatchingDeclarationName`：檔案裡只有一個頂層 class 時，檔名要跟 class 同名（PR #11 就是這個）。
- 新的 Compose 元件檔案開頭加 `@file:Suppress("FunctionNaming")`。
- Maven Central 偶爾回 429（太多請求）：暫時的，重跑失敗的 job 就好。

---

## 7. 待辦總表（收集自各篇交接檔）

### 程式待辦（沒人做）

| # | 項目 | 出處 | 備註 |
| --- | --- | --- | --- |
| 1 | 首頁趨勢卡「長大」成全螢幕詳情（shared element transition） | ui-polish | 交給 Claude Duet；不要改 `HomeScreen` 參數 |
| 2 | Rive 向量貓動畫 | ui-polish | 要先有 `.riv` 美術檔，程式是最後一步 |
| 3 | 小工具挑選畫面的即時預覽（generated previews） | ui-polish | 要升 Glance 到 1.2 系列（推測），升完跑小工具截圖測試 |
| 4 | 其他家的官方狀態頁網址 | ui-polish | 先確認 Atlassian 格式 |
| 5 | debug 版「試放彩紙」按鈕 | ui-polish | 只在 debug 版 |
| 6 | Gemini 方案名稱 PLUS 對應不到 | gemini-fix | 目前不顯示方案名稱，不會壞 |
| 7 | Gemini 多個 Google 帳號（/u/1、/u/2） | gemini-fix | 重新登入還是要登入時再做 |
| 8 | 陽台擺飾互動（點貓抓柱讓貓去抓…） | cat-alt-poses | 點子 |
| 9 | 讓新增一家 AI 只動那家資料夾 | 本篇第 3 節 | 要動 `AppContainer`，小心 detekt baseline；建議先問阿蝕要不要做 |
| 10 | ~~合併上游 KyoMio~~ | 本篇第 1 節 | 12-21 已合到 0.3.2（PR #13）；上游是公開 repo，雲端沙盒可匿名 clone |

### 文件待辦

- （已完成）PR #2 換串流程 ADR 12-15 已合併，現為 ADR 0006。

### 實機要看的（S23 Ultra，阿蝕）

把各篇的檢查收在一起，看完可以在這裡打勾：

- [ ] 貓動畫順不順：開發人員選項 → GPU 呈現模式分析（Profile HWUI rendering）→ 在螢幕上顯示為長條圖，看綠線以上的長條多不多
- [ ] 首頁額度卡：倒數文字、小圓環、波浪用量條（淺色、深色都看）
- [ ] 長按桌面圖示：兩個捷徑會不會開到對的頁面
- [ ] 返回手勢：從螢幕邊緣往內滑有沒有返回預覽
- [ ] 趨勢卡點開：每小時長條圖
- [ ] 狀態通知（設定裡打開）：Android 16 上是不是進度條
- [ ] Gemini 卡片：PR #9 之後有沒有正常抓到額度
- [ ] 深色模式胖胖貓：停下來會不會偶爾換成另一組姿勢、換姿勢有沒有比較不跳
- [ ] 帳號頁三樣玩具（毛線球、小魚、羽毛）會不會擋到按鈕
- [ ] PR #11 那次自動發版成功後，手機有沒有收到更新通知、能不能直接更新（不用移除重裝）

---

## 8. 給接手的 Claude 的工作守則（濃縮）

- 用台灣繁中跟阿蝕講話；阿蝕是新手，技術詞附英文原文；步驟附驗證方法，分「已驗證／推測」。
- 程式碼註解用繁體中文，App 介面字串用台灣繁中（`values-zh-rTW`）。
- 改 repo：branch + PR，不推 main；PR 檢查變綠再請阿蝕 merge。
- 新增／移除／替換一家 AI，不准動到其他家的程式；停用的程式先留著。
- token、cookie、keystore 不准進 repo、log、對話。
- 動簽章設定前先問。
- 對話變長就提醒阿蝕換串：寫交接檔（放 `docs/handoff/`，用 PR）→ merge → 結束舊串 → 新串先讀最新交接檔。
