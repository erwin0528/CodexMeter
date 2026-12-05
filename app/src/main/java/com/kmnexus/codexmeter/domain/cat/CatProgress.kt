package com.kmnexus.codexmeter.domain.cat

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 陽台小紀念品（8 枚）。全部只進不退，達標或發生過一次就永久解鎖，沒有每日任務。 */
enum class Keepsake(val storageValue: String) {
    /** 金色碗緣：有一碗在重置前 30 分鐘內清到 5% 以下（壓線清光光）。 */
    GOLD_RIM("gold_rim"),

    /** 小紙箱：同一天所有帳號都低於 20%（三碗全清）。 */
    BOX("box"),

    /** 小魚乾罐頭：累計餵 30 次。 */
    FISH_CAN("fish_can"),

    /** 毛線球：累計摸頭 50 次。 */
    YARN("yarn"),

    /** 雙貓小軟墊：兩隻貓互蹭 10 次。 */
    CUSHION("cushion"),

    /** 夜班小月亮：深夜（23～5 點）跟黑貓互動 5 次。 */
    MOON("moon"),

    /** 安全帽小吊飾：下班時段（18:00～20:30）開 App 累計 14 天。 */
    HELMET("helmet"),

    /** 老搭檔徽章：開 App 累計 30 天（不用連續）。 */
    BADGE("badge"),
    ;

    companion object {
        fun fromStorage(value: String?): Keepsake? = entries.firstOrNull { it.storageValue == value }
    }
}

/** 長期養成的累計數字（只增不減）。 */
data class CatProgress(
    val groomCount: Int = 0,
    /** 黑貓在家時一起吃飯的次數，決定兩隻貓的關係階段。 */
    val sharedMeals: Int = 0,
    val nightBlackCount: Int = 0,
    val eveningDays: Int = 0,
    val lastEveningDate: LocalDate? = null,
    val keepsakes: Set<Keepsake> = emptySet(),
    /** 擺在陽台上的那一件；null＝不擺。 */
    val displayedKeepsake: Keepsake? = null,
    /** 「長按碗可以換點心」只提示一次。 */
    val snackHintShown: Boolean = false,
    /** 上次播週日回顧是哪天，同一個週日只講一次。 */
    val sundayRecapDate: LocalDate? = null,
    /** 陽台小舖的錢（小魚乾）與買過的擺飾，見 [CatShop]。 */
    val fishCoins: Int = 0,
    val trialGranted: Boolean = false,
    val coinDay: LocalDate? = null,
    val coinsToday: Int = 0,
    val ownedDecor: Set<Decor> = emptySet(),
    val hiddenDecor: Set<Decor> = emptySet(),
)

/**
 * 等著下次打開 App 時講的事件。背景刷新、小工具會寫進來，首頁播完就清掉。
 * 時間都是 epoch 毫秒。
 */
data class CatPendingEvents(
    val widgetFedAt: Long? = null,
    /** 桌面偷餵後，進 App 還沒道謝。 */
    val widgetFedUnthanked: Boolean = false,
    val clutchClearAt: Long? = null,
    val allClearAt: Long? = null,
    val keepsakeUnlocked: Boolean = false,
    /** 本週各帳號週額度平均用掉幾 %（背景刷新算好），週日回顧用。 */
    val weeklyUsedAverage: Int? = null,
)

object CatKeepsakeRules {
    const val FISH_CAN_FEEDS = 30
    const val YARN_PETS = 50
    const val CUSHION_GROOMS = 10
    const val MOON_NIGHT_PLAYS = 5
    const val HELMET_EVENINGS = 14
    const val BADGE_DAYS = 30
    private const val EVENING_FROM_HOUR = 18
    private const val EVENING_UNTIL_HOUR = 20
    private const val EVENING_UNTIL_MINUTE = 30
    private val EVENING_FROM: LocalTime = LocalTime.of(EVENING_FROM_HOUR, 0)
    private val EVENING_UNTIL: LocalTime = LocalTime.of(EVENING_UNTIL_HOUR, EVENING_UNTIL_MINUTE)
    private const val NIGHT_FROM_HOUR = 23
    private const val NIGHT_UNTIL_HOUR = 5

    fun isEvening(now: LocalDateTime): Boolean {
        val time = now.toLocalTime()
        return !time.isBefore(EVENING_FROM) && !time.isAfter(EVENING_UNTIL)
    }

    fun isNight(now: LocalDateTime): Boolean = now.hour >= NIGHT_FROM_HOUR || now.hour < NIGHT_UNTIL_HOUR

    /** 由累計數字推出來的紀念品（金色碗緣、小紙箱是事件型，由背景刷新另外加）。 */
    fun earnedByCounts(memory: CatMemory): Set<Keepsake> = buildSet {
        if (memory.totalFeedCount >= FISH_CAN_FEEDS) add(Keepsake.FISH_CAN)
        if (memory.totalPetCount >= YARN_PETS) add(Keepsake.YARN)
        if (memory.progress.groomCount >= CUSHION_GROOMS) add(Keepsake.CUSHION)
        if (memory.progress.nightBlackCount >= MOON_NIGHT_PLAYS) add(Keepsake.MOON)
        if (memory.progress.eveningDays >= HELMET_EVENINGS) add(Keepsake.HELMET)
        if (memory.daysVisited >= BADGE_DAYS) add(Keepsake.BADGE)
    }
}

/** 把新拿到的紀念品收進櫃子；有新的就記一個「待宣布」。 */
fun CatMemory.withKeepsakes(extra: Set<Keepsake> = emptySet()): CatMemory {
    val earned = CatKeepsakeRules.earnedByCounts(this) + extra
    val fresh = earned - progress.keepsakes
    if (fresh.isEmpty()) return this
    return copy(
        progress = progress.copy(keepsakes = progress.keepsakes + fresh),
        events = events.copy(keepsakeUnlocked = true),
    )
}

/** 下班時段開 App：同一天只算一次。 */
fun CatMemory.visitedAt(now: LocalDateTime): CatMemory {
    val base = visited(now.toLocalDate())
    val today = now.toLocalDate()
    if (!CatKeepsakeRules.isEvening(now) || base.progress.lastEveningDate == today) return base.withKeepsakes()
    return base.copy(
        progress = base.progress.copy(eveningDays = base.progress.eveningDays + 1, lastEveningDate = today),
    ).withKeepsakes()
}

fun CatMemory.groomed(): CatMemory =
    copy(progress = progress.copy(groomCount = progress.groomCount + 1)).withKeepsakes()

/** 深夜跟黑貓玩一次。 */
fun CatMemory.playedWithBlackAt(now: LocalDateTime): CatMemory =
    if (!CatKeepsakeRules.isNight(now)) {
        this
    } else {
        copy(progress = progress.copy(nightBlackCount = progress.nightBlackCount + 1)).withKeepsakes()
    }

/** 擺一件紀念品上陽台（還沒解鎖的不能擺）；null＝收起來。 */
fun CatMemory.displayKeepsake(keepsake: Keepsake?): CatMemory =
    if (keepsake != null && keepsake !in progress.keepsakes) {
        this
    } else {
        copy(progress = progress.copy(displayedKeepsake = keepsake))
    }

/** 小工具偷餵冷卻：5 秒內連點只算一次。 */
const val WIDGET_FEED_COOLDOWN_MILLIS = 5_000L

fun CatMemory.canBeFedFromWidget(nowMillis: Long): Boolean {
    val last = events.widgetFedAt ?: return true
    return nowMillis - last >= WIDGET_FEED_COOLDOWN_MILLIS || nowMillis < last
}

/** 桌面偷餵：算一次餵食，記下時間，等開 App 時道謝。 */
fun CatMemory.fedFromWidget(nowMillis: Long): CatMemory =
    fed().let { it.copy(events = it.events.copy(widgetFedAt = nowMillis, widgetFedUnthanked = true)) }
