package com.kmnexus.codexmeter.providers.gemini.dto

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

/** gemini.google.com/usage 頁面 `UsagePageQuery` 回應裡 `getUsageInfo` 的部分（新舊版位置見 [GeminiUsageDecoder]）。 */
@Serializable
data class GeminiUsageInfoDto(
    val subscriptionTier: String? = null,
    val pools: List<Pool>? = null,
) {
    @Serializable
    data class Pool(
        val poolType: String? = null,
        val percentageUsed: Double? = null,
        val gxu: Gxu? = null,
    )

    @Serializable
    data class Gxu(val windowRefreshesAt: String? = null)
}

/**
 * 解析 GraphQL 回應。判斷規則照 CodexBar `gemini-web` 外掛（2026-12 版）：
 * - 回傳 HTML（被轉去登入頁）或 `viewer: null` → 已登出，需要重新登入。
 * - 額度資料現在放在 `viewer.if_can_see_usage_limits.rpcs.getUsageInfo`（新版），
 *   舊版的 `viewer.rpcs.getUsageInfo` 仍當備援讀取。
 * - 回應可能拆成好幾段（GraphQL @defer：先回一段、後面再補一段），要每段都找一次。
 * - 額度欄位是 null 而且錯誤碼是 7／16（沒權限／未驗證）→ 當成需要重新登入。
 * - 其他結構對不上 → 視為 Google 改版，回報 Invalid，不猜數字。
 */
object GeminiUsageDecoder {
    private val json = Json { ignoreUnknownKeys = true }
    private const val XSSI_PREFIX = ")]}'"
    private const val LIMITS_KEY = "if_can_see_usage_limits"

    // gRPC 錯誤碼：7 = PERMISSION_DENIED（沒權限），16 = UNAUTHENTICATED（未驗證）
    private const val GRPC_PERMISSION_DENIED = 7
    private const val GRPC_UNAUTHENTICATED = 16
    private val DENIED_CODES = setOf(GRPC_PERMISSION_DENIED, GRPC_UNAUTHENTICATED)

    sealed interface Decoded {
        data class Usage(val usage: GeminiUsageInfoDto) : Decoded
        data object SignedOut : Decoded
        data object Invalid : Decoded
    }

    /** 找到的額度欄位，以及它在回應裡的路徑（用來比對同一路徑上的錯誤）。 */
    private data class Located(val value: JsonElement, val path: List<String>)

    fun decode(body: String): Decoded {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) return Decoded.SignedOut
        val results = parseResults(trimmed) ?: return Decoded.Invalid

        // 只看有 viewer 的那幾段；每段的錯誤只跟自己那段比對。
        val viewerEntries = results
            .mapNotNull { it as? JsonObject }
            .filter { (it["data"] as? JsonObject)?.containsKey("viewer") == true }
        if (viewerEntries.isEmpty()) return Decoded.Invalid

        val found = viewerEntries.firstNotNullOfOrNull { entry ->
            (viewerOf(entry) as? JsonObject)?.let(::locateUsage)?.let { entry to it }
        }
        if (found == null) {
            val signedOut = viewerEntries.any { viewerOf(it) is JsonNull } ||
                viewerEntries.any(::isDeniedNullContainer)
            return if (signedOut) Decoded.SignedOut else Decoded.Invalid
        }

        val (entry, located) = found
        if (located.value is JsonNull) {
            return if (isDenied(entry, located.path)) Decoded.SignedOut else Decoded.Invalid
        }
        val usage = try {
            json.decodeFromJsonElement<GeminiUsageInfoDto>(located.value)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        return if (usage?.pools != null) Decoded.Usage(usage) else Decoded.Invalid
    }

    private fun parseResults(text: String): JsonArray? =
        try {
            json.parseToJsonElement(text.removePrefix(XSSI_PREFIX)) as? JsonArray
        } catch (_: SerializationException) {
            null
        }

    private fun viewerOf(entry: JsonObject): JsonElement? = (entry["data"] as? JsonObject)?.get("viewer")

    /** 先找新版位置，找不到再找舊版位置；兩邊都沒有就回 null。 */
    private fun locateUsage(viewer: JsonObject): Located? {
        val nested = (viewer[LIMITS_KEY] as? JsonObject)?.usageInfoField()
            ?.let { Located(it, listOf("viewer", LIMITS_KEY, "rpcs", "getUsageInfo")) }
        return nested ?: viewer.usageInfoField()?.let { Located(it, listOf("viewer", "rpcs", "getUsageInfo")) }
    }

    private fun JsonObject.usageInfoField(): JsonElement? = (this["rpcs"] as? JsonObject)?.get("getUsageInfo")

    /** `if_can_see_usage_limits` 整個是 null，而且錯誤都是沒權限／未驗證。 */
    private fun isDeniedNullContainer(entry: JsonObject): Boolean {
        val viewer = viewerOf(entry) as? JsonObject
        return viewer?.get(LIMITS_KEY) is JsonNull && isDenied(entry, listOf("viewer", LIMITS_KEY))
    }

    /** 這段回應裡，路徑以 [pathPrefix] 開頭的錯誤至少一個，而且全部都是 7 或 16。 */
    private fun isDenied(entry: JsonObject, pathPrefix: List<String>): Boolean {
        val errors = (entry["errors"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val related = errors.filter { error ->
            val path = (error["path"] as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull }
            path != null && path.size >= pathPrefix.size && path.subList(0, pathPrefix.size) == pathPrefix
        }
        return related.isNotEmpty() && related.all { errorCode(it) in DENIED_CODES }
    }

    private fun errorCode(error: JsonObject): Int? {
        val status = ((error["extensions"] as? JsonObject)?.get("status") as? JsonObject)
        return (status?.get("code") as? JsonPrimitive)?.intOrNull
    }
}
