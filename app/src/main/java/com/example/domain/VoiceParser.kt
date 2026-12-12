package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.PaymentMode
import com.example.data.local.VoiceShortcutEntity
import kotlin.math.roundToLong

enum class VoiceEntryType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Self-Transfer"),
    RECEIVABLE("Receivable"),
    PAYABLE("Payable"),
    REIMBURSEMENT("Reimbursement")
}

data class ParsedVoiceEntry(
    val rawText: String,
    val entryType: VoiceEntryType,
    val amountPaise: Long?,
    val accountId: Long?,
    val toAccountId: Long?,
    val paymentMode: PaymentMode,
    val category: String,
    val partyName: String,
    val purpose: String,
    val chargedToOfficePaise: Long? = null
)

object VoiceParser {

    private val numberRegex = Regex("""(?:rs\.?|inr|₹)?\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val multiConnectorRegex = Regex("""(?:\s*;\s*|\n+|\s*,\s*and\s+|\s+and\s+|\s+then\s+|\s+plus\s+)""", RegexOption.IGNORE_CASE)

    fun parseMulti(
        transcript: String,
        accounts: List<AccountEntity>,
        availableCategories: List<String> = listOf(
            "Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other"
        ),
        shortcuts: List<VoiceShortcutEntity> = emptyList(),
        defaultEntryType: VoiceEntryType? = null
    ): List<ParsedVoiceEntry> {
        val trimmed = transcript.trim()
        if (trimmed.isBlank()) return emptyList()

        // Don't split reimbursement phrases like "Paid 300 cash for auto, charged 350"
        val lower = trimmed.lowercase()
        if (containsAny(lower, "charged to office", "charged ", "reimburse", "claim")) {
            return listOf(parse(trimmed, accounts, availableCategories, shortcuts, defaultEntryType))
        }

        val clauses = multiConnectorRegex.split(trimmed)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val clausesWithAmounts = clauses.filter { numberRegex.containsMatchIn(it) }
        if (clausesWithAmounts.size >= 2) {
            return clausesWithAmounts.map { clause ->
                parse(clause, accounts, availableCategories, shortcuts, defaultEntryType)
            }
        }
        return listOf(parse(trimmed, accounts, availableCategories, shortcuts, defaultEntryType))
    }

    fun parse(
        transcript: String,
        accounts: List<AccountEntity>,
        availableCategories: List<String> = listOf(
            "Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other"
        ),
        shortcuts: List<VoiceShortcutEntity> = emptyList(),
        defaultEntryType: VoiceEntryType? = null
    ): ParsedVoiceEntry {
        val text = transcript.trim()
        val lower = text.lowercase()

        // 1. Entry Type
        val entryType = detectEntryType(lower, defaultEntryType)

        // 2. Amount(s)
        val numbers = numberRegex.findAll(text)
            .mapNotNull { match ->
                val raw = match.groupValues[1].replace(",", "")
                raw.toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
            }
            .toList()
        val amountPaise = numbers.firstOrNull()
        val chargedPaise = if (entryType == VoiceEntryType.REIMBURSEMENT && numbers.size >= 2) {
            numbers[1]
        } else {
            amountPaise
        }

        val matchedShortcut = findMatchingShortcut(lower, shortcuts)

        // 3. Payment mode
        val explicitMode = detectPaymentModeOrNull(lower)
        val paymentMode = explicitMode ?: matchedShortcut?.paymentMode ?: PaymentMode.UPI

        // 4. Account matching
        val (detectedAccId, toAccountId) = detectAccounts(lower, entryType, paymentMode, accounts)
        val explicitAccountMentioned = findAccountMentionedInText(lower, accounts) != null
        val accountId = if (!explicitAccountMentioned && matchedShortcut?.accountId != null && entryType != VoiceEntryType.TRANSFER) {
            accounts.firstOrNull { it.id == matchedShortcut.accountId }?.id ?: detectedAccId
        } else {
            detectedAccId
        }

        // 5. Party name (for Receivable / Payable)
        val partyName = if (entryType == VoiceEntryType.RECEIVABLE || entryType == VoiceEntryType.PAYABLE) {
            extractPartyName(text)
        } else ""

        // 6. Category (checks custom shortcuts first!)
        val category = detectCategoryWithShortcuts(lower, entryType, availableCategories, shortcuts)

        // 7. Purpose
        val purpose = extractPurpose(text, entryType, partyName, category, accounts)

        return ParsedVoiceEntry(
            rawText = text,
            entryType = entryType,
            amountPaise = amountPaise,
            accountId = accountId,
            toAccountId = toAccountId,
            paymentMode = paymentMode,
            category = category,
            partyName = partyName,
            purpose = purpose,
            chargedToOfficePaise = if (entryType == VoiceEntryType.REIMBURSEMENT) chargedPaise else null
        )
    }

    fun findMatchingShortcut(lower: String, shortcuts: List<VoiceShortcutEntity>): VoiceShortcutEntity? {
        return shortcuts
            .filter { it.keyword.isNotBlank() }
            .sortedByDescending { it.keyword.length }
            .firstOrNull { shortcut ->
                val kw = shortcut.keyword.trim().lowercase()
                Regex("""\b${Regex.escape(kw)}\b""").containsMatchIn(lower) || lower.contains(kw)
            }
    }

    fun detectCategoryWithShortcuts(
        lower: String,
        entryType: VoiceEntryType,
        availableCategories: List<String>,
        shortcuts: List<VoiceShortcutEntity>
    ): String {
        val shortcut = findMatchingShortcut(lower, shortcuts)
        if (shortcut != null && entryType == VoiceEntryType.EXPENSE) {
            return shortcut.category
        }
        if (shortcut != null && entryType == VoiceEntryType.INCOME) {
            return shortcut.category
        }
        return detectCategory(lower, entryType, availableCategories)
    }

    private fun detectEntryType(lower: String, defaultEntryType: VoiceEntryType? = null): VoiceEntryType {
        return when {
            containsAny(lower, "reimburse", "reimbursement", "office expense", "internship expense", "claim", "charged to office", "charged ") ->
                VoiceEntryType.REIMBURSEMENT
            containsAny(lower, "transferred", "transfer", "self transfer", "withdraw", "withdrew", "atm", "deposited") ->
                VoiceEntryType.TRANSFER
            containsAny(lower, "lent", "loaned", "owe me", "owes me", "receivable", "gave to") ->
                VoiceEntryType.RECEIVABLE
            containsAny(lower, "borrowed", "owe ", "payable", "took loan", "need to pay") ->
                VoiceEntryType.PAYABLE
            containsAny(lower, "received", "credited", "salary", "stipend", "earned", "income", "got paid", "bonus", "refund") ->
                VoiceEntryType.INCOME
            else -> defaultEntryType ?: VoiceEntryType.EXPENSE
        }
    }

    private fun detectPaymentModeOrNull(lower: String): PaymentMode? {
        return when {
            containsAny(lower, "upi", "gpay", "google pay", "phonepe", "paytm", "bhim") -> PaymentMode.UPI
            containsAny(lower, "credit card", "debit card", "card", "visa", "mastercard", "rupay") -> PaymentMode.CARD
            containsAny(lower, "netbanking", "net banking", "neft", "imps", "rtgs", "bank transfer") -> PaymentMode.NET_BANKING
            containsAny(lower, "cash", "wallet", "notes") -> PaymentMode.CASH
            else -> null
        }
    }

    private fun detectAccounts(
        lower: String,
        entryType: VoiceEntryType,
        paymentMode: PaymentMode,
        accounts: List<AccountEntity>
    ): Pair<Long?, Long?> {
        if (accounts.isEmpty()) return null to null

        if (entryType == VoiceEntryType.TRANSFER) {
            val fromMatch = Regex("""from\s+([a-z0-9\s]+?)(?:\s+to\b|$)""", RegexOption.IGNORE_CASE).find(lower)
            val toMatch = Regex("""to\s+([a-z0-9\s]+?)(?:\s+for\b|$)""", RegexOption.IGNORE_CASE).find(lower)
            val fromAccount = fromMatch?.groupValues?.get(1)?.let { findBestAccount(it, accounts) }
            val toAccount = toMatch?.groupValues?.get(1)?.let { findBestAccount(it, accounts) }
            val resolvedFrom = fromAccount ?: findAccountMentionedInText(lower, accounts) ?: accounts.firstOrNull()
            val resolvedTo = toAccount ?: accounts.firstOrNull { it.id != resolvedFrom?.id }
            return resolvedFrom?.id to resolvedTo?.id
        }

        val mentioned = findAccountMentionedInText(lower, accounts)
        if (mentioned != null) return mentioned.id to null

        val fallback = when {
            paymentMode == PaymentMode.CASH ->
                accounts.firstOrNull { it.type == AccountType.CASH } ?: accounts.first()
            paymentMode == PaymentMode.CARD ->
                accounts.firstOrNull { it.type == AccountType.CREDIT_CARD }
                    ?: accounts.firstOrNull { it.type == AccountType.BANK }
                    ?: accounts.first()
            else ->
                accounts.firstOrNull { it.type == AccountType.BANK } ?: accounts.first()
        }
        return fallback.id to null
    }

    private fun findAccountMentionedInText(lower: String, accounts: List<AccountEntity>): AccountEntity? {
        for (acc in accounts) {
            val tokens = acc.name.lowercase().split(" ").filter { it.length >= 2 }
            if (lower.contains(acc.name.lowercase())) return acc
            for (token in tokens) {
                if (token != "bank" && token != "wallet" && token != "card" &&
                    Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(lower)
                ) {
                    return acc
                }
            }
        }
        if (containsAny(lower, "credit card")) {
            return accounts.firstOrNull { it.type == AccountType.CREDIT_CARD }
        }
        if (containsAny(lower, "cash")) {
            return accounts.firstOrNull { it.type == AccountType.CASH }
        }
        return null
    }

    private fun findBestAccount(fragment: String, accounts: List<AccountEntity>): AccountEntity? {
        val fragLower = fragment.trim().lowercase()
        return accounts.firstOrNull { acc ->
            fragLower.contains(acc.name.lowercase()) ||
                acc.name.lowercase().split(" ").any { token ->
                    token.length >= 2 && token != "bank" && token != "card" && fragLower.contains(token)
                }
        } ?: when {
            fragLower.contains("credit") -> accounts.firstOrNull { it.type == AccountType.CREDIT_CARD }
            fragLower.contains("cash") -> accounts.firstOrNull { it.type == AccountType.CASH }
            else -> null
        }
    }

    private fun detectCategory(
        lower: String,
        entryType: VoiceEntryType,
        availableCategories: List<String>
    ): String {
        if (entryType == VoiceEntryType.TRANSFER) return "Transfer"
        if (entryType == VoiceEntryType.INCOME) {
            return when {
                containsAny(lower, "stipend", "internship") -> "Stipend"
                containsAny(lower, "salary", "paycheck", "payroll") -> "Salary"
                else -> "Salary"
            }
        }
        for (cat in availableCategories) {
            if (cat.lowercase() != "other" && Regex("""\b${Regex.escape(cat.lowercase())}\b""").containsMatchIn(lower)) {
                return cat
            }
        }
        return when {
            containsAny(lower, "lunch", "dinner", "breakfast", "coffee", "tea", "chai", "food", "snack", "swiggy", "zomato", "restaurant", "meal", "biryani", "grocer") -> "Food"
            containsAny(lower, "auto", "cab", "uber", "ola", "rapido", "metro", "bus", "train", "flight", "petrol", "fuel", "diesel", "rickshaw", "commute") -> "Transport"
            containsAny(lower, "electricity", "water", "wifi", "internet", "recharge", "mobile", "bill", "rent", "gas", "broadband", "jio", "airtel") -> "Utilities"
            containsAny(lower, "movie", "netflix", "spotify", "game", "concert", "outing", "party", "bookmyshow") -> "Entertainment"
            containsAny(lower, "amazon", "flipkart", "myntra", "clothes", "shoes", "shopping", "mall", "electronics") -> "Shopping"
            else -> "Other"
        }
    }

    private fun extractPartyName(text: String): String {
        val toMatch = Regex("""\b(?:to|from)\s+([A-Z][a-zA-Z]+(?:\s+[A-Z][a-zA-Z]+)?|[a-zA-Z]+)""").find(text)
        val candidate = toMatch?.groupValues?.get(1)?.trim().orEmpty()
        val ignored = setOf("cash", "upi", "bank", "hdfc", "icici", "sbi", "axis", "card", "wallet")
        if (candidate.isNotBlank() && candidate.lowercase() !in ignored) {
            return candidate.replaceFirstChar { it.uppercase() }
        }
        return ""
    }

    private fun extractPurpose(
        text: String,
        entryType: VoiceEntryType,
        partyName: String,
        category: String,
        accounts: List<AccountEntity>
    ): String {
        val forMatch = Regex(
            """\b(?:for|on|at)\s+(.+?)(?:\s+(?:from|in|by|via|charged)\b|$)""",
            RegexOption.IGNORE_CASE
        ).find(text)
        val fromFor = forMatch?.groupValues?.get(1)?.trim()
        if (!fromFor.isNullOrBlank()) {
            return fromFor.replaceFirstChar { it.uppercase() }
        }
        if (entryType == VoiceEntryType.RECEIVABLE && partyName.isNotBlank()) return "Lent to $partyName"
        if (entryType == VoiceEntryType.PAYABLE && partyName.isNotBlank()) return "Borrowed from $partyName"
        if (entryType == VoiceEntryType.TRANSFER) return "Self-Transfer"
        val cleaned = text
            .replace(
                Regex("""\b(spent|paid|received|got|rupees|rs\.?|inr|by|via|from|in|to|upi|cash|card|credit|netbanking)\b""", RegexOption.IGNORE_CASE),
                " "
            )
            .replace(Regex("""\d+(?:,\d+)*(?:\.\d{1,2})?"""), " ")
            .apply {
                var s = this
                accounts.forEach { acc ->
                    s = s.replace(Regex(Regex.escape(acc.name), RegexOption.IGNORE_CASE), " ")
                }
            }
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (cleaned.length >= 2) cleaned.replaceFirstChar { it.uppercase() } else category
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
