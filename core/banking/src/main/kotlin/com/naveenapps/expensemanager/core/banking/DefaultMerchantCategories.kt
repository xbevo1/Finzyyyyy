package com.naveenapps.expensemanager.core.banking

/**
 * Categories shipped with the app. The user's own rules are stored in the database and are always
 * checked first, so editing this list in an update never changes a choice the user made.
 */
object DefaultMerchantCategories {
    private val prefixes: List<Pair<String, List<String>>> = listOf(
        "Bank Fees" to listOf("foreign transaction fee", "transfer fee", "relationship fee", "fee", "charges incl vat"),
        "Groceries" to listOf(
            "lulu", "carrefour", "hyper", "hypmk", "grocery", "supermarket", "amazon now", "noon minut", "spinneys",
            "waitrose", "union coop", "choithrams", "viva", "instashop", "panda", "tamimi", "danube", "kazyon", "talabat mart",
        ),
        "Food" to listOf(
            "mcdonald", "talabat", "noon food", "restaurant", "cafe", "caffe", "coffee", "kfc", "burger", "pizza",
            "deliveroo", "starbucks", "costa", "tim hortons", "subway", "dominos", "hungerstation", "jahez", "elmenus", "bakery",
        ),
        "Transportation" to listOf(
            "careem", "uber", "taxi", "adnoc", "enoc", "eppco", "emarat", "fuel", "petrol", "salik", "darb", "rta",
            "metro", "bus", "parking", "bolt", "yango", "indrive",
        ),
        "Leisure" to listOf(
            "booking", "hotel", "egyptair", "air arabia", "etihad", "emirates airline", "flydubai", "flight", "trip com",
            "airbnb", "agoda", "vox cinemas", "reel cinemas",
        ),
        "Health" to listOf("pharm", "clinic", "hospital", "health", "medical", "dental", "aster", "nahdi"),
        "Utilities" to listOf(
            "google", "netflix", "spotify", "subscription", "etisalat", "e and", "du telecom", "dewa", "sewa", "addc", "aadc",
            "taqa", "vodafone", "stc", "openai", "apple com bill", "youtube",
        ),
    )

    const val FALLBACK = "Shopping"

    /** Matches from the start of a word: "bus" fits "BUS STATION" but not "ROBUST" or "BUSINESS". */
    fun categoryFor(merchant: String?): String {
        val text = " " + (MerchantNormalizer.key(merchant) ?: return FALLBACK) + " "
        return prefixes.firstOrNull { (_, names) ->
            names.any { name -> if (name.length <= 4) " $name " in text else " $name" in text }
        }?.first ?: FALLBACK
    }

    fun categoryFor(kind: ParsedTransactionKind, merchant: String?): String = when (kind) {
        ParsedTransactionKind.REFUND -> "Refunds"
        ParsedTransactionKind.TRANSFER_OUT -> "Transfers"
        ParsedTransactionKind.INCOME -> if (merchant.equals("Salary", ignoreCase = true)) "Salary" else "Gift"
        ParsedTransactionKind.EXPENSE -> categoryFor(merchant)
    }
}
