package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.widget.LocalWidgetGlass
import com.kmnexus.codexmeter.widget.WidgetQuotaTone
import com.kmnexus.codexmeter.widget.statusAccentProvider
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatHeadInputs
import com.kmnexus.codexmeter.ui.cat.drawableRes
import java.time.Instant

/**
 * 2×2 精簡版總覽：只放「現在最該用」的那個帳號（沒有推薦就放第一個）。
 * 頂列＝帳號名＋貓頭＋重新整理；中間＝雙圓環＋大字 %；底列＝重置時間與週額度。
 * 貓頭只看不能點（空間小、戴手套容易誤觸），整塊點了開 App。
 */
@Suppress("FunctionNaming", "LongMethod") // Glance 元件；三段排版寫在一起比較好對照畫面
@Composable
internal fun CompactOverviewContent(
    context: Context,
    rows: List<OverviewRow>,
    now: Instant,
    refreshing: Boolean,
    catInputs: CatHeadInputs?,
) {
    val pick = UseItAdvisor.recommend(rows, now)
    val row = pick ?: rows.firstOrNull()
    val catHead = widgetCatHead(rows, pick, catInputs, now)
    Box(modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(launchIntent(context)))) {
        Image(
            provider = ImageProvider(LocalWidgetGlass.current),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Column(modifier = GlanceModifier.fillMaxSize().padding(OverviewLayout.PADDING_DP.dp)) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row?.accountName ?: context.getString(R.string.overview_widget_title),
                    style = TextStyle(color = InkText, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (catHead != null) {
                    Image(
                        provider = ImageProvider(catHead.drawableRes()),
                        contentDescription = null,
                        modifier = GlanceModifier.width(20.dp).height(20.dp),
                    )
                }
                Box(
                    modifier = GlanceModifier.width(24.dp).height(22.dp)
                        .clickable(actionRunCallback<OverviewRefreshAction>()),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_action_refresh),
                        contentDescription = context.getString(R.string.overview_widget_refresh),
                        modifier = GlanceModifier.width(16.dp).height(16.dp),
                        colorFilter = ColorFilter.tint(MutedText),
                    )
                }
            }
            if (row == null) {
                Text(
                    text = context.getString(R.string.overview_widget_empty),
                    style = TextStyle(color = MutedText, fontSize = 11.sp),
                    modifier = GlanceModifier.padding(top = 6.dp),
                )
                return@Column
            }
            val pace = QuotaPaceCalculator.pace(row, now)
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(ringBitmap(context, row, pace, now)),
                    contentDescription = row.spokenSummary(context),
                    modifier = GlanceModifier.width(COMPACT_RING_DP.dp).height(COMPACT_RING_DP.dp),
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Column {
                    CompactValue(context, row, pace, refreshing)
                    paceLabelRes(pace)?.let { label ->
                        Text(
                            text = context.getString(label),
                            style = TextStyle(color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                text = cellDetail(context, row, now),
                style = TextStyle(color = MutedText, fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().height(16.dp),
            )
        }
    }
}

/** 圓環旁邊的大字：更新中、要登入、沒資料時寫字，其他時候寫「剩 58%」。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun CompactValue(context: Context, row: OverviewRow, pace: QuotaPace, refreshing: Boolean) {
    val main = row.main
    if (refreshing || row.needsAttention || main == null) {
        val label = if (refreshing) R.string.overview_widget_refreshing else statusLabelFor(row)
        val color = if (row.needsAttention && !refreshing) WidgetQuotaTone.Danger.statusAccentProvider() else MutedText
        Text(
            text = context.getString(label),
            style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 2,
        )
        return
    }
    Row(verticalAlignment = Alignment.Bottom) {
        RemainingPrefix(context, main)
        Text(
            text = main.valueText(context),
            style = TextStyle(color = paceText(pace, main.tone), fontSize = 22.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

private const val COMPACT_RING_DP = 52
