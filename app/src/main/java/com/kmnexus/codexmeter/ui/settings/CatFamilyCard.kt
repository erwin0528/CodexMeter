package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatBond
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.bond
import com.kmnexus.codexmeter.domain.cat.CatShop
import com.kmnexus.codexmeter.domain.cat.displayKeepsake
import com.kmnexus.codexmeter.ui.home.CatNameDialog
import com.kmnexus.codexmeter.ui.home.LocalCatMemoryStore
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import kotlinx.coroutines.launch

/** 開哪個取名視窗。 */
private enum class CatNaming { Ginger, Black, Adopt }

/**
 * 設定頁的「貓咪家族」：兩隻貓改名、收編黑貓、讓黑貓去陽台外散步（收起來）。
 * 跟首頁一樣透過 CatMemoryStore 介面讀寫，不直接碰存檔。
 */
// Compose 元件；幾列設定、取名視窗、紀念品櫃放一起比較好對照（分支多是「黑貓收編了沒」）
@Suppress("FunctionNaming", "LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun CatFamilyCard() {
    val store = LocalCatMemoryStore.current
    val memory by store.memory.collectAsState(initial = CatMemory())
    val scope = rememberCoroutineScope()
    var naming by rememberSaveable { mutableStateOf<CatNaming?>(null) }
    var showKeepsakes by rememberSaveable { mutableStateOf(false) }
    var showShop by rememberSaveable { mutableStateOf(false) }
    val gingerName = memory.gingerName.ifBlank { stringResource(R.string.home_cat_ginger_default_name) }
    val blackName = memory.blackName.ifBlank { stringResource(R.string.home_cat_black_default_name) }

    SettingsSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs)) {
            CatRow(text = stringResource(R.string.settings_cat_ginger_row, gingerName)) {
                TextButton(onClick = { naming = CatNaming.Ginger }) {
                    Text(stringResource(R.string.settings_cat_rename))
                }
            }
            if (memory.blackAdopted) {
                CatRow(text = stringResource(R.string.settings_cat_black_row, blackName)) {
                    TextButton(onClick = { naming = CatNaming.Black }) {
                        Text(stringResource(R.string.settings_cat_rename))
                    }
                }
                CatRow(text = stringResource(R.string.settings_cat_bond, stringResource(memory.bond.labelRes()))) {}
                CatRow(text = stringResource(R.string.settings_cat_black_home)) {
                    Switch(
                        checked = !memory.blackAway,
                        onCheckedChange = { home -> scope.launch { store.update { it.blackAway(!home) } } },
                    )
                }
            } else {
                CatRow(text = stringResource(R.string.settings_cat_black_not_adopted)) {
                    TextButton(onClick = { naming = CatNaming.Adopt }) {
                        Text(stringResource(R.string.settings_cat_black_adopt))
                    }
                }
            }
            CatRow(text = stringResource(R.string.settings_cat_roam)) {
                Switch(
                    checked = memory.roamOtherTabs,
                    onCheckedChange = { roam -> scope.launch { store.update { it.copy(roamOtherTabs = roam) } } },
                )
            }
            CatRow(text = stringResource(R.string.settings_cat_keepsakes, memory.progress.keepsakes.size)) {
                TextButton(onClick = { showKeepsakes = true }) {
                    Text(stringResource(R.string.settings_cat_keepsakes_open))
                }
            }
            CatRow(text = stringResource(R.string.cat_shop_open, memory.progress.fishCoins)) {
                TextButton(onClick = {
                    // 第一次打開送試用金，馬上就能買幾樣試試
                    scope.launch { store.update(CatShop::withTrialGrant) }
                    showShop = true
                }) {
                    Text(stringResource(R.string.settings_cat_keepsakes_open))
                }
            }
        }
    }

    if (showKeepsakes) {
        KeepsakeSheet(
            unlocked = memory.progress.keepsakes,
            displayed = memory.progress.displayedKeepsake,
            onToggle = { keepsake ->
                scope.launch {
                    store.update {
                        it.displayKeepsake(if (it.progress.displayedKeepsake == keepsake) null else keepsake)
                    }
                }
            },
            onDismiss = { showKeepsakes = false },
        )
    }

    if (showShop) {
        CatShopSheet(
            memory = memory,
            onBuy = { decor -> scope.launch { store.update { CatShop.buy(it, decor) } } },
            onToggle = { decor -> scope.launch { store.update { CatShop.toggleShown(it, decor) } } },
            onDismiss = { showShop = false },
        )
    }

    naming?.let { target ->
        val adopt = target == CatNaming.Adopt
        CatNameDialog(
            title = if (adopt) {
                stringResource(R.string.cat_adopt_title)
            } else {
                stringResource(R.string.cat_rename_title, if (target == CatNaming.Ginger) gingerName else blackName)
            },
            message = if (adopt) stringResource(R.string.cat_adopt_message) else null,
            initialName = when (target) {
                CatNaming.Ginger -> gingerName
                CatNaming.Black -> blackName
                CatNaming.Adopt -> stringResource(R.string.home_cat_black_default_name)
            },
            confirmLabel = stringResource(if (adopt) R.string.cat_adopt_confirm else R.string.cat_rename_confirm),
            dismissLabel = stringResource(if (adopt) R.string.cat_adopt_later else R.string.cat_cancel),
            onConfirm = { name ->
                naming = null
                scope.launch {
                    store.update {
                        when (target) {
                            CatNaming.Ginger -> it.renamedGinger(name)
                            CatNaming.Black -> it.renamedBlack(name)
                            CatNaming.Adopt -> it.adoptedBlack(name)
                        }
                    }
                }
            },
            onDismiss = { naming = null },
        )
    }
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun CatRow(text: String, trailing: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

private fun CatBond.labelRes(): Int = when (this) {
    CatBond.NEW_ROOMMATES -> R.string.cat_bond_new
    CatBond.BUDDIES -> R.string.cat_bond_buddies
    CatBond.BEST_FRIENDS -> R.string.cat_bond_best
}
