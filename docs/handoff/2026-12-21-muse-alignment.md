# 交接：跟 Muse 交接包對齊＋合併上游（2026-12-21）

接手前先讀 `2026-12-15-full-code-handoff.md`（總交接），這篇只寫 12-21 這輪改了什麼、還有什麼等阿蝕決定。

寫法約定：**已驗證** = 看過程式、跑過指令或 CI；**推測** = 沒實際跑過。

## 背景

Muse（阿蝕在用的另一個 AI）在 12-15～12-17 做過一包 CodexMeter 交接包（ZIP，155 檔、40 MB：新貓 72 張幀、31 種 skin 目錄、PR A～H 的 patch 草案、Muse 額度欄位草案）。
這輪做法：Muse 只看和挑問題，Claude 比對 repo、寫程式、自己驗證。阿蝕 12-21 拍板：**先合上游、再修可信度，新貓／步態／skin 擴充凍結**。

## 這輪進 main 的東西

| PR | 內容 | 驗證 |
| --- | --- | --- |
| #13 | 合併上游 KyoMio 0.3.2（11-27 之後 31 個 commit） | CI 全綠（已驗證）、Muse 校驗編譯修正 diff 對齊 |
| #14 | 未知的 AI 不讓 app 當掉（`configOrNull`）＋ CI 截圖沒產出就失敗 | CI 結果見 PR、Muse 校驗對齊 |

### 合上游的重點（#13）
- 上游改了：常駐通知換帳號競態（CM-10）、Cloudflare 挑戰處理、debug 版測試資料注入、架構守門測試擴充、ADR 0001～0005、刪大量英文註解
- 衝突處理：保留阿蝕版繁中註解與功能；`ProviderHttpClient` 兩邊欄位都留；WebView 保留較嚴的 `MIXED_CONTENT_NEVER_ALLOW`
- **沒採用上游 `.github/workflows/ci.yml`**：它拿上游 golden 圖比對我們的畫面，一定失敗。沿用 `pr-check.yml`
- ADR 撞號：上游 0001～0005 保留，阿蝕版換串流程改成 `0006`
- 合完 CI 抓到三處要跟上上游的介面：`GeminiSessionImporter` 改回傳 `ValidatedSessionImport`（存檔移到 `SessionLoginUseCase` 共用鎖裡，鎖內會再確認帳號沒被刪，已驗證）、`AccountCards` import、`pinGoldenEnvironment` 參數
- 以後再合上游：上游公開，沙盒用 `GIT_LFS_SKIP_SMUDGE=1 git clone` 匿名就讀得到

### 本機能做的檢查（已驗證可用）
- detekt：GitHub Releases 的 `detekt-cli-1.23.8-all.jar` ＋ `config/detekt/` 設定和 baseline，輸入 `app/src/main/java,app/src/test/java`
- `ArchitectureGuardrailsTest`：純 JVM，用 kotlinc ＋ junit 4.13.2 單獨編譯執行（在 `app/` 目錄下跑）

## Muse 交接包跟 repo 對不上的地方（Muse 已承認並修正說法）

1. PR A 片段照貼編譯不過 → 這輪照 repo 重寫
2. PR B（玩具改 graphicsLayer）前提不成立：玩具本來就是 lambda 版 offset → Muse 撤回，不做
3. PR D 的 `DataFreshness.kt` 跟 repo 現有檔撞名 → 要做也只能擴充現有檔
4. Muse 額度欄位跟「只准官方用量 API」與 `AGENTS.md` 衝突 → 見下方待決定
5. `ManualEntry` authKind 會動到別家共用程式 → Muse 改建議「獨立手動卡片」
6. 「換格不淡化」只限走路幀之間，PR #10 的姿勢淡化保留
7. 新貓圖要照舊拼成橫向套圖、走既有切圖工具，不改一格一檔
8. 「先上 round、classic」原意是把 skin 毛色套到這兩種 Canvas 畫風，不是新增畫風
9. 「優化四項」Muse 自己也還原不出原文

## 12-22 決定（阿蝕交給 Claude 拍板）

1. ~~**Muse 額度欄位：不做。**~~（**12-22 已被阿蝕推翻**：要做 Muse 測試版獨立卡片，另一串接手） 手動抄的數字不是官方用量 API，違反專案「額度只准官方 API」和 `AGENTS.md`；而且手動數字沒人更新就會變舊，正好是這輪在修的可信度問題。等 Muse 開放官方用量 API 再當成一家正式 provider 加進來（只動它自己的資料夾）。Muse 交接包裡的 muse-provider 草案不進 repo。
2. **資料新鮮度：維持一條線（超過 2 小時變灰），不分四級。** 現在首頁、帳號頁、小工具都用同一個 `DataFreshness`，行為一致；多一個「AGING」只是多一種灰階，沒有幫助判斷。要重開這題的條件：實際用起來發現 2 小時太寬或太嚴。
3. **「優化四項」：原文已找不回，改以 Muse 的 P0 五項為準。** 現況：
   - configFor 安全退路：PR #14 已做（已驗證）
   - PR 檢查沒綠不准 merge：`pr-check.yml`＋`release.yml` 都會擋（已驗證）
   - 解析器契約測試：Claude、Gemini 都有 mapping 測試（`ClaudeUsageMappingTest`、`GeminiUsageMappingTest`，已驗證存在）
   - 數字新鮮度標示：現有 `DataFreshness`，見第 2 點
   - 實機清單清零：要阿蝕在手機上做，見總交接第 7 節＋本篇最後

~~新貓／步態／skin 繼續凍結。~~（**12-22 已被阿蝕推翻**：貓咪改為最優先，另一串接手）

## 程式待辦（新增）
- ~~未知 AI 點新增／重新登入時沒反應、沒提示~~（PR #17）
- ~~CI 截圖只拍麻糬圓貓~~（寫錯了：流線貓、胖胖貓本來就有拍。真正的洞見 `2026-12-22-cats-and-muse-entry.md`）

## 實機要看的（新增）
- [x] 合上游後的新版：Gemini 正常（12-22 阿蝕實機回報）
- [ ] 常駐通知：切換帳號後通知有沒有跟著換
