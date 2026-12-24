package com.naveenapps.expensemanager.core.data.repository.export

import com.naveenapps.expensemanager.core.model.summary
import android.content.Context
import android.util.Log
import com.naveenapps.expensemanager.core.common.utils.toCapitalize
import com.naveenapps.expensemanager.core.common.utils.toCompleteDate
import com.naveenapps.expensemanager.core.common.utils.toTimeAndMinutes
import com.naveenapps.expensemanager.core.data.R
import com.naveenapps.expensemanager.core.model.ExportData
import com.naveenapps.expensemanager.core.model.ExportFileType
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.TransactionType
import com.opencsv.CSVWriter
import java.util.Date

class CsvExportStrategy(context: Context) : BaseExportStrategy(context) {

    override fun getFileType(): ExportFileType = ExportFileType.CSV

    override fun export(uri: String?, transactions: List<Transaction>): Resource<ExportData> {
        return kotlin.runCatching {
            val fileUri = generateFile(getFileName(), uri) { output ->
                val writer = CSVWriter(output.writer())
                val data = mutableListOf<Array<String>>()

                val now = Date()

                data.add(
                    arrayOf(
                        context.getString(R.string.exported_on),
                        "${now.toCompleteDate()} ${now.toTimeAndMinutes()}"
                    )
                )
                data.add(
                    arrayOf(
                        context.getString(R.string.total_transactions),
                        transactions.size.toString()
                    )
                )
                transactions.exportTotals().forEach { totals ->
                    listOf(
                        R.string.total_income to totals.income,
                        R.string.total_expense to totals.expense,
                        R.string.net_balance to totals.net,
                    ).forEach { (label, value) ->
                        data.add(arrayOf(totals.label(context.getString(label)), value.toTrimAmount()))
                    }
                }
                data.add(arrayOf())

                data.add(
                    arrayOf(
                        context.getString(R.string.date),
                        context.getString(R.string.time),
                        context.getString(R.string.transaction_type),
                        context.getString(R.string.category),
                        context.getString(R.string.category_type),
                        context.getString(R.string.from_account),
                        context.getString(R.string.account_type),
                        context.getString(R.string.to_account),
                        context.getString(R.string.amount),
                        context.getString(R.string.notes),
                        context.getString(R.string.currency),
                    )
                )

                transactions.forEach { transaction ->
                    val signedAmount = when (transaction.type) {
                        TransactionType.EXPENSE -> -transaction.amount.amount
                        else -> transaction.amount.amount
                    }
                    data.add(
                        arrayOf(
                            transaction.createdOn.toCompleteDate(),
                            transaction.createdOn.toTimeAndMinutes(),
                            transaction.type.toCapitalize(),
                            transaction.category.titleResId?.let { context.getString(it) }
                                ?: transaction.category.name,
                            transaction.category.type.toCapitalize(),
                            transaction.fromAccount.name,
                            transaction.fromAccount.type.toCapitalize(),
                            transaction.toAccount?.name ?: "",
                            signedAmount.toTrimAmount(),
                            transaction.summary,
                            transaction.fromAccount.currencyCode.orEmpty(),
                        )
                    )
                }

                writer.writeAll(data)
                writer.close()
            }
            Resource.Success(fileUri)
        }.onFailure {
            Log.e("CsvExportStrategy", it.localizedMessage ?: "")
        }.getOrNull() ?: Resource.Error(Exception())
    }
}
