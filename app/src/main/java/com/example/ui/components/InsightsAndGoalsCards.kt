package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.SavingsGoalEntity
import com.example.domain.CashflowForecastSummary
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.MonthOverMonthSummary
import com.example.domain.TagSummary
import com.example.ui.theme.LocalWalletFlowColors
import kotlin.math.abs

@Composable
fun MonthOverMonthCard(
    summary: MonthOverMonthSummary,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    val expenseIncreased = summary.expenseDeltaPaise > 0L
    val deltaColor = when {
        summary.expenseDeltaPaise > 0L -> semantic.expense
        summary.expenseDeltaPaise < 0L -> semantic.income
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val pctText = summary.expenseDeltaPercent?.let { pct ->
        val sign = if (pct > 0f) "+" else ""
        " ($sign${"%.0f".format(pct)}%)"
    }.orEmpty()

    WalletCard(modifier = modifier.fillMaxWidth().testTag("month_over_month_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Month-over-Month",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "${summary.currentMonthLabel} vs ${summary.previousMonthLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(
                text = if (isMasked) "••••" else {
                    val sign = if (expenseIncreased) "+" else if (summary.expenseDeltaPaise < 0L) "-" else ""
                    "$sign${CurrencyFormatter.formatCompactInr(abs(summary.expenseDeltaPaise))}$pctText"
                },
                color = deltaColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("This Month Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = CurrencyFormatter.formatInr(summary.currentExpensePaise, masked = isMasked),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Last Month Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = CurrencyFormatter.formatInr(summary.previousExpensePaise, masked = isMasked),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Savings Shift", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (isMasked) "••••" else {
                        val sign = if (summary.savingsDeltaPaise > 0L) "+" else if (summary.savingsDeltaPaise < 0L) "-" else ""
                        "$sign${CurrencyFormatter.formatCompactInr(abs(summary.savingsDeltaPaise))}"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (summary.savingsDeltaPaise >= 0L) semantic.income else semantic.expense
                )
            }
        }

        if (summary.topCategoryDeltas.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                summary.topCategoryDeltas.forEach { delta ->
                    val sign = if (delta.deltaPaise > 0L) "+" else "-"
                    val tint = if (delta.deltaPaise > 0L) semantic.expense else semantic.income
                    val pillText = if (isMasked) {
                        delta.categoryName
                    } else {
                        "${delta.categoryName} $sign${CurrencyFormatter.formatCompactInr(abs(delta.deltaPaise))}"
                    }
                    StatusPill(text = pillText, color = tint)
                }
            }
        }
    }
}

@Composable
fun EventTagsCard(
    tagSummaries: List<TagSummary>,
    selectedTag: String?,
    isMasked: Boolean,
    onSelectTag: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tagSummaries.isEmpty() && selectedTag == null) return

    WalletCard(modifier = modifier.fillMaxWidth().testTag("event_tags_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Event & Trip Tags",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            if (selectedTag != null) {
                TextButton(onClick = { onSelectTag(null) }) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tagSummaries.forEach { item ->
                val isSelected = selectedTag?.equals(item.tag, ignoreCase = true) == true
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTag(item.tag) },
                    label = {
                        Text(
                            if (isMasked) "#${item.tag} (${item.count})"
                            else "#${item.tag} • ${CurrencyFormatter.formatCompactInr(item.totalSpendPaise)}"
                        )
                    },
                    modifier = Modifier.testTag("event_tag_chip_${item.tag}")
                )
            }
        }
    }
}

@Composable
fun CashflowForecastCard(
    forecast: CashflowForecastSummary,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    var expanded by remember { mutableStateOf(false) }

    WalletCard(
        onClick = { expanded = !expanded },
        modifier = modifier.fillMaxWidth().testTag("cashflow_forecast_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TrendingUp,
                    contentDescription = null,
                    tint = semantic.transfer
                )
                Column {
                    Text(
                        text = "30-Day Cashflow Forecast",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "${forecast.items.size} upcoming bills, dues & recurring entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val forecastChevronRotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "forecastChevron"
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse forecast" else "Expand forecast",
                modifier = Modifier.rotate(forecastChevronRotation)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Expected In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (isMasked) "••••" else if (forecast.expectedInflowsPaise > 0L) {
                        "+${CurrencyFormatter.formatCompactInr(forecast.expectedInflowsPaise)}"
                    } else {
                        CurrencyFormatter.formatCompactInr(forecast.expectedInflowsPaise)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = semantic.income
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Expected Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (isMasked) "••••" else "-${CurrencyFormatter.formatCompactInr(forecast.expectedOutflowsPaise)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = semantic.expense
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Projected Cash", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = CurrencyFormatter.formatInr(forecast.projectedEndLiquidPaise, masked = isMasked),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (forecast.projectedEndLiquidPaise >= 0L) MaterialTheme.colorScheme.onSurface else semantic.expense
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && forecast.items.isNotEmpty(),
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                forecast.items.take(12).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${DateTimeUtils.formatDateShort(item.dueDateMillis)} • ${item.kind.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isMasked) "••••" else {
                                if (item.isInflow) CurrencyFormatter.formatInr(item.amountPaise, showPlus = true)
                                else "-${CurrencyFormatter.formatInr(item.amountPaise)}"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.isInflow) semantic.income else semantic.expense
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SavingsGoalsCard(
    goals: List<SavingsGoalEntity>,
    liquidCashPaise: Long,
    isMasked: Boolean,
    onAddGoal: () -> Unit,
    onContributeGoal: (SavingsGoalEntity) -> Unit,
    onEditGoal: (SavingsGoalEntity) -> Unit,
    onDeleteGoal: (SavingsGoalEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    val totalAllocated = remember(goals) { goals.sumOf { it.savedAmountPaise } }
    val freeToSpend = liquidCashPaise - totalAllocated

    WalletCard(modifier = modifier.fillMaxWidth().testTag("savings_goals_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Savings,
                    contentDescription = null,
                    tint = semantic.income
                )
                Column {
                    Text(
                        text = "Savings Goals",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Free to spend: ${CurrencyFormatter.formatInr(freeToSpend, masked = isMasked)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (freeToSpend >= 0L) semantic.income else semantic.expense
                    )
                }
            }
            OutlinedButton(
                onClick = onAddGoal,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("add_savings_goal_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Goal")
            }
        }

        if (goals.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Set aside funds for an emergency buffer, trip, or laptop to see your true free-to-spend cash.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                goals.forEach { goal ->
                    val goalColor = Color(goal.colorHex)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(goalColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = goal.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(CurrencyFormatter.formatCompactInr(goal.savedAmountPaise, masked = isMasked))
                                            append(" / ")
                                            append(CurrencyFormatter.formatCompactInr(goal.targetAmountPaise, masked = isMasked))
                                            goal.targetDateMillis?.let {
                                                append(" • By ${DateTimeUtils.formatDateShort(it)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { onContributeGoal(goal) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("contribute_goal_${goal.id}")
                                ) {
                                    Text("+ Add")
                                }
                                IconButton(onClick = { onEditGoal(goal) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit goal", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteGoal(goal) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete goal",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        val animatedGoalProgress by animateFloatAsState(
                            targetValue = goal.progressRatio.coerceIn(0f, 1f),
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "goalProgress_${goal.id}"
                        )
                        LinearProgressIndicator(
                            progress = { animatedGoalProgress },
                            color = goalColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalEditorDialog(
    editing: SavingsGoalEntity?,
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        name: String,
        targetAmountPaise: Long,
        savedAmountPaise: Long,
        targetDateMillis: Long?,
        linkedAccountId: Long?,
        colorHex: Long,
        notes: String
    ) -> Unit
) {
    val palette = remember {
        listOf(0xFF4ADE80L, 0xFF60A5FAL, 0xFFC5C0F7L, 0xFFFBBF24L, 0xFFF472B6L)
    }
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var targetText by remember {
        mutableStateOf(
            if (editing != null) CurrencyFormatter.paiseToEditableString(editing.targetAmountPaise)
            else ""
        )
    }
    var savedText by remember {
        mutableStateOf(
            if (editing != null) CurrencyFormatter.paiseToEditableString(editing.savedAmountPaise)
            else "0"
        )
    }
    var targetDateMillis by remember { mutableStateOf(editing?.targetDateMillis) }
    var linkedAccountId by remember { mutableStateOf(editing?.linkedAccountId) }
    var colorHex by remember { mutableStateOf(editing?.colorHex ?: palette.first()) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "New Savings Goal" else "Edit Savings Goal") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Goal Name (e.g. Emergency Fund, Goa Trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goal_name_input")
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goal_target_input")
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = it },
                    label = { Text("Already Saved (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        targetDateMillis?.let { "Target: ${DateTimeUtils.formatDateFull(it)}" }
                            ?: "Optional Target Date"
                    )
                }
                if (accounts.isNotEmpty()) {
                    Text("Linked Account (Optional)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = linkedAccountId == null,
                            onClick = { linkedAccountId = null },
                            label = { Text("Any") }
                        )
                        accounts.filter { !it.isCreditCard }.forEach { acc ->
                            FilterChip(
                                selected = linkedAccountId == acc.id,
                                onClick = { linkedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        FilterChip(
                            selected = colorHex == hex,
                            onClick = { colorHex = hex },
                            label = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = CurrencyFormatter.rupeesInputToPaise(targetText) ?: 0L
                    val saved = CurrencyFormatter.rupeesInputToPaise(savedText) ?: 0L
                    if (name.isNotBlank() && target > 0L) {
                        onSave(
                            editing?.id ?: 0L,
                            name.trim(),
                            target,
                            saved,
                            targetDateMillis,
                            linkedAccountId,
                            colorHex,
                            notes.trim()
                        )
                    }
                },
                modifier = Modifier.testTag("goal_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(
                targetDateMillis ?: System.currentTimeMillis()
            )
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        targetDateMillis = DateTimeUtils.utcPickerMillisToLocalStartOfDay(it)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun ContributeGoalDialog(
    goal: SavingsGoalEntity,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onApplyDelta: (deltaPaise: Long) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var isWithdraw by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update \"${goal.name}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saved: ${CurrencyFormatter.formatInr(goal.savedAmountPaise, masked = isMasked)} of ${CurrencyFormatter.formatInr(goal.targetAmountPaise, masked = isMasked)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isWithdraw,
                        onClick = { isWithdraw = false },
                        label = { Text("Add Funds") }
                    )
                    FilterChip(
                        selected = isWithdraw,
                        onClick = { isWithdraw = true },
                        label = { Text("Withdraw") }
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goal_contribute_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = CurrencyFormatter.rupeesInputToPaise(amountText) ?: 0L
                    if (amt > 0L) {
                        onApplyDelta(if (isWithdraw) -amt else amt)
                    }
                },
                modifier = Modifier.testTag("goal_contribute_confirm")
            ) {
                Text(if (isWithdraw) "Withdraw" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
