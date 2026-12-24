package com.naveenapps.expensemanager.core.banking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class GenericBankParserTest {
    private fun read(text: String) =
        GenericBankParser.parse(BankNotification("com.example.bank", null, text, Date(1_000_000L)))

    private fun transaction(text: String): ParsedTransaction = (read(text) as ParseResult.Transaction).value

    @Test
    fun englishDebitWithBalance() {
        val result = transaction("SAR 45.50 spent on your card ending 1234 at JARIR BOOKSTORE on 25/06/2026. Available balance: SAR 1,200.75")
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(45.5, result.amount, 0.0)
        assertEquals("SAR", result.currencyCode)
        assertEquals("JARIR BOOKSTORE", result.merchant)
        assertEquals(ParsedBalance(1200.75, "SAR"), result.balance)
        assertFalse(result.isVerified)
    }

    @Test
    fun englishCreditWithAmountAfterVerb() {
        val result = transaction("Your account 1234 has been credited with EGP 5,000. Balance EGP 7,500")
        assertEquals(ParsedTransactionKind.INCOME, result.kind)
        assertEquals(5000.0, result.amount, 0.0)
        assertEquals(7500.0, result.balance!!.amount, 0.0)
        assertEquals("1234", result.accountHint)
    }

    @Test
    fun arabicDebitWithArabicDigits() {
        val result = transaction("تم خصم ١٥٠٫٥٠ درهم من حسابك رقم ١٢٣٤ لدى كارفور. الرصيد المتاح ٢٬٥٠٠٫٠٠ درهم")
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(150.5, result.amount, 0.0)
        assertEquals("AED", result.currencyCode)
        assertEquals("كارفور", result.merchant)
        assertEquals(ParsedBalance(2500.0, "AED"), result.balance)
        assertEquals("1234", result.accountHint)
        assertFalse(result.isVerified)
    }

    @Test
    fun arabicCredit() {
        val result = transaction("تم إيداع راتب بمبلغ 9000 ريال سعودي في حسابك. رصيدك الحالي 9100 ريال سعودي")
        assertEquals(ParsedTransactionKind.INCOME, result.kind)
        assertEquals(9000.0, result.amount, 0.0)
        assertEquals(ParsedBalance(9100.0, "SAR"), result.balance)
    }

    @Test
    fun creditCardPurchaseIsADebitAndItsLimitIsNotABalance() {
        val result = transaction("Purchase of AED 99.00 with credit card ending 4321 at IKEA. Available limit AED 5,000.00")
        assertEquals(ParsedTransactionKind.EXPENSE, result.kind)
        assertEquals(99.0, result.amount, 0.0)
        assertNull(result.balance)
        assertTrue(result.isCreditCard)
        assertEquals("4321", result.accountHint)
    }

    @Test
    fun ambiguousTextIsLeftForReview() {
        assertNull("two amounts", read("AED 100 debited from your account with AED 2 charged"))
        assertNull("both directions", read("AED 100 debited from account 111 and credited to account 222"))
        assertNull("unclear currency", read("تم خصم 100 ريال من حسابك"))
        assertNull("future", read("AED 100 will be debited from your account tomorrow"))
        assertNull("declined", read("Your card purchase of AED 100 was declined"))
        assertNull("advert", read("Get up to AED 100 deposited in your bank account, apply now"))
        assertNull("chat", read("I paid AED 50 for lunch"))
    }

    @Test
    fun oneTimeCode() {
        assertEquals(ParseResult.Sensitive, read("رمز التحقق 123456 لعملية شراء بمبلغ 100 درهم ببطاقتك"))
    }
}
