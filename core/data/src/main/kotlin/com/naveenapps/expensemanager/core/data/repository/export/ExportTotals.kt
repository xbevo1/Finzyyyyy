package com.naveenapps.expensemanager.core.data.repository.export

import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.TransactionType

/** Income and expense in one currency. Amounts in different currencies are never added together. */
data class ExportTotals(val currencyCode: String?, val income: Double, val expense: Double) {
    val net: Double get() = income - expense

    fun label(text: String): String = if (currencyCode.isNullOrBlank()) text else "$text ($currencyCode)"
}

fun List<Transaction>.exportTotals(): List<ExportTotals> {
    fun List<Transaction>.sum(type: TransactionType) = filter { it.type == type }.sumOf { it.amount.amount }
    return groupBy { it.fromAccount.currencyCode }
        .map { (code, items) ->
            ExportTotals(code, items.sum(TransactionType.INCOME), items.sum(TransactionType.EXPENSE))
        }
        .ifEmpty { listOf(ExportTotals(null, 0.0, 0.0)) }
}
