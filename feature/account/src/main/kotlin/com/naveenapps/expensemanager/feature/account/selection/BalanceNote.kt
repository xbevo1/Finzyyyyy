package com.naveenapps.expensemanager.feature.account.selection

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.naveenapps.expensemanager.core.common.utils.toCompleteDateWithDate
import com.naveenapps.expensemanager.core.common.utils.toTimeAndMinutes
import com.naveenapps.expensemanager.core.model.AccountUiModel
import com.naveenapps.expensemanager.core.model.BalanceStatus
import com.naveenapps.expensemanager.feature.account.R

/** Says how far a balance can be trusted. */
@Composable
fun balanceNote(account: AccountUiModel): String {
    val confirmedOn = account.balanceConfirmedOn
        ?.let { "${it.toCompleteDateWithDate()} ${it.toTimeAndMinutes()}" }.orEmpty()
    return when (account.balanceStatus) {
        BalanceStatus.CONFIRMED -> if (confirmedOn.isEmpty()) "" else stringResource(R.string.balance_as_of, confirmedOn)
        BalanceStatus.STALE -> stringResource(R.string.balance_stale, confirmedOn)
        BalanceStatus.UNCONFIRMED -> stringResource(R.string.balance_unconfirmed)
        BalanceStatus.UNKNOWN -> stringResource(R.string.balance_unknown)
    }
}
