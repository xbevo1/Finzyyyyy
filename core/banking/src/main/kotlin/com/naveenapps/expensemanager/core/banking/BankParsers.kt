package com.naveenapps.expensemanager.core.banking

/** What happened when a notification was offered to the parsers. */
sealed interface NotificationOutcome {
    data class Read(val bank: BankParser, val result: ParseResult) : NotificationOutcome

    /** From a bank, or clearly about money, but not understood. The user should see it. */
    data class Unmatched(val bank: BankParser?) : NotificationOutcome

    /** Not a bank message, or a one-time password. Nothing is kept. */
    data object Discard : NotificationOutcome
}

object BankParsers {
    /** Banks with their own parser. */
    val dedicated: List<BankParser> = registeredBankParsers

    /** Choices for the bank list, with the fallback last. */
    val selectable: List<BankParser> = dedicated.sortedBy { it.displayName } + GenericBankParser

    fun find(id: String?): BankParser? = selectable.firstOrNull { it.id == id }

    /**
     * Reads a notification for a user of [activeBankIds]. An empty set means no bank was chosen
     * yet, as after an upgrade from an older version, so every dedicated parser stays active.
     */
    fun read(notification: BankNotification, activeBankIds: Set<String>): NotificationOutcome {
        val source = dedicated.firstOrNull { it.matches(notification) }
        if (source != null && (activeBankIds.isEmpty() || source.id in activeBankIds)) {
            source.parse(notification)?.let { return it.toOutcome(source) }
            GenericBankParser.parse(notification)?.let { return it.toOutcome(source) }
            return NotificationOutcome.Unmatched(source)
        }

        if (!GenericBankParser.matches(notification)) return NotificationOutcome.Discard
        if (source == null && GenericBankParser.id in activeBankIds) {
            GenericBankParser.parse(notification)?.let { return it.toOutcome(GenericBankParser) }
        }
        val text = BankText.normalize(notification.text)
        return if (!BankText.isOneTimeCode(text) && GenericBankParser.looksFinancial(text)) {
            NotificationOutcome.Unmatched(source)
        } else {
            NotificationOutcome.Discard
        }
    }

    private fun ParseResult.toOutcome(bank: BankParser): NotificationOutcome =
        if (this is ParseResult.Sensitive) NotificationOutcome.Discard else NotificationOutcome.Read(bank, this)
}
