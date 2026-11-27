package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.model.CategorySliceUi
import com.example.ui.model.MonthlyBarPoint
import com.example.ui.theme.LocalSaldoColors
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.util.FormatUtils
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MonthlyDonutChart(
    slices: List<CategorySliceUi>,
    totalExpense: Double,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    centerLabel: String = "Gasto total"
) {
    var selectedIndex by remember(slices) { mutableIntStateOf(-1) }
    val sweepProgress = remember(slices) { Animatable(0f) }

    LaunchedEffect(slices) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    val selectedSlice = slices.getOrNull(selectedIndex)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports_donut_chart"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(228.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(228.dp)
                    .pointerInput(slices) {
                        if (slices.isEmpty()) return@pointerInput
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = size.width / 2f
                            val innerR = outerR * 0.56f
                            if (dist in innerR..outerR) {
                                var angle = (atan2(dy, dx) * 180.0 / PI).toFloat() + 90f
                                if (angle < 0f) angle += 360f
                                var cumulative = 0f
                                val tappedIdx = slices.indexOfFirst { slice ->
                                    val sweep = (slice.percentage / 100f) * 360f
                                    val hit = angle in cumulative..(cumulative + sweep)
                                    cumulative += sweep
                                    hit
                                }
                                selectedIndex = if (selectedIndex == tappedIdx) -1 else tappedIdx
                            } else {
                                selectedIndex = -1
                            }
                        }
                    }
            ) {
                val strokeWidth = size.width * 0.16f
                val inset = strokeWidth / 2f + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f

                slices.forEachIndexed { index, slice ->
                    val rawSweep = (slice.percentage / 100f) * 360f * sweepProgress.value
                    val drawSweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                    val isSelected = index == selectedIndex
                    val activeStroke = if (isSelected) strokeWidth + 6.dp.toPx() else strokeWidth
                    val sliceColor = Color(slice.category.colorHex)
                    val alpha = if (selectedIndex == -1 || isSelected) 1f else 0.35f

                    drawArc(
                        color = sliceColor.copy(alpha = alpha),
                        startAngle = startAngle,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = activeStroke, cap = StrokeCap.Butt)
                    )

                    if (sweepProgress.value > 0.85f && slice.percentage >= 7f) {
                        val midRad = Math.toRadians((startAngle + drawSweep / 2f).toDouble())
                        val midR = arcSize.width / 2f
                        val labelText = "${slice.percentage.roundToInt()}%"
                        val measured = textMeasurer.measure(
                            text = labelText,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        val lx = (size.width / 2f + midR * cos(midRad)).toFloat() - measured.size.width / 2f
                        val ly = (size.height / 2f + midR * sin(midRad)).toFloat() - measured.size.height / 2f
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(lx, ly)
                        )
                    }
                    startAngle += rawSweep
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                Text(
                    text = selectedSlice?.category?.name ?: centerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = FormatUtils.formatMoney(
                        selectedSlice?.amount ?: totalExpense,
                        currencySymbol
                    ),
                    style = MonoMediumStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selectedSlice != null) {
                    Text(
                        text = String.format(Locale.US, "%.1f%%", selectedSlice.percentage),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(selectedSlice.category.colorHex),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            slices.forEachIndexed { index, slice ->
                val isSelected = index == selectedIndex
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        Color(slice.category.colorHex).copy(alpha = 0.12f)
                    } else {
                        surfaceColor
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (isSelected) Color(slice.category.colorHex) else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            selectedIndex = if (selectedIndex == index) -1 else index
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(slice.category.colorHex))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = slice.category.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f%%", slice.percentage),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                        Text(
                            text = FormatUtils.formatMoney(slice.amount, currencySymbol),
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SixMonthBarChart(
    points: List<MonthlyBarPoint>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return

    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex) }
    val heightProgress = remember(points) { Animatable(0f) }

    LaunchedEffect(points) {
        heightProgress.snapTo(0f)
        heightProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
    }

    val saldoColors = LocalSaldoColors.current
    val gridColor = MaterialTheme.colorScheme.outline
    val maxVal = points.maxOf { maxOf(it.incomeTotal, it.expenseTotal) }.coerceAtLeast(1.0)
    val selectedPoint = points.getOrNull(selectedIdx) ?: points.last()

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend + Selected Month Summary Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(saldoColors.income)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ingresos",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(saldoColors.expense)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Gastos",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = selectedPoint.monthYear.formattedTitle(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "+ ${FormatUtils.formatMoney(selectedPoint.incomeTotal, currencySymbol)}",
                style = MonoSmallStyle,
                color = saldoColors.income
            )
            Text(
                text = "- ${FormatUtils.formatMoney(selectedPoint.expenseTotal, currencySymbol)}",
                style = MonoSmallStyle,
                color = saldoColors.expense
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .pointerInput(points) {
                    detectTapGestures { tapOffset ->
                        val groupWidth = size.width / points.size.toFloat()
                        val idx = (tapOffset.x / groupWidth).toInt().coerceIn(0, points.lastIndex)
                        selectedIdx = idx
                    }
                }
        ) {
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            val gridSteps = 3
            for (i in 0..gridSteps) {
                val y = size.height * (i.toFloat() / gridSteps.toFloat())
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (i < gridSteps) dashEffect else null
                )
            }

            val groupWidth = size.width / points.size.toFloat()
            val barWidth = (groupWidth * 0.24f).coerceIn(8.dp.toPx(), 20.dp.toPx())
            val gap = 4.dp.toPx()

            points.forEachIndexed { index, point ->
                val centerX = groupWidth * index + groupWidth / 2f
                val isSelected = index == selectedIdx
                val barAlpha = if (isSelected) 1f else 0.55f

                val incomeHeight = ((point.incomeTotal / maxVal).toFloat() * (size.height - 8.dp.toPx())) * heightProgress.value
                val expenseHeight = ((point.expenseTotal / maxVal).toFloat() * (size.height - 8.dp.toPx())) * heightProgress.value

                if (incomeHeight > 0f) {
                    drawRoundRect(
                        color = saldoColors.income.copy(alpha = barAlpha),
                        topLeft = Offset(centerX - barWidth - gap / 2f, size.height - incomeHeight),
                        size = Size(barWidth, incomeHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }

                if (expenseHeight > 0f) {
                    drawRoundRect(
                        color = saldoColors.expense.copy(alpha = barAlpha),
                        topLeft = Offset(centerX + gap / 2f, size.height - expenseHeight),
                        size = Size(barWidth, expenseHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { index, point ->
                val isSelected = index == selectedIdx
                Text(
                    text = point.monthYear.shortLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedIdx = index }
                        .padding(vertical = 4.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
