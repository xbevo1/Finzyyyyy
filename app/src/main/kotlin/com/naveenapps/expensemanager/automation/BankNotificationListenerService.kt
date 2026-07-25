package com.naveenapps.expensemanager.automation

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Date

class BankNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val source = sbn ?: return
        if (source.packageName == packageName) return
        if (!AutomationPreferences(this).enabled) return
        if (source.packageName !in ALLOWED_SOURCE_PACKAGES) return

        val isMessagingApp = source.packageName in ALLOWED_MESSAGING_PACKAGES
        extractVisibleMessages(source.notification)
            .filter { message -> !isMessagingApp || message.isFromAdcb() }
            .forEach { visibleMessage ->
                val parsed = runCatching {
                    BankNotificationParser.parse(visibleMessage.text, Date(source.postTime))
                }.getOrNull() ?: return@forEach

                scope.launch {
                    val result = runCatching {
                        AutomationTransactionWriter(this@BankNotificationListenerService).save(parsed)
                    }.getOrElse { error ->
                        AutomationSaveResult.Failed(error.message ?: "Automatic tracking failed")
                    }
                    when (result) {
                        is AutomationSaveResult.Saved -> AutomaticTransactionNotification.showSaved(
                            this@BankNotificationListenerService,
                            result,
                        )
                        AutomationSaveResult.QueuedForRate -> AutomaticTransactionNotification.showQueued(
                            this@BankNotificationListenerService,
                            parsed,
                        )
                        is AutomationSaveResult.PendingRefund -> AutomaticTransactionNotification.showPendingRefund(
                            this@BankNotificationListenerService,
                            result,
                        )
                        is AutomationSaveResult.Failed -> AutomaticTransactionNotification.showFailure(
                            this@BankNotificationListenerService,
                            result.reason,
                        )
                        AutomationSaveResult.Duplicate -> Unit
                    }
                }
            }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun extractVisibleMessages(notification: Notification): List<VisibleNotificationMessage> {
        val extras = notification.extras
        val notificationTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val values = buildList {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.let {
                add(VisibleNotificationMessage(it, notificationTitle))
            }
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.let {
                add(VisibleNotificationMessage(it, notificationTitle))
            }
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach {
                add(VisibleNotificationMessage(it.toString(), notificationTitle))
            }
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.let { bundles ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles)
                        .forEach { message ->
                            @Suppress("DEPRECATION")
                            val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                message.senderPerson?.name?.toString() ?: message.sender?.toString()
                            } else {
                                message.sender?.toString()
                            } ?: notificationTitle
                            add(VisibleNotificationMessage(message.text.toString(), sender))
                        }
                } else {
                    // Android 8-10: the public bundle parser did not exist yet. Read only the
                    // same visible text/sender fields that the notification UI receives.
                    bundles.filterIsInstance<android.os.Bundle>().forEach { bundle ->
                        val text = bundle.getCharSequence("text")?.toString() ?: return@forEach
                        val sender = bundle.getCharSequence("sender")?.toString() ?: notificationTitle
                        add(VisibleNotificationMessage(text, sender))
                    }
                }
            }
            notification.tickerText?.toString()?.let {
                add(VisibleNotificationMessage(it, notificationTitle))
            }
        }
        return values
            .map {
                it.copy(
                    text = it.text.replace(Regex("\\s+"), " ").trim(),
                    sender = it.sender?.replace(Regex("\\s+"), " ")?.trim(),
                )
            }
            .filter { it.text.isNotBlank() }
            .distinctBy { "${it.sender.orEmpty().lowercase()}|${it.text.lowercase()}" }
    }

    private data class VisibleNotificationMessage(
        val text: String,
        val sender: String?,
    ) {
        fun isFromAdcb(): Boolean {
            val normalizedSender = sender.orEmpty().replace(Regex("[^A-Za-z0-9]"), "")
            return normalizedSender.contains("ADCB", ignoreCase = true)
        }
    }

    companion object {
        private val ALLOWED_BANK_PACKAGES = setOf(
            "com.adcb.bank",
            "com.adcb.nexgen",
        )
        private val ALLOWED_MESSAGING_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
        )
        private val ALLOWED_SOURCE_PACKAGES = ALLOWED_BANK_PACKAGES + ALLOWED_MESSAGING_PACKAGES
    }
}
