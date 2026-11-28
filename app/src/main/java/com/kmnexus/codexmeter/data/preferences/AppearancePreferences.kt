package com.kmnexus.codexmeter.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatMemoryStore
import com.kmnexus.codexmeter.domain.cat.CatSnack
import java.time.LocalDate
import com.kmnexus.codexmeter.domain.theme.AppearancePreferenceStore
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

    // 額度貓的記憶跟外觀設定放同一個檔案：都是「這支手機上的個人化」，量很小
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
    )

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
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CAT_EFFECTS = stringPreferencesKey("cat_effects")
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
