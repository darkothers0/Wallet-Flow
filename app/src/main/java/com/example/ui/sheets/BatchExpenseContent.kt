package com.example.ui.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors

data class BatchExpenseDraft(
    val key: Int,
    val amountText: String = "",
    val purposeText: String = "",
    val category: String = "Food",
    val paymentMode: PaymentMode = PaymentMode.UPI,
    val accountId: Long? = null
)

@Composable
fun BatchExpenseSection(
    drafts: List<BatchExpenseDraft>,
    accounts: List<AccountEntity>,
    expenseCategories: List<CategoryEntity>,
    isMasked: Boolean,
    selectedDateMillis: Long,
    onPickDate: () -> Unit,
    onUpdateDraft: (key: Int, updated: BatchExpenseDraft) -> Unit,
    onRemoveDraft: (key: Int) -> Unit,
    onAddDraft: () -> Unit,
    onAddCategoryClick: () -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val totalPaise = remember(drafts) {
        drafts.sumOf { CurrencyFormatter.rupeesInputToPaise(it.amountText)?.coerceAtLeast(0L) ?: 0L }
    }
    val filledCount = remember(drafts) {
        drafts.count { (CurrencyFormatter.rupeesInputToPaise(it.amountText) ?: 0L) > 0L }
    }

    WalletCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Shared Date Summary",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$filledCount ready • ${CurrencyFormatter.formatInr(totalPaise, masked = isMasked)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = semantic.expense
                )
            }
            StatusPill(
                text = "${drafts.size} ${if (drafts.size == 1) "item" else "items"}",
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onPickDate,
            modifier = Modifier.fillMaxWidth().testTag("batch_date_button")
        ) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Same Date: ${DateTimeUtils.formatDateFull(selectedDateMillis)}")
        }
    }

    drafts.forEachIndexed { index, draft ->
        WalletCard(
            modifier = Modifier.fillMaxWidth().testTag("batch_row_$index")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Expense #${index + 1}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (drafts.size > 1) {
                    IconButton(
                        onClick = { onRemoveDraft(draft.key) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove expense #${index + 1}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.amountText,
                    onValueChange = { onUpdateDraft(draft.key, draft.copy(amountText = it)) },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(0.44f).testTag("batch_amount_$index")
                )
                OutlinedTextField(
                    value = draft.purposeText,
                    onValueChange = { onUpdateDraft(draft.key, draft.copy(purposeText = it)) },
                    label = { Text("Purpose") },
                    singleLine = true,
                    modifier = Modifier.weight(0.56f).testTag("batch_purpose_$index")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            AccountSelectorField(
                label = "Pay From (Bank / Cash)",
                accounts = accounts,
                selectedAccountId = draft.accountId,
                isMasked = isMasked,
                onSelect = { acc ->
                    val nextMode = when {
                        acc.type == AccountType.CASH -> PaymentMode.CASH
                        draft.paymentMode == PaymentMode.CASH -> PaymentMode.UPI
                        else -> draft.paymentMode
                    }
                    onUpdateDraft(
                        draft.key,
                        draft.copy(accountId = acc.id, paymentMode = nextMode)
                    )
                },
                testTag = "batch_account_$index"
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Payment Method",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PaymentMode.entries.forEach { mode ->
                    FilterChip(
                        selected = draft.paymentMode == mode,
                        onClick = { onUpdateDraft(draft.key, draft.copy(paymentMode = mode)) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("batch_mode_${index}_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                expenseCategories.forEach { cat ->
                    FilterChip(
                        selected = draft.category == cat.name,
                        onClick = { onUpdateDraft(draft.key, draft.copy(category = cat.name)) },
                        label = { Text(cat.name) }
                    )
                }
                AssistChip(
                    onClick = onAddCategoryClick,
                    label = { Text("+ New") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }
    }

    OutlinedButton(
        onClick = onAddDraft,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .testTag("batch_add_row_button")
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text("Add Another Expense")
    }
}
