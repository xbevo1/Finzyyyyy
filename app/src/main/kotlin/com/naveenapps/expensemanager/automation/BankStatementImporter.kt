package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.BankParsers
import com.naveenapps.expensemanager.core.banking.MerchantNormalizer
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import com.naveenapps.expensemanager.core.domain.usecase.transaction.AddTransactionUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.FindTransactionByIdUseCase
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.repository.BankCaptureRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import java.util.Date

data class StatementImportResult(
    val imported: Int,
    val skippedDuplicates: Int,
    val failed: Int,
    val accountName: String,
    val currencyCode: String,
    /** The balance printed on the newest row, when it was newer than the stored one. */
    val confirmedBalance: Double?,
)

class BankStatementImporter {
    private val koin get() = GlobalContext.get()
    private val addTransactionUseCase: AddTransactionUseCase get() = koin.get()
    private val findTransactionByIdUseCase: FindTransactionByIdUseCase get() = koin.get()
    private val transactionRepository: TransactionRepository get() = koin.get()
    private val captures: BankCaptureRepository get() = koin.get()

    suspend fun import(statement: ParsedStatement): StatementImportResult {
        val bank = BankParsers.find("adcb") ?: error("ADCB is not supported in this version")
        val account = BankAccounts(koin.get(), koin.get(), koin.get()).resolve(
            bank = bank,
            currencyCode = statement.currencyCode,
            accountHint = statement.accountLabel.filter(Char::isDigit).takeIf { it.length >= 3 },
            isCreditCard = false,
        )?.account ?: error("No account is available")
        val autoCategories = AutoCategories(koin.get(), koin.get())
        val captured = transactionRepository.getAllTransaction().first().orEmpty()
            .filter { it.fromAccountId == account.id }
        val alreadyCaptured = StatementMatcher.alreadyCaptured(statement.rows, captured)

        var imported = 0
        var duplicates = 0
        var failed = 0
        for (row in statement.rows) {
            if (row.sourceId in alreadyCaptured ||
                findTransactionByIdUseCase.invoke(row.sourceId) is Resource.Success
            ) {
                duplicates++
                continue
            }
            val category = autoCategories.categoryFor(row.kind, row.merchant)
            if (category == null) {
                failed++
                continue
            }
            val notes = buildList {
                if (row.kind == ParsedTransactionKind.TRANSFER_OUT) {
                    add("Outgoing bank transfer; change to an internal transfer if it was between your own accounts")
                }
                if (row.description.isNotBlank() && !row.description.equals(row.merchant, ignoreCase = true)) {
                    add(row.description)
                }
                if (row.reference.isNotBlank()) add("Ref ${row.reference}")
                add("Imported locally from ADCB CSV")
            }.joinToString(" · ").take(500)
            val transaction = Transaction(
                id = row.sourceId,
                notes = notes,
                categoryId = category.id,
                fromAccountId = account.id,
                toAccountId = null,
                amount = Amount(if (row.creditAmount > 0.0) row.creditAmount else row.debitAmount),
                imagePath = "",
                type = row.kind.transactionType,
                createdOn = row.postedAt,
                updatedOn = Date(),
                merchant = row.merchant,
                merchantKey = MerchantNormalizer.key(row.merchant),
            )
            when (addTransactionUseCase(transaction)) {
                is Resource.Success -> imported++
                is Resource.Error -> failed++
            }
        }

        val confirmed = newestRow(statement.rows)?.let { row ->
            row.balance?.takeIf { captures.confirmBalance(account.id, it, row.postedAt) }
        }
        return StatementImportResult(imported, duplicates, failed, account.name, statement.currencyCode, confirmed)
    }

    /** Statements run oldest first or newest first, which decides between rows with equal times. */
    private fun newestRow(rows: List<ParsedStatementRow>): ParsedStatementRow? {
        val newest = rows.maxOfOrNull { it.postedAt } ?: return null
        val oldestFirst = rows.first().postedAt <= rows.last().postedAt
        return if (oldestFirst) rows.last { it.postedAt == newest } else rows.first { it.postedAt == newest }
    }
}
