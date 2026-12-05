package com.kmnexus.codexmeter.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle

/** 會跑跳的畫風（麻糬圓貓、流線貓）共用的入口：同一套動作，依設定換畫法。 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；每個參數都是畫一隻貓必要的即時狀態
@Composable
internal fun StyledCat(
    style: CatStyle,
    black: Boolean,
    dark: Boolean,
    activity: () -> CatActivity,
    facingRight: () -> Boolean,
    speed: () -> Float,
    purring: () -> Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    if (style == CatStyle.SLEEK) {
        // 深色模式的黑貓用發光線稿那一列，不然黑貓會融進深色背景
        val sheet = when {
            !black -> SpriteSheet.SAND
            dark -> SpriteSheet.OUTLINE_DARK
            else -> SpriteSheet.BLACK
        }
        SpriteCat(sheet, activity, facingRight, speed, purring, animate, modifier)
    } else {
        RoundCat(
            palette = if (black) RoundCatPalette.black(dark) else RoundCatPalette.Orange,
            activity = activity,
            facingRight = facingRight,
            speed = speed,
            purring = purring,
            animate = animate,
            modifier = modifier,
        )
    }
}
