# 第三方開源元件（Third-party notices）

阿蝕版另外加進來的開源套件，依授權要求保留原作者與授權資訊。
（上游 KyoMio/CodexMeter 原本就有的套件不另列。）

| 套件 | 版本 | 用在哪裡 | 授權 | 原始碼 |
| --- | --- | --- | --- | --- |
| Vico | 3.2.3 | 趨勢詳情的每小時長條圖（PR #4） | Apache-2.0 | https://github.com/patrykandpatrick/vico |
| Konfetti（Dion Segijn） | 2.0.5 | 額度重置時的彩紙（PR #7） | ISC | https://github.com/DanielMartinus/Konfetti |

參考了做法、但沒有引入程式碼的專案：
CodexBar（MIT，https://github.com/steipete/CodexBar）的重置倒數與官方狀態燈構想；
compose-shimmer（Apache-2.0，https://github.com/valentinilk/compose-shimmer）的骨架閃光效果。

> 版本為什麼停在這裡：這兩個套件更新的版本都要求 Kotlin 2.4，專案目前是 Kotlin 2.3.21。
> 要升級前，先把專案的 Kotlin 和 Compose 一起升。
