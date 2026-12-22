package com.kmnexus.codexmeter.domain.quota

import java.time.Duration
import java.time.Instant

/**
 * 兩個重置時間是不是同一輪額度。官方每次回的時間可能差零點幾秒到幾秒，
 * 直接比「相等」會把同一輪當成新的一輪，同一則提醒就會一直重發。
 */
fun isSameQuotaCycle(a: Instant, b: Instant): Boolean = Duration.between(a, b).abs() < RESET_JITTER

// 比官方的誤差大得多，又比常見最短的額度週期（5 小時）小得多
private const val RESET_JITTER_MINUTES = 5L
private val RESET_JITTER: Duration = Duration.ofMinutes(RESET_JITTER_MINUTES)
