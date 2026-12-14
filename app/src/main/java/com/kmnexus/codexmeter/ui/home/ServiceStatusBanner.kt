@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.status.ServiceStatus
import com.kmnexus.codexmeter.domain.status.ServiceStatusLevel
import com.kmnexus.codexmeter.domain.status.ServiceStatusReader
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.ui.components.LiquidGlassSurfaceRole
import com.kmnexus.codexmeter.ui.components.QmLiquidGlassSurface
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/**
 * 讀官方狀態頁的來源。正式 App 在 MainActivity 提供；預覽、截圖測試沒提供就是「讀不到」，不顯示。
 * 用 CompositionLocal 傳，不用一路加參數穿過導覽和首頁。
 */
val LocalServiceStatusReader = staticCompositionLocalOf { ServiceStatusReader { null } }

/**
 * 官方服務出狀況時，在額度卡上面放一條提醒：分得出是「額度用完」還是「官方掛了」。
 * 正常、沒資料、這家沒登記狀態頁 → 什麼都不畫（保持首頁乾淨）。
 */
@Composable
internal fun ServiceStatusBanner(providerId: ProviderId?) {
    val reader = LocalServiceStatusReader.current
    // 只看目前這個帳號那一家；換帳號就重查（讀取端自己有 5 分鐘快取）
    val status by produceState<ServiceStatus?>(initialValue = null, providerId, reader) {
        value = providerId?.let { reader.read(it) }
    }
    ServiceStatusRow(status = status, providerId = providerId)
}

@Composable
private fun ServiceStatusRow(status: ServiceStatus?, providerId: ProviderId?) {
    if (status == null || status.level == ServiceStatusLevel.Operational) return
    val providerName = ProviderRegistry.all.firstOrNull { it.providerId == providerId }?.displayName.orEmpty()
    val color = when (status.level) {
        ServiceStatusLevel.Minor -> CodexMeterTheme.colors.warning
        else -> CodexMeterTheme.colors.danger
    }
    val titleRes = when (status.level) {
        ServiceStatusLevel.Minor -> R.string.home_service_status_minor
        else -> R.string.home_service_status_major
    }
    QmLiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        role = LiquidGlassSurfaceRole.Card,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = CodexMeterSpacing.lg, vertical = CodexMeterSpacing.md),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
            Column {
                Text(
                    text = stringResource(titleRes, providerName),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = status.description ?: stringResource(R.string.home_service_status_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
