package com.kmnexus.codexmeter.ui.home

import androidx.annotation.StringRes
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.providers.ProviderRegistry

/** 首頁這張 Muse 卡現在該講什麼。 */
internal enum class MuseCardMode(@get:StringRes val titleResId: Int, @get:StringRes val hintResId: Int) {
    Setup(R.string.home_muse_entry_title, R.string.home_muse_entry_hint),
    Update(R.string.home_muse_update_title, R.string.home_muse_update_hint),
    NoNumber(R.string.home_muse_empty_title, R.string.home_muse_empty_hint),
    ;

    companion object {
        /**
         * 還沒加 Muse：放設定入口。正在看 Muse：放更新入口。
         * 加了但在看別家就不放（帳號膠囊已經有 Muse，不要出現兩個）。
         */
        fun from(uiState: HomeUiState): MuseCardMode? {
            val added = uiState.accountChoices.any { it.providerId == ProviderRegistry.MUSE }
            return when {
                ProviderRegistry.configOrNull(ProviderRegistry.MUSE) == null -> null
                uiState.account?.providerId == ProviderRegistry.MUSE ->
                    if (uiState.quotaCards.isEmpty()) NoNumber else Update
                added || uiState.contentStatus == HomeContentStatus.Loading -> null
                else -> Setup
            }
        }
    }
}
