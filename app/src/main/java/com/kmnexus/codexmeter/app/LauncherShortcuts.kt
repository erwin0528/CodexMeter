package com.kmnexus.codexmeter.app

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.kmnexus.codexmeter.MainActivity
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.navigation.CodexMeterLaunchDestination
import com.kmnexus.codexmeter.ui.navigation.CodexMeterRoute

/**
 * 長按桌面圖示跳出的捷徑（App Shortcuts）：新增帳號、看全部帳號。
 * 用程式動態登記而不是寫在 XML，因為 debug 版套件名稱不同，XML 寫死的話 debug 版點了會打不開。
 * 捷徑只帶「要開哪一頁」，不綁定任何一家 AI。
 */
object LauncherShortcuts {
    fun publish(context: Context) {
        val shortcuts = listOf(
            shortcut(
                context,
                id = "add_account",
                destination = CodexMeterLaunchDestination.AddAccount,
                shortLabel = R.string.shortcut_add_account_short,
                longLabel = R.string.shortcut_add_account_long,
                icon = R.drawable.ic_add,
            ),
            shortcut(
                context,
                id = "accounts",
                destination = CodexMeterLaunchDestination.Account,
                shortLabel = R.string.shortcut_accounts_short,
                longLabel = R.string.shortcut_accounts_long,
                icon = R.drawable.ic_tab_account,
            ),
        )
        // 登記失敗（例如桌面程式不支援）只是少了捷徑，不影響 App 本身
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }

    @Suppress("LongParameterList") // 每個參數都是捷徑必填的一個欄位
    private fun shortcut(
        context: Context,
        id: String,
        destination: CodexMeterLaunchDestination,
        shortLabel: Int,
        longLabel: Int,
        icon: Int,
    ): ShortcutInfoCompat {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(CodexMeterRoute.EXTRA_LAUNCH_DESTINATION, destination.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(context.getString(shortLabel))
            .setLongLabel(context.getString(longLabel))
            .setIcon(IconCompat.createWithResource(context, icon))
            .setIntent(intent)
            .build()
    }
}
