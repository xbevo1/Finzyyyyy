package com.naveenapps.expensemanager.core.data.repository

import com.naveenapps.expensemanager.core.common.utils.AppCoroutineDispatchers
import com.naveenapps.expensemanager.core.data.repository.export.ExportStrategy
import com.naveenapps.expensemanager.core.model.ExportData
import com.naveenapps.expensemanager.core.model.ExportFileType
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.repository.CurrencyRepository
import com.naveenapps.expensemanager.core.repository.ExportRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class ExportRepositoryImpl(
    private val dispatchers: AppCoroutineDispatchers,
    private val strategies: List<ExportStrategy>,
    private val currencyRepository: CurrencyRepository,
) : ExportRepository {

    override suspend fun createCsvFile(
        uri: String?,
        transactions: List<Transaction>,
    ): Resource<ExportData> = withContext(dispatchers.io) {
        strategy(ExportFileType.CSV).export(uri, transactions.withCurrencyCodes())
    }

    override suspend fun createPdfFile(
        uri: String?,
        transactions: List<Transaction>,
    ): Resource<ExportData> = withContext(dispatchers.io) {
        strategy(ExportFileType.PDF).export(uri, transactions.withCurrencyCodes())
    }

    /** Accounts without their own currency use the app's main one. */
    private suspend fun List<Transaction>.withCurrencyCodes(): List<Transaction> {
        val main = currencyRepository.getSelectedCurrency().first().code.ifBlank { null }
        return map {
            if (it.fromAccount.currencyCode == null) {
                it.copy(fromAccount = it.fromAccount.copy(currencyCode = main))
            } else {
                it
            }
        }
    }

    private fun strategy(type: ExportFileType): ExportStrategy =
        strategies.first { it.getFileType() == type }
}
