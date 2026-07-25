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

    fun showSaved(context: Context, result: AutomationSaveResult.Saved) {
        show(
            context,
            title = "Transaction captured",
            message = "AED ${String.format(Locale.US, "%.2f", result.amountAed)} saved as ${result.category}",
            id = result.transactionId.hashCode(),
        )
    }

    fun showQueued(context: Context, parsed: ParsedBankNotification) {
        show(
            context,
            title = "Waiting for exchange rate",
            message = "${parsed.currencyCode} ${String.format(Locale.US, "%.2f", parsed.amount)} will be added when internet is available.",
            id = AutomationTransactionWriter.stableNotificationId(parsed).hashCode(),
        )
    }


    fun showPendingRefund(context: Context, result: AutomationSaveResult.PendingRefund) {
        show(
            context,
            title = "Refund pending",
            message = "${result.currencyCode} ${String.format(Locale.US, "%.2f", result.amount)} from ${result.merchant} was noted but not added to your balance yet.",
            id = "pending-refund-${result.currencyCode}-${result.amount}-${result.merchant}".hashCode(),
        )
    }

    fun showFailure(context: Context, message: String) {
        show(context, "Transaction needs attention", message, message.hashCode())
    }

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
