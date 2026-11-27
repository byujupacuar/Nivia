package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PieChartOutline
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSwitcherPill
import com.example.ui.components.SaldoTopBar
import com.example.ui.model.BudgetHealth
import com.example.ui.model.CategoryBudgetUi
import com.example.ui.model.SaldoUiState
import com.example.ui.theme.LocalSaldoColors
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.util.FormatUtils
import kotlin.math.roundToInt

private enum class BudgetViewFilter(val label: String) {
    ALL("Todas"),
    WITH_LIMIT("Con límite"),
    SAVED("Con ahorro"),
    EXCEEDED("Excedidas")
}

private enum class CategoryTypeFilter(val label: String) {
    ALL("Todas"),
    EXPENSE("Gastos"),
    INCOME("Ingresos")
}

@Composable
fun BudgetsScreen(
    uiState: SaldoUiState,
    isDarkTheme: Boolean,
    onToggleDarkMode: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onEditBudgetClick: (CategoryEntity) -> Unit,
    onNewCategoryClick: () -> Unit,
    onEditCategoryClick: (CategoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Presupuestos, 1 = Categorías
    var budgetFilter by remember { mutableStateOf(BudgetViewFilter.ALL) }
    var categoryTypeFilter by remember { mutableStateOf(CategoryTypeFilter.ALL) }
    val saldoColors = LocalSaldoColors.current

    val expenseCategories = remember(uiState.categories) {
        uiState.categories.filter { it.typeEnum == TransactionType.EXPENSE }
    }
    val incomeCategories = remember(uiState.categories) {
        uiState.categories.filter { it.typeEnum == TransactionType.INCOME }
    }

    val filteredBudgets = remember(uiState.categoryBudgets, budgetFilter) {
        when (budgetFilter) {
            BudgetViewFilter.ALL -> uiState.categoryBudgets
            BudgetViewFilter.WITH_LIMIT -> uiState.categoryBudgets.filter { it.category.monthlyBudget > 0.0 }
            BudgetViewFilter.SAVED -> uiState.categoryBudgets.filter {
                it.category.monthlyBudget > 0.0 && it.spentAmount <= it.category.monthlyBudget
            }
            BudgetViewFilter.EXCEEDED -> uiState.categoryBudgets.filter { it.health == BudgetHealth.EXCEEDED }
        }
    }

    val healthyCount = remember(uiState.categoryBudgets) {
        uiState.categoryBudgets.count { it.health == BudgetHealth.HEALTHY }
    }
    val cautionCount = remember(uiState.categoryBudgets) {
        uiState.categoryBudgets.count { it.health == BudgetHealth.CAUTION }
    }
    val exceededCount = remember(uiState.categoryBudgets) {
        uiState.categoryBudgets.count { it.health == BudgetHealth.EXCEEDED }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("budgets_lazy_column"),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item {
                SaldoTopBar(
                    title = "Presupuestos",
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = onToggleDarkMode,
                    trailingAction = {
                        FilledTonalButton(
                            onClick = onNewCategoryClick,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_category_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Categoría")
                        }
                    }
                )
            }

            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("tab_budgets")
                    ) { Text("Presupuesto mensual") }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("tab_categories")
                    ) { Text("Categorías (${uiState.categories.size})") }
                }
            }

            if (selectedTab == 0) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MonthSwitcherPill(
                            monthYear = uiState.selectedMonth,
                            onPreviousMonth = onPreviousMonth,
                            onNextMonth = onNextMonth
                        )
                    }
                }

                // Overall Monthly Budget Card
                item {
                    val totalRatio = if (uiState.totalBudgeted > 0.0) {
                        (uiState.totalSpentInBudgeted / uiState.totalBudgeted).toFloat().coerceIn(0f, 1f)
                    } else 0f
                    val animatedRatio by animateFloatAsState(
                        targetValue = totalRatio,
                        animationSpec = tween(500),
                        label = "overall_budget_ratio"
                    )
                    val remaining = uiState.totalBudgeted - uiState.totalSpentInBudgeted
                    val barColor = when {
                        uiState.totalBudgeted <= 0.0 -> MaterialTheme.colorScheme.primary
                        uiState.totalSpentInBudgeted >= uiState.totalBudgeted -> saldoColors.expense
                        totalRatio >= 0.75f -> saldoColors.caution
                        else -> saldoColors.income
                    }

                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Progreso mensual global",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (uiState.totalBudgeted > 0.0) {
                                        "${((uiState.totalSpentInBudgeted / uiState.totalBudgeted) * 100).roundToInt()}%"
                                    } else "Sin definir",
                                    style = MonoSmallStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = barColor
                                )
                            }

                            if (uiState.totalBudgeted > 0.0) {
                                val overallIsSaved = remaining >= 0.0
                                val overallOutcomeColor = if (overallIsSaved) saldoColors.income else saldoColors.expense
                                val overallOutcomeLabel = if (overallIsSaved) "Ahorro" else "Sobrepasado"

                                LinearProgressIndicator(
                                    progress = { animatedRatio },
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .testTag("overall_budget_progress")
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Gasto actual",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = FormatUtils.formatMoney(uiState.totalSpentInBudgeted, uiState.currencySymbol),
                                                style = MonoSmallStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Presupuesto",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = FormatUtils.formatMoney(uiState.totalBudgeted, uiState.currencySymbol),
                                                style = MonoSmallStyle,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = overallOutcomeColor.copy(alpha = 0.16f),
                                                modifier = Modifier.testTag("overall_budget_outcome_badge")
                                            ) {
                                                Text(
                                                    text = overallOutcomeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = overallOutcomeColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = FormatUtils.formatMoney(kotlin.math.abs(remaining), uiState.currencySymbol),
                                                style = MonoSmallStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = overallOutcomeColor
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BudgetStatusMiniBadge("En rango: $healthyCount", saldoColors.income)
                                    BudgetStatusMiniBadge("Alerta: $cautionCount", saldoColors.caution)
                                    BudgetStatusMiniBadge("Excedidos: $exceededCount", saldoColors.expense)
                                }
                            } else {
                                Text(
                                    text = "Toca cualquier categoría abajo para asignar su límite mensual y comparar el gasto real con su barra de progreso.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Filter chips for budgeted categories
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(BudgetViewFilter.entries) { filter ->
                            FilterChip(
                                selected = budgetFilter == filter,
                                onClick = { budgetFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("budget_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredBudgets.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PieChartOutline,
                            title = if (budgetFilter == BudgetViewFilter.ALL) {
                                "Sin categorías de gasto"
                            } else {
                                "Sin categorías en este filtro"
                            },
                            subtitle = if (budgetFilter == BudgetViewFilter.ALL) {
                                "Crea una categoría de gasto para configurar su presupuesto mensual."
                            } else {
                                "Cambia el filtro o asigna límites mensuales a tus categorías de gasto."
                            },
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                } else {
                    items(filteredBudgets, key = { it.category.id }) { budgetItem ->
                        CategoryBudgetCard(
                            item = budgetItem,
                            currencySymbol = uiState.currencySymbol,
                            onEditBudget = { onEditBudgetClick(budgetItem.category) },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(CategoryTypeFilter.entries) { filter ->
                            val countSuffix = when (filter) {
                                CategoryTypeFilter.ALL -> " (${uiState.categories.size})"
                                CategoryTypeFilter.EXPENSE -> " (${expenseCategories.size})"
                                CategoryTypeFilter.INCOME -> " (${incomeCategories.size})"
                            }
                            FilterChip(
                                selected = categoryTypeFilter == filter,
                                onClick = { categoryTypeFilter = filter },
                                label = { Text("${filter.label}$countSuffix") },
                                modifier = Modifier.testTag("cat_type_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (categoryTypeFilter == CategoryTypeFilter.ALL || categoryTypeFilter == CategoryTypeFilter.EXPENSE) {
                    item {
                        CategorySectionHeader(
                            title = "Gastos (${expenseCategories.size})",
                            accent = saldoColors.expense,
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .testTag("categories_expense_header")
                        )
                    }
                    if (expenseCategories.isEmpty()) {
                        item {
                            Text(
                                text = "Aún no tienes categorías de gasto.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        items(expenseCategories, key = { "cat_manage_exp_${it.id}" }) { cat ->
                            CategoryManageCard(
                                category = cat,
                                currencySymbol = uiState.currencySymbol,
                                onClick = { onEditCategoryClick(cat) },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp, vertical = 5.dp)
                                    .testTag("category_manage_card_${cat.id}")
                            )
                        }
                    }
                }

                if (categoryTypeFilter == CategoryTypeFilter.ALL || categoryTypeFilter == CategoryTypeFilter.INCOME) {
                    item {
                        CategorySectionHeader(
                            title = "Ingresos (${incomeCategories.size})",
                            accent = saldoColors.income,
                            modifier = Modifier
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = if (categoryTypeFilter == CategoryTypeFilter.ALL) 14.dp else 6.dp,
                                    bottom = 6.dp
                                )
                                .testTag("categories_income_header")
                        )
                    }
                    if (incomeCategories.isEmpty()) {
                        item {
                            Text(
                                text = "Aún no tienes categorías de ingreso.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        items(incomeCategories, key = { "cat_manage_inc_${it.id}" }) { cat ->
                            CategoryManageCard(
                                category = cat,
                                currencySymbol = uiState.currencySymbol,
                                onClick = { onEditCategoryClick(cat) },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp, vertical = 5.dp)
                                    .testTag("category_manage_card_${cat.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySectionHeader(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BudgetStatusMiniBadge(
    label: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CategoryBudgetCard(
    item: CategoryBudgetUi,
    currencySymbol: String,
    onEditBudget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val saldoColors = LocalSaldoColors.current
    val cat = item.category
    val hasLimit = cat.monthlyBudget > 0.0
    val rawPercent = if (hasLimit) {
        ((item.spentAmount / cat.monthlyBudget) * 100.0).roundToInt()
    } else 0
    val animatedProgress by animateFloatAsState(
        targetValue = if (hasLimit) item.progressRatio else 0f,
        animationSpec = tween(450),
        label = "cat_budget_${cat.id}"
    )

    val statusColor = when (item.health) {
        BudgetHealth.NO_LIMIT -> MaterialTheme.colorScheme.onSurfaceVariant
        BudgetHealth.HEALTHY -> saldoColors.income
        BudgetHealth.CAUTION -> saldoColors.caution
        BudgetHealth.EXCEEDED -> saldoColors.expense
    }
    val statusLabel = when (item.health) {
        BudgetHealth.NO_LIMIT -> "Sin límite"
        BudgetHealth.HEALTHY -> "En rango"
        BudgetHealth.CAUTION -> "Cerca del límite"
        BudgetHealth.EXCEEDED -> "Excedido"
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onEditBudget)
            .testTag("budget_card_${cat.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(iconKey = cat.iconKey, colorHex = cat.colorHex)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (hasLimit) "$statusLabel · $rawPercent%" else statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasLimit) {
                            "Gastado: ${FormatUtils.formatMoney(item.spentAmount, currencySymbol)} · Límite: ${FormatUtils.formatMoney(cat.monthlyBudget, currencySymbol)}"
                        } else {
                            "Gastado este mes: ${FormatUtils.formatMoney(item.spentAmount, currencySymbol)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatMoney(item.spentAmount, currencySymbol),
                        style = MonoMediumStyle,
                        fontWeight = FontWeight.Bold,
                        color = if (item.health == BudgetHealth.EXCEEDED) saldoColors.expense else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hasLimit) {
                            "de ${FormatUtils.formatMoney(cat.monthlyBudget, currencySymbol)}"
                        } else {
                            "Definir límite"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasLimit) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (hasLimit) statusColor else MaterialTheme.colorScheme.outline,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .testTag("budget_progress_${cat.id}")
            )

            // Direct comparison column bar: Actual Spent vs Monthly Budget -> Ahorro / Sobrepasado
            val isSaved = hasLimit && item.spentAmount <= cat.monthlyBudget
            val outcomeColor = when {
                !hasLimit -> MaterialTheme.colorScheme.onSurfaceVariant
                isSaved -> saldoColors.income
                else -> saldoColors.expense
            }
            val outcomeLabel = when {
                !hasLimit -> "Sin definir"
                isSaved -> "Ahorro"
                else -> "Sobrepasado"
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_comparison_${cat.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gasto actual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormatUtils.formatMoney(item.spentAmount, currencySymbol),
                            style = MonoSmallStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Presupuesto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (hasLimit) {
                                FormatUtils.formatMoney(cat.monthlyBudget, currencySymbol)
                            } else {
                                "Sin límite"
                            },
                            style = MonoSmallStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasLimit) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = outcomeColor.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("budget_outcome_badge_${cat.id}")
                        ) {
                            Text(
                                text = outcomeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = outcomeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (hasLimit) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatUtils.formatMoney(kotlin.math.abs(item.remainingAmount), currencySymbol),
                                style = MonoSmallStyle,
                                fontWeight = FontWeight.Bold,
                                color = outcomeColor
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hasLimit) {
                        if (item.remainingAmount >= 0.0) {
                            "Ahorro disponible: ${FormatUtils.formatMoney(item.remainingAmount, currencySymbol)}"
                        } else {
                            "Excedido por: ${FormatUtils.formatMoney(-item.remainingAmount, currencySymbol)}"
                        }
                    } else {
                        "Toca para fijar límite mensual"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasLimit) outcomeColor else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
                if (hasLimit) {
                    Text(
                        text = "Toca para editar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryManageCard(
    category: CategoryEntity,
    currencySymbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(iconKey = category.iconKey, colorHex = category.colorHex)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val subtitle = buildString {
                    append(if (category.typeEnum == TransactionType.EXPENSE) "Gasto" else "Ingreso")
                    if (category.monthlyBudget > 0.0) {
                        append(" · Presupuesto: ")
                        append(FormatUtils.formatMoney(category.monthlyBudget, currencySymbol))
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Editar categoría",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(16.dp)
                )
            }
        }
    }
}
