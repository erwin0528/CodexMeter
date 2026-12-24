package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.providers.ProviderRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MuseCardModeTest {
    @Test
    fun `offers set up until a Muse account exists`() {
        assertNull(MuseCardMode.from(HomeUiState.loading()))
        assertEquals(MuseCardMode.Setup, MuseCardMode.from(state(viewing = null, added = emptyList())))
        assertEquals(MuseCardMode.Setup, MuseCardMode.from(state(CODEX, listOf(CODEX))))
    }

    @Test
    fun `offers an update only while looking at Muse`() {
        assertNull(MuseCardMode.from(state(CODEX, listOf(CODEX, MUSE))))
        assertEquals(MuseCardMode.NoNumber, MuseCardMode.from(state(MUSE, listOf(CODEX, MUSE))))
    }

    private fun state(viewing: ProviderId?, added: List<ProviderId>): HomeUiState =
        HomeUiState.loading().copy(
            contentStatus = HomeContentStatus.Fresh,
            account = viewing?.let {
                HomeAccountUi(
                    providerId = it,
                    displayName = it.value,
                    avatarInitial = "A",
                    avatarColorKey = "a",
                    planType = null,
                    credits = HomeCreditsUi.Unavailable,
                )
            },
            accountChoices = added.map {
                HomeAccountChoiceUi(
                    localAccountId = LocalAccountId(it.value),
                    providerId = it,
                    displayName = it.value,
                    avatarInitial = "A",
                    avatarColorKey = "a",
                )
            },
        )

    private companion object {
        val CODEX = ProviderRegistry.CODEX
        val MUSE = ProviderRegistry.MUSE
    }
}
