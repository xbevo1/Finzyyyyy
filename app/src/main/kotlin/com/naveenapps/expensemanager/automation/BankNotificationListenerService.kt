package com.naveenapps.expensemanager.automation

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BankNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val source = sbn ?: return
        if (source.packageName == packageName) return
        if (!AutomationPreferences(this).enabled) return

        val messages = runCatching { NotificationReader.read(source) }.getOrDefault(emptyList())
        if (messages.isEmpty()) return
        scope.launch {
            val writer = AutomationTransactionWriter(applicationContext)
            messages.forEach { message ->
                val result = runCatching { writer.process(message) }.getOrElse { error ->
                    AutomationSaveResult.Failed(error.message ?: "Automatic tracking failed")
                }
                AutomaticTransactionNotification.show(applicationContext, result)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
