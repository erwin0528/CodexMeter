package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.widget.LocalWidgetGlass
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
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
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.MainActivity
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatHead
import com.kmnexus.codexmeter.domain.cat.CatHeadChooser
import com.kmnexus.codexmeter.domain.cat.CatHeadInputs
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.DataFreshness
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.ui.cat.drawableRes
import com.kmnexus.codexmeter.ui.navigation.CodexMeterLaunchDestination
import com.kmnexus.codexmeter.ui.navigation.CodexMeterRoute
import com.kmnexus.codexmeter.ui.quota.formatProviderBalance
import com.kmnexus.codexmeter.ui.quota.quotaWindowLabelRes
import com.kmnexus.codexmeter.widget.WidgetQuotaStatus
import com.kmnexus.codexmeter.widget.WidgetQuotaTone
import com.kmnexus.codexmeter.widget.percentProvider
import com.kmnexus.codexmeter.widget.statusAccentProvider
import com.kmnexus.codexmeter.widget.glassDrawable
import com.kmnexus.codexmeter.widget.statusLabelResId
import java.time.Instant
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 「AI 額度總覽」小工具：條列，一列一個帳號，左邊雙圓環。
 * 外圈＝5 小時剩餘、內圈＝7 天剩餘、刻度＝週期時間還剩多少；顏色代表用量節奏（見 QuotaPace）。
 * 右上角重新整理鈕會排一次立即刷新；點其他地方開 App 首頁。
 */
class CodexMeterOverviewWidget : GlanceAppWidget() {
    // Exact：依實際高度決定放幾列（見 OverviewLayout）。
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 第一次放到桌面時還沒有快照，先載一次，不用等下次背景刷新。
        val hasSnapshot = runCatching {
            androidx.glance.appwidget.state.getAppWidgetState(context, stateDefinition, id)[ROWS_KEY] != null
        }.getOrDefault(false)
        if (!hasSnapshot) writeSnapshot(context, id)
        // 特效調成「隱藏」時，小工具也不畫貓頭；讀不到設定就照常顯示
        val app = context.applicationContext as? CodexMeterApp
        val showCat = runCatching { app?.appearancePreferenceStore?.catEffects?.first() }
            .getOrNull() != CatEffectsLevel.HIDDEN
        val catMemory = if (showCat) runCatching { app?.catMemoryStore?.memory?.first() }.getOrNull() else null
        val glass = widgetGlass(app)

        provideContent { CompositionLocalProvider(LocalWidgetGlass provides glass) {
            val prefs = currentState<Preferences>()
            val rows = OverviewRowsCodec.decode(prefs[ROWS_KEY]).orEmpty()
            val now = Instant.now()
            val refreshing = OverviewLayout.isRefreshing(prefs[REFRESHING_SINCE_KEY], now)
            val catInputs = if (showCat) OverviewCatHead.inputs(rows, catMemory, now) else null
            val size = LocalSize.current
            if (size.width.value < OverviewLayout.COMPACT_MAX_WIDTH_DP) {
                // 2×2 精簡版：只放最該用的那個帳號，貓頭只看不能點（空間小，避免誤觸）
                CompactOverviewContent(context, rows, now, refreshing, catInputs)
            } else {
                OverviewContent(context, rows, size.height.value, now, refreshing, catInputs)
            }
        } }
    }

    companion object {
        internal val ROWS_KEY = stringPreferencesKey("overview_rows_json")

        /** 按下重新整理的時間；有新資料寫進來就清掉（見 writeSnapshot）。 */
        internal val REFRESHING_SINCE_KEY = androidx.datastore.preferences.core.longPreferencesKey("overview_refreshing_since")

        /** 從資料庫讀所有帳號的最新狀態，寫進這個小工具的狀態。只存額度數字，不含任何憑證。 */
        suspend fun writeSnapshot(context: Context, id: GlanceId) {
            val loader = (context.applicationContext as? CodexMeterApp)?.widgetOverviewLoader ?: return
            val rows = loader.loadOverview().mapNotNull { it.toOverviewRow() }
            updateAppWidgetState(context, id) { prefs ->
                prefs[ROWS_KEY] = OverviewRowsCodec.encode(rows)
                prefs.remove(REFRESHING_SINCE_KEY)
            }
        }
    }
}

@Composable
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件慣例大寫開頭；小工具內容需要的狀態都在參數裡
internal fun OverviewContent(
    context: Context,
    rows: List<OverviewRow>,
    heightDp: Float,
    now: Instant,
    refreshing: Boolean,
    catInputs: CatHeadInputs?,
) {
    val visible = rows.take(OverviewLayout.rowCapacity(heightDp, context.resources.configuration.fontScale))
    val hidden = rows.size - visible.size
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(launchIntent(context))),
    ) {
        Image(
            provider = ImageProvider(LocalWidgetGlass.current),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Column(modifier = GlanceModifier.fillMaxSize().padding(OverviewLayout.PADDING_DP.dp)) {
            Header(context, rows, visible, now, refreshing, catInputs)
            if (rows.isEmpty()) {
                Text(
                    text = context.getString(R.string.overview_widget_empty),
                    style = TextStyle(color = MutedText, fontSize = 12.sp),
                    modifier = GlanceModifier.padding(top = 6.dp),
                )
            }
            visible.forEach { row ->
                Box(modifier = GlanceModifier.fillMaxWidth().padding(top = OverviewLayout.ROW_GAP_DP.dp)) {
                    AccountRow(context, row, now)
                }
            }
            // 所有帳號都放得下、底下還有空：補一條 Gemini 合計，不讓下面空一大塊
            val pool = geminiPool(rows)
            val fontScale = context.resources.configuration.fontScale
            val showPool = pool != null && hidden == 0 &&
                OverviewLayout.hasRoomForSummary(heightDp, visible.size, fontScale)
            if (showPool && pool != null) PoolSummary(context, pool, now)
            // 再往下還有空：放一排貓陽台，點貓＝偷餵（跟標題列的貓頭一樣）
            val terraceHead = widgetCatHead(rows, UseItAdvisor.recommend(rows, now), catInputs, now)
            if (terraceHead != null && hidden == 0 &&
                OverviewLayout.hasRoomForTerrace(heightDp, visible.size, fontScale, withSummary = showPool)
            ) {
                CatTerrace(context, terraceHead, blackHome = catInputs?.blackHome == true)
            }
        }
    }
}

@Composable
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件慣例大寫開頭；標題要的資料都在這，包成物件只是多一層
private fun Header(
    context: Context,
    rows: List<OverviewRow>,
    visible: List<OverviewRow>,
    now: Instant,
    refreshing: Boolean,
    catInputs: CatHeadInputs?,
) {
    // 第二行：「現在最該用哪個」，給想把額度用完的人一眼決定。
    val pick = UseItAdvisor.recommend(rows, now)
    val catHead = widgetCatHead(rows, pick, catInputs, now)
    // 不寫死高度：大字體時推薦那行會被裁掉。
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        TitleRow(context, visible, rows.size - visible.size, now, refreshing, catHead)
        if (pick != null) {
            val reset = pick.main?.resetAtEpochMillis?.let { formatReset(context, Instant.ofEpochMilli(it), now) }
            // 膠囊底＋高明度字：放在花俏桌布上也一眼讀得到「現在用哪個」
            Box(
                modifier = GlanceModifier
                    .padding(top = 2.dp)
                    .background(RecommendPillBackground)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (reset != null) {
                        context.getString(R.string.overview_widget_recommend_with_reset_format, pick.accountName, reset)
                    } else {
                        context.getString(R.string.overview_widget_recommend_format, pick.accountName)
                    },
                    style = TextStyle(color = RecommendPillText, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

/** 小工具最底下的貓陽台：一條細欄杆、一兩顆靜態貓頭、一行提示；整排點了就偷餵。不跑動畫、不多耗電。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun CatTerrace(context: Context, head: CatHead, blackHome: Boolean) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().height(OverviewLayout.TERRACE_DP.dp)
            .padding(top = OverviewLayout.ROW_GAP_DP.dp)
            .clickable(actionRunCallback<OverviewFeedCatAction>()),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.Bottom) {
            Image(
                provider = ImageProvider(head.copy(black = false).drawableRes()),
                contentDescription = context.getString(R.string.overview_widget_feed_cat),
                modifier = GlanceModifier.width(30.dp).height(30.dp),
            )
            if (blackHome) {
                Image(
                    provider = ImageProvider(head.copy(black = true, fed = false).drawableRes()),
                    contentDescription = null,
                    modifier = GlanceModifier.width(30.dp).height(30.dp).padding(start = 2.dp),
                )
            }
            Text(
                text = context.getString(R.string.overview_widget_terrace_hint),
                style = TextStyle(color = MutedText, fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier.padding(start = 6.dp, bottom = 4.dp),
            )
        }
        // 欄杆：一條細線，讓貓頭看起來是趴在陽台上
        Box(modifier = GlanceModifier.fillMaxWidth().height(2.dp).background(MutedText).cornerRadius(1.dp)) {}
    }
}

/** 讀「小工具透明度」設定；讀不到就用原本的底板。 */
internal suspend fun widgetGlass(app: CodexMeterApp?): Int =
    runCatching { app?.appearancePreferenceStore?.widgetOpacity?.first() }.getOrNull()
        ?.glassDrawable() ?: R.drawable.widget_glass_xml

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun PoolSummary(context: Context, pool: GeminiPool, now: Instant) {
    val refill = pool.nextRefillEpochMillis?.let { formatReset(context, Instant.ofEpochMilli(it), now) }
    Text(
        text = if (refill != null) {
            context.getString(R.string.overview_widget_pool_with_refill_format, pool.totalPercent, refill)
        } else {
            context.getString(R.string.overview_widget_pool_format, pool.totalPercent)
        },
        style = TextStyle(color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        maxLines = 1,
        modifier = GlanceModifier.padding(top = OverviewLayout.ROW_GAP_DP.dp),
    )
}

@Composable
@Suppress("FunctionNaming", "LongParameterList") // 同上：標題列的資料
private fun TitleRow(
    context: Context,
    visible: List<OverviewRow>,
    hiddenCount: Int,
    now: Instant,
    refreshing: Boolean,
    catHead: CatHead?,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 靜態貓頭：只是一張圖，不跑動畫、不多耗電。點貓頭＝桌面偷餵（不開 App）
        if (catHead != null) {
            Box(
                modifier = GlanceModifier.width(32.dp).height(24.dp)
                    .clickable(actionRunCallback<OverviewFeedCatAction>()),
                contentAlignment = Alignment.CenterStart,
            ) {
                Image(
                    provider = ImageProvider(catHead.drawableRes()),
                    contentDescription = context.getString(R.string.overview_widget_feed_cat),
                    modifier = GlanceModifier.width(22.dp).height(22.dp),
                )
            }
        }
        Text(
            text = context.getString(R.string.overview_widget_title),
            style = TextStyle(color = InkText, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
        if (hiddenCount > 0) {
            // 放不下的帳號數量；拉高小工具就會顯示。
            Text(
                text = context.getString(R.string.overview_widget_more_format, hiddenCount),
                style = TextStyle(color = MutedText, fontSize = 11.sp),
                modifier = GlanceModifier.padding(start = 6.dp),
            )
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        // 按下重新整理後先顯示「更新中…」，不然資料沒變時看起來像按了沒反應。
        if (refreshing) {
            Text(
                text = context.getString(R.string.overview_widget_refreshing),
                style = TextStyle(color = WidgetQuotaTone.Neutral.statusAccentProvider(), fontSize = 10.sp),
                maxLines = 1,
            )
        }
        // 平常顯示畫面上最舊的那筆更新時間；沒顯示出來的帳號不算，免得看著新數字卻配舊時間。
        if (!refreshing) visible.oldestUpdatedAt()?.let { oldest ->
            Text(
                text = context.getString(R.string.overview_widget_updated_format, formatReset(context, Instant.ofEpochMilli(oldest), now)),
                style = TextStyle(color = MutedText, fontSize = 10.sp),
                maxLines = 1,
            )
        }
        // 觸控範圍放大到 32dp，手指好按。
        Box(
            modifier = GlanceModifier.width(32.dp).height(24.dp)
                .clickable(actionRunCallback<OverviewRefreshAction>()),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_action_refresh),
                contentDescription = context.getString(R.string.overview_widget_refresh),
                modifier = GlanceModifier.width(18.dp).height(18.dp),
                colorFilter = ColorFilter.tint(MutedText),
            )
        }
    }
}

@Composable
@Suppress("LongMethod") // Glance 一列的排版（圓環＋兩行文字）寫在一起比較好對照畫面
private fun AccountRow(context: Context, row: OverviewRow, now: Instant) {
    val pace = QuotaPaceCalculator.pace(row, now)
    val main = row.main
    // 太久沒更新（一般 2 小時，各家可以不同）：數字改灰、節奏標籤換成「舊資料」，提醒先刷新再相信這個數字
    val stale = DataFreshness.isStale(
        row.updatedAtEpochMillis?.let(Instant::ofEpochMilli),
        now,
        ProviderRegistry.freshnessFor(ProviderId(row.providerId)).staleAfter,
    )
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(ringBitmap(context, row, pace, now)),
            contentDescription = row.spokenSummary(context),
            modifier = GlanceModifier.width(OverviewLayout.RING_DP.dp).height(OverviewLayout.RING_DP.dp),
        )
        Spacer(modifier = GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            // 第一行：名稱＋大字百分比＋節奏；第二行：重置時間與週額度。兩行都只准一行，字放大也不會被切掉。
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = row.accountName,
                    style = TextStyle(color = InkText, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(end = 6.dp, bottom = 3.dp),
                )
                if (row.needsAttention || main == null) {
                    // 需要重新登入或沒資料：直接寫狀態，比一個「--」清楚。
                    val tone = if (row.needsAttention) WidgetQuotaTone.Danger else WidgetQuotaTone.Neutral
                    Text(
                        text = context.getString(statusLabelFor(row)),
                        style = TextStyle(color = tone.statusAccentProvider(), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(bottom = 3.dp),
                    )
                } else {
                    RemainingPrefix(context, main)
                    Text(
                        text = main.valueText(context),
                        style = TextStyle(
                            color = if (stale) MutedText else paceText(pace, main.tone),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    val label = if (stale) R.string.overview_widget_stale else paceLabelRes(pace)
                    label?.let {
                        Text(
                            text = context.getString(label),
                            style = TextStyle(
                                color = if (stale) {
                                    WidgetQuotaTone.Warning.statusAccentProvider()
                                } else {
                                    paceText(pace, main.tone)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = GlanceModifier.padding(start = 4.dp, bottom = 3.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (main != null && !row.needsAttention) {
                Text(
                    text = cellDetail(context, row, now),
                    style = TextStyle(color = MutedText, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

/** 大數字前面的小字「剩」；餘額和沒數字的不加。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun RemainingPrefix(context: Context, field: OverviewField) {
    if (field.isBalance || field.percent == null) return
    Text(
        text = context.getString(R.string.overview_widget_remaining_prefix),
        style = TextStyle(color = MutedText, fontSize = 11.sp),
        maxLines = 1,
        modifier = GlanceModifier.padding(end = 2.dp, bottom = 3.dp),
    )
}

/** 圓環給螢幕報讀用的一句話：帳號名＋剩多少；要登入或沒資料時報狀態。 */
internal fun OverviewRow.spokenSummary(context: Context): String {
    val field = main
    val value = when {
        needsAttention || field == null -> context.getString(statusLabelFor(this))
        field.isBalance || field.percent == null -> field.valueText(context)
        else -> context.getString(R.string.account_quota_percent_format, field.percent)
    }
    return "$accountName $value"
}

/** 第二行：「18:26 重置 · 7d 89%」；資料可能過期時補狀態，避免把舊數字當現在。 */
internal fun cellDetail(context: Context, row: OverviewRow, now: Instant): String {
    val main = row.main?.takeUnless { row.needsAttention } ?: return ""
    val parts = buildList {
        main.resetAtEpochMillis?.let {
            add(context.getString(R.string.widget_reset_at_compact_format, formatReset(context, Instant.ofEpochMilli(it), now)))
        }
        row.secondary?.let { second ->
            add(
                context.getString(
                    R.string.overview_widget_secondary_format,
                    shortWindowCode(second.limitWindowSeconds) ?: compactLabel(
                        context.getString(quotaWindowLabelRes(second.windowId, second.limitWindowSeconds)),
                    ),
                    second.valueText(context),
                ),
            )
        }
        if (row.status != WidgetQuotaStatus.Fresh) add(context.getString(statusLabelFor(row)))
    }
    return parts.joinToString(" · ")
}

internal fun ringBitmap(context: Context, row: OverviewRow, pace: QuotaPace, now: Instant): android.graphics.Bitmap {
    val main = row.main
    val night = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val attention = row.needsAttention || main == null
    return OverviewRingRenderer.render(
        spec = OverviewRingRenderer.Spec(
            outerFraction = if (attention) null else main.progressFraction,
            innerFraction = if (attention) null else row.secondary?.progressFraction,
            timeLeftFraction = if (attention) null else QuotaPaceCalculator.timeLeftFraction(main, now),
            color = paceRingColor(pace),
            tickColor = if (night) 0xFFFFFFFF.toInt() else 0xFF151821.toInt(),
        ),
        sizeDp = OverviewLayout.RING_DP.toFloat(),
        density = context.resources.displayMetrics.density,
    )
}

// 節奏配色：藍＝用太慢快去用、綠＝剛好、黃＝用太快、紅＝用完。藍色刻意跟「快沒了」的紅黃分開。
private fun paceRingColor(pace: QuotaPace): Int = when (pace) {
    QuotaPace.UnderUsing -> 0xFF378ADD.toInt()
    QuotaPace.OnTrack -> 0xFF1D9E75.toInt()
    QuotaPace.OverUsing -> 0xFFEF9F27.toInt()
    QuotaPace.Depleted -> 0xFFE24B4A.toInt()
    QuotaPace.Unknown -> 0xFF888780.toInt()
}

internal fun paceText(pace: QuotaPace, fallback: WidgetQuotaTone) = when (pace) {
    QuotaPace.UnderUsing -> ColorProvider(day = Color(0xFF185FA5), night = Color(BRIGHT_SKY_BLUE))
    QuotaPace.OnTrack -> ColorProvider(day = Color(0xFF0F6E56), night = Color(0xFF5DCAA5))
    QuotaPace.OverUsing -> ColorProvider(day = Color(0xFF854F0B), night = Color(0xFFEF9F27))
    QuotaPace.Depleted -> ColorProvider(day = Color(0xFFA32D2D), night = Color(0xFFF09595))
    QuotaPace.Unknown -> fallback.percentProvider()
}

internal fun paceLabelRes(pace: QuotaPace): Int? = when (pace) {
    QuotaPace.UnderUsing -> R.string.overview_pace_under
    QuotaPace.OnTrack -> R.string.overview_pace_on_track
    QuotaPace.OverUsing -> R.string.overview_pace_over
    QuotaPace.Depleted -> R.string.overview_pace_depleted
    QuotaPace.Unknown -> null
}

/** 副標空間很窄：「5 小時額度」縮成「5 小時」；只剩「額度」這種通用名稱時保留原文。 */
internal fun compactLabel(label: String): String =
    listOf("額度", "额度", " quota")
        .firstOrNull { label.endsWith(it) && label.length > it.length }
        ?.let { label.removeSuffix(it).trim() }
        ?: label

internal fun statusLabelFor(row: OverviewRow): Int =
    // 狀態正常卻沒有任何可顯示的額度時，明講「尚無額度資料」，不要顯示「正常」。
    if (row.status == WidgetQuotaStatus.Fresh && row.main == null) R.string.widget_status_no_data
    else com.kmnexus.codexmeter.widget.WidgetQuotaState(
        status = row.status,
        providerName = "",
        providerId = row.providerId,
        localAccountId = null,
        accountName = null,
        tone = row.tone,
        clickTarget = com.kmnexus.codexmeter.widget.WidgetClickTarget.Home,
    ).statusLabelResId()

internal fun OverviewField.valueText(context: Context): String =
    if (isBalance) {
        formatProviderBalance(balanceAmount, balanceCurrency) ?: context.getString(R.string.widget_percent_unavailable)
    } else {
        percent?.let { context.getString(R.string.widget_percent_format, it) }
            ?: context.getString(R.string.widget_percent_unavailable)
    }

internal fun formatReset(context: Context, reset: Instant, now: Instant): String {
    val locale = context.resources.configuration.locales[0]
    val zone = ZoneId.systemDefault()
    val skeleton = if (isSameLocalDay(reset, now, zone)) "Hm" else "MdHm"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return DateTimeFormatter.ofPattern(pattern, locale).withZone(zone).format(reset)
}

internal fun launchIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(CodexMeterRoute.EXTRA_LAUNCH_DESTINATION, CodexMeterLaunchDestination.Home.value)
    }

// 與單帳號小工具同一組配色（淺色／深色），兩種小工具並排時看起來是同一套。
internal val InkText = ColorProvider(day = Color(0xFF151821), night = Color(0xFFFFFFFF))
// 「現在用」膠囊：淺色模式淡藍底深藍字，深色模式黑色半透明底＋淺冰藍字
private const val DEEP_BLUE = 0xFF185FA5
private const val DEEP_BLUE_TINT = 0x1F185FA5
private const val SHADE_40 = 0x66000000
private const val ICE_BLUE = 0xFFB8E3FF
private const val BRIGHT_SKY_BLUE = 0xFF8FD3FF
private val RecommendPillBackground = ColorProvider(day = Color(DEEP_BLUE_TINT), night = Color(SHADE_40))
private val RecommendPillText = ColorProvider(day = Color(DEEP_BLUE), night = Color(ICE_BLUE))
internal val MutedText = ColorProvider(day = Color(0x8C151821), night = Color(0xE6FFFFFF))

/** 小工具的貓頭：看「推薦的那個」帳號，沒有推薦就看第一個；黑貓在家時可能換黑貓提醒別的帳號。 */
internal fun widgetCatHead(
    rows: List<OverviewRow>,
    pick: OverviewRow?,
    inputs: CatHeadInputs?,
    now: Instant,
): CatHead? {
    inputs ?: return null
    val focus = pick ?: rows.firstOrNull()
    val percent = focus?.takeUnless { it.needsAttention }?.main?.takeIf { !it.isBalance }?.percent
    return CatHeadChooser.choose(inputs, focus?.localAccountId, percent, now)
}
