package com.kmnexus.codexmeter.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle

/** 會跑跳的畫風（麻糬圓貓、胖胖貓、緬因貓）共用的入口：同一套動作，依設定換畫法。 */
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
    val sheet = spriteSheetFor(style, black, dark)
    if (sheet != null) {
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

/**
 * 用套圖畫的畫風要用哪一張；麻糬圓貓（用程式畫）回傳 null。
 * 胖胖貓的黑貓在深色模式用發光線稿那張，不然會融進深色背景；
 * 緬因貓的「黑貓」是銀虎斑，深淺背景都看得清楚，不用另外一張。
 */
internal fun spriteSheetFor(style: CatStyle, black: Boolean, dark: Boolean): SpriteSheet? = when (style) {
    CatStyle.CHUBBY -> when {
        !black -> SpriteSheet.CHUBBY_ORANGE
        dark -> SpriteSheet.CHUBBY_OUTLINE_DARK
        else -> SpriteSheet.CHUBBY_BLACK
    }
    CatStyle.MAINE_COON -> if (black) SpriteSheet.MAINE_COON_SILVER else SpriteSheet.MAINE_COON_BROWN
    CatStyle.ROUND, CatStyle.CLASSIC -> null
}
