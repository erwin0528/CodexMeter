package com.kmnexus.codexmeter.ui.muse

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.muse.MuseParseResult
import com.kmnexus.codexmeter.domain.muse.MuseReadingInbox
import com.kmnexus.codexmeter.domain.muse.MuseReadingParser
import com.kmnexus.codexmeter.domain.muse.MuseRejection
import java.time.Clock
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MuseQuotaUiState(
    val percent: String = "",
    val date: String = "",
    val time: String = "",
    val isSaving: Boolean = false,
    @get:StringRes val errorResId: Int? = null,
    /** 存成功後顯示剩多少；null 表示還沒存。 */
    val savedRemainingPercent: Int? = null,
)

/** 分享、貼上、手動輸入三條路都走同一套檢查；[clock] 的時區就是手動輸入用的時區。 */
class MuseQuotaViewModel(
    private val inbox: MuseReadingInbox,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(MuseQuotaUiState())
    val uiState: StateFlow<MuseQuotaUiState> = _uiState.asStateFlow()

    /** 同一輪額度的重置時間不會變，先填好，手動更新時只要打百分比。 */
    fun prefillReset() {
        viewModelScope.launch {
            val resetAt = runCatching { inbox.latestResetAt() }.getOrNull()
                ?.takeIf { it.isAfter(clock.instant()) }
                ?.atZone(clock.zone)
                ?: return@launch
            _uiState.update {
                if (it.date.isEmpty() && it.time.isEmpty()) {
                    it.copy(date = resetAt.format(DATE), time = resetAt.format(TIME))
                } else {
                    it
                }
            }
        }
    }

    fun editPercent(value: String) = _uiState.update { it.copy(percent = value, errorResId = null) }

    fun editDate(value: String) = _uiState.update { it.copy(date = value, errorResId = null) }

    fun editTime(value: String) = _uiState.update { it.copy(time = value, errorResId = null) }

    fun submitText(text: String) = submit(MuseReadingParser.parseShared(text, clock.instant()))

    fun submitManual() {
        val state = _uiState.value
        submit(MuseReadingParser.parseManual(state.percent, state.date, state.time, clock.instant(), clock.zone))
    }

    private fun submit(result: MuseParseResult) {
        if (_uiState.value.isSaving) return
        when (result) {
            is MuseParseResult.Rejected -> _uiState.update { it.copy(errorResId = result.reason.messageResId()) }
            is MuseParseResult.Accepted -> {
                _uiState.update { it.copy(isSaving = true, errorResId = null) }
                viewModelScope.launch {
                    val rejection = inbox.submit(result.reading)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorResId = rejection?.messageResId(),
                            savedRemainingPercent = if (rejection == null) FULL - result.reading.usedPercent else null,
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val FULL = 100
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d")
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

@StringRes
internal fun MuseRejection.messageResId(): Int = when (this) {
    MuseRejection.NoReadingLine -> R.string.muse_quota_error_no_line
    MuseRejection.TestLine -> R.string.muse_quota_error_test_line
    MuseRejection.UnsupportedVersion -> R.string.muse_quota_error_unsupported
    MuseRejection.InvalidPercent -> R.string.muse_quota_error_percent
    MuseRejection.InvalidTime -> R.string.muse_quota_error_time
    MuseRejection.CheckedInFuture -> R.string.muse_quota_error_future
    MuseRejection.AlreadyReset -> R.string.muse_quota_error_already_reset
    MuseRejection.ResetTooFar -> R.string.muse_quota_error_reset_too_far
    MuseRejection.NotNewer -> R.string.muse_quota_error_not_newer
    MuseRejection.SaveFailed -> R.string.muse_quota_error_save_failed
}
