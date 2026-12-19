package com.example.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.example.domain.CsvColumnMapping
import com.example.domain.CsvImportCandidate
import com.example.domain.CsvImporter
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ParsedCsvDocument
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvImportSheet(
    accounts: List<AccountEntity>,
    initialAccountId: Long?,
    existingTransactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    shortcuts: List<VoiceShortcutEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onImportTransactions: (List<TransactionEntity>) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalWalletFlowColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedAccountId by remember { mutableStateOf(initialAccountId ?: accounts.firstOrNull()?.id) }
    var parsedDoc by remember { mutableStateOf<ParsedCsvDocument?>(null) }
    var mapping by remember { mutableStateOf<CsvColumnMapping?>(null) }
    var candidates by remember { mutableStateOf<List<CsvImportCandidate>>(emptyList()) }
    var fileNameLabel by remember { mutableStateOf<String?>(null) }

    fun rebuildCandidates(doc: ParsedCsvDocument, colMap: CsvColumnMapping, accId: Long?) {
        val acc = accounts.firstOrNull { it.id == accId } ?: accounts.firstOrNull() ?: return
        candidates = CsvImporter.buildCandidates(
            doc = doc,
            mapping = colMap,
            targetAccount = acc,
            existingTransactions = existingTransactions,
            availableCategories = categories.map { it.name },
            shortcuts = shortcuts
        )
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Cannot read selected file")
                val doc = CsvImporter.parseCsvText(text)
                if (doc.headers.isEmpty() || doc.dataRows.isEmpty()) {
                    throw IllegalStateException("CSV has no readable transaction rows")
                }
                doc
            }.onSuccess { doc ->
                parsedDoc = doc
                mapping = doc.suggestedMapping
                fileNameLabel = uri.lastPathSegment?.substringAfterLast('/') ?: "statement.csv"
                rebuildCandidates(doc, doc.suggestedMapping, selectedAccountId)
            }.onFailure { err ->
                onShowMessage("CSV parse failed: ${err.message}")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Import Bank / UPI CSV Statement", style = MaterialTheme.typography.headlineSmall)
            Text(
                "100% offline parser with auto-categorization and duplicate detection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (accounts.isNotEmpty()) {
                AccountSelectorField(
                    label = "Target Account",
                    accounts = accounts,
                    selectedAccountId = selectedAccountId,
                    isMasked = isMasked,
                    onSelect = { acc ->
                        selectedAccountId = acc.id
                        val doc = parsedDoc
                        val map = mapping
                        if (doc != null && map != null) {
                            rebuildCandidates(doc, map, acc.id)
                        }
                    }
                )
            }

            OutlinedButton(
                onClick = { openCsvLauncher.launch(arrayOf("text/*", "text/csv", "application/csv", "*/*")) },
                modifier = Modifier.fillMaxWidth().testTag("csv_pick_file_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(fileNameLabel?.let { "Loaded: $it (Change CSV)" } ?: "Pick Bank / UPI .CSV File")
            }

            if (parsedDoc != null && mapping != null) {
                val doc = parsedDoc!!
                val curMap = mapping!!
                val selectedCount = candidates.count { it.selected }
                val dupCount = candidates.count { it.isDuplicate }

                // Compact column mapping selector if user needs to tweak inferred columns
                Text(
                    text = "Detected Columns (${doc.headers.size}) • $selectedCount selected • $dupCount duplicates skipped",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    doc.headers.forEachIndexed { colIdx, header ->
                        val tag = when (colIdx) {
                            curMap.dateIndex -> "Date"
                            curMap.narrationIndex -> "Note"
                            curMap.debitIndex -> "Debit"
                            curMap.creditIndex -> "Credit"
                            curMap.amountIndex -> "Amt"
                            curMap.drCrIndex -> "Dr/Cr"
                            else -> null
                        }
                        FilterChip(
                            selected = tag != null,
                            onClick = {
                                // Cycle narration column if tapped so user can re-assign easily
                                val nextMap = curMap.copy(narrationIndex = colIdx)
                                mapping = nextMap
                                rebuildCandidates(doc, nextMap, selectedAccountId)
                            },
                            label = {
                                Text(
                                    if (tag != null) "$header ($tag)" else header,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                if (selectedCount > 0 && categories.isNotEmpty()) {
                    Text(
                        text = "Bulk assign category to $selectedCount checked:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    candidates = candidates.map { cand ->
                                        if (cand.selected) cand.copy(category = cat.name) else cand
                                    }
                                    onShowMessage("Assigned ${cat.name} to $selectedCount selected rows")
                                },
                                label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("csv_bulk_cat_${cat.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(candidates, key = { _, item -> item.rowIndex }) { index, item ->
                        val isIncome = item.type == TransactionType.INCOME
                        val amtColor = if (isIncome) semantic.income else semantic.expense
                        WalletCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.selected,
                                    onCheckedChange = { checked ->
                                        candidates = candidates.toMutableList().also {
                                            it[index] = item.copy(selected = checked)
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.purpose,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.isDuplicate) {
                                            StatusPill(text = "Duplicate", color = semantic.warning)
                                        }
                                    }
                                    Text(
                                        text = "${DateTimeUtils.formatDateShort(item.dateMillis)} • ${item.category} • ${item.paymentMode.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = CurrencyFormatter.formatInr(
                                        item.amountPaise,
                                        masked = isMasked,
                                        showPlus = isIncome
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = amtColor
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val accId = selectedAccountId ?: accounts.firstOrNull()?.id ?: return@Button
                        val txs = candidates.filter { it.selected }.map { cand ->
                            TransactionEntity(
                                type = cand.type,
                                amountPaise = cand.amountPaise,
                                purpose = cand.purpose,
                                category = cand.category,
                                paymentMode = cand.paymentMode,
                                accountId = accId,
                                timestampMillis = cand.dateMillis,
                                notes = "Imported from CSV"
                            )
                        }
                        onImportTransactions(txs)
                        onDismiss()
                    },
                    enabled = selectedCount > 0 && selectedAccountId != null,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_csv_import_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import $selectedCount Transactions")
                }
            }
        }
    }
}
