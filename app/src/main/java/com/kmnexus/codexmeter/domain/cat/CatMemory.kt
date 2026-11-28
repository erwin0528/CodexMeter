package com.kmnexus.codexmeter.domain.cat

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** 三種點心，長按碗輪流換。 */
enum class CatSnack(val storageValue: String) {
    KIBBLE("kibble"),
    DRIED_FISH("dried_fish"),
    CHURU("churu"),
    ;

    fun next(): CatSnack = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromStorage(value: String?): CatSnack = entries.firstOrNull { it.storageValue == value } ?: KIBBLE
    }
}

/**
 * 額度貓的本機記憶，只存在手機裡、不上傳。
 * 只進不退、零懲罰：數字只會變多，沒來看牠也不會扣任何東西。
 */
data class CatMemory(
    val totalFeedCount: Int = 0,
    val totalPetCount: Int = 0,
    val daysVisited: Int = 0,
    val lastVisitDate: LocalDate? = null,
    /** 最近講過的台詞代號，最新的在最後；用來避免一直講同一句。 */
    val recentLineIds: List<String> = emptyList(),
    val snack: CatSnack = CatSnack.KIBBLE,
    /** 橘貓的名字；空字串代表用預設名（畫面層依語言顯示）。 */
    val gingerName: String = "",
    /** 黑貓收編了沒。沒收編前陽台右邊只會探出一對耳朵。 */
    val blackAdopted: Boolean = false,
    val blackName: String = "",
    /** 讓黑貓去陽台外散步：暫時收起來，名字跟記憶都留著。 */
    val blackAway: Boolean = false,
    /** 長期養成的累計（紀念品等）。 */
    val progress: CatProgress = CatProgress(),
    /** 等著下次開 App 時講的事件（桌面偷餵、壓線清光光…）。 */
    val events: CatPendingEvents = CatPendingEvents(),
    /** 貓會不會跑到「帳號」「設定」分頁的分頁列上散步。 */
    val roamOtherTabs: Boolean = true,
) {
    /** 黑貓現在在不在陽台上。 */
    val blackHome: Boolean get() = blackAdopted && !blackAway

    /** 熟悉程度 0～3：開 App 天數或餵食次數達標就升級，不會降。 */
    val level: Int
        get() = when {
            totalFeedCount >= LEVEL3_FEEDS -> MAX_LEVEL
            daysVisited >= LEVEL2_DAYS || totalFeedCount >= LEVEL2_FEEDS -> 2
            daysVisited >= LEVEL1_DAYS || totalFeedCount >= LEVEL1_FEEDS -> 1
            else -> 0
        }

    /** 今天第一次打開：天數加一。同一天開很多次只算一次。 */
    fun visited(today: LocalDate): CatMemory =
        if (lastVisitDate == today) this else copy(daysVisited = daysVisited + 1, lastVisitDate = today)

    fun fed(): CatMemory = copy(totalFeedCount = totalFeedCount + 1).withKeepsakes()

    fun petted(): CatMemory = copy(totalPetCount = totalPetCount + 1).withKeepsakes()

    fun spoke(lineId: String): CatMemory =
        copy(recentLineIds = (recentLineIds - lineId + lineId).takeLast(RECENT_LIMIT))

    fun switchedSnack(): CatMemory = copy(snack = snack.next())

    fun adoptedBlack(name: String): CatMemory =
        copy(blackAdopted = true, blackAway = false, blackName = CatName.sanitize(name))

    fun renamedGinger(name: String): CatMemory = copy(gingerName = CatName.sanitize(name))

    fun renamedBlack(name: String): CatMemory = copy(blackName = CatName.sanitize(name))

    fun blackAway(away: Boolean): CatMemory = copy(blackAway = away)

    companion object {
        const val RECENT_LIMIT = 8
        const val MAX_LEVEL = 3
        private const val LEVEL1_DAYS = 3
        private const val LEVEL1_FEEDS = 10
        private const val LEVEL2_DAYS = 10
        private const val LEVEL2_FEEDS = 30
        private const val LEVEL3_FEEDS = 60
    }
}

/** 貓名字的規則：去頭尾空白、拿掉換行等控制字元、最多 6 個字（emoji 算一個字）。 */
object CatName {
    const val MAX_LENGTH = 6

    fun sanitize(input: String): String {
        val cleaned = input.filterNot { it.isISOControl() }.trim()
        val end = cleaned.offsetByCodePoints(0, minOf(MAX_LENGTH, cleaned.codePointCount(0, cleaned.length)))
        return cleaned.substring(0, end).trim()
    }
}

/** 讀寫額度貓記憶。畫面層只透過這個介面，不直接碰 DataStore。 */
interface CatMemoryStore {
    val memory: Flow<CatMemory>
    suspend fun update(transform: (CatMemory) -> CatMemory)
}

/** 預覽、測試、或還沒接上正式存檔時用：只存在記憶體，關 App 就沒了。 */
class InMemoryCatMemoryStore(initial: CatMemory = CatMemory()) : CatMemoryStore {
    private val state = MutableStateFlow(initial)
    override val memory: Flow<CatMemory> = state

    override suspend fun update(transform: (CatMemory) -> CatMemory) = state.update(transform)
}
