package com.naveenapps.expensemanager.core.banking

import com.naveenapps.expensemanager.core.banking.banks.AdcbParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class BankParsersTest {
    private val sms = "com.google.android.apps.messaging"
    private fun notification(source: String, sender: String?, text: String) =
        BankNotification(source, sender, text, Date(1_000_000L))

    @Test
    fun registryIsBuiltFromTheBanksFolder() {
        assertTrue(AdcbParser in BankParsers.dedicated)
        assertEquals(GenericBankParser, BankParsers.selectable.last())
        assertEquals(BankParsers.selectable.size, BankParsers.selectable.map { it.id }.toSet().size)
    }

    @Test
    fun adcbWorksBeforeABankIsChosen() {
        val outcome = BankParsers.read(
            notification(sms, "ADCB", "AED 12.50 was deducted from your account."), emptySet(),
        ) as NotificationOutcome.Read
        assertEquals(AdcbParser, outcome.bank)
        assertTrue((outcome.result as ParseResult.Transaction).value.isVerified)
    }

    @Test
    fun knownBankWithNewWordingFallsBackAsUnverified() {
        val outcome = BankParsers.read(
            notification("com.adcb.bank", null, "Your account has been credited with AED 80.00"), setOf("adcb"),
        ) as NotificationOutcome.Read
        assertEquals(AdcbParser, outcome.bank)
        assertFalse((outcome.result as ParseResult.Transaction).value.isVerified)
    }

    @Test
    fun unreadableBankMessageIsKeptForReview() {
        assertEquals(
            NotificationOutcome.Unmatched(AdcbParser),
            BankParsers.read(notification("com.adcb.bank", null, "Your statement is ready"), setOf("adcb")),
        )
    }

    @Test
    fun otherBankOnlyCreatesTransactionsWhenChosen() {
        val alert = notification(sms, "MyBank", "SAR 20 debited from your account")
        assertEquals(NotificationOutcome.Unmatched(null), BankParsers.read(alert, setOf("adcb")))
        assertTrue(BankParsers.read(alert, setOf("other")) is NotificationOutcome.Read)
    }

    @Test
    fun personalMessagesAndCodesAreDiscarded() {
        val active = setOf("adcb", "other")
        assertEquals(
            NotificationOutcome.Discard,
            BankParsers.read(notification(sms, "+971501234567", "I paid AED 50 from my account"), active),
        )
        assertEquals(NotificationOutcome.Discard, BankParsers.read(notification(sms, "Mum", "See you at 5"), active))
        assertEquals(
            NotificationOutcome.Discard,
            BankParsers.read(notification(sms, "ADCB", "123456 is your OTP for AED 10 card purchase"), active),
        )
    }
}
