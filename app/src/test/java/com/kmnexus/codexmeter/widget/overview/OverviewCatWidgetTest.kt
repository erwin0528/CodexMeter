package com.kmnexus.codexmeter.widget.overview

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziComposeOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.kmnexus.codexmeter.domain.cat.CatHead
import com.kmnexus.codexmeter.domain.cat.CatHeadChooser
import com.kmnexus.codexmeter.domain.cat.CatHeadInputs
import com.kmnexus.codexmeter.domain.cat.CatHeadMood
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.canBeFedFromWidget
import com.kmnexus.codexmeter.domain.cat.fedFromWidget
import com.kmnexus.codexmeter.ui.pinGoldenEnvironment
import com.kmnexus.codexmeter.widget.WidgetQuotaStatus
import com.kmnexus.codexmeter.widget.WidgetQuotaTone
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OverviewCatWidgetTest {
    private val now = Instant.parse("2026-11-28T06:00:00Z")

    // 5 小時視窗還剩 2 小時（時間剩 40%）：剩 95% 的那碗明顯用太少（UnderUsing）
    private fun row(id: String, name: String, percent: Int) = OverviewRow(
        providerId = "gemini",
        accountName = name,
        status = WidgetQuotaStatus.Fresh,
        tone = WidgetQuotaTone.Success,
        main = OverviewField(
            windowId = "five_hour",
            isBalance = false,
            percent = percent,
            balanceAmount = null,
            balanceCurrency = null,
            resetAtEpochMillis = now.plusSeconds(2 * 3600).toEpochMilli(),
            limitWindowSeconds = 5 * 3600,
            tone = WidgetQuotaTone.Success,
        ),
        secondary = null,
        localAccountId = id,
        updatedAtEpochMillis = now.toEpochMilli(),
    )

    private val rows = listOf(row("a", "思考用Ai", 30), row("b", "旅燈Ai", 95), row("c", "Claude", 40))

    @Test
    fun `black cat takes over the head when another bowl is being wasted`() {
        val memory = CatMemory().adoptedBlack("墨點")
        val inputs = OverviewCatHead.inputs(rows, memory, now)
        assertEquals(mapOf("b" to 95), inputs.watchCandidates)
        assertEquals(CatHead(CatHeadMood.Hungry, black = true), CatHeadChooser.choose(inputs, "a", 30, now))
        // 黑貓不在家：照眼前這碗畫橘貓
        val ginger = OverviewCatHead.inputs(rows, CatMemory(), now)
        assertEquals(CatHead(CatHeadMood.Content), CatHeadChooser.choose(ginger, "a", 30, now))
        // 眼前這碗就是快浪費的那碗：不用黑貓提醒
        val self = inputs.copy(watchCandidates = mapOf("a" to 95))
        assertEquals(CatHead(CatHeadMood.Hungry), CatHeadChooser.choose(self, "a", 95, now))
    }

    @Test
    fun `widget feeding has a five second cooldown and shows a fed face for ten minutes`() {
        val t = now.toEpochMilli()
        val fed = CatMemory().fedFromWidget(t)
        assertEquals(1, fed.totalFeedCount)
        assertTrue(fed.events.widgetFedUnthanked)
        assertFalse(fed.canBeFedFromWidget(t + 4_000))
        assertTrue(fed.canBeFedFromWidget(t + 5_000))
        val inputs = CatHeadInputs(widgetFedAt = t)
        assertEquals(CatHead(CatHeadMood.Content, fed = true), CatHeadChooser.choose(inputs, "a", 90, now))
        assertEquals(CatHead(CatHeadMood.Hungry), CatHeadChooser.choose(inputs, "a", 90, now.plusSeconds(11 * 60)))
        assertNull(CatHeadChooser.choose(CatHeadInputs(), "a", null, now))
    }

    @Test
    @androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
    fun compactAndFullWidgets() {
        val inputs = OverviewCatHead.inputs(rows, CatMemory().adoptedBlack("墨點"), now)
        capture("overview_compact_2x2", 150, 150) { context ->
            CompactOverviewContent(context, rows, now, refreshing = false, catInputs = inputs)
        }
        capture("overview_full_4x2", 320, 180) { context ->
            OverviewContent(context, rows, 180f, now, refreshing = false, catInputs = inputs)
        }
    }

    @androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
    private fun capture(
        name: String,
        widthDp: Int,
        heightDp: Int,
        content: @androidx.compose.runtime.Composable (android.content.Context) -> Unit,
    ) {
        pinGoldenEnvironment {
            captureRoboImage(
                filePath = "src/test/roborazzi/$name.png",
                roborazziComposeOptions = RoborazziComposeOptions.Builder().build(),
            ) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { viewContext ->
                        kotlinx.coroutines.runBlocking {
                            val size = androidx.compose.ui.unit.DpSize(widthDp.dp, heightDp.dp)
                            androidx.glance.appwidget.GlanceRemoteViews()
                                .compose(viewContext, size) { content(viewContext) }
                                .remoteViews
                                .apply(viewContext, android.widget.FrameLayout(viewContext))
                        }
                    },
                    modifier = Modifier.size(widthDp.dp, heightDp.dp),
                )
            }
        }
    }
}
