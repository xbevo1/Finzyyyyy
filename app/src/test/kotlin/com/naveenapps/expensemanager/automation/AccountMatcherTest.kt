package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.banks.AdcbParser
import com.naveenapps.expensemanager.core.model.Account
import com.naveenapps.expensemanager.core.model.AccountType
import com.naveenapps.expensemanager.core.testing.FAKE_ACCOUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountMatcherTest {
    private fun account(id: String, bank: String? = "adcb", currency: String? = "AED", hint: String? = null) =
        FAKE_ACCOUNT.copy(id = id, name = id, bankId = bank, currencyCode = currency, accountNumberHint = hint)

    private fun match(
        vararg accounts: Account,
        currency: String = "AED",
        hint: String? = null,
        isCreditCard: Boolean = false,
        preferred: String? = null,
    ) = AccountMatcher.match(accounts.toList(), AdcbParser, currency, hint, isCreditCard, "AED", preferred)

    @Test
    fun theAccountNumberDecidesBetweenTwoAccounts() {
        val found = match(account("a", hint = "0001"), account("b", hint = "0002"), hint = "000002")
        assertEquals("b", (found as AccountMatch.Found).account.id)
        assertTrue(found.isCertain)
    }

    @Test
    fun aMessageWithoutANumberIsUncertainWhenTwoAccountsFit() {
        val found = match(account("a", hint = "0001"), account("b", hint = "0002"), preferred = "b")
        assertEquals("b", (found as AccountMatch.Found).account.id)
        assertFalse(found.isCertain)
    }

    @Test
    fun eachCurrencyAndNewNumberGetsItsOwnAccount() {
        assertEquals(AccountMatch.Create, match(account("a", hint = "0001"), currency = "USD"))
        assertEquals(AccountMatch.Create, match(account("a", hint = "0001"), hint = "0002"))
        assertEquals(AccountMatch.Create, match(account("a", hint = "0001"), isCreditCard = true))
    }

    @Test
    fun theFirstAlertLinksTheDefaultAccountButNotAnotherBanks() {
        val linked = match(account("cash", bank = null, currency = null), hint = "0001", preferred = "cash")
        with((linked as AccountMatch.Link).account) {
            assertEquals("adcb", bankId)
            assertEquals("AED", currencyCode)
            assertEquals("0001", accountNumberHint)
        }
        assertEquals(AccountMatch.Create, match(account("x", bank = "other"), preferred = "x"))
    }

    @Test
    fun aCreditCardNeverUsesARegularAccount() {
        val card = account("card").copy(type = AccountType.CREDIT)
        assertEquals("card", (match(account("a"), card, isCreditCard = true) as AccountMatch.Found).account.id)
    }
}
