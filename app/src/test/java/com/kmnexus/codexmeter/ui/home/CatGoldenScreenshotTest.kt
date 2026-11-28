package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziComposeLocaleOption
import com.github.takahirom.roborazzi.RoborazziComposeOptions
import com.github.takahirom.roborazzi.RoborazziComposeSizeOption
import com.github.takahirom.roborazzi.captureRoboImage
import com.kmnexus.codexmeter.domain.cat.CatMemory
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
    fun catFamilyLightAndDark() = capture("cat_family", CatMemory().adoptedBlack("墨點"))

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
