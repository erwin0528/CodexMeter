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
import kotlinx.serialization.SerializationException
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

    override suspend fun read(providerId: ProviderId): ServiceStatus? {
        val url = urlFor(providerId) ?: return null
        val now = clock.instant()
        mutex.withLock {
            cache[providerId]?.let { (at, status) ->
                if (Duration.between(at, now) < CACHE_TTL) return status
            }
        }
        val status = fetch(url)
        mutex.withLock { cache[providerId] = now to status }
        return status
    }

    private suspend fun fetch(url: String): ServiceStatus? {
        val body = try {
            val response = httpClient.get(url)
            if (response.statusCode !in HTTP_OK_RANGE) return null
            response.body
        } catch (ignored: IOException) {
            // 狀態頁連不上不是大事：不顯示狀態燈就好
            return null
        }
        return parseStatusPage(body)
    }

    internal companion object {
        private val CACHE_TTL: Duration = Duration.ofMinutes(5)
        private val HTTP_OK_RANGE = 200..299
        private val json = Json { ignoreUnknownKeys = true }

        /** 把 status.json 轉成 [ServiceStatus]；看不懂的 indicator 當作沒有資料。 */
        fun parseStatusPage(body: String): ServiceStatus? {
            val dto = try {
                json.decodeFromString<StatusPageDto>(body)
            } catch (ignored: SerializationException) {
                return null
            } catch (ignored: IllegalArgumentException) {
                return null
            }
            val level = when (dto.status?.indicator) {
                "none" -> ServiceStatusLevel.Operational
                "minor" -> ServiceStatusLevel.Minor
                "major" -> ServiceStatusLevel.Major
                "critical" -> ServiceStatusLevel.Critical
                else -> return null
            }
            return ServiceStatus(level, dto.status.description)
        }
    }

    @Serializable
    private data class StatusPageDto(val status: StatusDto? = null)

    @Serializable
    private data class StatusDto(val indicator: String? = null, val description: String? = null)
}
