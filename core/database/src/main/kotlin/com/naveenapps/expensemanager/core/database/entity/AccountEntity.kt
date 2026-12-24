package com.naveenapps.expensemanager.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.naveenapps.expensemanager.core.model.AccountType
import java.util.Date

@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey(autoGenerate = false)
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "type")
    val type: AccountType,
    @ColumnInfo(name = "icon_background_color")
    val iconBackgroundColor: String,
    @ColumnInfo(name = "icon_name")
    val iconName: String,
    @ColumnInfo(name = "amount")
    val amount: Double,
    @ColumnInfo(name = "credit_limit")
    val creditLimit: Double,
    @ColumnInfo(name = "sequence")
    val sequence: Int,
    @ColumnInfo(name = "created_on")
    val createdOn: Date,
    @ColumnInfo(name = "updated_on")
    val updatedOn: Date,
    @ColumnInfo(name = "bank_id", defaultValue = "NULL")
    val bankId: String? = null,
    @ColumnInfo(name = "currency_code", defaultValue = "NULL")
    val currencyCode: String? = null,
    /** Trailing digits the bank prints, used to tell two accounts at one bank apart. */
    @ColumnInfo(name = "account_number_hint", defaultValue = "NULL")
    val accountNumberHint: String? = null,
    /** When [amount] was last stated by the bank or typed by the user. Null when it never was. */
    @ColumnInfo(name = "balance_confirmed_on", defaultValue = "NULL")
    val balanceConfirmedOn: Date? = null,
    /** True when money moved after [balanceConfirmedOn] without a new balance. */
    @ColumnInfo(name = "is_balance_stale", defaultValue = "0")
    val isBalanceStale: Boolean = false,
)
