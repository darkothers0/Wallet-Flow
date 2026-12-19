package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CurrencyFormatter
import com.example.ui.CategorySliceData
import com.example.ui.TrendBucketData
import com.example.ui.theme.LocalWalletFlowColors
import kotlin.math.atan2
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDonutChartCard(
    slices: List<CategorySliceData>,
    selectedCategory: String?,
    isMasked: Boolean,
    onSliceClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    WalletCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Category Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (selectedCategory != null) {
                        "Filtering by $selectedCategory (tap to clear)"
                    } else {
                        "Tap any slice to filter transactions"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selectedCategory != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable { onSliceClick(selectedCategory) }
                ) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (slices.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.DonutLarge,
                title = "No expenses in this window",
                subtitle = "Log an expense to see your category distribution."
            )
            return@WalletCard
        }

        val totalExpense = remember(slices) { slices.sumOf { it.amountPaise } }
        val activeSlice = remember(slices, selectedCategory) {
            slices.firstOrNull { it.categoryName.equals(selectedCategory, ignoreCase = true) }
        }
        val slicesSignature = remember(slices) {
            slices.map { it.categoryName to it.amountPaise }
        }
        val sweepAnim = remember { Animatable(0f) }
        LaunchedEffect(slicesSignature) {
            if (sweepAnim.value >= 0.99f) {
                sweepAnim.snapTo(0.25f)
            }
            sweepAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
        val sweepProgress = sweepAnim.value

        val sliceAlphas = slices.map { slice ->
            key(slice.categoryName) {
                val isSelected = selectedCategory == null ||
                    slice.categoryName.equals(selectedCategory, ignoreCase = true)
                animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.28f,
                    animationSpec = tween(durationMillis = 180),
                    label = "sliceAlpha_${slice.categoryName}"
                ).value
            }
        }
        val sliceHighlightFactors = slices.map { slice ->
            key(slice.categoryName) {
                val isHighlighted = slice.categoryName.equals(selectedCategory, ignoreCase = true)
                animateFloatAsState(
                    targetValue = if (isHighlighted) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "sliceStroke_${slice.categoryName}"
                ).value
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            contentAlignment = Alignment.Center
        ) {
            val ringSurfaceColor = MaterialTheme.colorScheme.surfaceVariant
            Canvas(
                modifier = Modifier
                    .size(188.dp)
                    .testTag("category_donut_canvas")
                    .pointerInput(slices) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = size.width / 2f
                            val innerR = outerR * 0.45f
                            if (dist in innerR..outerR) {
                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                angle = (angle + 90f + 360f) % 360f
                                var cursor = 0f
                                for (slice in slices) {
                                    val sweep = slice.percentage * 360f
                                    if (angle in cursor..(cursor + sweep)) {
                                        onSliceClick(slice.categoryName)
                                        break
                                    }
                                    cursor += sweep
                                }
                            }
                        }
                    }
            ) {
                val baseStroke = 26.dp.toPx()
                val selectedStroke = 33.dp.toPx()
                val inset = selectedStroke / 2f
                val arcSize = Size(size.width - selectedStroke, size.height - selectedStroke)

                drawArc(
                    color = ringSurfaceColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = baseStroke)
                )

                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                slices.forEachIndexed { index, slice ->
                    val rawSweep = slice.percentage * 360f * sweepProgress
                    val sweep = rawSweep - gapDegrees
                    if (sweep > 0.5f) {
                        val alpha = sliceAlphas[index]
                        val highlight = sliceHighlightFactors[index]
                        val strokeW = baseStroke + (selectedStroke - baseStroke) * highlight
                        drawArc(
                            color = Color(slice.colorHex).copy(alpha = alpha),
                            startAngle = startAngle + gapDegrees / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(
                                width = strokeW,
                                cap = StrokeCap.Butt
                            )
                        )
                    }
                    startAngle += rawSweep
                }
            }

            AnimatedContent(
                targetState = Triple(activeSlice, totalExpense, isMasked),
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)))
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "donutCenter"
            ) { (sliceState, totalState, maskedState) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(106.dp)
                ) {
                    Text(
                        text = sliceState?.categoryName ?: "Total Spent",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.formatCompactInr(
                            sliceState?.amountPaise ?: totalState,
                            masked = maskedState
                        ),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    if (sliceState != null) {
                        Text(
                            text = "${(sliceState.percentage * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(sliceState.colorHex)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slices.forEach { slice ->
                val isSelected = slice.categoryName.equals(selectedCategory, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) {
                        Color(slice.colorHex).copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSliceClick(slice.categoryName) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(slice.colorHex))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${slice.categoryName} ${(slice.percentage * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TrendsBarChartCard(
    buckets: List<TrendBucketData>,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    var selectedIndex by remember(buckets) {
        mutableIntStateOf(
            buckets.indexOfLast { it.expensePaise > 0L || it.incomePaise > 0L }
                .takeIf { it >= 0 } ?: (buckets.lastIndex.coerceAtLeast(0))
        )
    }

    WalletCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Spending & Income Trends",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap any period bar to inspect totals",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot(label = "In", color = semantic.income)
                LegendDot(label = "Out", color = semantic.expense)
            }
        }

        if (buckets.isEmpty() || buckets.all { it.incomePaise == 0L && it.expensePaise == 0L }) {
            Spacer(modifier = Modifier.height(12.dp))
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.ShowChart,
                title = "No trend activity yet",
                subtitle = "Income and expense bars will appear here as you log transactions."
            )
            return@WalletCard
        }

        val inspected = buckets.getOrNull(selectedIndex)
        if (inspected != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = inspected to isMasked,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                    label = "trendBanner"
                ) { (bucket, masked) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bucket.inspectLabel.ifBlank { "Period" },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "In: ${CurrencyFormatter.formatInr(bucket.incomePaise, masked = masked)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.income
                            )
                            Text(
                                text = "Out: ${CurrencyFormatter.formatInr(bucket.expensePaise, masked = masked)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.expense
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val maxVal = remember(buckets) {
            buckets.maxOf { maxOf(it.incomePaise, it.expensePaise) }.coerceAtLeast(1L)
        }
        val bucketsSignature = remember(buckets) {
            buckets.map { Triple(it.label, it.incomePaise, it.expensePaise) }
        }
        val barGrowthAnim = remember { Animatable(0f) }
        LaunchedEffect(bucketsSignature) {
            if (barGrowthAnim.value >= 0.99f) {
                barGrowthAnim.snapTo(0.35f)
            }
            barGrowthAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        }
        val barGrowth = barGrowthAnim.value
        val animatedSlotIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "trendSlotSlide"
        )
        val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        val gridLineColor = MaterialTheme.colorScheme.outlineVariant

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .testTag("trends_bar_canvas")
                .pointerInput(buckets) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty()) {
                            val slotWidth = size.width.toFloat() / buckets.size
                            val idx = (offset.x / slotWidth).toInt().coerceIn(0, buckets.lastIndex)
                            selectedIndex = idx
                        }
                    }
                }
        ) {
            val slotWidth = size.width / buckets.size.coerceAtLeast(1)
            val chartHeight = size.height - 6.dp.toPx()

            // Subtle horizontal guide lines
            for (step in 0..2) {
                val y = chartHeight * (step / 2f)
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Smoothly gliding highlight column behind the selected slot
            if (buckets.isNotEmpty()) {
                val highlightLeft = animatedSlotIndex * slotWidth
                drawRoundRect(
                    color = highlightBg,
                    topLeft = Offset(highlightLeft + 2.dp.toPx(), 0f),
                    size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(4f), chartHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }

            buckets.forEachIndexed { index, bucket ->
                val slotLeft = index * slotWidth
                val barWidth = (slotWidth * 0.30f).coerceIn(2.dp.toPx(), 14.dp.toPx())
                val gap = if (buckets.size > 15) 1.dp.toPx() else 2.dp.toPx()
                val pairWidth = barWidth * 2 + gap
                val startX = slotLeft + (slotWidth - pairWidth) / 2f

                val inHeight = if (bucket.incomePaise > 0L) {
                    ((bucket.incomePaise.toFloat() / maxVal.toFloat()) * (chartHeight - 8.dp.toPx()) * barGrowth)
                        .coerceAtLeast(4.dp.toPx() * barGrowth)
                } else 0f

                val outHeight = if (bucket.expensePaise > 0L) {
                    ((bucket.expensePaise.toFloat() / maxVal.toFloat()) * (chartHeight - 8.dp.toPx()) * barGrowth)
                        .coerceAtLeast(4.dp.toPx() * barGrowth)
                } else 0f

                if (inHeight > 0f) {
                    drawRoundRect(
                        color = semantic.income,
                        topLeft = Offset(startX, chartHeight - inHeight),
                        size = Size(barWidth, inHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
                if (outHeight > 0f) {
                    drawRoundRect(
                        color = semantic.expense,
                        topLeft = Offset(startX + barWidth + gap, chartHeight - outHeight),
                        size = Size(barWidth, outHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact X-axis labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val step = when {
                buckets.size <= 7 -> 1
                buckets.size <= 12 -> 2
                else -> 5
            }
            buckets.forEachIndexed { idx, bucket ->
                val showLabel = idx % step == 0 || idx == buckets.lastIndex
                Text(
                    text = if (showLabel) bucket.label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (idx == selectedIndex) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
