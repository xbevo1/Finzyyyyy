package com.naveenapps.expensemanager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.naveenapps.expensemanager.core.database.entity.CapturedAlertEntity
import com.naveenapps.expensemanager.core.database.entity.TransactionEntity
import com.naveenapps.expensemanager.core.database.entity.UnmatchedNotificationEntity
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Dao
interface BankCaptureDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(transaction: TransactionEntity): Long

    @Insert
    suspend fun rememberAlert(alert: CapturedAlertEntity)

    @Query("SELECT * FROM captured_alert WHERE text_hash = :textHash OR posted_at BETWEEN :from AND :to")
    suspend fun findAlerts(textHash: String, from: Long, to: Long): List<CapturedAlertEntity>

    /** Stores a balance the bank stated, unless a more recent one is already stored. */
    @Query(
        """
        UPDATE account SET amount = :amount, balance_confirmed_on = :on, is_balance_stale = EXISTS(
            SELECT 1 FROM `transaction`
            WHERE (from_account_id = :accountId OR to_account_id = :accountId) AND created_on > :on
        )
        WHERE id = :accountId AND (balance_confirmed_on IS NULL OR balance_confirmed_on <= :on)
        """,
    )
    suspend fun confirmBalance(accountId: String, amount: Double, on: Date): Int

    @Query(
        """
        UPDATE account SET is_balance_stale = 1
        WHERE id = :accountId AND balance_confirmed_on IS NOT NULL AND balance_confirmed_on < :on
        """,
    )
    suspend fun markBalanceStale(accountId: String, on: Date)

    /** Saves the transaction, its duplicate record and its effect on the balance together. */
    @Transaction
    suspend fun capture(
        transaction: TransactionEntity,
        alert: CapturedAlertEntity?,
        balance: Double?,
        on: Date,
    ): Boolean {
        if (insertIfNew(transaction) == -1L) return false
        alert?.let { rememberAlert(it) }
        if (balance != null) {
            confirmBalance(transaction.fromAccountId, balance, on)
        } else {
            markBalanceStale(transaction.fromAccountId, on)
        }
        return true
    }

    @Query("SELECT * FROM unmatched_notification WHERE is_dismissed = 0 ORDER BY posted_at DESC")
    fun getUnmatched(): Flow<List<UnmatchedNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnmatched(notification: UnmatchedNotificationEntity): Long

    @Query("UPDATE unmatched_notification SET is_dismissed = 1, text = '', sender = NULL WHERE id = :id")
    suspend fun dismissUnmatched(id: String)

    @Query("UPDATE unmatched_notification SET is_dismissed = 1, text = '', sender = NULL")
    suspend fun dismissAllUnmatched()

    /** Keeps the newest [limit], so an unsupported bank cannot fill the phone. */
    @Query(
        """
        DELETE FROM unmatched_notification WHERE id NOT IN (
            SELECT id FROM unmatched_notification ORDER BY posted_at DESC LIMIT :limit
        )
        """,
    )
    suspend fun trimUnmatched(limit: Int)
}
