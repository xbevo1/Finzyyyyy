package com.naveenapps.expensemanager.core.model

import androidx.compose.runtime.Stable
import com.naveenapps.expensemanager.core.common.utils.getAmountTextColor
import java.util.Date

@Stable
data class AccountUiModel(
    val id: String,
    val name: String,
    val storedIcon: StoredIcon,
    val amount: Amount,
    val amountTextColor: Int,
    val type: AccountType = AccountType.REGULAR,
    val availableCreditLimit: Amount? = null,
    val balanceStatus: BalanceStatus = BalanceStatus.CONFIRMED,
    val balanceConfirmedOn: Date? = null,
) {
    /** The balance as text, or a dash when no balance was ever stated. */
    val balanceText: String?
        get() = if (balanceStatus == BalanceStatus.UNKNOWN) "—" else amount.amountString
}

fun Account.toAccountUiModel(
    amount: Amount,
    availableCreditLimit: Amount? = null
) = AccountUiModel(
    id = this.id,
    name = this.name,
    storedIcon = this.storedIcon,
    amount = amount,
    type = this.type,
    amountTextColor = this.amount.getAmountTextColor(),
    availableCreditLimit = availableCreditLimit.takeIf { balanceStatus != BalanceStatus.UNKNOWN },
    balanceStatus = balanceStatus,
    balanceConfirmedOn = balanceConfirmedOn,
)
