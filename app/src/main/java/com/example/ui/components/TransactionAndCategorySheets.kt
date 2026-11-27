package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountEntity
import com.example.data.model.AccountType
import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.ui.theme.CategoryColorSwatches
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    initialTransaction: TransactionEntity?,
    defaultType: TransactionType = TransactionType.EXPENSE,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String,
        title: String,
        amount: Double,
        type: TransactionType,
        categoryId: String?,
        accountId: String,
        destinationAccountId: String?,
        timestamp: Long,
        notes: String
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onRequestNewCategory: (TransactionType) -> Unit,
    onRequestNewAccount: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(initialTransaction, defaultType) {
        mutableStateOf(initialTransaction?.typeEnum ?: defaultType)
    }
    var amountText by remember(initialTransaction) {
        mutableStateOf(
            if (initialTransaction != null) initialTransaction.amount.toString() else ""
        )
    }
    var title by remember(initialTransaction, defaultType) {
        mutableStateOf(
            initialTransaction?.title
                ?: if (defaultType == TransactionType.TRANSFER) "Transferencia" else ""
        )
    }
    var notes by remember(initialTransaction) {
        mutableStateOf(initialTransaction?.notes ?: "")
    }
    var timestamp by remember(initialTransaction) {
        mutableLongStateOf(initialTransaction?.timestamp ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val matchingCategories = remember(categories, type) {
        if (type == TransactionType.TRANSFER) emptyList() else categories.filter { it.typeEnum == type }
    }
    var selectedCategoryId by remember(initialTransaction, matchingCategories) {
        val initialId = initialTransaction?.categoryId
        val valid = matchingCategories.any { it.id == initialId }
        mutableStateOf(
            if (valid && initialId != null) initialId else (matchingCategories.firstOrNull()?.id ?: "")
        )
    }

    var selectedAccountId by remember(initialTransaction, accounts) {
        val initialAccId = initialTransaction?.accountId
        val valid = accounts.any { it.id == initialAccId }
        mutableStateOf(
            if (valid && initialAccId != null) initialAccId else (accounts.firstOrNull()?.id ?: "")
        )
    }

    var selectedDestAccountId by remember(initialTransaction, accounts) {
        val initialDestId = initialTransaction?.destinationAccountId
        val valid = initialDestId != null && accounts.any { it.id == initialDestId }
        val fallbackDest = accounts.firstOrNull { it.id != selectedAccountId }?.id
            ?: accounts.firstOrNull()?.id ?: ""
        mutableStateOf(if (valid && initialDestId != null) initialDestId else fallbackDest)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        initialTransaction != null -> "Editar movimiento"
                        type == TransactionType.TRANSFER -> "Nueva transferencia"
                        else -> "Nuevo movimiento"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                if (initialTransaction != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete(initialTransaction.id)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("delete_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar movimiento",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = type == TransactionType.EXPENSE,
                    onClick = {
                        type = TransactionType.EXPENSE
                        if (title == "Transferencia") title = ""
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    modifier = Modifier.testTag("tx_type_expense")
                ) {
                    Text("Gasto", maxLines = 1)
                }
                SegmentedButton(
                    selected = type == TransactionType.INCOME,
                    onClick = {
                        type = TransactionType.INCOME
                        if (title == "Transferencia") title = ""
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    modifier = Modifier.testTag("tx_type_income")
                ) {
                    Text("Ingreso", maxLines = 1)
                }
                SegmentedButton(
                    selected = type == TransactionType.TRANSFER,
                    onClick = {
                        type = TransactionType.TRANSFER
                        if (title.isBlank()) title = "Transferencia"
                        if (selectedDestAccountId == selectedAccountId || selectedDestAccountId.isBlank()) {
                            selectedDestAccountId = accounts.firstOrNull { it.id != selectedAccountId }?.id
                                ?: selectedAccountId
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    modifier = Modifier.testTag("tx_type_transfer")
                ) {
                    Text("Transferir", maxLines = 1)
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    val filtered = raw.replace(',', '.')
                    if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = filtered
                    }
                },
                label = { Text("Monto ($currencySymbol)") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Concepto") },
                placeholder = {
                    Text(
                        if (type == TransactionType.TRANSFER) "Ej. Retiro cajero, Pago tarjeta"
                        else "Ej. Supermercado, Nómina, Café"
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_title_input")
            )

            // Source Account Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (type == TransactionType.TRANSFER) "Cuenta origen" else "Cuenta",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onRequestNewAccount,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nueva cuenta")
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(accounts, key = { "acc_${it.id}" }) { acc ->
                        val selected = acc.id == selectedAccountId
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedAccountId = acc.id
                                if (type == TransactionType.TRANSFER && selectedDestAccountId == acc.id) {
                                    accounts.firstOrNull { it.id != acc.id }?.let { other ->
                                        selectedDestAccountId = other.id
                                    }
                                }
                            },
                            label = { Text(acc.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = CategoryIconMapper.iconForKey(acc.iconKey),
                                    contentDescription = null,
                                    tint = Color(acc.colorHex),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }
            }

            if (type == TransactionType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cuenta destino",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(accounts, key = { "dest_acc_${it.id}" }) { acc ->
                            val selected = acc.id == selectedDestAccountId
                            FilterChip(
                                selected = selected,
                                onClick = { selectedDestAccountId = acc.id },
                                enabled = acc.id != selectedAccountId,
                                label = { Text(acc.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = CategoryIconMapper.iconForKey(acc.iconKey),
                                        contentDescription = null,
                                        tint = Color(acc.colorHex),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                    if (accounts.size < 2) {
                        Text(
                            text = "Necesitas al menos 2 cuentas para transferir. Crea otra cuenta arriba.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (selectedDestAccountId == selectedAccountId) {
                        Text(
                            text = "La cuenta destino debe ser distinta a la cuenta origen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                // Category Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Categoría",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { onRequestNewCategory(type) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Nueva categoría")
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(matchingCategories, key = { it.id }) { cat ->
                            val selected = cat.id == selectedCategoryId
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = CategoryIconMapper.iconForKey(cat.iconKey),
                                        contentDescription = null,
                                        tint = Color(cat.colorHex),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Fecha: ${FormatUtils.formatDate(timestamp)}")
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notas (opcional)") },
                maxLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
            val canSave = parsedAmount > 0.0 && selectedAccountId.isNotBlank() && if (type == TransactionType.TRANSFER) {
                accounts.size >= 2 && selectedDestAccountId.isNotBlank() && selectedDestAccountId != selectedAccountId
            } else {
                title.isNotBlank() && selectedCategoryId.isNotBlank()
            }

            Button(
                onClick = {
                    onSave(
                        initialTransaction?.id.orEmpty(),
                        title,
                        parsedAmount,
                        type,
                        if (type == TransactionType.TRANSFER) null else selectedCategoryId,
                        selectedAccountId,
                        if (type == TransactionType.TRANSFER) selectedDestAccountId else null,
                        timestamp,
                        notes
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_transaction_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    when {
                        initialTransaction != null -> "Actualizar movimiento"
                        type == TransactionType.TRANSFER -> "Realizar transferencia"
                        else -> "Guardar movimiento"
                    }
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = timestamp)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { timestamp = it }
                        showDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountEditorDialog(
    initialAccount: AccountEntity?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String,
        name: String,
        accountType: AccountType,
        initialBalance: Double,
        colorHex: Long,
        iconKey: String
    ) -> Unit,
    onDelete: ((AccountEntity) -> Unit)? = null
) {
    var name by remember(initialAccount) { mutableStateOf(initialAccount?.name ?: "") }
    var accountType by remember(initialAccount) {
        mutableStateOf(initialAccount?.accountTypeEnum ?: AccountType.BANK)
    }
    var balanceText by remember(initialAccount) {
        mutableStateOf(
            if (initialAccount != null && initialAccount.initialBalance != 0.0) {
                initialAccount.initialBalance.toString()
            } else {
                ""
            }
        )
    }
    var colorHex by remember(initialAccount) {
        mutableLongStateOf(initialAccount?.colorHex ?: CategoryColorSwatches[1])
    }
    var iconKey by remember(initialAccount) {
        mutableStateOf(initialAccount?.iconKey ?: accountType.defaultIconKey)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialAccount == null) "Nueva cuenta" else "Editar cuenta",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la cuenta") },
                    placeholder = { Text("Ej. BBVA Débito, Efectivo, Caja") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input")
                )

                Text(
                    text = "Tipo de cuenta",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = accountType == t,
                            onClick = {
                                accountType = t
                                if (initialAccount == null) {
                                    iconKey = t.defaultIconKey
                                }
                            },
                            label = { Text(t.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { raw ->
                        val filtered = raw.replace(',', '.')
                        if (filtered.isEmpty() || filtered == "-" || filtered.matches(Regex("^-?\\d*\\.?\\d{0,2}$"))) {
                            balanceText = filtered
                        }
                    },
                    label = { Text("Saldo inicial ($currencySymbol)") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_initial_balance_input")
                )

                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryColorSwatches.forEach { swatch ->
                        val isSelected = swatch == colorHex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = swatch },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Seleccionado",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Ícono",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconMapper.accountOptions.forEach { opt ->
                        val isSelected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) Color(colorHex).copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) Color(colorHex) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (isSelected) Color(colorHex) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val balance = balanceText.toDoubleOrNull() ?: 0.0
                    onSave(
                        initialAccount?.id.orEmpty(),
                        name,
                        accountType,
                        balance,
                        colorHex,
                        iconKey
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            Row {
                if (initialAccount != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete(initialAccount)
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Eliminar")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorDialog(
    initialCategory: CategoryEntity?,
    defaultType: TransactionType,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String,
        name: String,
        colorHex: Long,
        iconKey: String,
        type: TransactionType,
        monthlyBudget: Double
    ) -> Unit,
    onDelete: ((CategoryEntity) -> Unit)? = null
) {
    var name by remember(initialCategory) { mutableStateOf(initialCategory?.name ?: "") }
    var type by remember(initialCategory) { mutableStateOf(initialCategory?.typeEnum ?: defaultType) }
    var colorHex by remember(initialCategory) {
        mutableLongStateOf(initialCategory?.colorHex ?: CategoryColorSwatches.first())
    }
    var iconKey by remember(initialCategory) {
        mutableStateOf(initialCategory?.iconKey ?: CategoryIconMapper.options.first().key)
    }
    var budgetText by remember(initialCategory) {
        mutableStateOf(
            if (initialCategory != null && initialCategory.monthlyBudget > 0.0) {
                initialCategory.monthlyBudget.toString()
            } else {
                ""
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialCategory == null) "Nueva categoría" else "Editar categoría",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = type == TransactionType.EXPENSE,
                        onClick = { type = TransactionType.EXPENSE },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Gasto") }
                    SegmentedButton(
                        selected = type == TransactionType.INCOME,
                        onClick = { type = TransactionType.INCOME },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Ingreso") }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de categoría") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_name_input")
                )

                if (type == TransactionType.EXPENSE) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { raw ->
                            val filtered = raw.replace(',', '.')
                            if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                budgetText = filtered
                            }
                        },
                        label = { Text("Presupuesto mensual ($currencySymbol, opcional)") },
                        placeholder = { Text("Sin límite") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryColorSwatches.forEach { swatch ->
                        val isSelected = swatch == colorHex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = swatch },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Seleccionado",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Ícono",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconMapper.options.forEach { opt ->
                        val isSelected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) Color(colorHex).copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) Color(colorHex) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (isSelected) Color(colorHex) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val budgetVal = budgetText.toDoubleOrNull() ?: 0.0
                    onSave(
                        initialCategory?.id.orEmpty(),
                        name,
                        colorHex,
                        iconKey,
                        type,
                        if (type == TransactionType.EXPENSE) budgetVal else 0.0
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_category_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            Row {
                if (initialCategory != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete(initialCategory)
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Eliminar")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        }
    )
}

@Composable
fun BudgetLimitDialog(
    category: CategoryEntity,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onEditCategory: () -> Unit,
    onSave: (Double) -> Unit
) {
    var budgetText by remember(category) {
        mutableStateOf(
            if (category.monthlyBudget > 0.0) category.monthlyBudget.toString() else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Presupuesto: ${category.name}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Define un tope mensual para recibir alertas visuales de consumo. Déjalo vacío o en 0 para quitar el límite.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { raw ->
                        val filtered = raw.replace(',', '.')
                        if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            budgetText = filtered
                        }
                    },
                    label = { Text("Límite mensual ($currencySymbol)") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_limit_input")
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onEditCategory()
                    }
                ) {
                    Text("Editar nombre, color o ícono de la categoría")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = budgetText.toDoubleOrNull() ?: 0.0
                    onSave(value)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_budget_button")
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
