package com.naveenapps.expensemanager.core.repository

import com.naveenapps.expensemanager.core.banking.CapturedAlert
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.UnmatchedNotification
import kotlinx.coroutines.flow.Flow
import java.util.Date

/** Storage for what the notification listener reads. Everything stays on the device. */
interface BankCaptureRepository {

    suspend fun isDuplicate(alert: CapturedAlert): Boolean

    /** Remembers a handled alert that created no transaction yet. */
    suspend fun rememberAlert(alert: CapturedAlert)

    /**
     * Saves a captured transaction. With a [balance] the account is updated to it, and without
     * one the last known balance is marked out of date. Returns false when the id already exists.
     */
    suspend fun saveCaptured(transaction: Transaction, alert: CapturedAlert?, balance: Double?, on: Date): Boolean

    /** Returns false when a more recent balance is already stored. */
    suspend fun confirmBalance(accountId: String, amount: Double, on: Date): Boolean

    fun getUnmatched(): Flow<List<UnmatchedNotification>>

    suspend fun addUnmatched(notification: UnmatchedNotification)

    suspend fun dismissUnmatched(id: String)

    suspend fun dismissAllUnmatched()
}
