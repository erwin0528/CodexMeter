# 交接：Gemini 額度抓取修復（2026-12-14）

## 問題
Gemini 卡片顯示 `Gemini usage fetch failed: error_provider_changed`，但 gemini.google.com/usage 頁面本身正常。

## 原因（已對照 CodexBar 確認，非實機抓包）
Google 在 2026-12 改了 `UsagePageQuery`：
- persisted query 簽章（signature）換成 `2/5lDNmBrHIZkSoin7wYb4bP/STTnKMgWgTsrorauoKeg=`
- 變數多了 `"includeUsageLimits":true`
- 額度資料搬到 `viewer.if_can_see_usage_limits.rpcs.getUsageInfo`，回應可能拆成多段（@defer）

舊程式只認 `viewer.rpcs.getUsageInfo`，對不上就回報「網頁格式變了」。

## 改了什麼
- `GeminiUsageClient`：換新簽章與變數。
- `GeminiUsageDecoder`：先找新位置、再找舊位置；每段回應都找；null + 錯誤碼 7／16 當成要重新登入。
- 新增對應單元測試。

## 還沒處理 / 待觀察
- 方案名稱：Google 頁面顯示 PLUS，但 app 只認 `TIER1` = Google AI Pro。PLUS 對應的代碼未知，目前不顯示方案名稱（不會壞）。
- 多個 Google 帳號（/u/1、/u/2…）切換：CodexBar 有逐一嘗試，我們沒做。若重新登入仍顯示要登入，再考慮。
- 參考來源：steipete/CodexBar `Sources/CodexBarCore/Resources/Plugins/gemini-web.ts`、`docs/gemini.md`（MIT）。
