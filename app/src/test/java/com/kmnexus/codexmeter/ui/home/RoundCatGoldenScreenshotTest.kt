package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 麻糬圓貓、胖胖貓、緬因貓的每個動作排成一張圖（橘貓、黑貓淺色底、黑貓深色底）：改畫法之後一眼看出哪個歪掉。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 三種畫風各三排、一排 70dp，共 630dp：畫面要比這高，不然最後一排會被切掉
@Config(sdk = [35], qualifiers = "w1000dp-h800dp")
class RoundCatGoldenScreenshotTest {
    @Test
    fun allActivities() {
        captureRoboImage(filePath = "src/test/roborazzi/round_cat_activities.png") {
            Column {
                listOf(
                                    Triple(CatStyle.ROUND, false, false),
                                    Triple(CatStyle.ROUND, true, false),
                                    Triple(CatStyle.ROUND, true, true),
                                    Triple(CatStyle.CHUBBY, false, false),
                                    Triple(CatStyle.CHUBBY, true, false),
                                    Triple(CatStyle.CHUBBY, true, true),
                                    Triple(CatStyle.MAINE_COON, false, false),
                                    Triple(CatStyle.MAINE_COON, true, false),
                                    Triple(CatStyle.MAINE_COON, true, true),
                ).forEach { (style, black, dark) ->
                    Row(modifier = Modifier.background(if (dark) Color(0xFF111827) else Color(0xFFF4F7FB))) {
                        CatActivity.entries.forEach { activity ->
                            StyledCat(
                                style = style,
                                black = black,
                                dark = dark,
                                activity = { activity },
                                facingRight = { true },
                                speed = { 0f },
                                purring = { false },
                                animate = false,
                                modifier = Modifier.padding(3.dp).size(64.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    /** 陽台大碗＋全部擺飾，碗從滿到空各一排：額度多寡的樣子一次看完。 */
    @Test
    fun balconyWithAllDecor() {
        captureRoboImage(filePath = "src/test/roborazzi/balcony_all_decor.png") {
            Column {
                listOf(1f to com.kmnexus.codexmeter.domain.cat.CatSnack.DRIED_FISH,
                    0.6f to com.kmnexus.codexmeter.domain.cat.CatSnack.DRIED_FISH,
                    0.25f to com.kmnexus.codexmeter.domain.cat.CatSnack.KIBBLE,
                    0.08f to com.kmnexus.codexmeter.domain.cat.CatSnack.DRIED_FISH,
                    0f to com.kmnexus.codexmeter.domain.cat.CatSnack.DRIED_FISH).forEachIndexed { i, (fill, snack) ->
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        modifier = Modifier.background(Color(0xFFF4F7FB)).size(width = 420.dp, height = 96.dp),
                    ) {
                        val unitDp = maxHeight / 64f
                        BalconyScene(
                            fill = fill,
                            locked = false,
                            snack = snack,
                            feedSerial = 0,
                            decor = if (i == 0) com.kmnexus.codexmeter.domain.cat.Decor.entries.toSet() else emptySet(),
                            stageUnits = maxWidth / unitDp,
                            unitDp = unitDp,
                            animate = false,
                        )
                    }
                }
            }
        }
    }
}
