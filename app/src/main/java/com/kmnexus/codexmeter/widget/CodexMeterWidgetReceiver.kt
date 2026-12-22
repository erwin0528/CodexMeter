package com.kmnexus.codexmeter.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.kmnexus.codexmeter.refresh.WidgetRefreshTick

class CodexMeterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CodexMeterWidget()

    // 系統定期叫小工具更新時（約 30 分鐘），順便檢查額度要不要重抓
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefreshTick.enqueue(context)
    }
}
