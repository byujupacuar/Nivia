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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SaldoTopBar
import com.example.ui.model.LoanFilter
import com.example.ui.model.LoanItemUi
import com.example.ui.model.SaldoUiState
import com.example.ui.theme.LocalSaldoColors
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.util.FormatUtils

@Composable
fun LoansScreen(
    uiState: SaldoUiState,
    isDarkTheme: Boolean,
    onToggleDarkMode: () -> Unit,
    onFilterChange: (LoanFilter) -> Unit,
    onAddLoanClick: () -> Unit,
    onEditLoanClick: (LoanItemUi) -> Unit,
    onRecordPaymentClick: (LoanItemUi) -> Unit,
    onEditPaymentClick: (LoanItemUi, LoanPaymentEntity) -> Unit,
    onToggleSettledClick: (LoanEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val saldoColors = LocalSaldoColors.current
    val accountNamesById = remember(uiState.accounts) {
        uiState.accounts.associate { it.account.id to it.account.name }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item {
                SaldoTopBar(
                    title = "Préstamos",
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = onToggleDarkMode,
                    trailingAction = {
                        FilledTonalButton(
                            onClick = onAddLoanClick,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_loan_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Préstamo")
                        }
                    }
                )
            }

            // Net Loans Summary Cards
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LoanSummaryCard(
                        title = "Por cobrar",
                        subtitle = "Otorgados",
                        amount = FormatUtils.formatMoney(uiState.totalToCollect, uiState.currencySymbol),
                        accent = saldoColors.loanGranted,
                        modifier = Modifier.weight(1f)
                    )
                    LoanSummaryCard(
                        title = "Por pagar",
                        subtitle = "Recibidos",
                        amount = FormatUtils.formatMoney(uiState.totalToPay, uiState.currencySymbol),
                        accent = saldoColors.loanReceived,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Filter Chips
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LoanFilter.entries) { filter ->
                        FilterChip(
                            selected = uiState.loanFilter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("loan_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (uiState.loans.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Sin préstamos en esta vista",
                        subtitle = "Registra dinero que prestaste o te prestaron y lleva control de cada abono.",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            } else {
                items(uiState.loans, key = { it.loan.id }) { item ->
                    LoanCard(
                        item = item,
                        accountNamesById = accountNamesById,
                        currencySymbol = uiState.currencySymbol,
                        onCardClick = { onEditLoanClick(item) },
                        onRecordPayment = { onRecordPaymentClick(item) },
                        onEditPayment = { payment -> onEditPaymentClick(item, payment) },
                        onToggleSettled = { onToggleSettledClick(item.loan) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LoanSummaryCard(
    title: String,
    subtitle: String,
    amount: String,
    accent: Color,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = amount,
                style = MonoMediumStyle,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LoanCard(
    item: LoanItemUi,
    accountNamesById: Map<String, String>,
    currencySymbol: String,
    onCardClick: () -> Unit,
    onRecordPayment: () -> Unit,
    onEditPayment: (LoanPaymentEntity) -> Unit,
    onToggleSettled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val saldoColors = LocalSaldoColors.current
    val loan = item.loan
    val isGranted = loan.directionEnum == LoanDirection.GRANTED
    val accent = if (isGranted) saldoColors.loanGranted else saldoColors.loanReceived
    val directionTag = if (isGranted) "Otorgado · Te deben" else "Recibido · Debes"
    var showAllPayments by remember(loan.id) { mutableStateOf(false) }

    val animatedProgress by animateFloatAsState(
        targetValue = item.progressRatio,
        animationSpec = tween(450),
        label = "loan_progress_${loan.id}"
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = loan.personName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.personName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = directionTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (loan.dueDate != null) {
                            Text(
                                text = "Vence ${FormatUtils.formatShortDate(loan.dueDate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (loan.isSettled) "Saldado"
                        else FormatUtils.formatMoney(item.remainingAmount, currencySymbol),
                        style = MonoMediumStyle,
                        fontWeight = FontWeight.Bold,
                        color = if (loan.isSettled) saldoColors.income else accent
                    )
                    Text(
                        text = "de ${FormatUtils.formatMoney(loan.principalAmount, currencySymbol)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCardClick,
                    modifier = Modifier.testTag("edit_loan_${loan.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar préstamo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            val metaParts = buildList {
                add(FormatUtils.formatDate(loan.loanDate))
                item.accountName?.let { add("Cuenta: $it") }
                if (isGranted) {
                    item.expenseCategoryName?.let { add("Gasto: $it") }
                } else {
                    item.incomeCategoryName?.let { add("Ingreso: $it") }
                }
            }
            Text(
                text = metaParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            LinearProgressIndicator(
                progress = { if (loan.isSettled) 1f else animatedProgress },
                color = if (loan.isSettled) saldoColors.income else accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
            )

            if (loan.notes.isNotBlank()) {
                Text(
                    text = loan.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.payments.isNotEmpty()) {
                val visiblePayments = if (showAllPayments) item.payments else item.payments.take(3)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Abonos (${item.payments.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (item.payments.size > 3) {
                                TextButton(
                                    onClick = { showAllPayments = !showAllPayments },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(if (showAllPayments) "Ver menos" else "Ver todos")
                                }
                            }
                        }
                        visiblePayments.forEach { payment ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onEditPayment(payment) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp)
                                    .testTag("loan_payment_row_${payment.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val accLabel = payment.accountId?.let { accountNamesById[it] }
                                    val subtitle = buildString {
                                        append(FormatUtils.formatDate(payment.timestamp))
                                        if (!accLabel.isNullOrBlank()) {
                                            append(" · ")
                                            append(accLabel)
                                        }
                                        if (payment.note.isNotBlank()) {
                                            append(" · ")
                                            append(payment.note)
                                        }
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatMoney(payment.amount, currencySymbol),
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Editar abono",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!loan.isSettled) {
                    FilledTonalButton(
                        onClick = onRecordPayment,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("loan_abonar_${loan.id}"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Abonar")
                    }
                }
                OutlinedButton(
                    onClick = onToggleSettled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loan_settle_${loan.id}"),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (loan.isSettled) Icons.Rounded.Replay else Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (loan.isSettled) "Reabrir" else "Saldar")
                }
            }
        }
    }
}
