package com.naveenapps.expensemanager.core.data.repository

import com.google.common.truth.Truth.assertThat
import com.naveenapps.expensemanager.core.data.repository.export.ExportTotals
import com.naveenapps.expensemanager.core.data.repository.export.exportTotals
import com.naveenapps.expensemanager.core.testing.FAKE_ACCOUNT
import com.naveenapps.expensemanager.core.testing.FAKE_EXPENSE_TRANSACTION
import com.naveenapps.expensemanager.core.testing.FAKE_INCOME_TRANSACTION
import org.junit.Test

class ExportTotalsTest {
    @Test
    fun currenciesAreNeverAddedTogether() {
        val dirhams = FAKE_ACCOUNT.copy(currencyCode = "AED")
        val dollars = FAKE_ACCOUNT.copy(currencyCode = "USD")
        val expense = FAKE_EXPENSE_TRANSACTION.amount.amount
        val totals = listOf(
            FAKE_EXPENSE_TRANSACTION.copy(fromAccount = dirhams),
            FAKE_EXPENSE_TRANSACTION.copy(fromAccount = dollars),
            FAKE_INCOME_TRANSACTION.copy(fromAccount = dollars),
        ).exportTotals()

        assertThat(totals).containsExactly(
            ExportTotals("AED", 0.0, expense),
            ExportTotals("USD", FAKE_INCOME_TRANSACTION.amount.amount, expense),
        )
        assertThat(totals.first().label("Total")).isEqualTo("Total (AED)")
    }
}
