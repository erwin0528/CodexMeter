package com.kmnexus.codexmeter.providers.muse

import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.muse.MuseReading
import com.kmnexus.codexmeter.domain.muse.MuseReadingInbox
import com.kmnexus.codexmeter.domain.muse.MuseReadingSource
import com.kmnexus.codexmeter.domain.muse.MuseRejection
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.refresh.RefreshResult
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Muse 帳號只是一個放額度的位置，沒有登入資料，所以不走其他家的登入流程。 */
interface MuseAccountStore {
    suspend fun find(): ProviderAccount?

    suspend fun create(): ProviderAccount

    suspend fun latestSnapshot(account: ProviderAccount): QuotaSnapshot?
}

/** 收下一筆用量，馬上刷新 Muse 這一個帳號；不碰其他家。第一次收到時順便建立帳號。 */
class MuseReadingRecorder(
    private val accounts: MuseAccountStore,
    private val provider: MuseRefreshProvider,
    private val refresh: suspend (ProviderAccount) -> RefreshResult,
) : MuseReadingInbox {
    private val mutex = Mutex()

    override suspend fun latestResetAt(): Instant? =
        accounts.find()?.let { accounts.latestSnapshot(it) }?.windows?.firstOrNull()?.resetAt

    // 分享視窗可能存到一半就被關掉，存檔要做完
    override suspend fun submit(reading: MuseReading): MuseRejection? = withContext(NonCancellable) {
        mutex.withLock {
            try {
                record(reading)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                MuseRejection.SaveFailed
            }
        }
    }

    private suspend fun record(reading: MuseReading): MuseRejection? {
        val account = accounts.find() ?: accounts.create()
        val lastCheckedAt = accounts.latestSnapshot(account)?.fetchedAt
        val accepted = when {
            lastCheckedAt == null || reading.checkedAt.isAfter(lastCheckedAt) -> reading
            // 手動輸入一定算最新的：填錯時重填一次就能蓋掉
            reading.source == MuseReadingSource.Manual -> reading.copy(checkedAt = lastCheckedAt.plusMillis(1))
            else -> return MuseRejection.NotNewer
        }
        return if (save(MuseReadingMapper.toSnapshot(accepted, account), account)) null else MuseRejection.SaveFailed
    }

    private suspend fun save(snapshot: QuotaSnapshot, account: ProviderAccount): Boolean =
        try {
            provider.offer(snapshot)
            // 剛好有一輪背景刷新在跑時，會先等到它的「沒有新資料」，再刷一次才輪到這一筆
            (1..MAX_ATTEMPTS).any {
                val result = refresh(account)
                result is RefreshResult.Success && result.snapshot.snapshotId == snapshot.snapshotId
            }
        } finally {
            provider.withdraw(account.localAccountId)
        }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
