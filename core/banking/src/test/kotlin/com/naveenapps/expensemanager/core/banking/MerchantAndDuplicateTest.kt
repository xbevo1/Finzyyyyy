package com.naveenapps.expensemanager.core.banking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantAndDuplicateTest {
    @Test
    fun oneKeyPerMerchant() {
        listOf("Carrefour", "CARREFOUR,AE", "carrefour  DUBAI", "Carrefour 00123", "CARREFOUR ABU DHABI").forEach {
            assertEquals(it, "carrefour", MerchantNormalizer.key(it))
        }
        assertEquals("mcdonalds", MerchantNormalizer.key("McDonald's"))
        assertEquals("كارفور", MerchantNormalizer.key("كارفور"))
        assertEquals("dubai", MerchantNormalizer.key("DUBAI"))
        assertNull(MerchantNormalizer.key("  "))
    }

    @Test
    fun defaults() {
        assertEquals("Food", DefaultMerchantCategories.categoryFor("MCDONALD'S 123"))
        assertEquals("Groceries", DefaultMerchantCategories.categoryFor("LULU HYPERMARKET"))
        assertEquals("Transportation", DefaultMerchantCategories.categoryFor("BUS STATION"))
        assertEquals("Shopping", DefaultMerchantCategories.categoryFor("BUSINESS CENTRE"))
    }

    private val base = CapturedAlert(
        textHash = "a", bankId = "adcb", sourcePackage = "app", isCredit = false, amount = 5.0, currencyCode = "AED",
        merchantKey = "cafe", accountHint = "000001", balance = 95.0, occurredAt = 0, hasExplicitTime = true, postedAt = 0,
    )
    private val minute = 60_000L

    @Test
    fun appAlertAndSmsAreOneTransaction() {
        val sms = base.copy(textHash = "b", sourcePackage = "sms", merchantKey = null, postedAt = 3 * minute)
        assertTrue(DuplicateDetector.isDuplicate(sms, base))
        assertTrue(DuplicateDetector.isDuplicate(sms.copy(balance = null, hasExplicitTime = false), base))
    }

    @Test
    fun twoEqualPurchasesInOneMinuteAreKept() {
        assertFalse(DuplicateDetector.isDuplicate(base.copy(textHash = "b", balance = 90.0), base))
    }

    @Test
    fun repeatedOldMessageIsADuplicate() {
        assertTrue(DuplicateDetector.isDuplicate(base.copy(postedAt = 90 * 24 * 60 * minute), base))
    }

    @Test
    fun sameWordingNextMonthIsNew() {
        val fee = base.copy(balance = null, hasExplicitTime = false)
        assertFalse(DuplicateDetector.isDuplicate(fee.copy(postedAt = 30L * 24 * 60 * minute), fee))
    }

    @Test
    fun differentAccountsAreDifferentTransactions() {
        assertFalse(DuplicateDetector.isDuplicate(base.copy(textHash = "b", accountHint = "000002"), base))
    }
}
