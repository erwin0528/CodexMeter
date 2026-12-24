package com.kmnexus.codexmeter.widget.overview

import android.app.PendingIntent
import android.content.Context
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.notification.NotificationChannels
import com.kmnexus.codexmeter.notification.NotificationPendingIntentMetadata
import com.kmnexus.codexmeter.notification.NotificationRequest
import com.kmnexus.codexmeter.notification.NotificationRequestOptionsReader
import com.kmnexus.codexmeter.notification.NotificationSink
import com.kmnexus.codexmeter.notification.NotificationText
import com.kmnexus.codexmeter.refresh.CurrentQuotaStatePublisher
import com.kmnexus.codexmeter.refresh.PerAccountQuotaEffectPublisher
import com.kmnexus.codexmeter.widget.WidgetOverviewLoader
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 記住提醒過什麼：只存帳號代號、重置時間和提醒到哪一段，不存任何登入資料。 */
interface QuotaReminderStore {
    fun weeklyWasteMark(localAccountId: String): WeeklyWasteMark?
    fun saveWeeklyWasteMark(localAccountId: String, mark: WeeklyWasteMark)
    fun isUsedUp(localAccountId: String): Boolean
    fun setUsedUp(localAccountId: String, usedUp: Boolean)
}

class SharedPreferencesQuotaReminderStore(context: Context) : QuotaReminderStore {
    private val prefs = context.applicationContext.getSharedPreferences("quota_reminder", Context.MODE_PRIVATE)

    override fun weeklyWasteMark(localAccountId: String): WeeklyWasteMark? {
        val stageName = prefs.getString(STAGE_PREFIX + localAccountId, null)
        val stage = WeeklyWasteStage.entries.firstOrNull { it.name == stageName }
        return stage?.let { WeeklyWasteMark(prefs.getLong(RESET_PREFIX + localAccountId, 0L), it) }
    }

    override fun saveWeeklyWasteMark(localAccountId: String, mark: WeeklyWasteMark) {
        prefs.edit()
            .putLong(RESET_PREFIX + localAccountId, mark.resetAtEpochMillis)
            .putString(STAGE_PREFIX + localAccountId, mark.stage.name)
            .apply()
    }

    override fun isUsedUp(localAccountId: String): Boolean = prefs.getBoolean(USED_UP_PREFIX + localAccountId, false)

    override fun setUsedUp(localAccountId: String, usedUp: Boolean) {
        prefs.edit().putBoolean(USED_UP_PREFIX + localAccountId, usedUp).apply()
    }

    private companion object {
        const val RESET_PREFIX = "weekly_reset_"
        const val STAGE_PREFIX = "weekly_stage_"
        const val USED_UP_PREFIX = "used_up_"
    }
}

/**
 * 每個帳號刷新完就檢查兩件事：週額度快作廢了沒、用光的額度回來了沒。規則在 [QuotaReminderRules]。
 * 跟著「額度警示」開關走。關掉時仍記錄有沒有用光，免得重新打開時報一則過時的「回來了」。
 */
class QuotaReminderPublisher(
    private val loader: WidgetOverviewLoader,
    private val sink: NotificationSink,
    private val optionsReader: NotificationRequestOptionsReader,
    private val store: QuotaReminderStore,
    private val formatWhen: (Instant) -> String,
    private val clock: Clock = Clock.systemUTC(),
) : CurrentQuotaStatePublisher, PerAccountQuotaEffectPublisher {
    // 多個帳號會同時刷新完；排隊檢查才不會同一則發兩次
    private val mutex = Mutex()

    override suspend fun publishAccountEffects(state: CurrentQuotaState) = publish(state)

    override suspend fun publish(state: CurrentQuotaState) = mutex.withLock {
        val options = optionsReader.currentOptions()
        val canNotify = options.notificationPermissionAvailable && options.quotaAlertsEnabled
        val rows = loader.loadOverview().mapNotNull { it.toOverviewRow() }
        rows.filter { it.isRecentEnoughToRemind(clock.instant()) }.forEach { row ->
            val accountId = row.localAccountId ?: return@forEach
            checkQuotaBack(accountId, row, canNotify)
            if (canNotify) checkWeeklyWaste(accountId, row)
        }
    }

    private fun checkQuotaBack(accountId: String, row: OverviewRow, canNotify: Boolean) {
        val usable = QuotaReminderRules.usablePercent(row) ?: return
        if (usable <= 0) {
            store.setUsedUp(accountId, true)
        } else if (usable >= QuotaReminderRules.USABLE_FROM_PERCENT && store.isUsedUp(accountId)) {
            store.setUsedUp(accountId, false)
            if (canNotify) {
                post(
                    id = QUOTA_BACK_ID_BASE + accountId.idOffset(),
                    title = NotificationText(R.string.quota_back_title_format, listOf(row.accountName)),
                    body = NotificationText(R.string.quota_back_body_format, listOf(usable)),
                    timeout = QUOTA_BACK_TIMEOUT,
                )
            }
        }
    }

    private fun checkWeeklyWaste(accountId: String, row: OverviewRow) {
        val now = clock.instant()
        val stage = QuotaReminderRules.weeklyWasteStage(row, store.weeklyWasteMark(accountId), now) ?: return
        val weekly = QuotaReminderRules.weeklyField(row)
        val resetAt = Instant.ofEpochMilli(requireNotNull(weekly?.resetAtEpochMillis))
        val body = if (stage == WeeklyWasteStage.LastHours) {
            R.string.weekly_waste_last_hours_body_format
        } else {
            R.string.weekly_waste_body_format
        }
        post(
            id = WEEKLY_WASTE_ID_BASE + accountId.idOffset(),
            title = NotificationText(R.string.weekly_waste_title_format, listOf(row.accountName)),
            body = NotificationText(body, listOf(requireNotNull(weekly?.percent), formatWhen(resetAt))),
            // 重置之後這則就沒意義了，自動消失
            timeout = Duration.between(now, resetAt),
        )
        store.saveWeeklyWasteMark(accountId, WeeklyWasteMark(resetAt.toEpochMilli(), stage))
    }

    private fun post(id: Int, title: NotificationText, body: NotificationText, timeout: Duration) {
        sink.post(
            NotificationRequest(
                notificationId = id,
                channelId = NotificationChannels.QUOTA_ALERTS_CHANNEL_ID,
                title = title,
                body = body,
                pendingIntent = NotificationPendingIntentMetadata(
                    requestCode = id,
                    flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
                ongoing = false,
                timeoutAfterMillis = timeout.toMillis().coerceAtLeast(MIN_TIMEOUT_MILLIS),
            ),
        )
    }

    private fun String.idOffset(): Int = hashCode() and ID_MASK

    private companion object {
        const val WEEKLY_WASTE_ID_BASE = 8_200
        const val QUOTA_BACK_ID_BASE = 9_300
        const val ID_MASK = 0x3FF
        const val MIN_TIMEOUT_MILLIS = 60_000L
        val QUOTA_BACK_TIMEOUT: Duration = Duration.ofHours(12)
    }
}
