package com.example.ui.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.data.local.VoiceShortcutEntity
import com.example.ui.components.AccountSelectorField

@Composable
fun VoiceShortcutsDialog(
    shortcuts: List<VoiceShortcutEntity>,
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    initialKeyword: String = "",
    onDismiss: () -> Unit,
    onSaveShortcut: (keyword: String, category: String, mode: PaymentMode?, accountId: Long?) -> Unit,
    onDeleteShortcut: (VoiceShortcutEntity) -> Unit
) {
    var keyword by remember { mutableStateOf(initialKeyword) }
    var selectedCategory by remember {
        mutableStateOf(categories.firstOrNull { it.isExpenseCategory }?.name ?: "Food")
    }
    var selectedMode by remember { mutableStateOf<PaymentMode?>(null) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Voice & Merchant Shortcuts") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Teach WalletFlow your regular merchants (e.g. \"canteen\" → Food, \"raju auto\" → Transport).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("Keyword / Merchant Phrase") },
                    placeholder = { Text("e.g., canteen, metro, chai") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("shortcut_keyword_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.name,
                            onClick = { selectedCategory = cat.name },
                            label = { Text(cat.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedMode == null,
                        onClick = { selectedMode = null },
                        label = { Text("Any Mode") }
                    )
                    PaymentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (accounts.isNotEmpty()) {
                    AccountSelectorField(
                        label = "Default Account (Optional)",
                        accounts = accounts,
                        selectedAccountId = selectedAccountId,
                        isMasked = isMasked,
                        onSelect = { acc ->
                            selectedAccountId = if (selectedAccountId == acc.id) null else acc.id
                        }
                    )
                }

                Button(
                    onClick = {
                        if (keyword.isNotBlank()) {
                            onSaveShortcut(keyword, selectedCategory, selectedMode, selectedAccountId)
                            keyword = ""
                        }
                    },
                    enabled = keyword.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("shortcut_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Shortcut")
                }

                if (shortcuts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(shortcuts, key = { it.id }) { item ->
                            val accLabel = item.accountId?.let { accountsById[it]?.name }?.let { " • $it" }.orEmpty()
                            val modeLabel = item.paymentMode?.label?.let { " • $it" }.orEmpty()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("\"${item.keyword}\" → ${item.category}", style = MaterialTheme.typography.titleSmall)
                                    if (modeLabel.isNotBlank() || accLabel.isNotBlank()) {
                                        Text(
                                            text = (modeLabel + accLabel).removePrefix(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteShortcut(item) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete shortcut",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
