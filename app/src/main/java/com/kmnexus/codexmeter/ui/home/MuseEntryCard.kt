@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.core.net.toUri
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.components.LiquidGlassSurfaceRole
import com.kmnexus.codexmeter.ui.components.QmLiquidGlassSurface
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing

/**
 * Muse 測試版入口：點了只是打開 Muse，讓人自己看額度。
 * 不登入、不連線、不抓數字：Meta 服務條款不准未經同意用自動化方式存取（2026-12-22 阿蝕選的做法）。
 * 所以也不登記在 ProviderRegistry；要拿掉就刪這個檔和 HomeScreen 裡那一行。
 */
@Composable
internal fun MuseEntryCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    QmLiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CORNER))
            .clickable(role = Role.Button) {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, MUSE_URL.toUri()))
                } catch (_: ActivityNotFoundException) {
                    // 手機上沒有能開網頁的 App：沒東西可開，保持原畫面，不要當掉
                }
            },
        role = LiquidGlassSurfaceRole.Card,
        cornerRadius = CORNER,
        contentPadding = PaddingValues(horizontal = CodexMeterSpacing.lg, vertical = CodexMeterSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs)) {
            Text(
                text = stringResource(R.string.home_muse_entry_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.home_muse_entry_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val MUSE_URL = "https://muse.ai/"
private val CORNER = 20.dp
