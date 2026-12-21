package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.ProviderPools

/**
 * 帳號列下面一行「額度池」：同一家的帳號合起來看，平均還剩多少、幾碗還能用。
 * 例：「Gemini ×2 平均剩 64%（2 碗能用）· Claude 剩 40%」。只有兩個以上帳號才顯示。
 * 高度跟著字走，不能鎖死：系統字放大時會把字的下半截切掉。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun HomePoolLine(choices: List<HomeAccountChoiceUi>) {
    if (choices.size < MIN_ACCOUNTS) return
    val pools = ProviderPools.aggregate(
        choices.map { ProviderPools.Input(it.providerId.value, it.remainingPercent, stale = false) },
    )
    if (pools.isEmpty()) return
    val parts = pools.map { pool ->
        val name = providerLabel(pool.providerKey)
        if (pool.accounts > 1) {
            stringResource(R.string.home_pool_multi, name, pool.accounts, pool.averageRemaining, pool.withQuota)
        } else {
            stringResource(R.string.home_pool_single, name, pool.averageRemaining)
        }
    }
    Text(
        text = parts.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = POOL_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().heightIn(min = POOL_ROW_MIN_HEIGHT),
    )
}

/** provider id 轉成顯示名稱：gemini → Gemini、zai → Zai。 */
internal fun providerLabel(providerKey: String): String =
    providerKey.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }

private const val MIN_ACCOUNTS = 2
private const val POOL_MAX_LINES = 2
private val POOL_ROW_MIN_HEIGHT = 18.dp
