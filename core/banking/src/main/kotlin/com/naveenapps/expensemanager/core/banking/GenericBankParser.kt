package com.naveenapps.expensemanager.core.banking

import java.util.Date
import java.util.Locale

/**
 * Best-effort reader for banks without their own parser, in English and Arabic.
 *
 * It returns nothing when the text is ambiguous (two amounts, both directions, or an unclear
 * currency). Such messages go to the review list. Everything it does read is marked unverified.
 */
object GenericBankParser : BankParser {
    override val id = "other"
    override val displayName = "Other bank (basic support)"
    override val homeCurrency: String? = null
    override val packages = emptySet<String>()
    override val senders = emptySet<String>()

    /** Any sender could be a bank; [parse] decides from the text itself. */
    override fun matches(notification: BankNotification): Boolean {
        if (!MessagingApps.isMessagingApp(notification.sourcePackage)) return true
        // Banks text from a name. A phone number is a person.
        val sender = notification.sender ?: return false
        return sender.any(Char::isLetter)
    }

    private const val NUMBER = "[0-9]+(?:[.,][0-9]+)*"

    // Longest names first, so "ريال سعودي" is not read as an unspecified "ريال".
    private val currencyWords: List<Pair<String, String>> = listOf(
        "درهم اماراتي" to "AED", "د\\.\\s?ا\\.?" to "AED", "درهم" to "AED", "dirhams?" to "AED", "dhs?\\.?" to "AED",
        "ريال سعودي" to "SAR", "ر\\.\\s?س\\.?" to "SAR", "s\\.?r\\.?" to "SAR",
        "ريال قطري" to "QAR", "ر\\.\\s?ق\\.?" to "QAR",
        "ريال عماني" to "OMR", "ر\\.\\s?ع\\.?" to "OMR",
        "دينار كويتي" to "KWD", "د\\.\\s?ك\\.?" to "KWD",
        "دينار بحريني" to "BHD", "د\\.\\s?ب\\.?" to "BHD",
        "دينار اردني" to "JOD",
        "جنيه مصري" to "EGP", "ج\\.\\s?م\\.?" to "EGP", "جنيه" to "EGP", "l\\.?e\\.?" to "EGP",
        "دولار امريكي" to "USD", "دولار" to "USD", "us\\$" to "USD", "\\$" to "USD",
        "يورو" to "EUR", "€" to "EUR", "£" to "GBP", "₹" to "INR", "rs\\.?" to "INR",
    )
    private val currency = "(?:" + currencyWords.joinToString("|") { it.first } + "|[a-z]{3})"
    private val wordStart = "(?<![\\p{L}\\p{N}])"
    private val wordEnd = "(?![\\p{L}\\p{N}])"
    private val money = Regex(
        "(?i)$wordStart(?:($currency)\\s*(-?$NUMBER)|(-?$NUMBER)\\s*($currency))$wordEnd",
    )

    private val balanceWord =
        "(?:(?:avl|avail|available|current|remaining|new|closing|ledger)\\.?\\s*bal(?:ance)?|\\bbal(?:ance)?|" +
            "(?:ال)?رصيد(?:ك|كم)?(?: ال(?:متاح|حالي|متبقي|جديد|متوفر))?)"
    private val balance = Regex(
        "(?i)$balanceWord\\.?\\s*(?:in your account|after (?:the )?transaction|في حسابك)?\\s*(?:is|now|:|=|هو)*\\s*" +
            "(?:($currency)\\s*(-?$NUMBER)|(-?$NUMBER)\\s*($currency))$wordEnd",
    )

    // A credit limit is not a balance and not an amount spent.
    private val limit = Regex(
        "(?i)(?:available|avl\\.?|remaining|credit|الحد)\\s*(?:credit\\s*)?(?:limit|الائتماني|المتاح|المتبقي)" +
            "[^0-9]{0,20}$NUMBER(?:\\s*$currency$wordEnd)?",
    )

    private val cardNames = Regex("(?i)\\b(?:credit|debit|prepaid)[- ]cards?\\b|بطاق[هة] (?:ال)?(?:ا[يئ]تمان(?:يه|ية)?|خصم)")
    private val debit = Regex(
        "(?i)\\b(?:debited|deducted|withdrawn|withdrawal|spent|purchase|paid|charged|sent|dr|used (?:for|at)|" +
            "payment of|transferred from your)\\b|" +
            "(?:تم )?خصم|سحب|شراء|مشتريات|دفع|مدين|صادر[هة]|تحويل من حسابك",
    )
    private val credit = Regex(
        "(?i)\\b(?:credited|received|deposited|deposit|refunded|refund|salary|cr|added to your)\\b|" +
            "ايداع|اضاف[هة]|استلام|استلمت|راتب|دائن|وارد[هة]|استرداد",
    )
    private val refund = Regex("(?i)\\brefund(?:ed)?\\b|استرداد")
    private val notDone = Regex(
        "(?i)\\b(?:declined|unsuccessful|not successful|failed|rejected|insufficient|not been|was not|could not|" +
            "will be|due|upcoming|scheduled|request(?:ed|s)?|reminder|minimum payment|reversed)\\b|" +
            "رفض|مرفوض|فشل|لم تتم|لم يتم|غير كاف|سيتم|مستحق",
    )
    private val promotion = Regex(
        "(?i)\\b(?:offer|win|eligible|apply now|up to|when you|if you|discount|% off|promo|voucher|code)\\b|عرض|اربح|خصومات|كوبون",
    )
    private val bankContext = Regex(
        "(?i)\\b(?:account|acct?|a/c|card|bank|atm|iban)\\b|حساب|بطاق|بنك|مصرف|صراف",
    )

    private val merchantPatterns = listOf(
        Regex("(?i)\\bat\\s+(.+?)(?=\\s+(?:on|dated|using|with|from|via)\\b|\\s*[.;\\n](?:\\s|$)|,\\s|$)"),
        Regex("(?:لدي|عند)\\s+(.+?)(?=\\s+(?:في|بتاريخ|يوم|من|باستخدام)\\s|\\s*[.;،](?:\\s|$)|$)"),
    )
    private val accountHint = Regex(
        "(?i)(?:\\b(?:account|acct?|a/c)\\b\\.?|حساب\\p{L}*)\\s*(?:no\\.?|number|ending(?: with| in)?|رقم|المنتهي ب)?\\s*[x*#.]*\\s*([0-9]{3,})",
    )
    private val creditCardHint = Regex("(?i)\\bcredit card\\s*(?:no\\.?|ending(?: with| in)?)?\\s*[x*]*\\s*([0-9]{3,})")

    private val dates = Regex(
        "(?<![0-9])([0-9]{1,2}[/-][0-9]{1,2}[/-][0-9]{4}|[0-9]{4}-[0-9]{2}-[0-9]{2})[ T,]+(?:at )?([0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)(?:\\s*(AM|PM))?",
        RegexOption.IGNORE_CASE,
    )

    /** True when the text reads like money moving in or out of a bank account. */
    fun looksFinancial(text: String): Boolean {
        val clean = prepare(text)
        return bankContext.containsMatchIn(clean) &&
            money.findAll(clean).any { it.toMoney() != null } &&
            (debit.containsMatchIn(clean) || credit.containsMatchIn(clean))
    }

    override fun parse(notification: BankNotification): ParseResult? {
        val text = prepare(notification.text)
        if (text.isBlank()) return null
        if (BankText.isOneTimeCode(text)) return ParseResult.Sensitive
        if (!bankContext.containsMatchIn(text)) return null

        val balances = balance.findAll(text).mapNotNull { it.toMoney() }.distinct().toList()
        // Two different balances in one message: there is no safe way to choose.
        val stated = balances.singleOrNull()
        val cardHint = creditCardHint.find(text)?.groupValues?.get(1)
        val hint = accountHint.find(text)?.groupValues?.get(1)

        val body = text.replace(balance, " ").replace(limit, " ")
        val words = body.replace(cardNames, " ")
        if (notDone.containsMatchIn(words) || promotion.containsMatchIn(words)) return null

        val isDebit = debit.containsMatchIn(words)
        val isCredit = credit.containsMatchIn(words)
        val amounts = money.findAll(body).mapNotNull { it.toMoney() }.filter { it.amount > 0.0 }.distinct().toList()

        if (!isDebit && !isCredit && amounts.isEmpty()) {
            return stated?.let { ParseResult.BalanceOnly(it, hint) }
        }
        if (isDebit == isCredit) return null
        val amount = amounts.singleOrNull() ?: return null

        val merchant = merchantPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(body)?.groupValues?.get(1)?.trim(' ', '.', ',', '،')?.take(80)
                ?.takeIf { value -> value.any(Char::isLetter) && !bankContext.containsMatchIn(value) }
        }
        val explicitTime = occurredAt(text, notification)
        return ParseResult.Transaction(
            ParsedTransaction(
                kind = when {
                    isDebit -> ParsedTransactionKind.EXPENSE
                    refund.containsMatchIn(words) -> ParsedTransactionKind.REFUND
                    else -> ParsedTransactionKind.INCOME
                },
                amount = amount.amount,
                currencyCode = amount.currencyCode,
                merchant = merchant,
                label = merchant ?: if (isDebit) "Account debit" else "Account credit",
                occurredAt = explicitTime ?: notification.postedAt,
                hasExplicitTime = explicitTime != null,
                balance = stated,
                accountHint = hint ?: cardHint,
                isCreditCard = hint == null && cardHint != null,
                isVerified = false,
            ),
        )
    }

    /** Arabic letters are written several ways; use one form so each keyword needs one spelling. */
    private fun prepare(text: String): String = BankText.normalize(text)
        .replace(Regex("[أإآ]"), "ا")
        .replace('ى', 'ي')

    private fun MatchResult.toMoney(): ParsedBalance? {
        val (codeBefore, amountAfter, amountBefore, codeAfter) = destructured
        val code = currencyCode(codeBefore.ifBlank { codeAfter }) ?: return null
        val amount = BankText.amount(amountAfter.ifBlank { amountBefore }) ?: return null
        return ParsedBalance(amount, code)
    }

    private fun currencyCode(raw: String): String? =
        currencyWords.firstOrNull { (pattern, _) -> Regex("(?i)$pattern").matches(raw) }?.second
            ?: raw.uppercase(Locale.ENGLISH).takeIf(BankText::isCurrency)

    private fun occurredAt(text: String, notification: BankNotification): Date? {
        val match = dates.find(text) ?: return null
        val (day, time, half) = match.destructured
        val dayPattern = if (day[4] == '-' && day.length == 10 && day[2] != '-') "yyyy-MM-dd" else "d/M/yyyy"
        val raw = (if (dayPattern == "d/M/yyyy") day.replace('-', '/') else day) + " " + time + half.uppercase()
        val patterns = listOf("H:mm", "H:mm:ss", "h:mma", "h:mm:ssa").map { "$dayPattern $it" }
        val parsed = BankText.date(raw, patterns, timeZone) ?: return null
        // Month-first dates read as day-first land on the wrong day. Trust only recent ones.
        val distance = kotlin.math.abs(parsed.time - notification.postedAt.time)
        return parsed.takeIf { distance <= 2 * 24 * 60 * 60 * 1000L }
    }
}
