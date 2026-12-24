package com.kmnexus.codexmeter.ui.muse

/** 小視窗上每個按鈕和欄位要做的事。 */
internal class MuseQuotaActions(
    val onPercentChange: (String) -> Unit = {},
    val onDateChange: (String) -> Unit = {},
    val onTimeChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onPaste: () -> Unit = {},
    val onCopyQuestion: () -> Unit = {},
    val onOpenMuse: () -> Unit = {},
    val onClose: () -> Unit = {},
)
