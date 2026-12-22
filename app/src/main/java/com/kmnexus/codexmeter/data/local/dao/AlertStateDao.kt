package com.kmnexus.codexmeter.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kmnexus.codexmeter.data.local.entity.ALERT_STATES_TABLE_NAME
import com.kmnexus.codexmeter.data.local.entity.AlertStateEntity

@Dao
interface AlertStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alertState: AlertStateEntity)

    /** 這個額度、這個門檻最近一次通知；是不是同一輪由呼叫端比對，因為官方的重置時間會有小誤差。 */
    @Query(
        "SELECT * FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId" +
            " AND local_account_id = :localAccountId" +
            " AND window_id = :windowId" +
            " AND threshold = :threshold" +
            " ORDER BY last_notified_at DESC LIMIT 1",
    )
    suspend fun getLatestNotified(
        providerId: String,
        localAccountId: String,
        windowId: String,
        threshold: Double,
    ): AlertStateEntity?

    @Query(
        "DELETE FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId AND local_account_id = :localAccountId",
    )
    suspend fun deleteForAccount(
        providerId: String,
        localAccountId: String,
    ): Int

    @Query("DELETE FROM " + ALERT_STATES_TABLE_NAME)
    suspend fun deleteAll(): Int
}
