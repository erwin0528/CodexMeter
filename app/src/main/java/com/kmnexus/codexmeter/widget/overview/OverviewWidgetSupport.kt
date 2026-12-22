package com.kmnexus.codexmeter.widget.overview

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.kmnexus.codexmeter.domain.cat.canBeFedFromWidget
import com.kmnexus.codexmeter.domain.cat.fedFromWidget
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.refresh.CurrentQuotaStatePublisher
import com.kmnexus.codexmeter.refresh.PerAccountQuotaEffectPublisher
import com.kmnexus.codexmeter.refresh.QuotaRefreshWorker
import com.kmnexus.codexmeter.refresh.WidgetRefreshTick

class CodexMeterOverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CodexMeterOverviewWidget()

    // 系統定期叫小工具更新時（約 30 分鐘），順便檢查額度要不要重抓
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefreshTick.enqueue(context)
    }
}

/**
 * 任何帳號刷新完成後都會呼叫這裡：重寫每個總覽小工具的快照再重繪。
 * 沒有放總覽小工具時 getGlanceIds 是空的，幾乎沒有成本。
 */
class OverviewWidgetPublisher(context: Context) :
    CurrentQuotaStatePublisher,
    PerAccountQuotaEffectPublisher {
    private val appContext = context.applicationContext

    // publish 只有「目前選取的帳號」刷新完才會被叫到；總覽列的是所有帳號，所以每個帳號刷新完都要重畫。
    override suspend fun publishAccountEffects(state: CurrentQuotaState) = publish(state)

    override suspend fun publish(state: CurrentQuotaState) {
        val widget = CodexMeterOverviewWidget()
        GlanceAppWidgetManager(appContext).getGlanceIds(CodexMeterOverviewWidget::class.java).forEach { id ->
            CodexMeterOverviewWidget.writeSnapshot(appContext, id)
            widget.update(appContext, id)
        }
    }
}

/** 小工具上的重新整理鈕：排一次立即刷新所有帳號（同一時間只排一個，連點不會重複打 API）。 */
class OverviewRefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // 先讓小工具顯示「更新中…」，按下去馬上有回饋；新資料寫入時會清掉這個旗標。
        androidx.glance.appwidget.state.updateAppWidgetState(context, glanceId) { prefs ->
            prefs[CodexMeterOverviewWidget.REFRESHING_SINCE_KEY] = System.currentTimeMillis()
        }
        CodexMeterOverviewWidget().update(context, glanceId)
        val request = OneTimeWorkRequestBuilder<QuotaRefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "overview_widget_refresh"
    }
}

/**
 * 小工具上點貓頭＝桌面偷餵：只改本機記憶（餵食次數＋1、記下時間），不開 App、不打 API。
 * 5 秒內連點只算一次，免得一直重畫小工具。下次打開 App，貓會道謝。
 */
class OverviewFeedCatAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val store = (context.applicationContext as? com.kmnexus.codexmeter.CodexMeterApp)?.catMemoryStore ?: return
        val now = System.currentTimeMillis()
        var fed = false
        store.update { memory ->
            if (memory.canBeFedFromWidget(now)) {
                fed = true
                memory.fedFromWidget(now)
            } else {
                memory
            }
        }
        if (fed) CodexMeterOverviewWidget().update(context, glanceId)
    }
}
