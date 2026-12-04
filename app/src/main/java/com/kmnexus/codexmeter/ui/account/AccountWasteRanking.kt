package com.kmnexus.codexmeter.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.roundToInt

/** 一列：哪個帳號、照目前速度週額度重置時大約還會剩多少（＝會浪費多少）。 */
data class AccountWasteUi(val accountName: String, val leftoverPercent: Int)

/**
 * 「本週預估會浪費」排行：用帳號頁原本就有的週預測，挑「撐得到重置、而且會剩 5% 以上」的帳號，
 * 剩越多排越前面。會提早用完的、資料還不夠預測的（剛重置）不列。
 */
object AccountWasteRanking {
    const val MIN_REPORTED_PERCENT = 5

    fun from(accounts: List<AccountItemUi>): List<AccountWasteUi> =
        accounts.mapNotNull { account ->
            val forecast = account.quotaSummaries.firstNotNullOfOrNull { it.weeklyForecast }
                ?.takeIf { it.willLastToReset }
            val leftover = forecast?.projectedLeftoverPercent?.roundToInt()
            leftover?.takeIf { it >= MIN_REPORTED_PERCENT }?.let { AccountWasteUi(account.displayName, it) }
        }.sortedByDescending { it.leftoverPercent }
}

/** 帳號頁最上面的排行卡；每列固定高度，資料變了也不會讓下面的卡片跳。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun AccountWasteCard(ranking: List<AccountWasteUi>) {
    if (ranking.isEmpty()) return
    AccountSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs)) {
            Text(
                text = stringResource(R.string.account_waste_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ranking.forEach { WasteRow(it) }
            Text(
                text = stringResource(R.string.account_waste_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun WasteRow(row: AccountWasteUi) {
    val colors = CodexMeterTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm),
    ) {
        Text(
            text = row.accountName,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(BAR_WIDTH)
                .height(BAR_HEIGHT)
                .clip(RoundedCornerShape(BAR_HEIGHT))
                .background(colors.neutralAlt),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(row.leftoverPercent.coerceIn(0, FULL) / FULL.toFloat())
                    .background(colors.warning),
            )
        }
        Text(
            text = stringResource(R.string.account_waste_value, row.leftoverPercent),
            style = MaterialTheme.typography.labelMedium,
            color = colors.warning,
            maxLines = 1,
            softWrap = false,
            // 不鎖寬度：系統字放大時「約剩 46%」也要整串放得下（帳號名稱那欄會讓出空間）
            modifier = Modifier.widthIn(min = VALUE_WIDTH),
        )
    }
}

private const val FULL = 100
private val ROW_HEIGHT = 28.dp
private val BAR_WIDTH = 88.dp
private val BAR_HEIGHT = 8.dp
private val VALUE_WIDTH = 64.dp

/** 帳號頁最上面的兩張分析卡：本週預估會浪費、12 週清碗熱力圖。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun AccountInsightCards(
    accounts: List<AccountItemUi>,
    heatmapCells: List<com.kmnexus.codexmeter.domain.quota.UsageHeatmap.Cell>,
) {
    AccountWasteCard(ranking = AccountWasteRanking.from(accounts))
    UsageHeatmapCard(cells = heatmapCells)
}
