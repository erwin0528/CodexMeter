package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.notification.NotificationRequest
import com.kmnexus.codexmeter.notification.NotificationRequestOptions
import com.kmnexus.codexmeter.widget.WidgetClickTarget
import com.kmnexus.codexmeter.widget.WidgetField
import com.kmnexus.codexmeter.widget.WidgetQuotaState
import com.kmnexus.codexmeter.widget.WidgetQuotaStatus
import com.kmnexus.codexmeter.widget.WidgetQuotaTone
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaReminderPublisherTest {
    private val weeklyReset = Instant.parse("2026-12-25T12:00:00Z")
    private val posted = mutableListOf<NotificationRequest>()
    private var alertsEnabled = true
    private val store = object : QuotaReminderStore {
        val marks = mutableMapOf<String, WeeklyWasteMark>()
        val usedUp = mutableSetOf<String>()
        override fun weeklyWasteMark(localAccountId: String) = marks[localAccountId]
        override fun saveWeeklyWasteMark(localAccountId: String, mark: WeeklyWasteMark) {
            marks[localAccountId] = mark
        }
        override fun isUsedUp(localAccountId: String) = localAccountId in usedUp
        override fun setUsedUp(localAccountId: String, usedUp: Boolean) {
            if (usedUp) this.usedUp += localAccountId else this.usedUp -= localAccountId
        }
    }

    /** 模擬「離週重置還有幾小時」時刷新了一次。 */
    private suspend fun refresh(
        hoursLeft: Long,
        weekly: Int,
        short: Int = 100,
        status: WidgetQuotaStatus = WidgetQuotaStatus.Fresh,
        resetAt: Instant = weeklyReset,
    ) {
        val state = WidgetQuotaState(
            status = status,
            providerName = "Claude",
            providerId = "claude",
            localAccountId = "a",
            accountName = "Claude",
            tone = WidgetQuotaTone.Success,
            clickTarget = WidgetClickTarget.Home,
            fields = listOf(
                // 5 小時額度還沒開始計時的時候，官方不給重置時間
                WidgetField("claude_5h_window", false, short, null, null, null, WidgetQuotaTone.Success, 18_000),
                WidgetField("claude_7d_window", false, weekly, null, null, resetAt, WidgetQuotaTone.Success, 604_800),
            ),
        )
        QuotaReminderPublisher(
            loader = { listOf(state) },
            sink = { posted += it },
            optionsReader = {
                NotificationRequestOptions(notificationPermissionAvailable = true, quotaAlertsEnabled = alertsEnabled)
            },
            store = store,
            formatWhen = { "週五 20:00" },
            clock = Clock.fixed(resetAt.minus(Duration.ofHours(hoursLeft)), ZoneOffset.UTC),
        ).publish(dummyState())
    }

    private fun titles() = posted.map { it.title.resourceId }
    private fun bodies() = posted.map { it.body.resourceId }

    @Test
    fun `weekly waste reminds once per stage`() = runTest {
        refresh(hoursLeft = 60, weekly = 80)
        assertTrue(posted.isEmpty())

        listOf(47L, 30L, 23L, 10L, 5L, 2L).forEach { refresh(hoursLeft = it, weekly = 40) }

        assertEquals(
            listOf(
                R.string.weekly_waste_body_format,
                R.string.weekly_waste_body_format,
                R.string.weekly_waste_last_hours_body_format,
            ),
            bodies(),
        )
        assertEquals(listOf(40, "週五 20:00"), posted.first().body.formatArgs)
        assertEquals(Duration.ofHours(47).toMillis(), posted.first().timeoutAfterMillis)
    }

    @Test
    fun `first look in the last hours sends only the last reminder`() = runTest {
        refresh(hoursLeft = 5, weekly = 40)
        assertEquals(listOf(R.string.weekly_waste_last_hours_body_format), bodies())
    }

    @Test
    fun `last reminder still comes after partial progress`() = runTest {
        refresh(hoursLeft = 47, weekly = 30)
        refresh(hoursLeft = 23, weekly = 19)
        refresh(hoursLeft = 5, weekly = 19)
        assertEquals(2, posted.size)
    }

    @Test
    fun `too little left is not worth a reminder`() = runTest {
        refresh(hoursLeft = 47, weekly = 29)
        refresh(hoursLeft = 23, weekly = 19)
        refresh(hoursLeft = 5, weekly = 9)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `waits until the short window has room`() = runTest {
        refresh(hoursLeft = 5, weekly = 40, short = 5)
        assertTrue(posted.isEmpty())
        refresh(hoursLeft = 3, weekly = 40, short = 100)
        assertEquals(1, posted.size)
    }

    @Test
    fun `reset time jitter is the same cycle but next week is a new one`() = runTest {
        refresh(hoursLeft = 47, weekly = 40)
        refresh(hoursLeft = 46, weekly = 40, resetAt = weeklyReset.plusSeconds(2))
        assertEquals(1, posted.size)
        refresh(hoursLeft = 47, weekly = 40, resetAt = weeklyReset.plus(Duration.ofDays(7)))
        assertEquals(2, posted.size)
    }

    @Test
    fun `failed or old readings never remind`() = runTest {
        refresh(hoursLeft = 5, weekly = 40, status = WidgetQuotaStatus.ErrorWithLastKnownGood)
        refresh(hoursLeft = 5, weekly = 40, status = WidgetQuotaStatus.PossiblyStale)
        assertTrue(posted.isEmpty())
    }

    @Test
    fun `quota back notifies once and only after it was used up`() = runTest {
        refresh(hoursLeft = 100, weekly = 60, short = 100)
        refresh(hoursLeft = 99, weekly = 50, short = 0)
        refresh(hoursLeft = 98, weekly = 50, short = 0, status = WidgetQuotaStatus.ErrorWithLastKnownGood)
        refresh(hoursLeft = 97, weekly = 50, short = 1)
        assertTrue(posted.isEmpty())

        refresh(hoursLeft = 96, weekly = 50, short = 100)
        refresh(hoursLeft = 95, weekly = 50, short = 100)

        assertEquals(listOf(R.string.quota_back_title_format), titles())
        // 短額度滿了，但實際能用的是週額度剩下的 50%
        assertEquals(listOf(50), posted.single().body.formatArgs)
    }

    @Test
    fun `short window refill is not back while weekly is still used up`() = runTest {
        refresh(hoursLeft = 100, weekly = 0, short = 0)
        refresh(hoursLeft = 95, weekly = 0, short = 100)
        assertTrue(posted.isEmpty())

        refresh(hoursLeft = 167, weekly = 100, resetAt = weeklyReset.plus(Duration.ofDays(7)))
        assertEquals(listOf(R.string.quota_back_title_format), titles())
    }

    @Test
    fun `alerts off stays silent and does not report an old comeback later`() = runTest {
        refresh(hoursLeft = 99, weekly = 50, short = 0)
        alertsEnabled = false
        refresh(hoursLeft = 96, weekly = 50)
        refresh(hoursLeft = 5, weekly = 50)
        alertsEnabled = true
        refresh(hoursLeft = 70, weekly = 50)
        assertTrue(posted.isEmpty())
    }

    // publisher 不看傳入的 state（它自己讀全部帳號），給一個空殼即可。
    private fun dummyState() = com.kmnexus.codexmeter.domain.quota.CurrentQuotaState(
        status = com.kmnexus.codexmeter.domain.quota.CurrentQuotaStatus.NoData,
        freshness = com.kmnexus.codexmeter.domain.quota.CurrentQuotaFreshness.entries.first(),
        account = null,
        snapshot = null,
        latestAttempt = null,
        primaryWindow = null,
        secondaryWindows = emptyList(),
        primaryWindowCanAlert = false,
        error = null,
    )
}
