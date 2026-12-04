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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 麻糬圓貓的每個動作排成一張圖（淺色底、深色底各一排黑貓）：改畫法之後一眼看出哪個歪掉。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1000dp-h700dp")
class RoundCatGoldenScreenshotTest {
    @Test
    fun allActivities() {
        captureRoboImage(filePath = "src/test/roborazzi/round_cat_activities.png") {
            Column {
                listOf(
                    RoundCatPalette.Orange to Color(0xFFF4F7FB),
                    RoundCatPalette.black(false) to Color(0xFFF4F7FB),
                    RoundCatPalette.black(true) to Color(0xFF111827),
                ).forEach { (palette, bg) ->
                    Row(modifier = Modifier.background(bg)) {
                        CatActivity.entries.forEach { activity ->
                            RoundCat(
                                palette = palette,
                                activity = { activity },
                                facingRight = { true },
                                speed = { 0f },
                                purring = { false },
                                animate = false,
                                modifier = Modifier.padding(4.dp).size(68.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
