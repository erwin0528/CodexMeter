package com.kmnexus.codexmeter.providers

import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.QuotaFreshnessLimits
import java.time.Duration

object ProviderRegistry {
    /** 每天回報一次還算新，多留 2 小時給晚一點才問的日子。 */
    private const val SELF_REPORT_STALE_HOURS = 26L

    val CODEX = ProviderId("codex")
    val DEEPSEEK = ProviderId("deepseek")
    val GROK = ProviderId("grok")
    val ZAI = ProviderId("zai")
    val MINIMAX = ProviderId("minimax")
    val CURSOR = ProviderId("cursor")
    val GEMINI = ProviderId("gemini")
    val KIMI = ProviderId("kimi")
    val KIMI_CODE = ProviderId("kimi_code")
    val CLAUDE = ProviderId("claude")
    val ANTIGRAVITY = ProviderId("antigravity")
    val ZAI_BALANCE = ProviderId("zai_balance")
    val MUSE = ProviderId("muse")

    val all: List<ProviderConfig> = listOf(
        ProviderConfig(
            providerId = ANTIGRAVITY,
            displayName = "Antigravity",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_antigravity,
            authKind = ProviderAuthKind.OAuthPkceLogin,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = CLAUDE,
            displayName = "Claude",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_claude,
            authKind = ProviderAuthKind.OAuthPkceLogin,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
            // 2026-12-14 查過 https://status.claude.com/api 文件：indicator 為 none/minor/major/critical
            statusPageUrl = "https://status.claude.com/api/v2/status.json",
        ),
        ProviderConfig(
            providerId = CODEX,
            displayName = "Codex",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_codex,
            authKind = ProviderAuthKind.OAuthWebView,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = true,
        ),
        ProviderConfig(
            providerId = CURSOR,
            displayName = "Cursor",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_cursor,
            authKind = ProviderAuthKind.CookieAuth,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = DEEPSEEK,
            displayName = "DeepSeek",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_deepseek,
            authKind = ProviderAuthKind.ApiKeyImport,
            supportsBalance = true,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = GEMINI,
            displayName = "Gemini",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_gemini,
            authKind = ProviderAuthKind.CookieAuth,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = GROK,
            displayName = "Grok",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_grok,
            authKind = ProviderAuthKind.DeviceCodeLogin,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = KIMI,
            displayName = "Kimi",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_kimi,
            authKind = ProviderAuthKind.CookieAuth,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = KIMI_CODE,
            displayName = "Kimi Code API",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_kimi,
            authKind = ProviderAuthKind.ApiKeyImport,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = MINIMAX,
            displayName = "MiniMax",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_minimax,
            authKind = ProviderAuthKind.ApiKeyImport,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = MUSE,
            displayName = "Muse",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_muse,
            authKind = ProviderAuthKind.SelfReport,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
            // 一兩天才回報一次；每週額度重置後，舊數字就沒有意義
            freshness = QuotaFreshnessLimits(
                possiblyStaleAfter = Duration.ofHours(SELF_REPORT_STALE_HOURS),
                expiredAfter = null,
                staleAfter = Duration.ofHours(SELF_REPORT_STALE_HOURS),
                unknownAfterReset = true,
            ),
        ),
        ProviderConfig(
            providerId = ZAI_BALANCE,
            displayName = "z.ai API",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_zai,
            authKind = ProviderAuthKind.ApiKeyImport,
            supportsBalance = true,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
        ProviderConfig(
            providerId = ZAI,
            displayName = "z.ai Coding Plan",
            iconResId = com.kmnexus.codexmeter.R.drawable.ic_brand_zai,
            authKind = ProviderAuthKind.ApiKeyImport,
            supportsBalance = false,
            supportsRefill = false,
            supportsInviteLimitSnooping = false,
            isDefault = false,
        ),
    )

    /** 找不到會丟例外，只給 id 一定來自 [all] 的地方用；id 可能來自舊資料或導航時改用 [configOrNull]。 */
    fun configFor(providerId: ProviderId): ProviderConfig =
        all.first { it.providerId == providerId }

    /**
     * 找不到就回 null，不丟例外。手機裡可能還留著已經從清單拿掉的 AI 帳號（停用、改名、舊資料），
     * 畫面和導航一律用這個，讓單一 AI 的登記消失時只影響那張卡片，不讓整個 app 當掉。
     */
    fun configOrNull(providerId: ProviderId): ProviderConfig? =
        all.firstOrNull { it.providerId == providerId }

    @androidx.annotation.DrawableRes
    fun iconFor(providerId: ProviderId): Int? =
        all.firstOrNull { it.providerId == providerId }?.iconResId

    fun displayNameFor(providerId: ProviderId): String =
        all.firstOrNull { it.providerId == providerId }?.displayName ?: providerId.value

    fun freshnessFor(providerId: ProviderId?): QuotaFreshnessLimits =
        all.firstOrNull { it.providerId == providerId }?.freshness ?: QuotaFreshnessLimits.DEFAULT

    /** 數字靠使用者回報、app 不會自己去抓的 AI。 */
    fun isSelfReported(providerId: ProviderId?): Boolean =
        all.firstOrNull { it.providerId == providerId }?.authKind == ProviderAuthKind.SelfReport

    fun defaultProvider(): ProviderConfig = all.first { it.isDefault }
}

enum class ProviderAuthKind {
    OAuthWebView,
    ApiKeyImport,
    CookieAuth,
    OAuthPkceLogin,
    DeviceCodeLogin,

    /** 不登入、不連線，數字由使用者分享或手動輸入。 */
    SelfReport,
}

data class ProviderConfig(
    val providerId: ProviderId,
    val displayName: String,
    @androidx.annotation.DrawableRes val iconResId: Int,
    val authKind: ProviderAuthKind,
    val supportsBalance: Boolean,
    val supportsRefill: Boolean,
    val supportsInviteLimitSnooping: Boolean,
    val isDefault: Boolean,
    /**
     * 官方狀態頁的 status.json 網址（Atlassian Statuspage 格式）；沒有或還沒確認過就留 null，
     * 那家 AI 的卡片就不顯示狀態燈。新增網址前先確認它真的回傳 `status.indicator`。
     */
    val statusPageUrl: String? = null,
    /** 資料放多久算舊；會自動抓的都用預設。 */
    val freshness: QuotaFreshnessLimits = QuotaFreshnessLimits.DEFAULT,
)
