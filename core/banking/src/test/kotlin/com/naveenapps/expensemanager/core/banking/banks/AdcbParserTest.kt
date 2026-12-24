package com.naveenapps.expensemanager.core.banking.banks

import com.naveenapps.expensemanager.core.banking.BankNotification
import com.naveenapps.expensemanager.core.banking.ParseResult
import com.naveenapps.expensemanager.core.banking.ParsedBalance
import com.naveenapps.expensemanager.core.banking.ParsedTransaction
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Date

class AdcbParserTest {
    private val now = Date.from(Instant.parse("2026-06-25T13:07:00Z"))

    private fun read(text: String) = AdcbParser.parse(BankNotification("com.adcb.bank", null, text, now))
    private fun transaction(text: String): ParsedTransaction = (read(text) as ParseResult.Transaction).value

    @Test
    fun creditTransaction() {
        val result = transaction(
            "A Cr. transaction of AED 100.00 on your account no. XXX000001 was successful.Available balance is AED9999.99.",
        )
        assertEquals(ParsedTransactionKind.INCOME, result.kind)
        assertEquals(100.0, result.amount, 0.0)
        assertEquals(ParsedBalance(9999.99, "AED"), result.balance)
        assertEquals("000001", result.accountHint)
        assertNull(result.merchant)
        assertEquals(now, result.occurredAt)
    }

    @Test
    fun debitTransaction() {
        val result = transaction(
            "A Dr. transaction of AED 75.25 on your account no. XXX000001 was successful. Available balance is AED9000.00.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(75.25, result.amount, 0.0)
        assertEquals(9000.0, result.balance!!.amount, 0.0)
    }

    @Test
    fun outgoingTransfer() {
        val result = transaction(
            "AED50.00 transferred via ADCB Personal Internet Banking / Mobile App from acc. no. XXX000001 on Jun 17 2026 7:28PM. Avl. bal. AED 9999.49.",
        )
        assertEquals(ParsedTransactionKind.TRANSFER_OUT, result.kind)
        assertEquals(50.0, result.amount, 0.0)
        assertEquals(9999.49, result.balance!!.amount, 0.0)
        assertEquals(Instant.parse("2026-06-17T15:28:00Z"), result.occurredAt.toInstant())
        assertTrue(result.hasExplicitTime)
    }

    @Test
    fun salary() {
        val result = transaction(
            "Your salary AED3000.13 has been credited to your account no. XXX000001 on Jun 25 2026 9:52AM. The available balance is AED12000.12.",
        )
        assertEquals(ParsedTransactionKind.INCOME, result.kind)
        assertEquals("Salary", result.merchant)
        assertEquals(12000.12, result.balance!!.amount, 0.0)
    }

    @Test
    fun cardPurchase() {
        val result = transaction(
            "Your debit card XXX0000 linked to acc. XXX000001 was used for AED171.00 on Jun 25 2026 5:06PM at TABBY,AE. Avl.Bal AED 11829.12.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(171.0, result.amount, 0.0)
        assertEquals("TABBY", result.merchant)
        assertEquals(11829.12, result.balance!!.amount, 0.0)
        assertEquals("000001", result.accountHint)
        assertEquals(Instant.parse("2026-06-25T13:06:00Z"), result.occurredAt.toInstant())
        assertTrue(result.isVerified)
    }

    @Test
    fun pendingRefund() {
        val result = transaction(
            "AED 30.00 has been refunded to your Debit Card xxxx0000 on Jul 06, 2026 12:40:17 by CAREEM PLUS.The amount will be credited to your account within 2-3 working days.",
        )
        assertEquals(ParsedTransactionKind.REFUND, result.kind)
        assertTrue(result.isPending)
        assertEquals("CAREEM PLUS", result.merchant)
        assertNull(result.balance)
        assertEquals(Instant.parse("2026-07-06T08:40:17Z"), result.occurredAt.toInstant())
    }

    @Test
    fun deducted() {
        val result = transaction("AED 12.50 was deducted from your account. Available balance is AED 8000.00.")
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(12.50, result.amount, 0.0)
    }

    @Test
    fun foreignCardPurchase() {
        val result = transaction(
            "Your debit card xxxx0000 was used for 3.65 USD at EXAMPLE STORE. Foreign currency fee 2.99%.",
        )
        assertEquals("USD", result.currencyCode)
        assertEquals(3.65, result.amount, 0.0)
        assertEquals(2.99, result.foreignFeePercent!!, 0.0)
        assertEquals("EXAMPLE STORE", result.merchant)
        assertNull(result.balance)
    }

    @Test
    fun truncatedBalanceIsNotUsed() {
        listOf("Avl.Bal AED 118…", "Avl.Bal AED 118...", "Avl.Bal AED 118", "Avl.Bal AED 11829.1", "Avl.B…").forEach { tail ->
            val result = transaction("Your debit card XXX0000 linked to acc. XXX000001 was used for AED171.00 at TABBY,AE. $tail")
            assertNull(tail, result.balance)
            assertEquals(171.0, result.amount, 0.0)
        }
    }

    @Test
    fun balanceOnlyAlertMovesNoMoney() {
        val result = read("Your account XXX000001 available balance is AED 500.00.")
        assertEquals(ParseResult.BalanceOnly(ParsedBalance(500.0, "AED"), "000001"), result)
    }

    @Test
    fun declinedPurchaseIsNotATransaction() {
        assertFalse(
            read("Your debit card XXX0000 was used for AED 900.00 at SHOP but was declined. Avl.Bal AED 20.00.") is ParseResult.Transaction,
        )
        assertNull(read("AED 900.00 could not be debited from your account due to insufficient funds."))
    }

    @Test
    fun oneTimeCodeIsSensitiveButItsFooterIsNot() {
        assertEquals(ParseResult.Sensitive, read("Your OTP is 123456 for AED 100 purchase"))
        assertEquals("HOTPOT", transaction("Your debit card XXX0000 was used for AED 40.00 at HOTPOT,AE. Avl.Bal AED 10.00.").merchant)
        assertTrue(read("AED 12.50 was deducted from your account. Never share your OTP.") is ParseResult.Transaction)
    }

    @Test
    fun advertIsNotATransaction() {
        assertNull(read("Special offer! Get AED 100 credited when you spend with your card."))
    }

    @Test
    fun senderNames() {
        assertTrue(AdcbParser.matchesSender("ADCB"))
        assertTrue(AdcbParser.matchesSender("ADCB-Alert"))
        assertFalse(AdcbParser.matchesSender("FAB"))
    }
}
