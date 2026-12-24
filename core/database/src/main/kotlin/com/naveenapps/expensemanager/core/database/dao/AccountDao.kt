package com.naveenapps.expensemanager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.naveenapps.expensemanager.core.database.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao : BaseDao<AccountEntity> {

    @Query("SELECT * FROM account ORDER BY sequence ASC")
    fun getAccounts(): Flow<List<AccountEntity>?>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun findById(id: String): AccountEntity?

    @Query("UPDATE account SET sequence = :sequence WHERE id = :id")
    suspend fun updateSequence(id: String, sequence: Int)

    /** Saves the order only, so a balance that arrived while reordering is not overwritten. */
    @Transaction
    suspend fun updateSequences(accounts: List<AccountEntity>) {
        accounts.forEach { updateSequence(it.id, it.sequence) }
    }

    /** Saves an edited account, but keeps a balance confirmed after the edit form was opened. */
    @Transaction
    suspend fun updateKeepingNewerBalance(account: AccountEntity) {
        val stored = findById(account.id) ?: return
        val storedOn = stored.balanceConfirmedOn?.time ?: Long.MIN_VALUE
        val editedOn = account.balanceConfirmedOn?.time ?: Long.MIN_VALUE
        update(
            if (storedOn >= editedOn) {
                account.copy(
                    amount = stored.amount,
                    balanceConfirmedOn = stored.balanceConfirmedOn,
                    isBalanceStale = stored.isBalanceStale,
                )
            } else {
                account
            },
        )
    }
}
