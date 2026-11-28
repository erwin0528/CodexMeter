package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatName
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing

/** 取名／改名用的小視窗：收編黑貓、設定頁改名都用這個。名字最多 6 個字。 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；標題、說明、按鈕文字都由呼叫端決定
@Composable
internal fun CatNameDialog(
    title: String,
    message: String?,
    initialName: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val cleaned = CatName.sanitize(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
                message?.let { Text(it) }
                OutlinedTextField(
                    value = name,
                    // 打字時就擋掉第 7 個字以後，免得按確定才發現被砍
                    onValueChange = { input ->
                        if (input.codePointCount(0, input.length) <= CatName.MAX_LENGTH) name = input
                    },
                    label = { Text(stringResource(R.string.cat_name_label)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(cleaned) }, enabled = cleaned.isNotEmpty()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}
