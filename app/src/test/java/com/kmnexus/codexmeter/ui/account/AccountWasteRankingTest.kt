package com.kmnexus.codexmeter.ui.account

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.AccountStatus
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.quota.WeeklyPaceForecast
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountWasteRankingTest {
    private fun forecast(leftover: Double?, lasts: Boolean) = WeeklyPaceForecast(
        expectedUsedPercent = 50.0,
        actualUsedPercent = 30.0,
        runOutAt = if (lasts) null else Instant.EPOCH,
        willLastToReset = lasts,
        projectedLeftoverPercent = leftover,
        dailyTargetPercent = null,
    )

    private fun account(name: String, forecast: WeeklyPaceForecast?) = AccountItemUi(
        id = LocalAccountId(name),
        displayName = name,
        avatarInitial = name.take(1),
        avatarColorKey = name,
        isDefault = false,
        status = AccountStatus.Active,
        tone = AccountStatusTone.Success,
        badgeLabelResId = R.string.app_name,
        statusLabelResId = R.string.app_name,
        refreshSummaryResId = R.string.app_name,
        lastSuccessfulRefreshAt = null,
        planType = null,
        credits = AccountCreditsUi.Unavailable,
        isExpanded = false,
        alertToggles = emptyList(),
        quotaSummaries = listOf(
            AccountQuotaSummaryUi(
                windowId = "weekly",
                labelResId = R.string.app_name,
                percent = 70,
                weeklyForecast = forecast,
            ),
        ),
    )

    @Test
    fun `ranks accounts by projected weekly leftover and skips the ones that run out or are too new`() {
        val ranking = AccountWasteRanking.from(
            listOf(
                account("Claude", forecast(12.4, lasts = true)),
                account("思考用Ai", forecast(48.6, lasts = true)),
                account("旅燈Ai", forecast(null, lasts = false)),
                account("剛重置", forecast(null, lasts = true)),
                account("剛好用完", forecast(3.0, lasts = true)),
                account("沒週額度", null),
            ),
        )
        assertEquals(listOf(AccountWasteUi("思考用Ai", 49), AccountWasteUi("Claude", 12)), ranking)
    }
}
