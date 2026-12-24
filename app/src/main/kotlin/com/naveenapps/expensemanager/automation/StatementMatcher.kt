package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.model.Transaction
import kotlin.math.abs
import kotlin.math.roundToLong

/** Pairs statement rows with transactions already captured from notifications. */
object StatementMatcher {
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** Banks post a card purchase up to a few days after it happened. */
    private const val POSTING_DELAY_MS = 4 * DAY_MS

    /** Returns the ids of rows that are already saved. Each saved transaction covers one row. */
    fun alreadyCaptured(rows: List<ParsedStatementRow>, captured: List<Transaction>): Set<String> {
        val free = captured.filter { it.id.startsWith("notification-") }.toMutableList()
        return rows.sortedBy { it.postedAt }.mapNotNull { row ->
            val amount = if (row.creditAmount > 0.0) row.creditAmount else row.debitAmount
            free.filter { transaction ->
                val delay = row.postedAt.time - transaction.createdOn.time
                transaction.type == row.kind.transactionType &&
                    (transaction.amount.amount * 100).roundToLong() == (amount * 100).roundToLong() &&
                    delay in -DAY_MS..POSTING_DELAY_MS
            }.minByOrNull { abs(row.postedAt.time - it.createdOn.time) }
                ?.let { free.remove(it); row.sourceId }
        }.toSet()
    }
}
