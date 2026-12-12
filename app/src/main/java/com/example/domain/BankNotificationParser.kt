package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.PaymentMode
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import java.security.MessageDigest
import kotlin.math.roundToLong

data class ParsedBankNotification(
    val appLabel: String,
    val type: TransactionType,
    val amountPaise: Long,
    val purpose: String,
    val category: String,
    val paymentMode: PaymentMode,
    val suggestedAccountId: Long?,
    val dedupeHash: String
)

object BankNotificationParser {

    private val knownPaymentOrBankPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "in.amazon.mShop.android.shopping",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.hdfcbank.hdfcbank",
        "com.axis.mobile",
        "com.sbi.lotusintouch",
        "com.sbi.SBIFreedomPlus",
        "com.msf.kbank.mobile", // Kotak
        "com.idfcfirstbank.optimus",
        "com.slice",
        "money.jupiter",
        "com.epifi.paisa",
        "com.whatsapp",
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging"
    )

    private val packageBrandKeywords = listOf(
        "paisa", "phonepe", "paytm", "upiapp", "dreamplug", "hdfc", "icici", "sbi",
        "axis", "kotak", "idfc", "indusind", "yesbank", "aubank", "bob", "canara",
        "federal", "rbl", "onecard", "amex", "slice", "jupiter", "messaging", "mms"
    )

    private val currencyAmountRegex = Regex(
        """(?:₹|rs\.?|inr)\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val verbAmountRegex = Regex(
        """(?:debited(?:\s+by)?|credited(?:\s+with)?|spent|paid|received|sent|withdrawn|charged|transfer(?:red)?(?:\s+of)?)\s+(?:₹|rs\.?|inr)?\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val balanceClauseRegex = Regex(
        """\b(?:avl\.?\s*bal(?:ance)?|avail\.?\s*bal(?:ance)?|available\s+bal(?:ance)?|clear\s+bal|a/c\s+bal|credit\s+limit|avail\.?\s*limit)\b.*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    fun parse(
        packageName: String,
        appLabel: String,
        title: String,
        text: String,
        accounts: List<AccountEntity>,
        availableCategories: List<String> = listOf(
            "Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other"
        ),
        shortcuts: List<VoiceShortcutEntity> = emptyList()
    ): ParsedBankNotification? {
        val rawCombined = listOf(title.trim(), text.trim()).filter { it.isNotBlank() }.joinToString(" - ")
        if (rawCombined.isBlank()) return null

        val lower = rawCombined.lowercase()
        val pkgLower = packageName.lowercase()

        if (!isRelevantFinancialNotification(pkgLower, lower)) return null
        if (isNonTransactionNoise(lower)) return null

        val amountPaise = extractTransactionAmountPaise(rawCombined) ?: return null
        if (amountPaise <= 0L) return null

        val txType = detectTransactionType(lower) ?: return null
        val matchedShortcut = VoiceParser.findMatchingShortcut(lower, shortcuts)

        val paymentMode = detectPaymentMode(pkgLower, lower, matchedShortcut)
        val suggestedAccountId = detectAccountId(lower, paymentMode, accounts, matchedShortcut)
        val category = detectCategory(lower, txType, availableCategories, matchedShortcut)
        val purpose = extractPurpose(title.trim(), text.trim(), txType, category, accounts)
        val dedupeHash = computeDedupeHash(txType, amountPaise, rawCombined)

        val cleanAppLabel = appLabel.trim().ifBlank { friendlyLabelFromPackage(pkgLower) }

        return ParsedBankNotification(
            appLabel = cleanAppLabel,
            type = txType,
            amountPaise = amountPaise,
            purpose = purpose,
            category = category,
            paymentMode = paymentMode,
            suggestedAccountId = suggestedAccountId,
            dedupeHash = dedupeHash
        )
    }

    fun parseSharedAlertText(
        rawText: String,
        sourceLabel: String = "Shared Alert",
        accounts: List<AccountEntity>,
        availableCategories: List<String> = listOf(
            "Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other"
        ),
        shortcuts: List<VoiceShortcutEntity> = emptyList()
    ): ParsedBankNotification? {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) return null
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        val title = if (lines.size > 1) lines.first() else ""
        val body = if (lines.size > 1) lines.drop(1).joinToString(" ") else cleaned
        return parse(
            packageName = "com.google.android.apps.messaging",
            appLabel = sourceLabel,
            title = title,
            text = body,
            accounts = accounts,
            availableCategories = availableCategories,
            shortcuts = shortcuts
        )
    }

    private fun isRelevantFinancialNotification(pkgLower: String, lower: String): Boolean {
        val hasCurrency = lower.contains("₹") ||
            Regex("""\b(?:rs\.?|inr)\s*\d""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        val hasTxVerb = containsAny(
            lower,
            "debited", "credited", "spent", "paid", "received", "sent ",
            "withdrawn", "purchase", "charged", "refund", "deposited", "txn "
        )
        if (!hasTxVerb) return false

        val isKnownPkg = pkgLower in knownPaymentOrBankPackages ||
            packageBrandKeywords.any { pkgLower.contains(it) }
        val hasBankOrUpiCues = containsAny(
            lower,
            "upi", "vpa", "a/c", "acct", "account", "card", "bank",
            "neft", "imps", "rtgs", "avl bal", "available bal", "utr", "gpay", "phonepe", "paytm"
        )
        return (isKnownPkg && (hasCurrency || hasTxVerb)) || (hasCurrency && hasBankOrUpiCues)
    }

    private fun isNonTransactionNoise(lower: String): Boolean {
        if (containsAny(
                lower,
                "otp", "one time password", "one-time password", "verification code",
                "cvv", "mpin", "do not share", "valid for", "login pin"
            )
        ) {
            return true
        }
        if (containsAny(
                lower,
                "failed", "declined", "unsuccessful", "could not", "couldn't",
                "timed out", "rejected", "insufficient", "blocked", "cancelled"
            )
        ) {
            return true
        }
        if (containsAny(
                lower,
                "pre-approved", "apply now", "loan offer", "credit score",
                "win upto", "win up to", "win ₹", "cashback offer", "scratch card",
                "get flat", "discount", "requested ₹", "requesting ₹", "payment request",
                "has requested", "bill due reminder", "statement generated"
            )
        ) {
            return true
        }
        return false
    }

    private fun extractTransactionAmountPaise(rawText: String): Long? {
        // Ignore trailing balance/limit clauses so we don't capture Avl Bal instead of txn amount
        val primarySegment = balanceClauseRegex.replace(rawText, "").ifBlank { rawText }
        val match = currencyAmountRegex.find(primarySegment)
            ?: verbAmountRegex.find(primarySegment)
            ?: currencyAmountRegex.find(rawText)
            ?: verbAmountRegex.find(rawText)
            ?: return null

        val numericStr = match.groupValues[1].replace(",", "")
        val rupees = numericStr.toDoubleOrNull() ?: return null
        return (rupees * 100.0).roundToLong()
    }

    private fun detectTransactionType(lower: String): TransactionType? {
        // Explicit credit/income markers
        val hasCreditCue = containsAny(
            lower,
            "credited", "you received", "received from", "received ₹", "received rs",
            "received inr", "has sent you", "paid you", "deposited", "refund of",
            "refunded", "cashback of", "salary"
        )
        val hasDebitCue = containsAny(
            lower,
            "debited", "spent", "paid to", "you paid", "sent to", "sent ₹", "sent rs",
            "sent inr", "withdrawn", "deducted", "charged", "purchase of", "used at",
            "used for"
        )
        // Edge case: credit card bill payment credited to card is not income; treat card usage as expense
        return when {
            hasDebitCue && !lower.contains("a/c credited") -> TransactionType.EXPENSE
            hasCreditCue -> TransactionType.INCOME
            hasDebitCue -> TransactionType.EXPENSE
            else -> null
        }
    }

    private fun detectPaymentMode(
        pkgLower: String,
        lower: String,
        shortcut: VoiceShortcutEntity?
    ): PaymentMode {
        return when {
            containsAny(lower, "credit card", "debit card", "card xx", "card ending", "visa", "mastercard", "rupay", "amex", "pos txn") ->
                PaymentMode.CARD
            containsAny(lower, "upi", "vpa", "@ok", "@ybl", "@ibl", "@axl", "@paytm", "gpay", "google pay", "phonepe", "paytm", "bhim") ->
                PaymentMode.UPI
            containsAny(lower, "neft", "imps", "rtgs", "netbanking", "net banking") ->
                PaymentMode.NET_BANKING
            containsAny(lower, "atm", "cash withdrawal") ->
                PaymentMode.CASH
            shortcut?.paymentMode != null ->
                shortcut.paymentMode
            pkgLower.contains("paisa") || pkgLower.contains("phonepe") || pkgLower.contains("paytm") || pkgLower.contains("upiapp") ->
                PaymentMode.UPI
            pkgLower.contains("dreamplug") ->
                PaymentMode.CARD
            else -> PaymentMode.UPI
        }
    }

    private fun detectAccountId(
        lower: String,
        mode: PaymentMode,
        accounts: List<AccountEntity>,
        shortcut: VoiceShortcutEntity?
    ): Long? {
        if (accounts.isEmpty()) return null

        // 1. Direct match by account name or meaningful tokens (bank/card brand or last-4 digits in name)
        for (acc in accounts) {
            val accLower = acc.name.lowercase()
            if (lower.contains(accLower)) return acc.id
            val tokens = accLower.split(Regex("""[\s\-_]+""")).filter { it.length >= 2 }
            for (token in tokens) {
                if (token !in setOf("bank", "wallet", "card", "account", "savings", "credit", "debit") &&
                    Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(lower)
                ) {
                    return acc.id
                }
            }
        }

        // 2. Shortcut account preference if no explicit bank/card token matched text
        if (shortcut?.accountId != null) {
            accounts.firstOrNull { it.id == shortcut.accountId }?.let { return it.id }
        }

        // 3. Fallback by account type & payment mode
        return when {
            lower.contains("credit card") || mode == PaymentMode.CARD ->
                accounts.firstOrNull { it.type == AccountType.CREDIT_CARD }?.id
                    ?: accounts.firstOrNull { it.type == AccountType.BANK }?.id
                    ?: accounts.first().id
            mode == PaymentMode.CASH ->
                accounts.firstOrNull { it.type == AccountType.CASH }?.id ?: accounts.first().id
            else ->
                accounts.firstOrNull { it.type == AccountType.BANK }?.id ?: accounts.first().id
        }
    }

    private fun detectCategory(
        lower: String,
        txType: TransactionType,
        availableCategories: List<String>,
        shortcut: VoiceShortcutEntity?
    ): String {
        if (shortcut != null && shortcut.category.isNotBlank()) {
            return shortcut.category
        }
        if (txType == TransactionType.INCOME) {
            return when {
                containsAny(lower, "stipend", "internship") -> matchAvailable(availableCategories, "Stipend")
                containsAny(lower, "salary", "payroll") -> matchAvailable(availableCategories, "Salary")
                containsAny(lower, "dividend", "interest") -> matchAvailable(availableCategories, "Other")
                else -> matchAvailable(availableCategories, "Other")
            }
        }
        for (cat in availableCategories) {
            if (!cat.equals("Other", ignoreCase = true) &&
                Regex("""\b${Regex.escape(cat.lowercase())}\b""").containsMatchIn(lower)
            ) {
                return cat
            }
        }
        val guessed = when {
            containsAny(
                lower,
                "swiggy", "zomato", "blinkit", "zepto", "instamart", "starbucks", "cafe",
                "restaurant", "food", "lunch", "dinner", "breakfast", "tea", "chai", "coffee",
                "mcdonald", "dominos", "kfc", "bakery", "canteen", "grocery", "bigbasket", "dmart"
            ) -> "Food"
            containsAny(
                lower,
                "uber", "ola", "rapido", "metro", "irctc", "indigo", "air india", "makemytrip",
                "redbus", "petrol", "fuel", "diesel", "hpcl", "bpcl", "iocl", "fastag", "toll", "cab", "auto"
            ) -> "Transport"
            containsAny(
                lower,
                "airtel", "jio", "vi ", "bsnl", "electricity", "bescom", "tata power", "adani",
                "water", "gas", "broadband", "wifi", "recharge", "billdesk", "rent", "maintenance"
            ) -> "Utilities"
            containsAny(
                lower,
                "netflix", "spotify", "prime video", "hotstar", "bookmyshow", "pvr", "inox",
                "cinema", "movie", "steam", "playstation", "youtube"
            ) -> "Entertainment"
            containsAny(
                lower,
                "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "decathlon",
                "croma", "reliance digital", "apple", "ikea", "shopping", "mall"
            ) -> "Shopping"
            else -> "Other"
        }
        return matchAvailable(availableCategories, guessed)
    }

    private fun matchAvailable(available: List<String>, target: String): String {
        return available.firstOrNull { it.equals(target, ignoreCase = true) } ?: target
    }

    private fun extractPurpose(
        title: String,
        text: String,
        txType: TransactionType,
        category: String,
        accounts: List<AccountEntity>
    ): String {
        val combined = "$title $text"
        val prepPattern = if (txType == TransactionType.INCOME) {
            Regex("""\b(?:from|by)\s+([A-Za-z0-9][A-Za-z0-9\s.&'-]{1,36}?)(?:\s+(?:via|using|through|on|dated|ref|upi|avl|with|for)\b|[.,;\n]|$)""", RegexOption.IGNORE_CASE)
        } else {
            Regex("""\b(?:at|to|towards|merchant)\s+([A-Za-z0-9][A-Za-z0-9\s.&'-]{1,36}?)(?:\s+(?:via|using|through|on|from|dated|ref|upi|avl|with|if\s+not)\b|[.,;\n]|$)""", RegexOption.IGNORE_CASE)
        }
        val prepMatch = prepPattern.find(combined)?.groupValues?.get(1)?.trim()
        if (!prepMatch.isNullOrBlank()) {
            val cleaned = stripAccountTokens(prepMatch, accounts)
            if (cleaned.length >= 2 && !cleaned.lowercase().startsWith("a/c") && !cleaned.lowercase().startsWith("upi")) {
                return cleaned.replaceFirstChar { it.uppercase() }.take(44)
            }
        }

        val vpaMatch = Regex("""\b([a-z0-9._-]{2,24})@[a-z]+\b""", RegexOption.IGNORE_CASE).find(combined)
        if (vpaMatch != null) {
            return vpaMatch.groupValues[1]
                .replace(".", " ")
                .replace("_", " ")
                .trim()
                .replaceFirstChar { it.uppercase() }
                .take(44)
        }

        val fallbackTitle = title
            .replace(currencyAmountRegex, "")
            .replace(Regex("""\b(debited|credited|paid|received|sent|transaction|alert|upi)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (fallbackTitle.length in 2..40 &&
            !fallbackTitle.lowercase().contains("a/c") &&
            !fallbackTitle.lowercase().contains("bank")
        ) {
            return fallbackTitle.replaceFirstChar { it.uppercase() }
        }

        return if (txType == TransactionType.INCOME) "Bank/UPI Receipt" else "$category Alert"
    }

    private fun stripAccountTokens(input: String, accounts: List<AccountEntity>): String {
        var result = input
        for (acc in accounts) {
            result = result.replace(Regex(Regex.escape(acc.name), RegexOption.IGNORE_CASE), " ")
        }
        return result.replace(Regex("""\s+"""), " ").trim()
    }

    private fun computeDedupeHash(type: TransactionType, amountPaise: Long, rawText: String): String {
        val normalized = rawText.lowercase().replace(Regex("""\s+"""), " ").trim().take(120)
        val payload = "${type.name}|$amountPaise|$normalized"
        val bytes = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun friendlyLabelFromPackage(pkgLower: String): String = when {
        pkgLower.contains("paisa") -> "Google Pay"
        pkgLower.contains("phonepe") -> "PhonePe"
        pkgLower.contains("paytm") -> "Paytm"
        pkgLower.contains("upiapp") -> "BHIM"
        pkgLower.contains("dreamplug") -> "CRED"
        pkgLower.contains("hdfc") -> "HDFC"
        pkgLower.contains("icici") -> "ICICI"
        pkgLower.contains("sbi") -> "SBI"
        pkgLower.contains("axis") -> "Axis Bank"
        pkgLower.contains("kotak") -> "Kotak"
        pkgLower.contains("messaging") || pkgLower.contains("mms") -> "SMS Alert"
        else -> "Bank Alert"
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
