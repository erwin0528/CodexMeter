package com.kmnexus.codexmeter.ui.muse

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.muse.MuseReading
import com.kmnexus.codexmeter.domain.muse.MuseReadingInbox
import com.kmnexus.codexmeter.domain.muse.MuseReadingSource
import com.kmnexus.codexmeter.domain.muse.MuseRejection
import com.kmnexus.codexmeter.ui.settings.SettingsViewModelTest
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MuseQuotaViewModelTest {
    @get:Rule
    val mainDispatcherRule = SettingsViewModelTest.MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-12-22T01:30:00Z"), ZoneId.of("Asia/Taipei"))
    private val inbox = FakeInbox()
    private val viewModel = MuseQuotaViewModel(inbox, clock)

    @Test
    fun `shared line is saved and shows what is left`() = runTest {
        viewModel.submitText("MQ1|53|2026-12-25T19:56+08:00|2026-12-22T09:00+08:00")
        runCurrent()

        assertEquals(47, viewModel.uiState.value.savedRemainingPercent)
        assertNull(viewModel.uiState.value.errorResId)
        assertEquals(MuseReadingSource.Shared, inbox.received.single().source)
    }

    @Test
    fun `text without a reading is not saved and says why`() = runTest {
        viewModel.submitText("哈囉")
        runCurrent()

        assertEquals(R.string.muse_quota_error_no_line, viewModel.uiState.value.errorResId)
        assertTrue(inbox.received.isEmpty())
    }

    @Test
    fun `refusal from the store is shown and typing clears it`() = runTest {
        inbox.rejection = MuseRejection.NotNewer
        viewModel.submitText("MQ1|53|2026-12-25T19:56+08:00|2026-12-22T09:00+08:00")
        runCurrent()

        assertEquals(R.string.muse_quota_error_not_newer, viewModel.uiState.value.errorResId)
        assertNull(viewModel.uiState.value.savedRemainingPercent)

        viewModel.editPercent("6")
        assertNull(viewModel.uiState.value.errorResId)
    }

    @Test
    fun `known reset time is filled in so only the percentage is needed`() = runTest {
        inbox.resetAt = Instant.parse("2026-12-25T11:56:00Z")
        viewModel.prefillReset()
        runCurrent()

        assertEquals("12/25", viewModel.uiState.value.date)
        assertEquals("19:56", viewModel.uiState.value.time)

        viewModel.editPercent("60")
        viewModel.submitManual()
        runCurrent()

        assertEquals(40, viewModel.uiState.value.savedRemainingPercent)
        assertEquals(inbox.resetAt, inbox.received.single().resetAt)
    }

    @Test
    fun `a reset time that has passed is not filled in`() = runTest {
        inbox.resetAt = Instant.parse("2026-12-18T11:56:00Z")
        viewModel.prefillReset()
        runCurrent()

        assertEquals("", viewModel.uiState.value.date)
    }

    private class FakeInbox : MuseReadingInbox {
        var resetAt: Instant? = null
        var rejection: MuseRejection? = null
        val received = mutableListOf<MuseReading>()

        override suspend fun latestResetAt(): Instant? = resetAt

        override suspend fun submit(reading: MuseReading): MuseRejection? {
            received += reading
            return rejection
        }
    }
}
