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

/** 麻糬圓貓、水墨貓的每個動作排成一張圖（橘貓、黑貓淺色底、黑貓深色底）：改畫法之後一眼看出哪個歪掉。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1000dp-h500dp")
class RoundCatGoldenScreenshotTest {
    @Test
    fun allActivities() {
        captureRoboImage(filePath = "src/test/roborazzi/round_cat_activities.png") {
            Column {
                listOf(
                                    Triple(CatStyle.ROUND, false, false),
                                    Triple(CatStyle.ROUND, true, false),
                                    Triple(CatStyle.ROUND, true, true),
                                    Triple(CatStyle.INK, false, false),
                                    Triple(CatStyle.INK, true, false),
                                    Triple(CatStyle.INK, true, true),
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

    /** 陽台大碗＋全部擺飾：買齊之後陽台長怎樣。 */
    @Test
    fun balconyWithAllDecor() {
        captureRoboImage(filePath = "src/test/roborazzi/balcony_all_decor.png") {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.background(Color(0xFFF4F7FB)).size(width = 400.dp, height = 82.dp),
            ) {
                val unitDp = maxHeight / 64f
                BalconyScene(
                    fill = 0.8f,
                    locked = false,
                    snack = com.kmnexus.codexmeter.domain.cat.CatSnack.DRIED_FISH,
                    feedSerial = 0,
                    decor = com.kmnexus.codexmeter.domain.cat.Decor.entries.toSet(),
                    stageUnits = maxWidth / unitDp,
                    unitDp = unitDp,
                    animate = false,
                )
            }
        }
    }
}
