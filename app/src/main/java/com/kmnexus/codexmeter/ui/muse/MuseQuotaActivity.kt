package com.kmnexus.codexmeter.ui.muse

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kmnexus.codexmeter.CodexMeterApp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/**
 * 收 Muse 用量的小視窗：從分享選單進來就直接處理那行字，從 App 裡打開就貼上或手動輸入。
 * 只在使用者按下去時動作，不連去 Muse，也不讀通知。
 */
class MuseQuotaActivity : ComponentActivity() {
    private val viewModel: MuseQuotaViewModel by viewModels { factory() }

    private fun factory(): ViewModelProvider.Factory = viewModelFactory {
        initializer { MuseQuotaViewModel((application as CodexMeterApp).museReadingInbox) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 轉螢幕會重建畫面，同一次分享只處理一次
        if (savedInstanceState == null) {
            viewModel.prefillReset()
            if (intent?.action == Intent.ACTION_SEND) {
                viewModel.submitText(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())
            }
        }
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setContent {
            val app = application as CodexMeterApp
            val themeMode by app.appearancePreferenceStore.themeMode
                .collectAsStateWithLifecycle(initialValue = app.initialThemeMode)
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            CodexMeterTheme(themeMode = themeMode) {
                MuseQuotaScreen(
                    state = state,
                    actions = MuseQuotaActions(
                        onPercentChange = viewModel::editPercent,
                        onDateChange = viewModel::editDate,
                        onTimeChange = viewModel::editTime,
                        onSave = viewModel::submitManual,
                        onPaste = { viewModel.submitText(clipboardText()) },
                        onCopyQuestion = ::copyQuestion,
                        onOpenMuse = ::openMuse,
                        onClose = ::finish,
                    ),
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        window?.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun clipboardText(): String =
        getSystemService(ClipboardManager::class.java)?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()

    private fun copyQuestion() {
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Muse", getString(R.string.muse_quota_question)))
        Toast.makeText(this, R.string.muse_quota_copied, Toast.LENGTH_SHORT).show()
    }

    private fun openMuse() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, MUSE_URL.toUri()))
        } catch (_: ActivityNotFoundException) {
            // 手機上沒有能開網頁的 App：沒東西可開，保持原畫面，不要當掉
        }
    }

    companion object {
        private const val MUSE_URL = "https://muse.ai/"

        fun intent(context: Context): Intent = Intent(context, MuseQuotaActivity::class.java)
    }
}
