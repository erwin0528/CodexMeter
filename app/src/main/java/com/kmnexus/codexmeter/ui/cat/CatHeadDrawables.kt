package com.kmnexus.codexmeter.ui.cat

import androidx.annotation.DrawableRes
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatHeadMood

/** 貓頭表情對應的向量圖；小工具跟通知共用。 */
@DrawableRes
fun CatHeadMood.drawableRes(): Int = when (this) {
    CatHeadMood.Hungry -> R.drawable.ic_cat_head_hungry
    CatHeadMood.Content -> R.drawable.ic_cat_head_content
    CatHeadMood.Sleepy -> R.drawable.ic_cat_head_sleepy
}
