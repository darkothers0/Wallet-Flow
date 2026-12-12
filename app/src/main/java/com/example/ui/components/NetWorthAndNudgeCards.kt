package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CurrencyFormatter
import com.example.ui.NetWorthSummary
import com.example.ui.theme.LocalWalletFlowColors

@Composable
fun BackupReminderBanner(
    onExportNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    WalletCard(
        containerColor = semantic.warning.copy(alpha = 0.14f),
        borderColor = semantic.warning.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth().testTag("backup_nudge_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Backup,
                contentDescription = "Backup reminder",
                tint = semantic.warning
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Backup your data locally",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Export an offline JSON copy so you never lose local records.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text("Later")
            }
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = onExportNow,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text("Export Now")
            }
        }
    }
}

@Composable
fun TrueNetWorthCard(
    netWorth: NetWorthSummary,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    var expanded by remember { mutableStateOf(false) }
    val headlineColor = if (netWorth.trueNetWorthPaise >= 0L) semantic.income else semantic.expense
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "netWorthChevron"
    )

    WalletCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("true_net_worth_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = "True Net Worth",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "True Net Worth",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedContent(
                        targetState = CurrencyFormatter.formatInr(netWorth.trueNetWorthPaise, masked = isMasked),
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "netWorthValue"
                    ) { formattedNetWorth ->
                        Text(
                            text = formattedNetWorth,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = headlineColor
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (expanded) "Hide" else "Breakdown",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Toggle net worth breakdown",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(tween(200)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(2.dp))
                NetWorthBreakdownRow("Bank Accounts", netWorth.bankTotalPaise, isMasked, semantic.transfer)
                NetWorthBreakdownRow("Cash Wallets", netWorth.cashTotalPaise, isMasked, semantic.income)
                if (netWorth.creditCardDebtPaise > 0L || netWorth.creditCardNetPaise != 0L) {
                    NetWorthBreakdownRow(
                        label = "Credit Card Due",
                        paise = netWorth.creditCardNetPaise,
                        isMasked = isMasked,
                        valueColor = if (netWorth.creditCardNetPaise < 0L) semantic.expense else semantic.income
                    )
                }
                NetWorthBreakdownRow("Active Demat Value", netWorth.activeDematValuePaise, isMasked, MaterialTheme.colorScheme.primary)
                NetWorthBreakdownRow("Pending Claims", netWorth.pendingClaimsPaise, isMasked, semantic.warning)
                NetWorthBreakdownRow(
                    label = "Net Ledger (Recv − Pay)",
                    paise = netWorth.netLedgerPaise,
                    isMasked = isMasked,
                    valueColor = if (netWorth.netLedgerPaise >= 0L) semantic.income else semantic.expense,
                    showPlus = true
                )
            }
        }
    }
}

@Composable
private fun NetWorthBreakdownRow(
    label: String,
    paise: Long,
    isMasked: Boolean,
    valueColor: Color,
    showPlus: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = CurrencyFormatter.formatInr(paise, masked = isMasked, showPlus = showPlus),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}
