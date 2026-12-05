package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.BuyResult
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatShop
import com.kmnexus.codexmeter.domain.cat.Decor
import com.kmnexus.codexmeter.ui.home.drawDecorIcon
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/**
 * 陽台小舖：用小魚乾買擺飾，買了自動擺上陽台，點「擺在陽台／收起來了」可以切換。
 * 純虛擬：沒有真錢、沒有廣告、沒有抽卡，也沒有限時特價。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun CatShopSheet(
    memory: CatMemory,
    onBuy: (Decor) -> Unit,
    onToggle: (Decor) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CodexMeterSpacing.lg)
                .padding(bottom = CodexMeterSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm),
        ) {
            Text(text = stringResource(R.string.cat_shop_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.cat_shop_balance, memory.progress.fishCoins),
                style = MaterialTheme.typography.titleSmall,
                color = CodexMeterTheme.colors.accent,
            )
            Text(
                text = stringResource(R.string.cat_shop_hint, CatShop.DAILY_CAP),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Decor.entries.forEach { decor ->
                DecorRow(decor, memory, onBuy, onToggle)
            }
        }
    }
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun DecorRow(decor: Decor, memory: CatMemory, onBuy: (Decor) -> Unit, onToggle: (Decor) -> Unit) {
    val colors = CodexMeterTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(ICON)) {
            val unit = size.height / ICON_UNITS
            scale(unit, unit, pivot = Offset.Zero) { drawDecorIcon(decor, colors.primary, colors.accent) }
        }
        Text(
            text = stringResource(decor.nameRes()),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = CodexMeterSpacing.sm),
        )
        when (CatShop.canBuy(memory, decor)) {
            BuyResult.ALREADY_OWNED -> {
                val shown = decor in CatShop.shown(memory)
                TextButton(onClick = { onToggle(decor) }, modifier = Modifier.width(BUTTON_WIDTH)) {
                    Text(
                        stringResource(if (shown) R.string.cat_shop_owned_shown else R.string.cat_shop_owned_hidden),
                        maxLines = 1,
                    )
                }
            }
            BuyResult.BOUGHT -> FilledTonalButton(onClick = { onBuy(decor) }, modifier = Modifier.width(BUTTON_WIDTH)) {
                Text("🐟 " + stringResource(R.string.cat_shop_buy, decor.price), maxLines = 1)
            }
            BuyResult.NOT_ENOUGH -> TextButton(onClick = {}, enabled = false, modifier = Modifier.width(BUTTON_WIDTH)) {
                Text("🐟 " + stringResource(R.string.cat_shop_buy, decor.price), maxLines = 1)
            }
        }
    }
}

internal fun Decor.nameRes(): Int = when (this) {
    Decor.PLANT -> R.string.decor_plant
    Decor.LANTERN -> R.string.decor_lantern
    Decor.CAT_BED -> R.string.decor_cat_bed
    Decor.FISH_CUSHION -> R.string.decor_fish_cushion
    Decor.SCRATCH_POST -> R.string.decor_scratch_post
    Decor.STAR_GARLAND -> R.string.decor_star_garland
    Decor.BOX_CASTLE -> R.string.decor_box_castle
}

private val ROW_HEIGHT = 52.dp
private val ICON = 40.dp
private val BUTTON_WIDTH = 116.dp
private const val ICON_UNITS = 40f
