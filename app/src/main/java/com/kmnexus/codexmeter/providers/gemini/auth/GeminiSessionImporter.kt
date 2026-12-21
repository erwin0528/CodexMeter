package com.kmnexus.codexmeter.providers.gemini.auth

import com.kmnexus.codexmeter.data.secure.PayloadCipher
import com.kmnexus.codexmeter.data.secure.ProviderSessionEnvelope
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.providers.SessionImporter
import com.kmnexus.codexmeter.providers.ValidatedSessionImport
import com.kmnexus.codexmeter.providers.gemini.mapper.GeminiUsageMapper
import com.kmnexus.codexmeter.providers.gemini.network.GeminiUsageClient
import com.kmnexus.codexmeter.providers.gemini.session.GeminiSessionPayload
import java.time.Clock
import kotlinx.serialization.json.Json

/**
 * WebView 登入後交進來的是完整 Cookie header（見 NavHost 的 Gemini 設定）。
 * 先實際查一次額度確認登入有效，成功才回傳加密好的登入資料；真正存檔由呼叫端在共用鎖裡做
 * （上游 CM-10：避免刪帳號和晚到的登入結果互相覆蓋），這裡不直接寫入。
 */
class GeminiSessionImporter(
    private val usageClient: GeminiUsageClient,
    private val payloadCipher: PayloadCipher,
    private val clock: Clock = Clock.systemUTC(),
) : SessionImporter {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun importFromCookie(
        cookieJson: String,
        account: ProviderAccount,
    ): Result<ValidatedSessionImport> {
        val now = clock.instant()
        // 剛登入的 Cookie 是新的，標記為剛輪替過，避免登入當下多打一次 RotateCookies。
        val fresh = GeminiSessionPayload(cookieHeader = cookieJson, rotatedAt = now.toString())
        return when (val result = usageClient.fetchUsage(fresh)) {
            is GeminiUsageClient.Result.Failure ->
                Result.failure(RuntimeException("Gemini usage fetch failed: ${result.error.safeMessageKey}"))
            is GeminiUsageClient.Result.Success -> {
                val encrypted = payloadCipher.encrypt(
                    json.encodeToString(GeminiSessionPayload.serializer(), result.session).encodeToByteArray(),
                )
                val envelope = ProviderSessionEnvelope(
                    providerId = account.providerId.value,
                    localAccountId = account.localAccountId.value,
                    providerAccountId = account.providerAccountId?.value,
                    schemaVersion = 1,
                    payloadCiphertext = encrypted.ciphertext,
                    payloadNonce = encrypted.nonce,
                    createdAt = now.toString(),
                    updatedAt = now.toString(),
                )
                val snapshot = GeminiUsageMapper.map(
                    usage = result.usage,
                    localAccountId = account.localAccountId,
                    providerAccountId = account.providerAccountId,
                    fetchedAt = now,
                    source = QuotaSnapshotSource.CookieAuth,
                )
                Result.success(ValidatedSessionImport(snapshot, envelope))
            }
        }
    }

    override suspend fun importFromApiKey(
        apiKey: String,
        account: ProviderAccount,
        apiBaseUrl: String?,
    ): Result<ValidatedSessionImport> =
        Result.failure(UnsupportedOperationException("Gemini does not support API key auth"))

    override suspend fun importFromOAuthPkce(
        code: String,
        verifier: String,
        redirectUri: String,
        account: ProviderAccount,
    ): Result<ValidatedSessionImport> =
        Result.failure(UnsupportedOperationException("Gemini does not support OAuth PKCE auth"))
}
