package com.naveenapps.expensemanager.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.naveenapps.expensemanager.R
import java.util.Locale

object AutomaticTransactionNotification {
    private const val CHANNEL_ID = "automatic_transactions"

    fun show(context: Context, result: AutomationSaveResult) = when (result) {
        is AutomationSaveResult.Saved -> show(
            context,
            title = if (result.isVerified) "Transaction captured" else "Please check this transaction",
            message = "${money(result.currencyCode, result.amount)} saved as ${result.category}",
            id = result.transactionId.hashCode(),
        )
        is AutomationSaveResult.QueuedForRate -> show(
            context,
            title = "Waiting for exchange rate",
            message = "${money(result.currencyCode, result.amount)} will be added when internet is available.",
            id = result.id.hashCode(),
        )
        is AutomationSaveResult.PendingRefund -> show(
            context,
            title = "Refund pending",
            message = "${money(result.currencyCode, result.amount)} from ${result.merchant} was noted. " +
                "It is added when the bank credits it.",
            id = "pending-refund-${result.currencyCode}-${result.amount}-${result.merchant}".hashCode(),
        )
        is AutomationSaveResult.Failed ->
            show(context, "Transaction needs attention", result.reason, result.reason.hashCode())
        AutomationSaveResult.Quiet -> Unit
    }

    private fun money(currencyCode: String, amount: Double) =
        "$currencyCode ${String.format(Locale.US, "%.2f", amount)}"

    private fun show(context: Context, title: String, message: String, id: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Automatic transactions",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Confirms transactions captured from bank and messaging notifications"
                },
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_add)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
