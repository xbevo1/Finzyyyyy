package com.naveenapps.expensemanager.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BankNotificationParserTest {

    @Test
    fun creditTransactionIsIncome() {
        val result = BankNotificationParser.parse(
            "A Cr. transaction of AED 100.00 on your account no. XXX000001 was successful.Available balance is AED9999.99.",
        )
        assertNotNull(result)
        assertEquals(ParsedTransactionKind.INCOME, result?.kind)
        assertEquals(100.0, result?.amount ?: 0.0, 0.0)
    }

    @Test
    fun transferFromAccountIsTransferOut() {
        val result = BankNotificationParser.parse(
            "AED50.00 transferred via ADCB Personal Internet Banking / Mobile App from acc. no. XXX000001 on Jun 17 2026 7:28PM. Avl. bal. AED 9999.49.",
        )
        assertEquals(ParsedTransactionKind.TRANSFER_OUT, result?.kind)
        assertEquals(50.0, result?.amount ?: 0.0, 0.0)
    }

    @Test
    fun salaryIsIncome() {
        val result = BankNotificationParser.parse(
            "Your salary AED3000.13 has been credited to your account no. XXX000001 on Jun 25 2026 9:52AM. The available balance is AED12000.12.",
        )
        assertEquals(ParsedTransactionKind.INCOME, result?.kind)
        assertEquals("Salary", result?.merchant)
    }

    @Test
    fun debitCardUseIsExpenseAndIgnoresBalance() {
        val result = BankNotificationParser.parse(
            "Your debit card XXX0000 linked to acc. XXX000001 was used for AED171.00 on Jun 25 2026 5:06PM at TABBY,AE. Avl.Bal AED 11829.12.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result?.kind)
        assertEquals(171.0, result?.amount ?: 0.0, 0.0)
        assertEquals("TABBY", result?.merchant)
    }

    @Test
    fun refundIsPendingRefund() {
        val result = BankNotificationParser.parse(
            "AED 30.00 has been refunded to your Debit Card xxxx0000 on Jul 06, 2026 12:40:17 by CAREEM PLUS.The amount will be credited to your account within 2-3 working days.",
        )
        assertEquals(ParsedTransactionKind.REFUND, result?.kind)
        assertEquals(true, result?.isPending)
        assertEquals("CAREEM PLUS", result?.merchant)
    }


    @Test
    fun debitTransactionIsExpense() {
        val result = BankNotificationParser.parse(
            "A Dr. transaction of AED 75.25 on your account no. XXX000001 was successful. Available balance is AED9000.00.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result?.kind)
        assertEquals(75.25, result?.amount ?: 0.0, 0.0)
    }

    @Test
    fun deductedAlertIsExpense() {
        val result = BankNotificationParser.parse(
            "AED 12.50 was deducted from your account. Available balance is AED 8000.00.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result?.kind)
        assertEquals(12.50, result?.amount ?: 0.0, 0.0)
    }

    @Test
    fun amountFirstForeignCardAlertIsParsed() {
        val result = BankNotificationParser.parse(
            "Your debit card xxxx0000 was used for 3.65 USD at EXAMPLE STORE. Foreign currency fee 2.99%.",
        )
        assertEquals(ParsedTransactionKind.EXPENSE, result?.kind)
        assertEquals("USD", result?.currencyCode)
        assertEquals(3.65, result?.amount ?: 0.0, 0.0)
        assertEquals(2.99, result?.foreignFeePercent ?: 0.0, 0.0)
    }

    @Test
    fun otpIsRejected() {
        assertNull(BankNotificationParser.parse("Your OTP is 123456 for AED 100 purchase"))
    }
}
