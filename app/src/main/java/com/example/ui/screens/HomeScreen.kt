package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccountEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSwitcherPill
import com.example.ui.components.SaldoTopBar
import com.example.ui.components.SectionHeaderRow
import com.example.ui.model.AccountItemUi
import com.example.ui.model.SaldoUiState
import com.example.ui.model.TransactionFilter
import com.example.ui.model.TransactionItemUi
import com.example.ui.theme.LocalSaldoColors
import com.example.ui.theme.MonoLargeStyle
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.util.FormatUtils

@Composable
fun HomeScreen(
    uiState: SaldoUiState,
    isDarkTheme: Boolean,
    onToggleDarkMode: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchChange: (String) -> Unit,
    onTransactionFilterChange: (TransactionFilter) -> Unit,
    onCategoryFilterToggle: (String) -> Unit,
    onAccountFilterToggle: (String) -> Unit,
    onAddAccountClick: () -> Unit,
    onEditAccountClick: (AccountEntity) -> Unit,
    onAddTransactionClick: () -> Unit,
    onTransferClick: () -> Unit,
    onEditTransactionClick: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
    onClearFilters: () -> Unit = {},
    onAccountBadgeClick: () -> Unit = {}
) {
    val saldoColors = LocalSaldoColors.current
    val focusManager = LocalFocusManager.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("home_lazy_column"),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item {
                SaldoTopBar(
                    title = "Nivia",
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = onToggleDarkMode,
                    leadingLogoResId = R.drawable.nivia_icon_foreground,
                    trailingAction = {
                        val googleAuth = uiState.googleAuth
                        Surface(
                            shape = CircleShape,
                            color = if (googleAuth.isSignedIn) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .testTag("home_google_account_pill")
                                .clip(CircleShape)
                                .clickable(onClick = onAccountBadgeClick)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (googleAuth.isSignedIn) {
                                        (googleAuth.displayName ?: googleAuth.email ?: "G")
                                            .trim()
                                            .take(1)
                                            .uppercase()
                                    } else {
                                        "G"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (googleAuth.isSignedIn) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                )
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MonthSwitcherPill(
                        monthYear = uiState.selectedMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth
                    )
                }
            }

            // Hero Balance Card
            item {
                val gradientBrush = Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDarkTheme) 0.35f else 0.45f)
                    )
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                        .clip(MaterialTheme.shapes.large)
                        .background(gradientBrush)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Balance del mes",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Total cuentas: ${FormatUtils.formatMoney(uiState.totalAccountsBalance, uiState.currencySymbol)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = FormatUtils.formatMoney(
                                amount = uiState.monthNetBalance,
                                currencySymbol = uiState.currencySymbol,
                                showSign = uiState.monthNetBalance > 0
                            ),
                            style = MonoLargeStyle,
                            color = if (uiState.monthNetBalance >= 0) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                saldoColors.expense
                            }
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SummaryMetricPill(
                                label = "Ingresos",
                                amount = FormatUtils.formatMoney(uiState.monthIncome, uiState.currencySymbol),
                                accent = saldoColors.income,
                                icon = Icons.Rounded.ArrowUpward,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricPill(
                                label = "Gastos",
                                amount = FormatUtils.formatMoney(uiState.monthExpense, uiState.currencySymbol),
                                accent = saldoColors.expense,
                                icon = Icons.Rounded.ArrowDownward,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Quick Actions
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Rounded.Add,
                        label = "Registrar",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onAddTransactionClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_tx")
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.SwapHoriz,
                        label = "Transferir",
                        accent = saldoColors.loanGranted,
                        onClick = onTransferClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_transfer_tx")
                    )
                }
            }

            // Accounts Carousel Section
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeaderRow(
                        title = "Cuentas (${uiState.accounts.size})",
                        actionLabel = "+ Nueva cuenta",
                        onActionClick = onAddAccountClick,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.accounts, key = { "account_card_${it.account.id}" }) { accItem ->
                            AccountSummaryCard(
                                item = accItem,
                                currencySymbol = uiState.currencySymbol,
                                isSelected = uiState.selectedAccountFilterId == accItem.account.id,
                                onToggleFilter = { onAccountFilterToggle(accItem.account.id) },
                                onEditClick = { onEditAccountClick(accItem.account) }
                            )
                        }
                    }
                }
            }

            // Transaction History Header + Search Bar + Filter Chips
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeaderRow(
                        title = "Movimientos (${uiState.monthTransactions.size})",
                        actionLabel = if (uiState.hasActiveTransactionFilters) "Limpiar filtros" else null,
                        onActionClick = onClearFilters,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Buscar por descripción, categoría o cuenta...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Buscar movimientos"
                            )
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.testTag("clear_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Limpiar búsqueda"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { focusManager.clearFocus() }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .testTag("home_search_input")
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(TransactionFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.transactionFilter == filter,
                                onClick = { onTransactionFilterChange(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                        items(uiState.categories, key = { "filter_${it.id}" }) { cat ->
                            val selected = uiState.selectedCategoryFilterId == cat.id
                            FilterChip(
                                selected = selected,
                                onClick = { onCategoryFilterToggle(cat.id) },
                                label = { Text(cat.name) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(cat.colorHex))
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (uiState.monthTransactions.isEmpty()) {
                item {
                    if (uiState.hasActiveTransactionFilters) {
                        EmptyStateCard(
                            icon = Icons.Rounded.SearchOff,
                            title = "Sin resultados que coincidan",
                            subtitle = "No hay movimientos en ${uiState.selectedMonth.formattedTitle()} para esa descripción, categoría o cuenta.",
                            actionLabel = "Limpiar filtros",
                            onActionClick = onClearFilters,
                            actionTestTag = "empty_clear_filters_button",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    } else {
                        EmptyStateCard(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "Sin movimientos en ${uiState.selectedMonth.formattedTitle()}",
                            subtitle = "Toca + para registrar un gasto o ingreso y asignarlo a una de tus cuentas.",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                items(
                    items = uiState.monthTransactions,
                    key = { it.transaction.id }
                ) { item ->
                    TransactionRowCard(
                        item = item,
                        currencySymbol = uiState.currencySymbol,
                        selectedAccountFilterId = uiState.selectedAccountFilterId,
                        onClick = { onEditTransactionClick(item.transaction) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountSummaryCard(
    item: AccountItemUi,
    currencySymbol: String,
    isSelected: Boolean,
    onToggleFilter: () -> Unit,
    onEditClick: () -> Unit
) {
    val account = item.account
    val accent = Color(account.colorHex)
    val saldoColors = LocalSaldoColors.current

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .width(176.dp)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.medium
            )
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggleFilter)
            .testTag("account_card_${account.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(
                    iconKey = account.iconKey,
                    colorHex = account.colorHex,
                    size = 34.dp,
                    iconSize = 18.dp
                )
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("edit_account_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar cuenta ${account.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = account.accountTypeEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = FormatUtils.formatMoney(item.currentBalance, currencySymbol),
                style = MonoMediumStyle,
                fontWeight = FontWeight.Bold,
                color = if (item.currentBalance >= 0) MaterialTheme.colorScheme.onSurface else saldoColors.expense,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SummaryMetricPill(
    label: String,
    amount: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = amount,
                    style = MonoSmallStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TransactionRowCard(
    item: TransactionItemUi,
    currencySymbol: String,
    selectedAccountFilterId: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val saldoColors = LocalSaldoColors.current
    val tx = item.transaction
    val cat = item.category
    val acc = item.account
    val destAcc = item.destinationAccount
    val isExpense = tx.typeEnum == TransactionType.EXPENSE
    val isTransfer = tx.typeEnum == TransactionType.TRANSFER

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("tx_row_${tx.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isTransfer) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(saldoColors.loanGranted.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Transferencia",
                        tint = saldoColors.loanGranted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                CategoryIconBadge(
                    iconKey = cat?.iconKey ?: "category",
                    colorHex = cat?.colorHex ?: 0xFF64748B
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isTransfer) {
                        val route = "${acc?.name ?: "Origen"} → ${destAcc?.name ?: "Destino"}"
                        "$route · ${FormatUtils.formatShortDate(tx.timestamp)}"
                    } else {
                        buildString {
                            append(cat?.name ?: "Sin categoría")
                            if (acc != null) {
                                append(" · ")
                                append(acc.name)
                            }
                            append(" · ")
                            append(FormatUtils.formatShortDate(tx.timestamp))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                val (amountText, amountColor) = when {
                    isTransfer -> {
                        when (selectedAccountFilterId) {
                            tx.destinationAccountId -> "+${FormatUtils.formatMoney(tx.amount, currencySymbol)}" to saldoColors.income
                            tx.accountId -> "-${FormatUtils.formatMoney(tx.amount, currencySymbol)}" to saldoColors.expense
                            else -> FormatUtils.formatMoney(tx.amount, currencySymbol) to saldoColors.loanGranted
                        }
                    }
                    isExpense -> "-${FormatUtils.formatMoney(tx.amount, currencySymbol)}" to saldoColors.expense
                    else -> "+${FormatUtils.formatMoney(tx.amount, currencySymbol)}" to saldoColors.income
                }
                Text(
                    text = amountText,
                    style = MonoMediumStyle,
                    color = amountColor
                )
                Text(
                    text = "Editar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
