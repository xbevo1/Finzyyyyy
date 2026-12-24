package com.naveenapps.expensemanager.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

class ForeignRateRetryWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val queue = PendingTransactionQueue(applicationContext)
        val writer = AutomationTransactionWriter(applicationContext)
        var hasFailures = false
        queue.readAll().forEach { stored ->
            val request = if (stored.accountId.isBlank()) writer.assignAccount(stored) else stored
            when (request?.let { writer.persist(it) }) {
                is AutomationSaveResult.Saved, AutomationSaveResult.Quiet -> queue.remove(stored.id)
                else -> hasFailures = true
            }
        }
        return if (hasFailures) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "finzy_foreign_rate_retry"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<ForeignRateRetryWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
