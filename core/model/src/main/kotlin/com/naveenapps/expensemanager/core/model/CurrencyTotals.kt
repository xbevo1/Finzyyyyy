package com.naveenapps.expensemanager.core.model

/** The currency of this transaction's account, given the app's [main] currency. */
fun Transaction.currency(main: Currency): Currency = fromAccount.currency(main)

/** What the list and widget show for a transaction: the merchant, then the notes. */
val Transaction.summary: String
    get() = listOfNotNull(merchant, notes).filter(String::isNotBlank).distinct().joinToString(" · ")

/** Transactions that can be added up, because they are all in [currency]. */
data class CurrencyTotals(val currency: Currency, val transactions: List<Transaction>)

/**
 * Adding amounts in different currencies gives a meaningless number, so totals cover one: the
 * [main] currency when it is in use, otherwise the one with the most transactions.
 */
fun List<Transaction>.inOneCurrency(main: Currency): CurrencyTotals {
    val byCode = groupBy { (it.fromAccount.currencyCode ?: main.code).uppercase() }
    byCode[main.code.uppercase()]?.let { return CurrencyTotals(main, it) }
    val (code, transactions) = byCode.maxByOrNull { it.value.size } ?: return CurrencyTotals(main, emptyList())
    return CurrencyTotals(main.forCode(code), transactions)
}
