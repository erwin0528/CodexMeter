package com.kmnexus.codexmeter.data.status

import com.kmnexus.codexmeter.core.network.ProviderHttpClient
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.status.ServiceStatus
import com.kmnexus.codexmeter.domain.status.ServiceStatusLevel
import com.kmnexus.codexmeter.domain.status.ServiceStatusReader
import com.kmnexus.codexmeter.providers.ProviderRegistry
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 讀官方狀態頁（Atlassian Statuspage 的公開 `/api/v2/status.json`）。
 * 網址登記在各家的 [com.kmnexus.codexmeter.providers.ProviderConfig.statusPageUrl]，沒登記就不查。
 * 只發一個不帶任何帳號資料的 GET；結果在記憶體快取 5 分鐘，避免每次回首頁都打一次。
 */
class StatusPageServiceStatusReader(
    private val httpClient: ProviderHttpClient,
    private val clock: Clock = Clock.systemUTC(),
    private val urlFor: (ProviderId) -> String? = { id ->
        ProviderRegistry.all.firstOrNull { it.providerId == id }?.statusPageUrl
    },
) : ServiceStatusReader {
    private val mutex = Mutex()
    private val cache = mutableMapOf<ProviderId, Pair<Instant, ServiceStatus?>>()

    override suspend fun read(providerId: ProviderId): ServiceStatus? =
        urlFor(providerId)?.let { url -> cachedOrFetch(providerId, url) }

    private suspend fun cachedOrFetch(providerId: ProviderId, url: String): ServiceStatus? {
        val now = clock.instant()
        val cached = mutex.withLock { cache[providerId] }
        if (cached != null && Duration.between(cached.first, now) < CACHE_TTL) return cached.second
        val status = fetch(url)
        mutex.withLock { cache[providerId] = now to status }
        return status
    }

    private suspend fun fetch(url: String): ServiceStatus? {
        val response = try {
            httpClient.get(url)
        } catch (ignored: IOException) {
            // 狀態頁連不上不是大事：不顯示狀態燈就好
            null
        }
        return response?.takeIf { it.statusCode in HTTP_OK_RANGE }?.let { parseStatusPage(it.body) }
    }

    internal companion object {
        private val CACHE_TTL: Duration = Duration.ofMinutes(5)
        private val HTTP_OK_RANGE = 200..299
        private val json = Json { ignoreUnknownKeys = true }

        /** 把 status.json 轉成 [ServiceStatus]；看不懂的 indicator 或壞掉的 JSON 當作沒有資料。 */
        fun parseStatusPage(body: String): ServiceStatus? {
            val dto = try {
                json.decodeFromString<StatusPageDto>(body)
            } catch (ignored: IllegalArgumentException) {
                // SerializationException 也是 IllegalArgumentException 的一種
                null
            }
            val level = when (dto?.status?.indicator) {
                "none" -> ServiceStatusLevel.Operational
                "minor" -> ServiceStatusLevel.Minor
                "major" -> ServiceStatusLevel.Major
                "critical" -> ServiceStatusLevel.Critical
                else -> null
            }
            return level?.let { ServiceStatus(it, dto?.status?.description) }
        }
    }

    @Serializable
    private data class StatusPageDto(val status: StatusDto? = null)

    @Serializable
    private data class StatusDto(val indicator: String? = null, val description: String? = null)
}
