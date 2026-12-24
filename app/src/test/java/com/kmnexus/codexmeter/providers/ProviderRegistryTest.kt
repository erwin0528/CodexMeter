package com.kmnexus.codexmeter.providers

import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.QuotaFreshnessLimits
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderRegistryTest {
    @Test
    fun all_containsCodex() {
        val codex = ProviderRegistry.all.find { it.providerId == ProviderId("codex") }
        assertNotNull(codex)
        assertTrue(codex!!.isDefault)
    }

    @Test
    fun configFor_returnsCorrectProvider() {
        val config = ProviderRegistry.configFor(ProviderId("codex"))
        assertEquals("Codex", config.displayName)
        assertEquals(ProviderAuthKind.OAuthWebView, config.authKind)
    }

    @Test
    fun defaultProvider_isCodex() {
        assertEquals(ProviderId("codex"), ProviderRegistry.defaultProvider().providerId)
    }

    @Test
    fun deepseekProvider_hasBalanceSupport() {
        val ds = ProviderRegistry.configFor(ProviderId("deepseek"))
        assertTrue(ds.supportsBalance)
        assertEquals(ProviderAuthKind.ApiKeyImport, ds.authKind)
    }

    @Test
    fun zaiBalanceProviderIsApiKeyBalance() {
        val config = ProviderRegistry.configFor(com.kmnexus.codexmeter.domain.model.ProviderId("zai_balance"))
        assertEquals(ProviderAuthKind.ApiKeyImport, config.authKind)
        assertTrue(config.supportsBalance)
        assertEquals("z.ai API", config.displayName)
    }

    @Test
    fun zaiCodingPlanProvider_hasRenamedDisplayName() {
        assertEquals("z.ai Coding Plan", ProviderRegistry.configFor(ProviderId("zai")).displayName)
    }

    @Test
    fun grokProvider_isDeviceCodeLogin() {
        val config = ProviderRegistry.configFor(ProviderRegistry.GROK)
        assertEquals(ProviderAuthKind.DeviceCodeLogin, config.authKind)
        assertEquals("Grok", config.displayName)
        assertFalse(config.supportsBalance)
        assertFalse(config.isDefault)
    }

    @Test
    fun kimiCodeProvider_isApiKeyImportRightAfterKimi() {
        val config = ProviderRegistry.configFor(ProviderRegistry.KIMI_CODE)
        assertEquals("Kimi Code API", config.displayName)
        assertEquals(ProviderAuthKind.ApiKeyImport, config.authKind)
        assertFalse(config.supportsBalance)
        assertFalse(config.isDefault)
        assertEquals(
            com.kmnexus.codexmeter.R.drawable.ic_brand_kimi,
            config.iconResId,
        )
        val ids = ProviderRegistry.all.map { it.providerId }
        // Picker order is alphabetical by display name: "Kimi" < "Kimi Code API" < "MiniMax".
        assertEquals(ids.indexOf(ProviderRegistry.KIMI) + 1, ids.indexOf(ProviderRegistry.KIMI_CODE))
        assertTrue(ids.indexOf(ProviderRegistry.KIMI_CODE) < ids.indexOf(ProviderRegistry.MINIMAX))
    }

    // 手機裡可能留著已從清單移除的 AI 帳號：查詢要回 null／退回 id，不能丟例外讓 app 當掉
    @Test
    fun configOrNull_returnsNullForUnknownProvider() {
        assertNull(ProviderRegistry.configOrNull(ProviderId("retired_provider")))
    }

    @Test
    fun configOrNull_returnsSameConfigAsConfigForWhenKnown() {
        val claude = ProviderRegistry.CLAUDE
        assertEquals(ProviderRegistry.configFor(claude), ProviderRegistry.configOrNull(claude))
    }

    @Test
    fun displayNameAndIcon_fallBackForUnknownProvider() {
        assertEquals("retired_provider", ProviderRegistry.displayNameFor(ProviderId("retired_provider")))
        assertNull(ProviderRegistry.iconFor(ProviderId("retired_provider")))
    }

    @Test
    fun museProvider_isSelfReportedAndSitsAfterMiniMax() {
        val config = ProviderRegistry.configFor(ProviderRegistry.MUSE)
        assertEquals("Muse", config.displayName)
        assertEquals(ProviderAuthKind.SelfReport, config.authKind)
        assertFalse(config.isDefault)
        val ids = ProviderRegistry.all.map { it.providerId }
        assertEquals(ids.indexOf(ProviderRegistry.MINIMAX) + 1, ids.indexOf(ProviderRegistry.MUSE))
    }

    @Test
    fun onlyMuseUsesItsOwnFreshnessLimits() {
        ProviderRegistry.all.filterNot { it.providerId == ProviderRegistry.MUSE }.forEach {
            assertEquals(QuotaFreshnessLimits.DEFAULT, ProviderRegistry.freshnessFor(it.providerId))
            assertFalse(ProviderRegistry.isSelfReported(it.providerId))
        }
        assertTrue(ProviderRegistry.isSelfReported(ProviderRegistry.MUSE))
        assertEquals(Duration.ofHours(26), ProviderRegistry.freshnessFor(ProviderRegistry.MUSE).staleAfter)
        assertEquals(QuotaFreshnessLimits.DEFAULT, ProviderRegistry.freshnessFor(ProviderId("retired_provider")))
        assertEquals(QuotaFreshnessLimits.DEFAULT, ProviderRegistry.freshnessFor(null))
    }
}
