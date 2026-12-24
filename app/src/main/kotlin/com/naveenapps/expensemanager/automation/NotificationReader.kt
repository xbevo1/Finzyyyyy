package com.naveenapps.expensemanager.automation

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.naveenapps.expensemanager.core.banking.BankNotification
import com.naveenapps.expensemanager.core.banking.BankParsers
import com.naveenapps.expensemanager.core.banking.MessagingApps
import java.util.Date

/**
 * One message, with every wording the notification offered for it, most complete first.
 * Reading them as one message keeps a short preview and its full text from counting twice.
 */
data class VisibleMessage(val wordings: List<BankNotification>, val isGroupSummary: Boolean)

/** Turns a system notification into the messages a person would see in it. */
object NotificationReader {
    private val conversationCategories = setOf(
        Notification.CATEGORY_MESSAGE,
        Notification.CATEGORY_EMAIL,
        Notification.CATEGORY_SOCIAL,
    )

    fun read(source: StatusBarNotification): List<VisibleMessage> {
        val notification = source.notification
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val isSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val shownAt = notification.`when`
            .takeIf { it in (source.postTime - DAY_MS)..(source.postTime + MINUTE_MS) } ?: source.postTime

        val isBankApp = BankParsers.dedicated.any { source.packageName in it.packages }
        val conversation = conversationMessages(extras)
        if (!isBankApp && !MessagingApps.isMessagingApp(source.packageName)) {
            // Chats and email mention money too, but they are not bank alerts.
            if (conversation.isNotEmpty() || notification.category in conversationCategories) return emptyList()
        }

        fun message(texts: List<String>, sender: String?, at: Long): VisibleMessage? = texts
            .map { it.trim() }
            .filter(String::isNotEmpty)
            .distinct()
            .sortedByDescending(String::length)
            .map { BankNotification(source.packageName, sender, it, Date(at)) }
            .takeIf { it.isNotEmpty() }
            ?.let { VisibleMessage(it, isSummary) }

        if (conversation.isNotEmpty()) {
            return conversation.sortedBy { it.sentAt }.mapNotNull {
                message(listOf(it.text), it.sender ?: title, it.sentAt.takeIf { time -> time > 0 } ?: shownAt)
            }
        }
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map { it.toString() }
        if (lines.isNotEmpty()) return lines.mapNotNull { message(listOf(it), title, shownAt) }

        val texts = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            notification.tickerText?.toString(),
        )
        return listOfNotNull(message(texts, title, shownAt))
    }

    private data class ConversationMessage(val text: String, val sender: String?, val sentAt: Long)

    @Suppress("DEPRECATION")
    private fun conversationMessages(extras: Bundle): List<ConversationMessage> {
        val bundles = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles).mapNotNull { message ->
                val sender = message.senderPerson?.name?.toString() ?: message.sender?.toString()
                message.text?.let { ConversationMessage(it.toString(), sender, message.timestamp) }
            }
        }
        // Android 8-10 has no public reader for these bundles. Use the fields the notification shows.
        return bundles.filterIsInstance<Bundle>().mapNotNull { bundle ->
            bundle.getCharSequence("text")?.let {
                ConversationMessage(it.toString(), bundle.getCharSequence("sender")?.toString(), bundle.getLong("time"))
            }
        }
    }

    private const val MINUTE_MS = 60_000L
    private const val DAY_MS = 24 * 60 * MINUTE_MS
}
