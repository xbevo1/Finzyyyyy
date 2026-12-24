package com.naveenapps.expensemanager.automation

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.naveenapps.expensemanager.core.banking.BankNotification
import com.naveenapps.expensemanager.core.model.BalanceStatus
import com.naveenapps.expensemanager.core.model.balanceStatus
import com.naveenapps.expensemanager.core.repository.AccountRepository
import com.naveenapps.expensemanager.core.repository.BankCaptureRepository
import com.naveenapps.expensemanager.core.repository.CategoryRepository
import com.naveenapps.expensemanager.core.repository.MerchantRuleRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import com.naveenapps.expensemanager.initializer.KoinInitializer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import java.util.Date
import kotlin.random.Random

/** Runs alerts through the real capture pipeline and database, started the way the app starts. */
@RunWith(AndroidJUnit4::class)
class AutomationTransactionWriterTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val koin = KoinInitializer().create(context).koin
    private val writer = AutomationTransactionWriter(context)

    @After
    fun stopApp() = stopKoin()

    // A new account number per test, so tests do not affect each other.
    private val number = Random.nextInt(100_000, 999_999).toString()
    private val start = System.currentTimeMillis() - 60 * 60 * 1000L

    private fun send(text: String, minute: Int, from: String = "com.adcb.bank", sender: String? = null) = runBlocking {
        val message = BankNotification(from, sender, text, Date(start + minute * 60_000L))
        writer.process(VisibleMessage(listOf(message), isGroupSummary = false))
    }

    private fun account() = runBlocking {
        koin.get<AccountRepository>().getAccounts().first().single { it.accountNumberHint == number }
    }

    private fun transactions() = runBlocking {
        koin.get<TransactionRepository>().getAllTransaction().first().orEmpty().filter { it.fromAccountId == account().id }
    }

    private fun debit(amount: String, balance: String?) =
        "A Dr. transaction of AED $amount on your account no. XXX$number was successful." +
            balance?.let { " Available balance is AED$it." }.orEmpty()

    @Test
    fun savesTheTransactionWithTheStatedBalance() {
        val result = send(debit("75.25", "9000.10"), minute = 0) as AutomationSaveResult.Saved
        assertThat(result.isVerified).isTrue()
        assertThat(transactions().single().amount.amount).isEqualTo(75.25)
        assertThat(account().amount).isEqualTo(9000.10)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.CONFIRMED)
        assertThat(account().currencyCode).isEqualTo("AED")
    }

    @Test
    fun keepsTheLastBalanceWhenAMessageHasNone() {
        send(debit("10.00", "500.00"), minute = 0)
        send(debit("20.00", null), minute = 30)
        assertThat(transactions()).hasSize(2)
        assertThat(account().amount).isEqualTo(500.0)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.STALE)
        assertThat(account().balanceConfirmedOn).isEqualTo(Date(start))
    }

    @Test
    fun theSameAlertFromTheAppAndByTextCountsOnce() {
        send(debit("33.00", "400.00"), minute = 0)
        val copy = send(debit("33.00", "400.00"), minute = 1, from = "com.google.android.apps.messaging", sender = "ADCB")
        assertThat(copy).isEqualTo(AutomationSaveResult.Quiet)
        assertThat(transactions()).hasSize(1)
    }

    @Test
    fun anUnreadableBankMessageIsKeptForReview() = runBlocking {
        val text = "Your AED 45.00 instalment plan $number is being reviewed."
        send(text, minute = 0)
        val captures = koin.get<BankCaptureRepository>()
        val stored = captures.getUnmatched().first().single { it.text == text }
        captures.dismissUnmatched(stored.id)
        assertThat(captures.getUnmatched().first().map { it.id }).doesNotContain(stored.id)
    }

    @Test
    fun aOneTimeCodeIsNeverStored() = runBlocking {
        val text = "Your OTP is $number for AED 45.00 at SHOP. Do not share it."
        send(text, minute = 0)
        assertThat(koin.get<BankCaptureRepository>().getUnmatched().first().map { it.text }).doesNotContain(text)
    }

    @Test
    fun aLearnedCategoryBeatsTheDefaultForTheNextPurchase() = runBlocking {
        fun purchase(amount: String, balance: String) =
            "Your debit card XXX0000 linked to acc. XXX$number was used for AED$amount at TABBY,AE. Avl.Bal AED $balance."
        send(purchase("10.00", "90.00"), minute = 0)
        val first = transactions().single()
        val other = first.category.copy(id = "mine", name = "Mine", titleResId = null)
        koin.get<CategoryRepository>().addCategory(other)
        koin.get<MerchantRuleRepository>().saveRule(first.merchantKey!!, first.merchant!!, first.type, other.id)

        send(purchase("20.00", "70.00"), minute = 30)
        assertThat(transactions().single { it.amount.amount == 20.0 }.categoryId).isEqualTo(other.id)
        assertThat(transactions().single { it.amount.amount == 10.0 }.categoryId).isEqualTo(first.categoryId)
    }

    @Test
    fun twoEqualPurchasesWithDifferentBalancesBothCount() {
        send(debit("15.00", "100.00"), minute = 0)
        send(debit("15.00", "85.00"), minute = 1)
        assertThat(transactions()).hasSize(2)
        assertThat(account().amount).isEqualTo(85.0)
    }
}
