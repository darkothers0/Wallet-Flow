package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.core.graphics.toColorInt
import com.example.data.local.AccountEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.TransactionEntity
import java.io.FileOutputStream

private data class PdfReceiptAttachment(
    val title: String,
    val subtitle: String,
    val filePath: String
)

object ExportManager {

    fun sharePlainText(context: Context, subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    fun buildLedgerReminderText(entry: LedgerEntryEntity): String {
        val duePart = entry.dueDateMillis?.let { " (due by ${DateTimeUtils.formatDateFull(it)})" }.orEmpty()
        val reasonPart = if (entry.notes.isNotBlank()) " for ${entry.notes}" else ""
        return buildString {
            append("Hi ${entry.partyName}, gentle reminder regarding the pending balance of ")
            append(CurrencyFormatter.formatInr(entry.remainingPaise))
            append(reasonPart)
            append(duePart)
            append(". Total was ")
            append(CurrencyFormatter.formatInr(entry.totalAmountPaise))
            if (entry.settledAmountPaise > 0L) {
                append(", received ")
                append(CurrencyFormatter.formatInr(entry.settledAmountPaise))
            }
            append(". Please share an update when convenient. Thank you!")
        }
    }

    fun buildAllReceivablesReminderText(pendingReceivables: List<LedgerEntryEntity>): String {
        val totalRemaining = pendingReceivables.sumOf { it.remainingPaise }
        val sb = StringBuilder()
        sb.appendLine("Pending Receivables Summary (${pendingReceivables.size} parties)")
        sb.appendLine("Total Receivable: ${CurrencyFormatter.formatInr(totalRemaining)}")
        sb.appendLine()
        pendingReceivables.forEachIndexed { idx, entry ->
            val due = entry.dueDateMillis?.let { " • Due ${DateTimeUtils.formatDateShort(it)}" }.orEmpty()
            val note = if (entry.notes.isNotBlank()) " (${entry.notes})" else ""
            sb.appendLine("${idx + 1}. ${entry.partyName}: ${CurrencyFormatter.formatInr(entry.remainingPaise)}$due$note")
        }
        return sb.toString().trim()
    }

    fun buildPartyLedgerShareText(summary: PartyLedgerSummary): String {
        val sb = StringBuilder()
        sb.appendLine("Ledger Statement - ${summary.partyName}")
        val statusText = when {
            summary.netBalancePaise > 0L -> "Net Receivable: ${CurrencyFormatter.formatInr(summary.netBalancePaise)}"
            summary.netBalancePaise < 0L -> "Net Payable: ${CurrencyFormatter.formatInr(-summary.netBalancePaise)}"
            else -> "Account Settled (₹0)"
        }
        sb.appendLine(statusText)
        summary.nextDueDateMillis?.let {
            sb.appendLine("Due Date: ${DateTimeUtils.formatDateFull(it)}")
        }
        sb.appendLine("----------------------------------------")
        summary.rowsChronological.takeLast(15).forEach { row ->
            val sign = if (row.isOutflowToParty) "Gave/Paid" else "Received/Took"
            val notePart = if (row.notes.isNotBlank()) " • ${row.notes}" else ""
            sb.appendLine(
                "${DateTimeUtils.formatDateShort(row.dateMillis)} | $sign ${CurrencyFormatter.formatInr(row.amountPaise)} | Bal: ${CurrencyFormatter.formatInr(row.runningNetBalancePaise, showPlus = true)}$notePart"
            )
        }
        return sb.toString().trim()
    }

    fun buildConsolidatedClaimsText(
        reimbursements: List<ReimbursementEntity>,
        accountsById: Map<Long, AccountEntity>
    ): String {
        val totalCharged = reimbursements.sumOf { it.chargedToOfficePaise }
        val totalPending = reimbursements.sumOf { it.remainingPaise }
        val sb = StringBuilder()
        sb.appendLine("Expense Reimbursement Claim Sheet (${reimbursements.size} items)")
        sb.appendLine("Total Claimed: ${CurrencyFormatter.formatInr(totalCharged)} | Pending Payout: ${CurrencyFormatter.formatInr(totalPending)}")
        sb.appendLine("----------------------------------------")
        reimbursements.forEachIndexed { idx, item ->
            val paidVia = accountsById[item.paidFromAccountId]?.name ?: "Account"
            val receiptNote = if (!item.receiptPath.isNullOrBlank()) " [Receipt attached]" else ""
            sb.appendLine(
                "${idx + 1}. ${DateTimeUtils.formatDateShort(item.dateMillis)} • ${item.purpose} — " +
                    "${CurrencyFormatter.formatInr(item.chargedToOfficePaise)} (${item.status.label}, Paid via $paidVia)$receiptNote"
            )
            if (item.notes.isNotBlank()) {
                sb.appendLine("   Note: ${item.notes}")
            }
        }
        return sb.toString().trim()
    }

    fun buildPassbookCsv(
        accountName: String,
        rows: List<PassbookRow>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Account,Date,Particulars,Category / Details,Debit/Credit (INR),Running Balance (INR)")
        for (row in rows) {
            sb.appendLine(
                listOf(
                    csvCell(accountName),
                    csvCell(DateTimeUtils.formatDateFull(row.dateMillis)),
                    csvCell(row.title),
                    csvCell(row.subtitle),
                    csvCell(CurrencyFormatter.formatInr(row.deltaPaise, showPlus = true)),
                    csvCell(CurrencyFormatter.formatInr(row.runningBalancePaise))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildTransactionsCsv(
        transactions: List<TransactionEntity>,
        accountsById: Map<Long, AccountEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Date,Type,Purpose,Category,Payment Mode,Account,To Account,Amount (INR),Notes")
        for (tx in transactions) {
            val accName = accountsById[tx.accountId]?.name ?: "Unknown"
            val toAccName = tx.toAccountId?.let { accountsById[it]?.name ?: "Unknown" } ?: ""
            val amountStr = CurrencyFormatter.paiseToEditableString(tx.amountPaise)
            sb.appendLine(
                listOf(
                    csvCell(DateTimeUtils.formatDateFull(tx.timestampMillis)),
                    csvCell(tx.type.name),
                    csvCell(tx.purpose),
                    csvCell(tx.category),
                    csvCell(tx.paymentMode.label),
                    csvCell(accName),
                    csvCell(toAccName),
                    csvCell(amountStr),
                    csvCell(tx.notes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildReimbursementsCsv(
        reimbursements: List<ReimbursementEntity>,
        accountsById: Map<Long, AccountEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Date,Purpose,Paid From,Actual Paid (INR),Charged to Office (INR),Extra Profit (INR),Settled (INR),Pending (INR),Status,Notes")
        for (item in reimbursements) {
            val paidFrom = accountsById[item.paidFromAccountId]?.name ?: "Unknown"
            sb.appendLine(
                listOf(
                    csvCell(DateTimeUtils.formatDateFull(item.dateMillis)),
                    csvCell(item.purpose),
                    csvCell(paidFrom),
                    csvCell(CurrencyFormatter.paiseToEditableString(item.actualPaidPaise)),
                    csvCell(CurrencyFormatter.paiseToEditableString(item.chargedToOfficePaise)),
                    csvCell(CurrencyFormatter.paiseToEditableString(item.extraProfitPaise)),
                    csvCell(CurrencyFormatter.paiseToEditableString(item.settledAmountPaise)),
                    csvCell(CurrencyFormatter.paiseToEditableString(item.remainingPaise)),
                    csvCell(item.status.label),
                    csvCell(item.notes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun printTransactionsPdf(
        context: Context,
        title: String,
        subtitle: String,
        transactions: List<TransactionEntity>,
        accountsById: Map<Long, AccountEntity>
    ) {
        val rows = transactions.map { tx ->
            val acc = accountsById[tx.accountId]?.name ?: "-"
            val toAcc = tx.toAccountId?.let { " -> ${accountsById[it]?.name ?: ""}" } ?: ""
            listOf(
                DateTimeUtils.formatDateShort(tx.timestampMillis),
                tx.purpose.take(24),
                tx.category.take(14),
                "${tx.paymentMode.label} ($acc$toAcc)".take(22),
                "${tx.type.name.take(3)} ${CurrencyFormatter.formatInr(tx.amountPaise)}"
            )
        }
        printTablePdf(
            context = context,
            jobName = "WalletFlow_Transactions",
            title = title,
            subtitle = subtitle,
            headers = listOf("Date", "Purpose", "Category", "Mode / Account", "Amount"),
            colWeights = floatArrayOf(0.14f, 0.28f, 0.16f, 0.24f, 0.18f),
            rows = rows
        )
    }

    fun printReimbursementsPdf(
        context: Context,
        title: String,
        subtitle: String,
        reimbursements: List<ReimbursementEntity>,
        accountsById: Map<Long, AccountEntity>
    ) {
        val totalClaimed = reimbursements.sumOf { it.chargedToOfficePaise }
        val rows = reimbursements.map { item ->
            listOf(
                DateTimeUtils.formatDateShort(item.dateMillis),
                item.purpose.take(36),
                CurrencyFormatter.formatInr(item.chargedToOfficePaise),
                item.status.label
            )
        }.let { list ->
            if (list.isEmpty()) list
            else list + listOf(
                listOf(
                    "",
                    "TOTAL (${reimbursements.size} claims)",
                    CurrencyFormatter.formatInr(totalClaimed),
                    ""
                )
            )
        }
        val attachments = reimbursements.mapNotNull { item ->
            val path = item.receiptPath
            if (path.isNullOrBlank()) null
            else PdfReceiptAttachment(
                title = "Receipt: ${item.purpose}",
                subtitle = "${DateTimeUtils.formatDateFull(item.dateMillis)} • Amount ${CurrencyFormatter.formatInr(item.chargedToOfficePaise)} (${item.status.label})",
                filePath = path
            )
        }
        printTablePdf(
            context = context,
            jobName = "WalletFlow_Reimbursements",
            title = title,
            subtitle = subtitle,
            headers = listOf("Date", "Particulars", "Amount", "Status"),
            colWeights = floatArrayOf(0.15f, 0.48f, 0.21f, 0.16f),
            rows = rows,
            attachments = attachments
        )
    }

    private fun printTablePdf(
        context: Context,
        jobName: String,
        title: String,
        subtitle: String,
        headers: List<String>,
        colWeights: FloatArray,
        rows: List<List<String>>,
        attachments: List<PdfReceiptAttachment> = emptyList()
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            private var pdfDocument: PrintedPdfDocument? = null
            private val rowsPerPage = 28

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                pdfDocument = PrintedPdfDocument(context, newAttributes)
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val tablePages = ((rows.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1
                val totalPages = tablePages + attachments.size
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(totalPages)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = pdfDocument ?: return
                val tablePages = ((rows.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1
                val totalPages = tablePages + attachments.size
                for (pageIndex in 0 until tablePages) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        doc.close()
                        return
                    }
                    val page = doc.startPage(pageIndex)
                    drawPage(page.canvas, pageIndex, totalPages, title, subtitle, headers, colWeights, rows)
                    doc.finishPage(page)
                }
                attachments.forEachIndexed { attIdx, attachment ->
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        doc.close()
                        return
                    }
                    val pageIdx = tablePages + attIdx
                    val page = doc.startPage(pageIdx)
                    drawReceiptAttachmentPage(page.canvas, pageIdx, totalPages, attachment)
                    doc.finishPage(page)
                }
                try {
                    doc.writeTo(FileOutputStream(destination.fileDescriptor))
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    doc.close()
                    pdfDocument = null
                }
            }

            private fun drawPage(
                canvas: Canvas,
                pageIndex: Int,
                totalPages: Int,
                title: String,
                subtitle: String,
                headers: List<String>,
                colWeights: FloatArray,
                allRows: List<List<String>>
            ) {
                val margin = 36f
                val pageWidth = canvas.width.toFloat()
                val usableWidth = pageWidth - margin * 2

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#141416".toColorInt()
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#555566".toColorInt()
                    textSize = 10f
                }
                val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#1E1E24".toColorInt()
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#22222A".toColorInt()
                    textSize = 9f
                }
                val linePaint = Paint().apply {
                    color = "#D4D4DD".toColorInt()
                    strokeWidth = 0.8f
                }

                var y = margin + 18f
                canvas.drawText(title, margin, y, titlePaint)
                y += 16f
                canvas.drawText("$subtitle  •  Page ${pageIndex + 1} of $totalPages", margin, y, subPaint)
                y += 18f

                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 14f

                var x = margin
                headers.forEachIndexed { idx, h ->
                    canvas.drawText(h, x, y, headerPaint)
                    x += usableWidth * colWeights[idx]
                }
                y += 6f
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 14f

                val start = pageIndex * rowsPerPage
                val end = (start + rowsPerPage).coerceAtMost(allRows.size)
                if (allRows.isEmpty()) {
                    canvas.drawText("No records for the selected filter.", margin, y, subPaint)
                } else {
                    for (i in start until end) {
                        val row = allRows[i]
                        var rx = margin
                        row.forEachIndexed { cIdx, cell ->
                            canvas.drawText(cell, rx, y, cellPaint)
                            rx += usableWidth * colWeights[cIdx]
                        }
                        y += 18f
                        canvas.drawLine(margin, y - 12f, pageWidth - margin, y - 12f, linePaint.apply { alpha = 80 })
                    }
                }
            }

            private fun drawReceiptAttachmentPage(
                canvas: Canvas,
                pageIndex: Int,
                totalPages: Int,
                attachment: PdfReceiptAttachment
            ) {
                val margin = 36f
                val pageWidth = canvas.width.toFloat()
                val pageHeight = canvas.height.toFloat()
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#141416".toColorInt()
                    textSize = 15f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = "#555566".toColorInt()
                    textSize = 10f
                }
                var y = margin + 16f
                canvas.drawText(attachment.title, margin, y, titlePaint)
                y += 15f
                canvas.drawText("${attachment.subtitle}  •  Page ${pageIndex + 1} of $totalPages", margin, y, subPaint)
                y += 18f

                val bmp = ReceiptStorage.loadBitmap(attachment.filePath, maxDim = 1200)
                if (bmp == null) {
                    canvas.drawText("Receipt image file unavailable on device.", margin, y + 20f, subPaint)
                    return
                }
                val availW = pageWidth - margin * 2
                val availH = pageHeight - y - margin
                val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat(), 1.5f)
                val drawW = (bmp.width * scale).toInt()
                val drawH = (bmp.height * scale).toInt()
                val left = ((pageWidth - drawW) / 2f).toInt()
                val top = y.toInt()
                val destRect = Rect(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(bmp, null, destRect, null)
                bmp.recycle()
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
