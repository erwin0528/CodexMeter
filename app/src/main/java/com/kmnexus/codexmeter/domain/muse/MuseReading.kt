package com.kmnexus.codexmeter.domain.muse

import java.time.Instant

/** Muse 的一次用量回報。數字來自 Muse 自己或使用者手動輸入，app 沒有連去 Muse 核對。 */
data class MuseReading(
    val usedPercent: Int,
    val resetAt: Instant,
    /** 什麼時候查的，不是什麼時候收到的。 */
    val checkedAt: Instant,
    val source: MuseReadingSource,
)

enum class MuseReadingSource { Shared, Manual }

/** 為什麼沒收下這一筆；畫面照這個告訴使用者哪裡不對。 */
enum class MuseRejection {
    NoReadingLine,
    TestLine,
    UnsupportedVersion,
    InvalidPercent,
    InvalidTime,
    CheckedInFuture,
    AlreadyReset,
    ResetTooFar,
    NotNewer,
    SaveFailed,
}

sealed interface MuseParseResult {
    data class Accepted(val reading: MuseReading) : MuseParseResult
    data class Rejected(val reason: MuseRejection) : MuseParseResult
}

/** 收下一筆 Muse 用量並更新卡片。 */
interface MuseReadingInbox {
    /** 目前存著的重置時間，手動輸入時先幫忙填好；沒有就 null。 */
    suspend fun latestResetAt(): Instant?

    /** 收下就回 null，沒收下回原因。舊的數字不會被弄丟。 */
    suspend fun submit(reading: MuseReading): MuseRejection?
}
