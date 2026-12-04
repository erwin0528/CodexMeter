package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/** 2D 側面貓的每個姿勢排成一張圖：改畫法之後一眼看出哪個姿勢歪掉。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1000dp-h700dp")
class SideCatGoldenScreenshotTest {
    @Test
    fun allPoses() {
        captureRoboImage(filePath = "src/test/roborazzi/side_cat_poses.png") {
            Column(modifier = Modifier.background(Color(0xFFF4F7FB))) {
                listOf(CatCoat.Ginger, CatCoat.night(false)).forEach { coat ->
                    CatActivity.entries.chunked(5).forEach { row ->
                        Row {
                            row.forEach { activity ->
                                SideCat(
                                    coat = coat,
                                    activity = { activity },
                                    facingRight = { true },
                                    speed = { 0f },
                                    falling = { activity == CatActivity.Air && coat.moon != null },
                                    animate = false,
                                    modifier = Modifier.size(width = 192.dp, height = 132.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
