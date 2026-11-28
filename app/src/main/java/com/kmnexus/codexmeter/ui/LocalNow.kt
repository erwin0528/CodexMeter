package com.kmnexus.codexmeter.ui

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.Instant

/**
 * 畫面上判斷「資料舊不舊」用的現在時間。正式 App 就是系統時間；
 * 截圖測試換成固定時間，畫面才不會因為測試跑的日子不同而變。
 */
val LocalNow = staticCompositionLocalOf<() -> Instant> { Instant::now }
