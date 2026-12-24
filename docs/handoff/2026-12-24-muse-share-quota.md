# 交接：Muse 額度，分享一行字或手動輸入（2026-12-24）

**已驗證** = 跑過測試或讀過原始碼；**推測** = 還沒在手機上證實。

## 做了什麼
- 分享選單多一個「Muse 用量」。把 Muse 回的那一行分享過來就會存，跳出「已更新，剩 47%」。
- 同一個小視窗可以貼上、手動輸入、複製要問 Muse 的話、打開 Muse。
- 第一次存的時候自動建立 Muse 帳號，不用登入。目前在看別家時不會切走。
- 首頁那張 Muse 卡分三種：還沒設定、更新數字、額度重置後沒有數字。加了 Muse 但正在看別家時不顯示。
- 帳號頁的「重新登入」在 Muse 這張變成「更新數字」。
- 為什麼這樣設計：`docs/adr/0007-muse-self-reported-quota.md`。

## 檔案
- Muse 自己的：`domain/muse/`、`providers/muse/`、`ui/muse/`、`app/RoomMuseAccountStore.kt`、`ui/home/MuseEntryCard.kt`、`ui/home/MuseCardMode.kt`、`ic_brand_muse.xml`（自己畫的 M，不是官方商標）。
- 共用的：
  - `RefreshCoordinator`：多一種結果 `NoNewData`。
  - `QuotaFreshnessLimits`、`CurrentQuotaStateFactory`、`DataFreshness`、`AccountListRepository`：過期門檻可以各家自己訂，預設值沒變。
  - `ProviderRegistry`：Muse 的登記和 `SelfReport`。
  - 總覽小工具：標題時間和「該不該補抓」不看 Muse；提醒只用 2 小時內的數字。
  - `AccountScreen`：回到帳號頁會重讀一次。

## 行為細節
- 同一筆或比較舊的分享不收，會講原因。手動輸入一定蓋掉上一筆，填錯重填就好。
- 重置時間會先幫忙填好，手動更新時只要打百分比。
- 26 小時沒更新標「可能過期」，不會變「已過期」。重置時間一到，數字就消失，等下一次回報。
- 按重新整理不會有新的 Muse 數字，也不會跳失敗。

## 還沒做
- 全自動回報、讀通知：這版不做，主程式也不能宣告通知監聽。
- 「還原上一筆」：沒做，手動重填就能蓋掉。

## 實機要看的
- [ ] 首頁點 Muse 卡 → 「複製要問 Muse 的話」→ 貼給 Muse → 它有沒有照格式只回一行（**推測**會）
- [ ] 長按那行字 → 分享 → 選單裡找得到「Muse 用量」→ 跳出「已更新，剩 N%」
- [ ] 手動輸入一次：已用 60、日期、時間 → 顯示剩 40%
- [ ] 鍵盤跳出來時，「儲存」按鈕滑得到
- [ ] 總覽小工具有 Muse 那一列，右上角時間沒有被它拖舊
