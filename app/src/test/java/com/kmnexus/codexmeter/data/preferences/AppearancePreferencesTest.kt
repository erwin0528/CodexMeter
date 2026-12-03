package com.kmnexus.codexmeter.data.preferences

import androidx.datastore.preferences.preferencesDataStoreFile
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatPendingEvents
import com.kmnexus.codexmeter.domain.cat.CatProgress
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.domain.quota.WorkdayMode
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 needs Java 21; project is pinned to Java 17.
@Config(sdk = [35])
class AppearancePreferencesTest {
    private fun store(file: String) = AppearancePreferences.create(
        file = RuntimeEnvironment.getApplication().preferencesDataStoreFile(file),
    )

    @Test fun `defaults to system when unset`() = runTest {
        assertEquals(ThemeMode.SYSTEM, store("appearance-default.preferences_pb").themeMode.first())
    }

    @Test fun `persists and reads back each mode`() = runTest {
        val subject = store("appearance-roundtrip.preferences_pb")
        for (mode in ThemeMode.entries) {
            subject.setThemeMode(mode)
            assertEquals(mode, subject.themeMode.first())
        }
    }

    @Test fun `cat memory round-trips every field and old files read as defaults`() = runTest {
        val subject = store("appearance-cat.preferences_pb")
        // 舊版存檔沒有這些欄位：讀出來全是預設值，不會壞
        assertEquals(CatMemory(), subject.memory.first())
        val day = LocalDate.of(2026, 11, 28)
        val full = CatMemory(
            totalFeedCount = 31,
            totalPetCount = 7,
            daysVisited = 4,
            lastVisitDate = day,
            recentLineIds = listOf("a", "b"),
            snack = CatSnack.CHURU,
            gingerName = "麻糬",
            blackAdopted = true,
            blackName = "墨點",
            blackAway = true,
            progress = CatProgress(
                groomCount = 3,
                sharedMeals = 12,
                nightBlackCount = 2,
                eveningDays = 5,
                lastEveningDate = day,
                keepsakes = setOf(Keepsake.FISH_CAN, Keepsake.GOLD_RIM),
                displayedKeepsake = Keepsake.GOLD_RIM,
                snackHintShown = true,
                sundayRecapDate = day,
            ),
            events = CatPendingEvents(
                widgetFedAt = 1_000L,
                widgetFedUnthanked = true,
                clutchClearAt = 2_000L,
                allClearAt = 3_000L,
                keepsakeUnlocked = true,
                weeklyUsedAverage = 64,
            ),
        )
        subject.update { full }
        assertEquals(full, subject.memory.first())
        // 清掉可為空的欄位也要真的清掉
        subject.update { it.copy(events = CatPendingEvents(), progress = it.progress.copy(displayedKeepsake = null)) }
        val cleared = subject.memory.first()
        assertEquals(CatPendingEvents(), cleared.events)
        assertEquals(null, cleared.progress.displayedKeepsake)
        subject.setWorkdayMode(WorkdayMode.MON_FRI)
        assertEquals(WorkdayMode.MON_FRI, subject.workdayMode.first())
    }
}
