package com.kmnexus.codexmeter.domain.cat

/**
 * 兩隻貓的關係，照「一起吃飯的次數」慢慢升級，只升不降：
 * - 剛同居：黑貓在家時背對橘貓，還不互蹭。
 * - 默契搭檔：開始會互蹭，多一組一搭一唱。
 * - 最佳拍檔：半夜睡覺會靠在一起，再多一組一搭一唱。
 */
enum class CatBond(val minSharedMeals: Int, val allowsGrooming: Boolean, val sleepsTogether: Boolean) {
    NEW_ROOMMATES(0, allowsGrooming = false, sleepsTogether = false),
    BUDDIES(BUDDIES_FROM_MEALS, allowsGrooming = true, sleepsTogether = false),
    BEST_FRIENDS(BEST_FROM_MEALS, allowsGrooming = true, sleepsTogether = true),
    ;

    companion object {
        fun fromSharedMeals(meals: Int): CatBond = entries.last { meals >= it.minSharedMeals }
    }
}

private const val BUDDIES_FROM_MEALS = 5
private const val BEST_FROM_MEALS = 20

/** 兩隻貓現在的關係。 */
val CatMemory.bond: CatBond get() = CatBond.fromSharedMeals(progress.sharedMeals)

/** 加菜一次：黑貓在家才算「一起吃」。 */
fun CatMemory.sharedMealIfTogether(): CatMemory =
    if (blackHome) copy(progress = progress.copy(sharedMeals = progress.sharedMeals + 1)) else this
