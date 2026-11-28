package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.domain.cat.CatHead
import com.kmnexus.codexmeter.domain.cat.CatHeadMood
import com.kmnexus.codexmeter.ui.cat.drawableRes
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziComposeLocaleOption
import com.github.takahirom.roborazzi.RoborazziComposeOptions
import com.github.takahirom.roborazzi.RoborazziComposeSizeOption
import com.github.takahirom.roborazzi.captureRoboImage
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatProgress
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.domain.cat.InMemoryCatMemoryStore
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import com.kmnexus.codexmeter.ui.pinGoldenEnvironment
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.time.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 貓陽台的截圖：淺色、深色各一張，確認毛色在兩種背景上都看得清楚。 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CatGoldenScreenshotTest {
    @Test
    fun catTerraceLightAndDark() = capture("cat_terrace", CatMemory())

    @Test
    fun catFamilyLightAndDark() = capture(
        "cat_family",
        CatMemory().adoptedBlack("墨點").copy(
            progress = CatProgress(keepsakes = setOf(Keepsake.GOLD_RIM), displayedKeepsake = Keepsake.GOLD_RIM),
        ),
    )

    /** 帳號、設定分頁上站在分頁列上緣散步的兩隻貓（剛摸過橘貓，冒出泡泡）。 */
    @Test
    fun roamingCatsOnTabBar() {
        listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark").forEach { (mode, suffix) ->
            pinGoldenEnvironment {
                captureRoboImage(
                    filePath = "src/test/roborazzi/cat_roaming_$suffix.png",
                    roborazziComposeOptions = RoborazziComposeOptions.Builder()
                        .addOption(RoborazziComposeLocaleOption("zh-rTW"))
                        .addOption(RoborazziComposeSizeOption(360, 90))
                        .build(),
                ) {
                    val store = InMemoryCatMemoryStore(CatMemory().adoptedBlack("墨點"))
                    CompositionLocalProvider(LocalCatMemoryStore provides store) {
                        CodexMeterTheme(themeMode = mode) {
                            Surface(modifier = Modifier.fillMaxSize()) {
                                RoamingCats()
                            }
                        }
                    }
                }
            }
        }
    }

    /** 八枚陽台紀念品的小圖。 */
    @Test
    fun keepsakeIcons() {
        pinGoldenEnvironment {
            captureRoboImage(
                filePath = "src/test/roborazzi/cat_keepsakes.png",
                roborazziComposeOptions = RoborazziComposeOptions.Builder()
                    .addOption(RoborazziComposeSizeOption(400, 56))
                    .build(),
            ) {
                Row {
                    Keepsake.entries.forEach { keepsake ->
                        androidx.compose.foundation.Canvas(modifier = Modifier.size(48.dp)) {
                            val unit = size.minDimension / 18f
                            scale(unit, unit, pivot = Offset.Zero) {
                                drawKeepsake(keepsake, Offset.Zero, keepsake.tint(), Color.DarkGray)
                            }
                        }
                    }
                }
            }
        }
    }

    /** 小工具、通知用的三種靜態貓頭。 */
    @Test
    fun staticCatHeads() {
        pinGoldenEnvironment {
            captureRoboImage(
                filePath = "src/test/roborazzi/cat_heads.png",
                roborazziComposeOptions = RoborazziComposeOptions.Builder()
                    .addOption(RoborazziComposeSizeOption(460, 72))
                    .build(),
            ) {
                Row {
                    val heads = CatHeadMood.entries.map { CatHead(it) } +
                        CatHead(CatHeadMood.Content, fed = true) +
                        CatHeadMood.entries.map { CatHead(it, black = true) }
                    heads.forEach { head ->
                        Image(
                            painter = painterResource(head.drawableRes()),
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }
            }
        }
    }

    private fun capture(name: String, memory: CatMemory) {
        listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark").forEach { (mode, suffix) ->
            pinGoldenEnvironment {
                captureRoboImage(
                    filePath = "src/test/roborazzi/${name}_$suffix.png",
                    roborazziComposeOptions = RoborazziComposeOptions.Builder()
                        .addOption(RoborazziComposeLocaleOption("zh-rTW"))
                        .addOption(RoborazziComposeSizeOption(360, 200))
                        .build(),
                ) {
                    CompositionLocalProvider(LocalCatMemoryStore provides InMemoryCatMemoryStore(memory)) {
                        CodexMeterTheme(themeMode = mode) {
                            Surface(modifier = Modifier.fillMaxSize()) {
                                HomeMascotCard(
                                    state = HomeMascotState(mood = HomeMascotMood.Hungry, remainingPercent = 80),
                                    now = LocalDateTime.of(2026, 11, 28, 15, 0),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
