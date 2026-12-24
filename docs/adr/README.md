# 架構決策紀錄（ADR）

ADR 是 Architecture Decision Record 的縮寫，意思是「架構決策紀錄」：
把一個重要決定「為什麼這樣做、還考慮過什麼、帶來什麼影響」寫下來，
以後的人（包括新開的 Claude 討論串）不用再問一次，直接讀就知道。

## 規則

- 檔名：`NNNN-短名稱.md`，編號依序往上加，不重複使用。
- 0001～0005 是上游 KyoMio 寫的（簡體中文，保留原文）；0006 起是阿蝕版自己加的。
- 狀態（Status）：`提議中`（Proposed）→ `已採用`（Accepted）→ 之後若被取代，改成 `已被 NNNN 取代`（Superseded）。
- 已採用的 ADR 不直接改內容；決定變了就寫一條新的，舊的標「已被取代」。

## 目錄

| 編號 | 標題 | 狀態 | 來源 |
|------|------|------|------|
| [0001](0001-minimal-android-stack-and-single-module.md) | 极简技术栈与单模块 Gradle | 已生效 | 上游 |
| [0002](0002-async-writeback-and-notification-target-serialization.md) | 异步写回版本守卫与通知目标串行化 | 已生效 | 上游 |
| [0003](0003-antigravity-cloudcode-pa-and-proto3-quota-semantics.md) | Antigravity Cloud Code PA 与 proto3 额度语义 | 已生效 | 上游 |
| [0004](0004-provider-auth-and-token-rotation-tradeoffs.md) | Provider 认证与令牌轮换约束 | 已生效 | 上游 |
| [0005](0005-widget-glance-rendering-and-size-breakpoints.md) | Glance 微件渲染与尺寸断点 | 已生效 | 上游 |
| [0006](0006-thread-handoff-flow.md) | 討論串太長時的交接與換串流程（原編號 0001，合併上游時改號） | 已採用 | 阿蝕版 |
| [0007](0007-muse-self-reported-quota.md) | Muse 的額度由使用者回報，app 不連線 | 已採用 | 阿蝕版 |
