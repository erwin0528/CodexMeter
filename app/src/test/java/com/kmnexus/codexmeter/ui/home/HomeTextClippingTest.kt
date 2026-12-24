package com.kmnexus.codexmeter.ui.home

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.QuotaWindowDisplayKind
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 首頁的字不能被切掉：360dp 寬的手機、系統字放大 1.2 倍，每行都要整行看得到。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
class HomeTextClippingTest {
    private val compose = createComposeRule()

    // 測試用的空白 Activity 沒寫在 manifest 裡，要先跟 Robolectric 登記才開得起來
    private val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(registerActivity).around(compose)

    @Test
    fun poolLineIsFullyVisible() = assertNothingClipped(SCREEN_CONTENT_WIDTH, expectedTexts = 1) {
        HomePoolLine(listOf(choice("claude", 81), choice("gemini", 100)))
    }

    @Test
    fun poolLineWithSeveralProvidersIsFullyVisible() = assertNothingClipped(SCREEN_CONTENT_WIDTH, expectedTexts = 1) {
        HomePoolLine(listOf(choice("claude", 100), choice("gemini", 100), choice("codex", 100)))
    }

    @Test
    fun threeAccountPillsShowRemainingPercentInFull() = assertNothingClipped(SCREEN_CONTENT_WIDTH, expectedTexts = 6) {
        HomeAccountPills(listOf(choice("claude", 100), choice("gemini", 100), choice("codex", 100)), null) { _, _ -> }
    }

    @Test
    fun threeAccountPillsShowLoginNeededInFull() = assertNothingClipped(SCREEN_CONTENT_WIDTH, expectedTexts = 6) {
        val expired = listOf("claude", "gemini", "codex")
            .map { choice(it, 0).copy(remainingPercent = null, needsLogin = true) }
        HomeAccountPills(expired, null) { _, _ -> }
    }

    @Test
    fun countdownIsFullyVisible() = assertNothingClipped(HALF_CARD_TEXT_WIDTH, expectedTexts = 2) {
        QuotaResetLine(card(cappedByWeekly = false), now)
    }

    @Test
    fun weeklyCappedNoticeIsFullyVisible() = assertNothingClipped(HALF_CARD_TEXT_WIDTH, expectedTexts = 2) {
        QuotaResetLine(card(cappedByWeekly = true), now)
    }

    /** 對照組：故意塞不下的字要真的被抓到，不然上面幾個測試綠燈也沒意義。 */
    @Test
    fun ellipsizedTextIsReportedAsClipped() {
        val clipped = clippedTexts(HALF_CARD_TEXT_WIDTH, expectedTexts = 1) {
            Text(text = "還有 11 小時 44 分重置，還有 11 小時 44 分重置", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        assertEquals(1, clipped.size)
    }

    private fun assertNothingClipped(width: Dp, expectedTexts: Int, content: @Composable () -> Unit) {
        assertEquals(emptyList<String>(), clippedTexts(width, expectedTexts, content))
    }

    private fun clippedTexts(width: Dp, expectedTexts: Int, content: @Composable () -> Unit): List<String> {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, FONT_SCALE)) {
                CodexMeterTheme { Column(Modifier.width(width)) { content() } }
            }
        }
        // 可以點的元件會把裡面幾行字合併成一個節點；要逐行量，就得看沒合併的樹
        val nodes = compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(expectedTexts, nodes.size)
        return nodes.mapNotNull { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.single()
            // 只看高度：被「…」吃掉也算在這裡。寬度那個旗標會把比欄位短的字誤報成溢出
            "「${layout.layoutInput.text}」框 ${layout.size}，字高 ${layout.multiParagraph.height}"
                .takeIf { layout.didOverflowHeight }
        }
    }

    private fun choice(provider: String, remaining: Int) = HomeAccountChoiceUi(
        localAccountId = LocalAccountId("demo-$provider"),
        providerId = ProviderId(provider),
        displayName = provider,
        avatarInitial = "D",
        avatarColorKey = provider,
        remainingPercent = remaining,
    )

    private fun card(cappedByWeekly: Boolean) = HomeQuotaCardUi(
        windowId = "five_hour",
        titleResId = R.string.home_quota_window_five_hour,
        displayKind = QuotaWindowDisplayKind.Percent,
        usedPercent = 19,
        balanceAmount = null,
        balanceCurrency = null,
        usedCount = null,
        limitCount = null,
        subLabel = null,
        isPrimary = true,
        resetAt = now.plusSeconds(11 * 3600L + 44 * 60L),
        status = HomeQuotaStatus.Normal,
        tone = HomeStatusTone.Success,
        statusLabelResId = R.string.home_quota_status_normal,
        cappedByWeekly = cappedByWeekly,
    )

    private val now: Instant = Instant.parse("2026-12-21T23:16:00Z")

    private companion object {
        const val FONT_SCALE = 1.2f

        /** 360dp 扣掉左右各 20dp 頁邊。 */
        val SCREEN_CONTENT_WIDTH = 320.dp

        /** 兩張額度卡並排時，扣掉間距和卡片內距後剩下的字寬。 */
        val HALF_CARD_TEXT_WIDTH = 122.dp
    }
}
