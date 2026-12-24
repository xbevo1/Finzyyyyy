package com.naveenapps.expensemanager.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.naveenapps.expensemanager.core.banking.CapturedAlert
import com.naveenapps.expensemanager.core.common.utils.AppCoroutineDispatchers
import com.naveenapps.expensemanager.core.data.mappers.toEntityModel
import com.naveenapps.expensemanager.core.database.ExpenseManagerDatabase
import com.naveenapps.expensemanager.core.model.Account
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.BalanceStatus
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.model.UnmatchedNotification
import com.naveenapps.expensemanager.core.model.balanceStatus
import com.naveenapps.expensemanager.core.testing.BaseCoroutineTest
import com.naveenapps.expensemanager.core.testing.FAKE_ACCOUNT
import com.naveenapps.expensemanager.core.testing.FAKE_CATEGORY
import com.naveenapps.expensemanager.core.testing.FAKE_EXPENSE_TRANSACTION
import com.naveenapps.expensemanager.core.testing.FAKE_SECOND_CATEGORY
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@ExperimentalCoroutinesApi
@RunWith(AndroidJUnit4::class)
class BankCaptureRepositoryImplTest : BaseCoroutineTest() {
    private lateinit var database: ExpenseManagerDatabase
    private lateinit var captures: BankCaptureRepositoryImpl
    private lateinit var rules: MerchantRuleRepositoryImpl
    private lateinit var accounts: AccountRepositoryImpl
    private lateinit var transactions: TransactionRepositoryImpl

    override fun onCreate() {
        super.onCreate()
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ExpenseManagerDatabase::class.java,
        ).allowMainThreadQueries().build()
        val dispatcher = testCoroutineDispatcher.dispatcher
        val dispatchers = AppCoroutineDispatchers(dispatcher, dispatcher, dispatcher)
        captures = BankCaptureRepositoryImpl(database.bankCaptureDao(), dispatchers)
        rules = MerchantRuleRepositoryImpl(database.merchantRuleDao(), dispatchers)
        accounts = AccountRepositoryImpl(database.accountDao(), dispatchers)
        transactions = TransactionRepositoryImpl(
            database.transactionDao(), database.accountDao(), database.categoryDao(), dispatchers,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        database.close()
    }

    private suspend fun seed() {
        database.accountDao().insert(FAKE_ACCOUNT.toEntityModel())
        database.categoryDao().insert(FAKE_CATEGORY.toEntityModel())
        database.categoryDao().insert(FAKE_SECOND_CATEGORY.toEntityModel())
    }

    private suspend fun account(): Account = (accounts.findAccount(FAKE_ACCOUNT.id) as Resource.Success).data

    private fun spent(id: String, amount: Double, at: Long, merchant: String? = null) = FAKE_EXPENSE_TRANSACTION.copy(
        id = id, amount = Amount(amount), createdOn = Date(at), merchant = merchant, merchantKey = merchant,
    )

    private fun alert(hash: String, at: Long) = CapturedAlert(
        textHash = hash, bankId = "adcb", sourcePackage = "com.adcb.bank", isCredit = false, amount = 10.0,
        currencyCode = "AED", merchantKey = null, accountHint = null, balance = 90.0,
        occurredAt = at, hasExplicitTime = true, postedAt = at,
    )

    @Test
    fun balanceComesFromTheMessageAndIsNeverCalculated() = runTest {
        seed()
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.UNKNOWN)

        captures.saveCaptured(spent("a", 10.0, at = 1_000), alert("a", 1_000), balance = 90.0, on = Date(1_000))
        assertThat(account().amount).isEqualTo(90.0)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.CONFIRMED)

        captures.saveCaptured(spent("b", 25.0, at = 2_000), null, balance = null, on = Date(2_000))
        assertThat(account().amount).isEqualTo(90.0)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.STALE)
        assertThat(account().balanceConfirmedOn).isEqualTo(Date(1_000))
    }

    @Test
    fun aMessageDeliveredLateDoesNotReplaceANewerBalance() = runTest {
        seed()
        captures.confirmBalance(FAKE_ACCOUNT.id, 50.0, Date(5_000))
        captures.saveCaptured(spent("late", 10.0, at = 1_000), null, balance = 90.0, on = Date(1_000))

        assertThat(account().amount).isEqualTo(50.0)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.CONFIRMED)
    }

    @Test
    fun savingAnAccountFormOpenedEarlierKeepsTheNewerBalance() = runTest {
        seed()
        captures.confirmBalance(FAKE_ACCOUNT.id, 50.0, Date(1_000))
        val openForm = account()
        captures.confirmBalance(FAKE_ACCOUNT.id, 40.0, Date(2_000))
        accounts.updateAccount(openForm.copy(name = "Renamed"))

        assertThat(account().name).isEqualTo("Renamed")
        assertThat(account().amount).isEqualTo(40.0)
    }

    @Test
    fun editingAndDeletingATransactionLeavesTheAmountAlone() = runTest {
        seed()
        captures.confirmBalance(FAKE_ACCOUNT.id, 50.0, Date(1_000))
        val transaction = spent("manual", 10.0, at = 2_000)
        transactions.addTransaction(transaction)
        transactions.updateTransaction(transaction.copy(amount = Amount(30.0)))
        assertThat(account().amount).isEqualTo(50.0)
        assertThat(account().balanceStatus).isEqualTo(BalanceStatus.STALE)
        transactions.deleteTransaction(transaction)
        assertThat(account().amount).isEqualTo(50.0)
    }

    @Test
    fun theSameAlertIsRecognisedAndTheSameIdIsSavedOnce() = runTest {
        seed()
        val transaction = spent("a", 10.0, at = 1_000)
        assertThat(captures.isDuplicate(alert("a", 1_000))).isFalse()
        assertThat(captures.saveCaptured(transaction, alert("a", 1_000), 90.0, Date(1_000))).isTrue()
        assertThat(captures.isDuplicate(alert("a", 1_000))).isTrue()
        assertThat(captures.saveCaptured(transaction, alert("a", 1_000), 90.0, Date(1_000))).isFalse()
        assertThat(transactions.getAllTransaction().first()).hasSize(1)
    }

    @Test
    fun aRuleIsReplacedByTheNextOneAndCanMovePastTransactions() = runTest {
        seed()
        captures.saveCaptured(spent("a", 1.0, 1_000, "cafe"), null, null, Date(1_000))
        captures.saveCaptured(spent("b", 2.0, 2_000, "cafe"), null, null, Date(2_000))
        captures.saveCaptured(spent("c", 3.0, 3_000, "shop"), null, null, Date(3_000))
        val type = TransactionType.EXPENSE
        assertThat(rules.findCategoryId("cafe", type)).isNull()

        rules.saveRule("cafe", "Cafe", type, FAKE_CATEGORY.id)
        rules.saveRule("cafe", "Cafe", type, FAKE_SECOND_CATEGORY.id)
        assertThat(rules.findCategoryId("cafe", type)).isEqualTo(FAKE_SECOND_CATEGORY.id)
        assertThat(rules.findCategoryId("cafe", TransactionType.INCOME)).isNull()

        assertThat(rules.countInOtherCategories("cafe", type, FAKE_SECOND_CATEGORY.id)).isEqualTo(2)
        assertThat(rules.moveAllToCategory("cafe", type, FAKE_SECOND_CATEGORY.id)).isEqualTo(2)
        val moved = transactions.getAllTransaction().first().orEmpty().associate { it.id to it.categoryId }
        assertThat(moved).containsExactly("a", "2", "b", "2", "c", "1")
    }

    @Test
    fun aDismissedMessageIsErasedAndDoesNotComeBack() = runTest {
        val message = UnmatchedNotification("hash", "adcb", "com.adcb.bank", "ADCB", "AED 5 something", Date(1_000))
        captures.addUnmatched(message)
        assertThat(captures.getUnmatched().first()).containsExactly(message)

        captures.dismissUnmatched("hash")
        captures.addUnmatched(message)
        assertThat(captures.getUnmatched().first()).isEmpty()
        database.query("SELECT text FROM unmatched_notification", null).use {
            it.moveToFirst()
            assertThat(it.getString(0)).isEmpty()
        }
    }
}
