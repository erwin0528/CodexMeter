package com.kmnexus.codexmeter.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatMemoryStore
import com.kmnexus.codexmeter.domain.cat.CatPendingEvents
import com.kmnexus.codexmeter.domain.cat.CatProgress
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.domain.cat.CatSnack
import java.time.LocalDate
import com.kmnexus.codexmeter.domain.quota.WorkdayMode
import com.kmnexus.codexmeter.domain.theme.AppearancePreferenceStore
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.domain.cat.Decor
import com.kmnexus.codexmeter.domain.theme.CatStyle
import com.kmnexus.codexmeter.domain.theme.ColorTheme
import com.kmnexus.codexmeter.domain.theme.WidgetOpacity
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// 每個外觀設定就是「一個 flow＋一個 setter」，拆成多個類別反而要多開幾個 DataStore 檔
@Suppress("TooManyFunctions")
class AppearancePreferences(
    internal val dataStore: DataStore<Preferences>,
) : AppearancePreferenceStore, CatMemoryStore {
    override val themeMode: Flow<ThemeMode> =
        dataStore.data.map { prefs -> ThemeMode.fromStorage(prefs[Keys.THEME_MODE]) }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.storageValue }
    }

    override val catEffects: Flow<CatEffectsLevel> =
        dataStore.data.map { prefs -> CatEffectsLevel.fromStorage(prefs[Keys.CAT_EFFECTS]) }

    override suspend fun setCatEffects(level: CatEffectsLevel) {
        dataStore.edit { it[Keys.CAT_EFFECTS] = level.storageValue }
    }

    override val workdayMode: Flow<WorkdayMode> =
        dataStore.data.map { prefs -> WorkdayMode.fromStorage(prefs[Keys.WORKDAY_MODE]) }

    override suspend fun setWorkdayMode(mode: WorkdayMode) {
        dataStore.edit { it[Keys.WORKDAY_MODE] = mode.storageValue }
    }

    // 額度貓的記憶跟外觀設定放同一個檔案：都是「這支手機上的個人化」，量很小
    override val colorTheme: Flow<ColorTheme> =
        dataStore.data.map { prefs -> ColorTheme.fromStorage(prefs[Keys.COLOR_THEME]) }

    override suspend fun setColorTheme(theme: ColorTheme) {
        dataStore.edit { it[Keys.COLOR_THEME] = theme.storageValue }
    }

    override val oledBlack: Flow<Boolean> = dataStore.data.map { prefs -> prefs[Keys.OLED_BLACK] ?: false }

    override suspend fun setOledBlack(enabled: Boolean) {
        dataStore.edit { it[Keys.OLED_BLACK] = enabled }
    }

    override val widgetOpacity: Flow<WidgetOpacity> =
        dataStore.data.map { prefs -> WidgetOpacity.fromStorage(prefs[Keys.WIDGET_OPACITY]) }

    override suspend fun setWidgetOpacity(opacity: WidgetOpacity) {
        dataStore.edit { it[Keys.WIDGET_OPACITY] = opacity.storageValue }
    }

    override val catStyle: Flow<CatStyle> =
        dataStore.data.map { prefs -> CatStyle.fromStorage(prefs[Keys.CAT_STYLE]) }

    override suspend fun setCatStyle(style: CatStyle) {
        dataStore.edit { it[Keys.CAT_STYLE] = style.storageValue }
    }

    override val memory: Flow<CatMemory> = dataStore.data.map { prefs -> prefs.toCatMemory() }

    // 讀、改、寫放在同一個 edit 裡，碎念跟餵食同時寫入也不會互相蓋掉
    override suspend fun update(transform: (CatMemory) -> CatMemory) {
        dataStore.edit { prefs -> prefs.write(transform(prefs.toCatMemory())) }
    }

    private fun Preferences.toCatMemory() = CatMemory(
        totalFeedCount = this[Keys.CAT_FEEDS] ?: 0,
        totalPetCount = this[Keys.CAT_PETS] ?: 0,
        daysVisited = this[Keys.CAT_DAYS] ?: 0,
        lastVisitDate = this[Keys.CAT_LAST_VISIT]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        recentLineIds = this[Keys.CAT_RECENT]?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
        snack = CatSnack.fromStorage(this[Keys.CAT_SNACK]),
        gingerName = this[Keys.GINGER_NAME].orEmpty(),
        blackAdopted = this[Keys.BLACK_ADOPTED] ?: false,
        blackName = this[Keys.BLACK_NAME].orEmpty(),
        blackAway = this[Keys.BLACK_AWAY] ?: false,
        roamOtherTabs = this[Keys.ROAM_OTHER_TABS] ?: true,
        progress = toCatProgress(),
        events = toCatEvents(),
    )

    private fun Preferences.toCatProgress() = CatProgress(
        groomCount = this[Keys.GROOMS] ?: 0,
        sharedMeals = this[Keys.SHARED_MEALS] ?: 0,
        nightBlackCount = this[Keys.NIGHT_BLACK] ?: 0,
        eveningDays = this[Keys.EVENING_DAYS] ?: 0,
        lastEveningDate = this[Keys.LAST_EVENING]?.toLocalDateOrNull(),
        keepsakes = this[Keys.KEEPSAKES]?.split(',')?.mapNotNull(Keepsake::fromStorage)?.toSet().orEmpty(),
        displayedKeepsake = Keepsake.fromStorage(this[Keys.DISPLAYED_KEEPSAKE]),
        snackHintShown = this[Keys.SNACK_HINT] ?: false,
        sundayRecapDate = this[Keys.SUNDAY_RECAP]?.toLocalDateOrNull(),
        fishCoins = this[Keys.FISH_COINS] ?: 0,
        trialGranted = this[Keys.TRIAL_GRANTED] ?: false,
        coinDay = this[Keys.COIN_DAY]?.toLocalDateOrNull(),
        coinsToday = this[Keys.COINS_TODAY] ?: 0,
        ownedDecor = this[Keys.OWNED_DECOR].toDecorSet(),
        hiddenDecor = this[Keys.HIDDEN_DECOR].toDecorSet(),
    )

    private fun String?.toDecorSet(): Set<Decor> = this?.split(',')?.mapNotNull(Decor::fromStorage)?.toSet().orEmpty()

    private fun Preferences.toCatEvents() = CatPendingEvents(
        widgetFedAt = this[Keys.WIDGET_FED_AT],
        widgetFedUnthanked = this[Keys.WIDGET_FED_UNTHANKED] ?: false,
        clutchClearAt = this[Keys.CLUTCH_AT],
        allClearAt = this[Keys.ALL_CLEAR_AT],
        keepsakeUnlocked = this[Keys.KEEPSAKE_PENDING] ?: false,
        weeklyUsedAverage = this[Keys.WEEKLY_USED_AVG],
    )

    private fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

    private fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun MutablePreferences.write(next: CatMemory) {
        this[Keys.CAT_FEEDS] = next.totalFeedCount
        this[Keys.CAT_PETS] = next.totalPetCount
        this[Keys.CAT_DAYS] = next.daysVisited
        next.lastVisitDate?.let { this[Keys.CAT_LAST_VISIT] = it.toString() }
        this[Keys.CAT_RECENT] = next.recentLineIds.joinToString(",")
        this[Keys.CAT_SNACK] = next.snack.storageValue
        this[Keys.GINGER_NAME] = next.gingerName
        this[Keys.BLACK_ADOPTED] = next.blackAdopted
        this[Keys.BLACK_NAME] = next.blackName
        this[Keys.BLACK_AWAY] = next.blackAway
        this[Keys.ROAM_OTHER_TABS] = next.roamOtherTabs
        this[Keys.GROOMS] = next.progress.groomCount
        this[Keys.SHARED_MEALS] = next.progress.sharedMeals
        this[Keys.NIGHT_BLACK] = next.progress.nightBlackCount
        this[Keys.EVENING_DAYS] = next.progress.eveningDays
        setOrRemove(Keys.LAST_EVENING, next.progress.lastEveningDate?.toString())
        this[Keys.KEEPSAKES] = next.progress.keepsakes.joinToString(",") { it.storageValue }
        setOrRemove(Keys.DISPLAYED_KEEPSAKE, next.progress.displayedKeepsake?.storageValue)
        this[Keys.SNACK_HINT] = next.progress.snackHintShown
        setOrRemove(Keys.SUNDAY_RECAP, next.progress.sundayRecapDate?.toString())
        this[Keys.FISH_COINS] = next.progress.fishCoins
        this[Keys.TRIAL_GRANTED] = next.progress.trialGranted
        setOrRemove(Keys.COIN_DAY, next.progress.coinDay?.toString())
        this[Keys.COINS_TODAY] = next.progress.coinsToday
        this[Keys.OWNED_DECOR] = next.progress.ownedDecor.joinToString(",") { it.storageValue }
        this[Keys.HIDDEN_DECOR] = next.progress.hiddenDecor.joinToString(",") { it.storageValue }
        setOrRemove(Keys.WIDGET_FED_AT, next.events.widgetFedAt)
        this[Keys.WIDGET_FED_UNTHANKED] = next.events.widgetFedUnthanked
        setOrRemove(Keys.CLUTCH_AT, next.events.clutchClearAt)
        setOrRemove(Keys.ALL_CLEAR_AT, next.events.allClearAt)
        this[Keys.KEEPSAKE_PENDING] = next.events.keepsakeUnlocked
        setOrRemove(Keys.WEEKLY_USED_AVG, next.events.weeklyUsedAverage)
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CAT_EFFECTS = stringPreferencesKey("cat_effects")
        val WORKDAY_MODE = stringPreferencesKey("workday_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val OLED_BLACK = booleanPreferencesKey("oled_black")
        val WIDGET_OPACITY = stringPreferencesKey("widget_opacity")
        val CAT_STYLE = stringPreferencesKey("cat_style")
        val FISH_COINS = intPreferencesKey("cat_fish_coins")
        val TRIAL_GRANTED = booleanPreferencesKey("cat_trial_granted")
        val COIN_DAY = stringPreferencesKey("cat_coin_day")
        val COINS_TODAY = intPreferencesKey("cat_coins_today")
        val OWNED_DECOR = stringPreferencesKey("cat_owned_decor")
        val HIDDEN_DECOR = stringPreferencesKey("cat_hidden_decor")
        val CAT_FEEDS = intPreferencesKey("cat_feed_count")
        val CAT_PETS = intPreferencesKey("cat_pet_count")
        val CAT_DAYS = intPreferencesKey("cat_days_visited")
        val CAT_LAST_VISIT = stringPreferencesKey("cat_last_visit")
        val CAT_RECENT = stringPreferencesKey("cat_recent_lines")
        val CAT_SNACK = stringPreferencesKey("cat_snack")
        val GINGER_NAME = stringPreferencesKey("cat_ginger_name")
        val BLACK_ADOPTED = booleanPreferencesKey("cat_black_adopted")
        val BLACK_NAME = stringPreferencesKey("cat_black_name")
        val BLACK_AWAY = booleanPreferencesKey("cat_black_away")
        val ROAM_OTHER_TABS = booleanPreferencesKey("cat_roam_other_tabs")
        val GROOMS = intPreferencesKey("cat_groom_count")
        val SHARED_MEALS = intPreferencesKey("cat_shared_meals")
        val NIGHT_BLACK = intPreferencesKey("cat_night_black_count")
        val EVENING_DAYS = intPreferencesKey("cat_evening_days")
        val LAST_EVENING = stringPreferencesKey("cat_last_evening")
        val KEEPSAKES = stringPreferencesKey("cat_keepsakes")
        val DISPLAYED_KEEPSAKE = stringPreferencesKey("cat_displayed_keepsake")
        val SNACK_HINT = booleanPreferencesKey("cat_snack_hint_shown")
        val SUNDAY_RECAP = stringPreferencesKey("cat_sunday_recap")
        val WIDGET_FED_AT = longPreferencesKey("cat_widget_fed_at")
        val WIDGET_FED_UNTHANKED = booleanPreferencesKey("cat_widget_fed_unthanked")
        val CLUTCH_AT = longPreferencesKey("cat_clutch_at")
        val ALL_CLEAR_AT = longPreferencesKey("cat_all_clear_at")
        val KEEPSAKE_PENDING = booleanPreferencesKey("cat_keepsake_pending")
        val WEEKLY_USED_AVG = intPreferencesKey("cat_weekly_used_avg")
    }

    companion object {
        fun create(file: File): AppearancePreferences =
            AppearancePreferences(
                PreferenceDataStoreFactory.create(
                    produceFile = { file },
                ),
            )
    }
}
