package com.naveenapps.expensemanager.core.data.repository

import com.naveenapps.expensemanager.core.banking.CapturedAlert
import com.naveenapps.expensemanager.core.banking.DuplicateDetector
import com.naveenapps.expensemanager.core.common.utils.AppCoroutineDispatchers
import com.naveenapps.expensemanager.core.data.mappers.toEntityModel
import com.naveenapps.expensemanager.core.database.dao.BankCaptureDao
import com.naveenapps.expensemanager.core.database.entity.CapturedAlertEntity
import com.naveenapps.expensemanager.core.database.entity.UnmatchedNotificationEntity
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.UnmatchedNotification
import com.naveenapps.expensemanager.core.repository.BankCaptureRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Date

class BankCaptureRepositoryImpl(
    private val bankCaptureDao: BankCaptureDao,
    private val dispatchers: AppCoroutineDispatchers,
) : BankCaptureRepository {

    override suspend fun isDuplicate(alert: CapturedAlert): Boolean = withContext(dispatchers.io) {
        bankCaptureDao.findAlerts(
            textHash = alert.textHash,
            from = alert.postedAt - DuplicateDetector.LOOKBACK_MS,
            to = alert.postedAt + DuplicateDetector.LOOKBACK_MS,
        ).any { DuplicateDetector.isDuplicate(alert, it.toAlert()) }
    }

    override suspend fun rememberAlert(alert: CapturedAlert) = withContext(dispatchers.io) {
        bankCaptureDao.rememberAlert(alert.toEntity())
    }

    override suspend fun saveCaptured(
        transaction: Transaction,
        alert: CapturedAlert?,
        balance: Double?,
        on: Date,
    ): Boolean = withContext(dispatchers.io) {
        bankCaptureDao.capture(transaction.toEntityModel(), alert?.toEntity(), balance, on)
    }

    override suspend fun confirmBalance(accountId: String, amount: Double, on: Date): Boolean =
        withContext(dispatchers.io) { bankCaptureDao.confirmBalance(accountId, amount, on) > 0 }

    override fun getUnmatched(): Flow<List<UnmatchedNotification>> = bankCaptureDao.getUnmatched().map { rows ->
        rows.map { UnmatchedNotification(it.id, it.bankId, it.sourcePackage, it.sender, it.text, it.postedAt) }
    }

    override suspend fun addUnmatched(notification: UnmatchedNotification) = withContext(dispatchers.io) {
        with(notification) {
            bankCaptureDao.insertUnmatched(
                UnmatchedNotificationEntity(id, bankId, sourcePackage, sender, text, postedAt),
            )
        }
        bankCaptureDao.trimUnmatched(MAX_UNMATCHED)
    }

    override suspend fun dismissUnmatched(id: String) = withContext(dispatchers.io) {
        bankCaptureDao.dismissUnmatched(id)
    }

    override suspend fun dismissAllUnmatched() = withContext(dispatchers.io) { bankCaptureDao.dismissAllUnmatched() }

    private fun CapturedAlert.toEntity() = CapturedAlertEntity(
        textHash = textHash,
        bankId = bankId,
        sourcePackage = sourcePackage,
        isCredit = isCredit,
        amount = amount,
        currencyCode = currencyCode,
        merchantKey = merchantKey,
        accountHint = accountHint,
        balance = balance,
        occurredAt = occurredAt,
        hasExplicitTime = hasExplicitTime,
        postedAt = postedAt,
    )

    private fun CapturedAlertEntity.toAlert() = CapturedAlert(
        textHash, bankId, sourcePackage, isCredit, amount, currencyCode, merchantKey, accountHint, balance,
        occurredAt, hasExplicitTime, postedAt,
    )

    companion object {
        private const val MAX_UNMATCHED = 200
    }
}
