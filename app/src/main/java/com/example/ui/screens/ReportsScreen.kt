package com.example.ui.screens

import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSwitcherPill
import com.example.ui.components.MonthlyDonutChart
import com.example.ui.components.SaldoTopBar
import com.example.ui.components.SixMonthBarChart
import com.example.ui.model.ReportPeriodPreset
import com.example.ui.model.SaldoUiState
import com.example.ui.theme.LocalSaldoColors
import com.example.ui.theme.MonoMediumStyle
import com.example.util.DateRangeUtils
import com.example.util.FormatUtils

private enum class EditingRangeBound {
    START,
    END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    uiState: SaldoUiState,
    isDarkTheme: Boolean,
    onToggleDarkMode: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onReportPresetChange: (ReportPeriodPreset) -> Unit = {},
    onCustomDateRangeChange: (Long, Long) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val saldoColors = LocalSaldoColors.current
    var sliceTab by remember { mutableIntStateOf(0) } // 0 = Gastos reales, 1 = Ingresos reales
    var editingBound by remember { mutableStateOf<EditingRangeBound?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("reports_lazy_column"),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item {
                SaldoTopBar(
                    title = "Reportes",
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = onToggleDarkMode
                )
            }

            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ReportPeriodPreset.entries) { preset ->
                        FilterChip(
                            selected = uiState.reportPreset == preset,
                            onClick = { onReportPresetChange(preset) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("report_preset_${preset.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.reportPreset == ReportPeriodPreset.MONTH) {
                        MonthSwitcherPill(
                            monthYear = uiState.selectedMonth,
                            onPreviousMonth = onPreviousMonth,
                            onNextMonth = onNextMonth
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingBound = EditingRangeBound.START },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("report_range_start_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "Fecha desde",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${FormatUtils.formatDate(uiState.reportStartMillis)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = { editingBound = EditingRangeBound.END },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("report_range_end_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "Fecha hasta",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${FormatUtils.formatDate(uiState.reportEndMillis)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    Text(
                        text = "Basado en tus movimientos reales (${uiState.monthMovementCount} · ${uiState.reportPeriodLabel}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reports_movements_subtitle")
                    )
                }
            }

            // Movement-only KPI Grid: Ingresos, Gastos, Ahorro neto, Tasa ahorro
            item {
                val savingsRate = if (uiState.monthIncome > 0.0) {
                    (((uiState.monthIncome - uiState.monthExpense) / uiState.monthIncome) * 100.0).toInt()
                } else 0

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReportKpiCard(
                            label = "Ingresos (${uiState.monthIncomeCount})",
                            value = FormatUtils.formatMoney(uiState.monthIncome, uiState.currencySymbol),
                            accent = saldoColors.income,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_income")
                        )
                        ReportKpiCard(
                            label = "Gastos (${uiState.monthExpenseCount})",
                            value = FormatUtils.formatMoney(uiState.monthExpense, uiState.currencySymbol),
                            accent = saldoColors.expense,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_expense")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReportKpiCard(
                            label = "Ahorro neto",
                            value = FormatUtils.formatMoney(uiState.monthNetBalance, uiState.currencySymbol),
                            accent = if (uiState.monthNetBalance >= 0) saldoColors.income else saldoColors.expense,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_net")
                        )
                        ReportKpiCard(
                            label = "Tasa ahorro",
                            value = "$savingsRate%",
                            accent = if (savingsRate >= 0) MaterialTheme.colorScheme.primary else saldoColors.expense,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_rate")
                        )
                    }
                }
            }

            // Category Donut Chart Card (Expenses vs Incomes from actual movements)
            item {
                val showingExpenses = sliceTab == 0
                val activeSlices = if (showingExpenses) uiState.categorySlices else uiState.incomeCategorySlices
                val activeTotal = if (showingExpenses) uiState.monthExpense else uiState.monthIncome

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (showingExpenses) {
                                    "Gastos por categoría"
                                } else {
                                    "Ingresos por categoría"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Toca un segmento o categoría para inspeccionar el detalle en ${uiState.reportPeriodLabel}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = showingExpenses,
                                onClick = { sliceTab = 0 },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("report_tab_expenses")
                            ) {
                                Text("Gastos (${uiState.monthExpenseCount})", maxLines = 1)
                            }
                            SegmentedButton(
                                selected = !showingExpenses,
                                onClick = { sliceTab = 1 },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("report_tab_incomes")
                            ) {
                                Text("Ingresos (${uiState.monthIncomeCount})", maxLines = 1)
                            }
                        }

                        if (activeSlices.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Rounded.DonutLarge,
                                title = if (showingExpenses) {
                                    "Sin gastos en ${uiState.reportPeriodLabel}"
                                } else {
                                    "Sin ingresos en ${uiState.reportPeriodLabel}"
                                },
                                subtitle = if (showingExpenses) {
                                    "Registra gastos para visualizar la distribución por categoría."
                                } else {
                                    "Registra ingresos para visualizar la distribución por categoría."
                                }
                            )
                        } else {
                            MonthlyDonutChart(
                                slices = activeSlices,
                                totalExpense = activeTotal,
                                currencySymbol = uiState.currencySymbol,
                                centerLabel = if (showingExpenses) "Gasto total" else "Ingreso total"
                            )
                        }
                    }
                }
            }

            // 6-Month Bar Chart Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "Tendencia últimos 6 meses",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Comparativa mensual basada en ingresos y gastos reales.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        SixMonthBarChart(
                            points = uiState.sixMonthSeries,
                            currencySymbol = uiState.currencySymbol
                        )
                    }
                }
            }
        }

        editingBound?.let { bound ->
            val initialLocal = if (bound == EditingRangeBound.START) {
                uiState.reportStartMillis
            } else {
                uiState.reportEndMillis
            }
            val datePickerState = rememberDatePickerState(
                initialSelectedDateMillis = DateRangeUtils.localMillisToUtcPickerMillis(initialLocal)
            )
            DatePickerDialog(
                onDismissRequest = { editingBound = null },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val selectedUtc = datePickerState.selectedDateMillis
                            if (selectedUtc != null) {
                                val selectedLocal = DateRangeUtils.utcPickerMillisToLocalDayStart(selectedUtc)
                                val newStart = if (bound == EditingRangeBound.START) selectedLocal else uiState.reportStartMillis
                                val newEnd = if (bound == EditingRangeBound.END) selectedLocal else uiState.reportEndMillis
                                onCustomDateRangeChange(newStart, newEnd)
                            }
                            editingBound = null
                        },
                        modifier = Modifier.testTag("report_date_picker_confirm")
                    ) {
                        Text("Aplicar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingBound = null }) {
                        Text("Cancelar")
                    }
                }
            ) {
                DatePicker(
                    state = datePickerState,
                    title = {
                        Text(
                            text = if (bound == EditingRangeBound.START) {
                                "Selecciona fecha desde"
                            } else {
                                "Selecciona fecha hasta"
                            },
                            modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ReportKpiCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoMediumStyle,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}
