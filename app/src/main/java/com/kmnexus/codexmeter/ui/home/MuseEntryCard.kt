@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.ui.components.LiquidGlassSurfaceRole
import com.kmnexus.codexmeter.ui.components.QmLiquidGlassSurface
import com.kmnexus.codexmeter.ui.muse.MuseQuotaActivity
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing

/** Muse 不會自己更新，從這裡打開分享／手動輸入的小視窗。 */
@Composable
internal fun MuseEntryCard(uiState: HomeUiState, modifier: Modifier = Modifier) {
    val mode = MuseCardMode.from(uiState) ?: return
    val context = LocalContext.current
    QmLiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CORNER))
            .clickable(role = Role.Button) { context.startActivity(MuseQuotaActivity.intent(context)) },
        role = LiquidGlassSurfaceRole.Card,
        cornerRadius = CORNER,
        contentPadding = PaddingValues(horizontal = CodexMeterSpacing.lg, vertical = CodexMeterSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs)) {
            Text(
                text = stringResource(mode.titleResId),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(mode.hintResId),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val CORNER = 20.dp
