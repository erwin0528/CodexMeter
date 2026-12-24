@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.muse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.theme.CodexMeterShapes
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/** 存成功只剩一句結果和「完成」；還沒存或沒收下，就把原因和其他輸入方式一起擺出來。 */
@Composable
internal fun MuseQuotaScreen(state: MuseQuotaUiState, actions: MuseQuotaActions) {
    Surface(shape = CodexMeterShapes.xl, color = CodexMeterTheme.colors.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(CodexMeterSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.muse_quota_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (state.savedRemainingPercent != null) {
                Text(
                    text = stringResource(R.string.muse_quota_saved, state.savedRemainingPercent),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(onClick = actions.onClose, modifier = Modifier.fillMaxWidth(), shape = CodexMeterShapes.md) {
                    Text(stringResource(R.string.muse_quota_done))
                }
            } else {
                state.errorResId?.let { errorResId ->
                    Text(
                        text = stringResource(errorResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                MuseLineSection(state, actions)
                MuseManualSection(state, actions)
                TextButton(onClick = actions.onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.muse_quota_close))
                }
            }
        }
    }
}

@Composable
private fun MuseLineSection(state: MuseQuotaUiState, actions: MuseQuotaActions) {
    Text(
        text = stringResource(R.string.muse_quota_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SecondaryAction(R.string.muse_quota_copy_question, enabled = true, onClick = actions.onCopyQuestion)
    SecondaryAction(R.string.muse_quota_open, enabled = true, onClick = actions.onOpenMuse)
    SecondaryAction(R.string.muse_quota_paste, enabled = !state.isSaving, onClick = actions.onPaste)
}

@Composable
private fun MuseManualSection(state: MuseQuotaUiState, actions: MuseQuotaActions) {
    Text(
        text = stringResource(R.string.muse_quota_manual),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ReadingField(R.string.muse_quota_percent, state.percent, KeyboardType.Number, actions.onPercentChange)
    // 數字鍵盤沒有「/」和「:」，日期時間用一般鍵盤
    ReadingField(R.string.muse_quota_date, state.date, KeyboardType.Text, actions.onDateChange)
    ReadingField(R.string.muse_quota_time, state.time, KeyboardType.Text, actions.onTimeChange)
    Button(
        onClick = actions.onSave,
        enabled = !state.isSaving && state.percent.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
        shape = CodexMeterShapes.md,
    ) {
        Text(stringResource(R.string.muse_quota_save))
    }
}

@Composable
private fun SecondaryAction(labelResId: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = CodexMeterShapes.md,
    ) {
        Text(stringResource(labelResId))
    }
}

@Composable
private fun ReadingField(labelResId: Int, value: String, keyboardType: KeyboardType, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelResId)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
        shape = CodexMeterShapes.md,
    )
}
