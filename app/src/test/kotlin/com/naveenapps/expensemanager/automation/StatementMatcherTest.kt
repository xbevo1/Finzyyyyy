package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.testing.FAKE_EXPENSE_TRANSACTION
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

class StatementMatcherTest {
    private val day = 24 * 60 * 60 * 1000L

    private fun row(id: String, amount: Double, onDay: Int) = ParsedStatementRow(
        sourceId = id, postedAt = Date(onDay * day), reference = "", description = "", merchant = "Shop",
        debitAmount = amount, creditAmount = 0.0, balance = null, kind = ParsedTransactionKind.EXPENSE,
        suggestedCategory = "Shopping",
    )

    private fun captured(id: String, amount: Double, onDay: Int) =
        FAKE_EXPENSE_TRANSACTION.copy(id = id, amount = Amount(amount), createdOn = Date(onDay * day))

    @Test
    fun oneCapturedPurchaseCoversOneRow() {
        val rows = listOf(row("r1", 20.0, 10), row("r2", 20.0, 10), row("r3", 7.0, 10))
        assertEquals(
            setOf("r1"),
            StatementMatcher.alreadyCaptured(rows, listOf(captured("notification-1", 20.0, 9))),
        )
    }

    @Test
    fun distantDatesOtherAmountsAndManualEntriesDoNotMatch() {
        val rows = listOf(row("r1", 20.0, 10))
        assertEquals(emptySet<String>(), StatementMatcher.alreadyCaptured(rows, listOf(captured("notification-1", 20.0, 2))))
        assertEquals(emptySet<String>(), StatementMatcher.alreadyCaptured(rows, listOf(captured("notification-1", 20.5, 10))))
        assertEquals(emptySet<String>(), StatementMatcher.alreadyCaptured(rows, listOf(captured("manual", 20.0, 10))))
    }
}
