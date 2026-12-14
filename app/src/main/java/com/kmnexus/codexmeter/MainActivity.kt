package com.kmnexus.codexmeter

import com.kmnexus.codexmeter.domain.theme.CatStyle
import com.kmnexus.codexmeter.domain.theme.ColorTheme
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kmnexus.codexmeter.domain.theme.resolveDarkAppearance
import com.kmnexus.codexmeter.ui.navigation.CodexMeterNavHost
import com.kmnexus.codexmeter.ui.navigation.CodexMeterRoute
import com.kmnexus.codexmeter.ui.theme.CodexMeterFontScheme
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val codexMeterApp = application as CodexMeterApp
        val launchDestinationValue = intent?.getStringExtra(CodexMeterRoute.EXTRA_LAUNCH_DESTINATION)
        val startDestination = CodexMeterRoute.startRouteForLaunchDestination(launchDestinationValue)
        setContent {
            val themeMode by codexMeterApp.appearancePreferenceStore.themeMode
                .collectAsStateWithLifecycle(initialValue = codexMeterApp.initialThemeMode)
            val darkAppearance = resolveDarkAppearance(themeMode, isSystemInDarkTheme())
            val catEffects by codexMeterApp.appearancePreferenceStore.catEffects
                .collectAsStateWithLifecycle(initialValue = com.kmnexus.codexmeter.domain.theme.CatEffectsLevel.FULL)

            val look = codexMeterApp.appearancePreferenceStore.collectLook()

            SyncSystemBars(darkAppearance)

            CodexMeterTheme(
                themeMode = themeMode,
                fontScheme = CodexMeterFontScheme.MonoFocusGeistMono,
                colorTheme = look.colorTheme,
                oledBlack = look.oledBlack,
            ) {
              androidx.compose.runtime.CompositionLocalProvider(
                  com.kmnexus.codexmeter.ui.home.LocalCatEffects provides catEffects,
                  com.kmnexus.codexmeter.ui.home.LocalCatStyle provides look.catStyle,
                  com.kmnexus.codexmeter.ui.home.LocalCatMemoryStore provides codexMeterApp.catMemoryStore,
                  com.kmnexus.codexmeter.ui.home.LocalServiceStatusReader provides codexMeterApp.serviceStatusReader,
              ) {
                CodexMeterNavHost(
                    startDestination = startDestination,
                    launchDestinationValue = launchDestinationValue,
                    updatePreferenceStore = codexMeterApp.updatePreferenceStore,
                    deviceCodeLoginControllers = codexMeterApp.deviceCodeLoginControllers,
                    deviceCodeLoginNotifiers = codexMeterApp.deviceCodeLoginNotifiers,
                    deviceCodeLoginNotifier = codexMeterApp.deviceCodeLoginNotifier,
                    accountListUseCase = codexMeterApp.accountListUseCase,
                    accountDeleteUseCase = codexMeterApp.accountDeleteUseCase,
                    defaultAccountSelectUseCase = codexMeterApp.defaultAccountSelectUseCase,
                    accountRenameUseCase = codexMeterApp.accountRenameUseCase,
                    accountQuotaAlertEvaluationRequester = codexMeterApp.accountQuotaAlertEvaluationRequester,
                    accountRefreshAllUseCase = codexMeterApp.accountRefreshAllUseCase,
                    homeCurrentQuotaStateLoader = codexMeterApp.homeCurrentQuotaStateLoader,
                    homeRefreshUseCase = codexMeterApp.homeRefreshUseCase,
                    homeTrendHistoryLoader = codexMeterApp.homeTrendHistoryLoader,
                    retentionPreferenceStore = codexMeterApp.retentionPreferenceStore,
                    notificationPreferenceStore = codexMeterApp.notificationPreferenceStore,
                    backgroundRefreshStatusReader = codexMeterApp.backgroundRefreshStatusReader,
                    settingsDiagnosticsReader = codexMeterApp.settingsDiagnosticsReader,
                    quotaHistoryClearUseCase = codexMeterApp.quotaHistoryClearUseCase,
                    appUpdateChecker = codexMeterApp.appUpdateChecker,
                    appUpdateDownloader = codexMeterApp.appUpdateDownloader,
                    apiKeyLoginUseCase = codexMeterApp.apiKeyLoginUseCase,
                    currencyPreferenceReader = codexMeterApp.currencyPreferenceReader,
                    exchangeRateReader = codexMeterApp.exchangeRateReader,
                    notificationWindowChoicesLoader = codexMeterApp.notificationWindowChoicesLoader,
                    currencyPreferenceStore = codexMeterApp.currencyPreferenceStore,
                    appearancePreferenceStore = codexMeterApp.appearancePreferenceStore,
                )
              }
            }
        }
    }

    /** 狀態列、導覽列的圖示顏色跟著深淺色走（淺底配深圖示）。 */
    @Suppress("FunctionNaming") // Compose 元件
    @androidx.compose.runtime.Composable
    private fun SyncSystemBars(darkAppearance: Boolean) {
        val view = LocalView.current
        if (view.isInEditMode) return
        SideEffect {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkAppearance
            controller.isAppearanceLightNavigationBars = !darkAppearance
        }
    }
}

/** 外觀設定：配色主題、OLED 純黑、貓咪畫風，一起讀。 */
private data class Look(val colorTheme: ColorTheme, val oledBlack: Boolean, val catStyle: CatStyle)

@androidx.compose.runtime.Composable
private fun com.kmnexus.codexmeter.domain.theme.AppearancePreferenceStore.collectLook(): Look {
    val theme by colorTheme.collectAsStateWithLifecycle(initialValue = ColorTheme.AIR_GLASS)
    val oled by oledBlack.collectAsStateWithLifecycle(initialValue = false)
    val style by catStyle.collectAsStateWithLifecycle(initialValue = CatStyle.ROUND)
    return Look(theme, oled, style)
}
