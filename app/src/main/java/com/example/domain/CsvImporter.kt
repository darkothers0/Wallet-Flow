package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.PaymentMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class CsvColumnMapping(
    val dateIndex: Int,
    val narrationIndex: Int,
    val debitIndex: Int,
    val creditIndex: Int,
    val amountIndex: Int = -1,
    val drCrIndex: Int = -1
)

data class ParsedCsvDocument(
    val headers: List<String>,
    val dataRows: List<List<String>>,
    val suggestedMapping: CsvColumnMapping
)

data class CsvImportCandidate(
    val rowIndex: Int,
    val dateMillis: Long,
    val type: TransactionType,
    val amountPaise: Long,
    val purpose: String,
    val category: String,
    val paymentMode: PaymentMode,
    val isDuplicate: Boolean,
    val selected: Boolean = !isDuplicate
)

object CsvImporter {

    private val dateFormats = listOf(
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "yyyy-MM-dd",
        "dd MMM yyyy",
        "dd-MMM-yyyy",
        "dd/MM/yy",
        "dd-MM-yy",
        "MM/dd/yyyy",
        "yyyy/MM/dd"
    ).map { pattern ->
        SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
    }

    fun parseCsvText(rawText: String): ParsedCsvDocument {
        val cleanedText = rawText.removePrefix("\uFEFF")
        val allLines = cleanedText
            .lineSequence()
            .map { parseCsvLine(it) }
            .filter { row -> row.any { it.isNotBlank() } }
            .toList()

        if (allLines.isEmpty()) {
            return ParsedCsvDocument(
                headers = emptyList(),
                dataRows = emptyList(),
                suggestedMapping = CsvColumnMapping(0, 1, 2, 3)
            )
        }

        // Many Indian bank CSVs (HDFC/SBI/ICICI) include 1-10 metadata lines above the real table header
        val headerIdx = allLines.indexOfFirst { cells ->
            val lower = cells.map { it.trim().lowercase() }
            val hasDate = lower.any { it.contains("date") }
            val hasDescOrAmt = lower.any {
                it.contains("narration") || it.contains("description") || it.contains("particular") ||
                    it.contains("remark") || it.contains("debit") || it.contains("withdrawal") ||
                    it.contains("credit") || it.contains("deposit") || it.contains("amount")
            }
            cells.size >= 3 && hasDate && hasDescOrAmt
        }.let { if (it >= 0) it else 0 }

        val headers = allLines[headerIdx].map { it.trim().ifBlank { "Column" } }
        val dataRows = allLines.drop(headerIdx + 1).filter { row ->
            row.size >= 2 && row.any { it.isNotBlank() }
        }
        val mapping = inferMapping(headers)
        return ParsedCsvDocument(
            headers = headers,
            dataRows = dataRows,
            suggestedMapping = mapping
        )
    }

    fun inferMapping(headers: List<String>): CsvColumnMapping {
        val lower = headers.map { it.trim().lowercase() }

        fun findCol(vararg keywords: String, exclude: Set<Int> = emptySet()): Int {
            return lower.indexOfFirst { h ->
                val idx = lower.indexOf(h)
                idx !in exclude && keywords.any { kw -> h.contains(kw) }
            }.let { idx ->
                // indexOfFirst safely checks index separately:
                var found = -1
                for (i in lower.indices) {
                    if (i !in exclude && keywords.any { kw -> lower[i].contains(kw) }) {
                        found = i
                        break
                    }
                }
                found
            }
        }

        val dateIdx = findCol("txn date", "transaction date", "value date", "date").coerceAtLeast(0)
        val narrationIdx = findCol(
            "narration", "description", "particular", "remark", "merchant", "detail", "purpose",
            exclude = setOf(dateIdx)
        ).let { if (it >= 0) it else (if (headers.size > 1) 1 else 0) }
        val used = mutableSetOf(dateIdx, narrationIdx)

        val debitIdx = findCol("debit", "withdrawal", "dr amt", "paid", "outflow", exclude = used)
        if (debitIdx >= 0) used.add(debitIdx)

        val creditIdx = findCol("credit", "deposit", "cr amt", "received", "inflow", exclude = used)
        if (creditIdx >= 0) used.add(creditIdx)

        val amountIdx = if (debitIdx < 0 && creditIdx < 0) {
            findCol("amount", "amt", "inr", "value", exclude = used)
        } else -1
        if (amountIdx >= 0) used.add(amountIdx)

        val drCrIdx = if (amountIdx >= 0) {
            findCol("dr/cr", "type", "cr/dr", "indicator", exclude = used)
        } else -1

        return CsvColumnMapping(
            dateIndex = dateIdx,
            narrationIndex = narrationIdx,
            debitIndex = debitIdx,
            creditIndex = creditIdx,
            amountIndex = amountIdx,
            drCrIndex = drCrIdx
        )
    }

    fun buildCandidates(
        doc: ParsedCsvDocument,
        mapping: CsvColumnMapping,
        targetAccount: AccountEntity,
        existingTransactions: List<TransactionEntity>,
        availableCategories: List<String>,
        shortcuts: List<VoiceShortcutEntity>
    ): List<CsvImportCandidate> {
        val accountTxs = existingTransactions.filter { it.accountId == targetAccount.id }
        val candidates = mutableListOf<CsvImportCandidate>()

        doc.dataRows.forEachIndexed { idx, row ->
            val dateStr = row.getOrNull(mapping.dateIndex)?.trim().orEmpty()
            val dateMillis = parseDateMillis(dateStr) ?: return@forEachIndexed
            val narration = row.getOrNull(mapping.narrationIndex)?.trim().orEmpty()
                .ifBlank { "Imported statement entry" }

            var type = TransactionType.EXPENSE
            var amountPaise = 0L

            if (mapping.debitIndex >= 0 || mapping.creditIndex >= 0) {
                val debit = row.getOrNull(mapping.debitIndex)?.let(::parseAmountPaise) ?: 0L
                val credit = row.getOrNull(mapping.creditIndex)?.let(::parseAmountPaise) ?: 0L
                when {
                    debit > 0L -> {
                        type = TransactionType.EXPENSE
                        amountPaise = debit
                    }
                    credit > 0L -> {
                        type = TransactionType.INCOME
                        amountPaise = credit
                    }
                }
            } else if (mapping.amountIndex >= 0) {
                val rawAmt = row.getOrNull(mapping.amountIndex)?.trim().orEmpty()
                val drCrCell = row.getOrNull(mapping.drCrIndex)?.trim()?.lowercase().orEmpty()
                val parsedSigned = parseSignedAmountPaise(rawAmt) ?: 0L
                when {
                    drCrCell.contains("cr") || drCrCell.contains("credit") || drCrCell == "c" -> {
                        type = TransactionType.INCOME
                        amountPaise = abs(parsedSigned)
                    }
                    drCrCell.contains("dr") || drCrCell.contains("debit") || drCrCell == "d" -> {
                        type = TransactionType.EXPENSE
                        amountPaise = abs(parsedSigned)
                    }
                    rawAmt.trim().startsWith("+") -> {
                        type = TransactionType.INCOME
                        amountPaise = abs(parsedSigned)
                    }
                    rawAmt.trim().startsWith("-") -> {
                        type = TransactionType.EXPENSE
                        amountPaise = abs(parsedSigned)
                    }
                    parsedSigned > 0L -> {
                        type = TransactionType.EXPENSE
                        amountPaise = parsedSigned
                    }
                }
            }

            if (amountPaise <= 0L) return@forEachIndexed

            val lowerNarration = narration.lowercase()
            val paymentMode = when {
                targetAccount.type == AccountType.CASH -> PaymentMode.CASH
                targetAccount.type == AccountType.CREDIT_CARD -> PaymentMode.CARD
                lowerNarration.contains("upi") || lowerNarration.contains("gpay") ||
                    lowerNarration.contains("phonepe") || lowerNarration.contains("paytm") -> PaymentMode.UPI
                lowerNarration.contains("neft") || lowerNarration.contains("imps") ||
                    lowerNarration.contains("rtgs") -> PaymentMode.NET_BANKING
                lowerNarration.contains("pos") || lowerNarration.contains("card") ||
                    lowerNarration.contains("atm") -> PaymentMode.CARD
                else -> PaymentMode.UPI
            }

            val voiceType = if (type == TransactionType.INCOME) VoiceEntryType.INCOME else VoiceEntryType.EXPENSE
            val shortcutMatch = VoiceParser.findMatchingShortcut(lowerNarration, shortcuts)
            val category = VoiceParser.detectCategoryWithShortcuts(
                lower = lowerNarration,
                entryType = voiceType,
                availableCategories = availableCategories,
                shortcuts = shortcuts
            )
            val finalMode = shortcutMatch?.paymentMode ?: paymentMode

            val candidateDay = DateTimeUtils.startOfDayMillis(dateMillis)
            val normalizedPurpose = normalizeForDup(narration)
            val isDup = accountTxs.any { existing ->
                DateTimeUtils.startOfDayMillis(existing.timestampMillis) == candidateDay &&
                    existing.amountPaise == amountPaise &&
                    existing.type == type &&
                    (normalizeForDup(existing.purpose) == normalizedPurpose ||
                        normalizeForDup(existing.notes) == normalizedPurpose ||
                        normalizeForDup(existing.purpose).contains(normalizedPurpose.take(12)) ||
                        normalizedPurpose.contains(normalizeForDup(existing.purpose).take(12)))
            }

            candidates.add(
                CsvImportCandidate(
                    rowIndex = idx,
                    dateMillis = dateMillis,
                    type = type,
                    amountPaise = amountPaise,
                    purpose = narration.take(72),
                    category = category,
                    paymentMode = finalMode,
                    isDuplicate = isDup,
                    selected = !isDup
                )
            )
        }
        return candidates
    }

    fun parseDateMillis(raw: String): Long? {
        val candidate = raw.trim().substringBefore(" ").trim()
        val inputs = listOf(raw.trim(), candidate).distinct().filter { it.isNotBlank() }
        for (input in inputs) {
            for (fmt in dateFormats) {
                val parsed = synchronized(fmt) {
                    runCatching { fmt.parse(input) }.getOrNull()
                }
                if (parsed != null) {
                    return DateTimeUtils.startOfDayMillis(parsed.time) + 12L * 3600L * 1000L
                }
            }
        }
        return null
    }

    fun parseAmountPaise(raw: String): Long {
        val cleaned = raw
            .replace(",", "")
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "0" || cleaned == "0.00") return 0L
        val value = cleaned.toDoubleOrNull() ?: return 0L
        return abs((value * 100.0).roundToLong())
    }

    private fun parseSignedAmountPaise(raw: String): Long? {
        val cleaned = raw
            .replace(",", "")
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .trim()
        val value = cleaned.toDoubleOrNull() ?: return null
        return (value * 100.0).roundToLong()
    }

    fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun normalizeForDup(text: String): String =
        text.lowercase().replace(Regex("""[^a-z0-9]"""), "")
}
