package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.ui.home.drawKeepsake
import com.kmnexus.codexmeter.ui.home.howRes
import com.kmnexus.codexmeter.ui.home.nameRes
import com.kmnexus.codexmeter.ui.home.tint
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/**
 * 陽台紀念品櫃：2×4 固定格子。已解鎖的彩色、點一下擺上陽台（再點一次收起來）；
 * 沒解鎖的灰色剪影，下面寫怎麼拿到。沒有任何每日任務或倒數。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun KeepsakeSheet(
    unlocked: Set<Keepsake>,
    displayed: Keepsake?,
    onToggle: (Keepsake) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = CodexMeterSpacing.lg).height(SHEET_HEIGHT),
            verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.settings_cat_keepsakes_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.settings_cat_keepsakes_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Keepsake.entries.chunked(COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
                    row.forEach { keepsake ->
                        KeepsakeCell(
                            keepsake = keepsake,
                            unlocked = keepsake in unlocked,
                            displayed = keepsake == displayed,
                            onClick = { onToggle(keepsake) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun KeepsakeCell(
    keepsake: Keepsake,
    unlocked: Boolean,
    displayed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CodexMeterTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .height(CELL_HEIGHT)
            .border(BorderStroke(if (displayed) 2.dp else 1.dp, if (displayed) colors.accent else colors.border), shape)
            .clickable(enabled = unlocked, onClick = onClick)
            .padding(CodexMeterSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val fill = if (unlocked) keepsake.tint() else Color.Gray.copy(alpha = 0.35f)
        val ink = if (unlocked) colors.primary.copy(alpha = 0.7f) else Color.Gray.copy(alpha = 0.5f)
        Canvas(modifier = Modifier.size(ICON_SIZE)) {
            val unit = size.minDimension / KEEPSAKE_UNITS
            scale(unit, unit, pivot = Offset.Zero) { drawKeepsake(keepsake, Offset.Zero, fill, ink) }
        }
        Text(
            text = stringResource(if (unlocked) keepsake.nameRes() else keepsake.howRes()),
            style = MaterialTheme.typography.labelSmall,
            color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val COLUMNS = 4
private const val KEEPSAKE_UNITS = 18f
private val SHEET_HEIGHT = 340.dp
private val CELL_HEIGHT = 96.dp
private val ICON_SIZE = 40.dp
