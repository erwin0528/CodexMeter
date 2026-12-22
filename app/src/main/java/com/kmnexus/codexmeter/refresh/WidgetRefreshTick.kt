package com.kmnexus.codexmeter.refresh

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Duration
import java.time.Instant

/**
 * 桌面小工具的備援刷新：系統每 30 分鐘通知小工具該更新一次（updatePeriodMillis，Android 允許的最短間隔），
 * 趁這時檢查資料舊了沒，舊了就排一次背景刷新。
 * 主要的 15 分鐘定期刷新被系統延後時，小工具還有這條路可以自己跟上。
 */
object WidgetRefreshTick {
    internal const val INPUT_KEY = "widget_tick"

    // 跟使用者手動按的刷新分開排，免得手動那次被還在等的備援擋掉。
    private const val UNIQUE_WORK_NAME = "widget_tick_refresh"

    /** 使用者選「僅手動」就不刷；定期刷新有正常跑（資料還新）也不重複打 API。 */
    fun isDue(intervalMinutes: Int, newestFetchedAt: Instant?, now: Instant): Boolean =
        intervalMinutes > 0 &&
            (newestFetchedAt == null ||
                Duration.between(newestFetchedAt, now) >= Duration.ofMinutes(intervalMinutes.toLong()))

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<QuotaRefreshWorker>()
            .setInputData(workDataOf(INPUT_KEY to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
