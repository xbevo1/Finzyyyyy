package com.naveenapps.expensemanager.core.data.repository

import com.naveenapps.expensemanager.core.common.utils.AppCoroutineDispatchers
import com.naveenapps.expensemanager.core.database.dao.MerchantRuleDao
import com.naveenapps.expensemanager.core.database.entity.MerchantRuleEntity
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.repository.MerchantRuleRepository
import kotlinx.coroutines.withContext
import java.util.Date

class MerchantRuleRepositoryImpl(
    private val merchantRuleDao: MerchantRuleDao,
    private val dispatchers: AppCoroutineDispatchers,
) : MerchantRuleRepository {

    override suspend fun findCategoryId(merchantKey: String, type: TransactionType): String? =
        withContext(dispatchers.io) { merchantRuleDao.findCategoryId(merchantKey, type) }

    override suspend fun saveRule(
        merchantKey: String,
        merchantName: String,
        type: TransactionType,
        categoryId: String,
    ) = withContext(dispatchers.io) {
        merchantRuleDao.save(MerchantRuleEntity(merchantKey, type, merchantName, categoryId, Date()))
    }

    override suspend fun countInOtherCategories(
        merchantKey: String,
        type: TransactionType,
        categoryId: String,
    ): Int = withContext(dispatchers.io) { merchantRuleDao.countInOtherCategories(merchantKey, type, categoryId) }

    override suspend fun moveAllToCategory(
        merchantKey: String,
        type: TransactionType,
        categoryId: String,
    ): Int = withContext(dispatchers.io) { merchantRuleDao.moveAllToCategory(merchantKey, type, categoryId) }
}
