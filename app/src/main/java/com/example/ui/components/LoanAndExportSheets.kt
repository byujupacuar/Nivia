package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.export.CsvExportScope
import com.example.data.model.AccountEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionType
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanEditorSheet(
    initialLoan: LoanEntity?,
    initialPaymentsCount: Int = 0,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String,
        personName: String,
        direction: LoanDirection,
        principalAmount: Double,
        paidAmount: Double,
        createdAt: Long,
        dueDate: Long?,
        accountId: String?,
        incomeCategoryId: String?,
        expenseCategoryId: String?,
        transactionId: String?,
        recordAccountMovement: Boolean,
        notes: String
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var direction by remember(initialLoan) {
        mutableStateOf(initialLoan?.directionEnum ?: LoanDirection.RECEIVED)
    }
    var personName by remember(initialLoan) {
        mutableStateOf(initialLoan?.personName ?: "")
    }
    var principalText by remember(initialLoan) {
        mutableStateOf(initialLoan?.principalAmount?.toString() ?: "")
    }
    var paidText by remember(initialLoan) {
        mutableStateOf(
            if (initialLoan != null && initialLoan.paidAmount > 0.0) initialLoan.paidAmount.toString() else ""
        )
    }
    var loanDate by remember(initialLoan) {
        mutableLongStateOf(initialLoan?.loanDate ?: System.currentTimeMillis())
    }
    var dueDate by remember(initialLoan) {
        mutableStateOf(initialLoan?.dueDate)
    }
    var notes by remember(initialLoan) {
        mutableStateOf(initialLoan?.notes ?: "")
    }

    val incomeCategories = remember(categories) {
        categories.filter { it.typeEnum == TransactionType.INCOME }
    }
    val expenseCategories = remember(categories) {
        categories.filter { it.typeEnum == TransactionType.EXPENSE }
    }

    var selectedAccountId by remember(initialLoan, accounts) {
        val defaultAcc = initialLoan?.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id ?: ""
        mutableStateOf(defaultAcc)
    }
    var selectedIncomeCategoryId by remember(initialLoan, incomeCategories) {
        val preferred = initialLoan?.incomeCategoryId?.takeIf { id -> incomeCategories.any { it.id == id } }
            ?: incomeCategories.firstOrNull { it.name.equals("Préstamo recibido", ignoreCase = true) }?.id
            ?: incomeCategories.firstOrNull { it.name.contains("Préstamo", ignoreCase = true) }?.id
            ?: incomeCategories.firstOrNull()?.id ?: ""
        mutableStateOf(preferred)
    }
    var selectedExpenseCategoryId by remember(initialLoan, expenseCategories) {
        val preferred = initialLoan?.expenseCategoryId?.takeIf { id -> expenseCategories.any { it.id == id } }
            ?: expenseCategories.firstOrNull { it.name.equals("Préstamo otorgado", ignoreCase = true) }?.id
            ?: expenseCategories.firstOrNull { it.name.contains("préstamo", ignoreCase = true) }?.id
            ?: expenseCategories.firstOrNull()?.id ?: ""
        mutableStateOf(preferred)
    }
    var recordAccountMovement by remember(initialLoan) {
        mutableStateOf(
            if (initialLoan == null) true else !initialLoan.transactionId.isNullOrBlank()
        )
    }

    var showLoanDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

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
                    text = if (initialLoan == null) "Nuevo préstamo" else "Editar préstamo",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (initialLoan != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete(initialLoan.id)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("delete_loan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar préstamo",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = direction == LoanDirection.RECEIVED,
                    onClick = { direction = LoanDirection.RECEIVED },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("loan_direction_received")
                ) {
                    Text("Recibido (Debo)", maxLines = 1)
                }
                SegmentedButton(
                    selected = direction == LoanDirection.GRANTED,
                    onClick = { direction = LoanDirection.GRANTED },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("loan_direction_granted")
                ) {
                    Text("Otorgado (Presté)", maxLines = 1)
                }
            }

            OutlinedTextField(
                value = personName,
                onValueChange = { personName = it },
                label = { Text("Persona o entidad") },
                placeholder = { Text("Ej. Ana López, Banco") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loan_person_input")
            )

            OutlinedTextField(
                value = principalText,
                onValueChange = { raw ->
                    val filtered = raw.replace(',', '.')
                    if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        principalText = filtered
                    }
                },
                label = { Text("Monto total ($currencySymbol)") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loan_amount_input")
            )

            // Account selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (direction == LoanDirection.RECEIVED) {
                        "Cuenta donde entra el préstamo"
                    } else {
                        "Cuenta asociada"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accounts, key = { "loan_acc_${it.id}" }) { acc ->
                        FilterChip(
                            selected = acc.id == selectedAccountId,
                            onClick = { selectedAccountId = acc.id },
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

            if (direction == LoanDirection.RECEIVED) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("loan_income_category_section")
                ) {
                    Text(
                        text = "Categoría de ingreso (al recibir)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(incomeCategories, key = { "loan_inc_cat_${it.id}" }) { cat ->
                            FilterChip(
                                selected = cat.id == selectedIncomeCategoryId,
                                onClick = { selectedIncomeCategoryId = cat.id },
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
                    Text(
                        text = "La categoría de gasto se elige al registrar cada abono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("loan_expense_category_section")
                ) {
                    Text(
                        text = "Categoría de gasto (al otorgar)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(expenseCategories, key = { "loan_exp_cat_${it.id}" }) { cat ->
                            FilterChip(
                                selected = cat.id == selectedExpenseCategoryId,
                                onClick = { selectedExpenseCategoryId = cat.id },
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
                    Text(
                        text = "La categoría de ingreso se elige al cobrar cada abono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (direction == LoanDirection.RECEIVED) {
                                "Registrar entrada en cuenta"
                            } else {
                                "Registrar salida de cuenta"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (direction == LoanDirection.RECEIVED) {
                                "Suma el monto recibido como ingreso en la cuenta seleccionada."
                            } else {
                                "Descuenta el monto prestado como gasto de la cuenta seleccionada."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = recordAccountMovement,
                        onCheckedChange = { recordAccountMovement = it },
                        modifier = Modifier.testTag("loan_record_movement_switch")
                    )
                }
            }

            if (initialPaymentsCount == 0) {
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { raw ->
                        val filtered = raw.replace(',', '.')
                        if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            paidText = filtered
                        }
                    },
                    label = { Text("Ya abonado ($currencySymbol, opcional)") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = "Abonado en $initialPaymentsCount abono(s): ${FormatUtils.formatMoney(initialLoan?.paidAmount ?: 0.0, currencySymbol)}. Puedes editar cada abono directamente en la tarjeta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = { showLoanDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loan_created_date_button"),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Fecha del préstamo: ${FormatUtils.formatDate(loanDate)}")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showDueDatePicker = true },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = dueDate?.let { "Vence: ${FormatUtils.formatDate(it)}" }
                            ?: "Agregar fecha límite"
                    )
                }
                if (dueDate != null) {
                    TextButton(onClick = { dueDate = null }) {
                        Text("Quitar")
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notas (opcional)") },
                maxLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            val principal = principalText.toDoubleOrNull() ?: 0.0
            val paid = paidText.toDoubleOrNull() ?: 0.0
            val canSave = personName.isNotBlank() && principal > 0.0

            Button(
                onClick = {
                    onSave(
                        initialLoan?.id.orEmpty(),
                        personName,
                        direction,
                        principal,
                        paid,
                        loanDate,
                        dueDate,
                        selectedAccountId.takeIf { it.isNotBlank() },
                        if (direction == LoanDirection.RECEIVED) selectedIncomeCategoryId.takeIf { it.isNotBlank() } else null,
                        if (direction == LoanDirection.GRANTED) selectedExpenseCategoryId.takeIf { it.isNotBlank() } else null,
                        initialLoan?.transactionId,
                        recordAccountMovement,
                        notes
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_loan_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(if (initialLoan == null) "Guardar préstamo" else "Actualizar préstamo")
            }
        }
    }

    if (showLoanDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = loanDate)
        DatePickerDialog(
            onDismissRequest = { showLoanDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { loanDate = it }
                        showLoanDatePicker = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showLoanDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showDueDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = dueDate ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueDate = state.selectedDateMillis
                        showDueDatePicker = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanPaymentDialog(
    loan: LoanEntity,
    initialPayment: LoanPaymentEntity? = null,
    remainingAmount: Double,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirmPayment: (
        paymentId: String,
        amount: Double,
        timestamp: Long,
        accountId: String?,
        categoryId: String?,
        note: String
    ) -> Unit,
    onDeletePayment: ((LoanPaymentEntity) -> Unit)? = null
) {
    val isReceivedLoan = loan.directionEnum == LoanDirection.RECEIVED
    val matchingType = if (isReceivedLoan) TransactionType.EXPENSE else TransactionType.INCOME
    val matchingCategories = remember(categories, matchingType) {
        categories.filter { it.typeEnum == matchingType }
    }

    var amountText by remember(loan, initialPayment) {
        mutableStateOf(
            if (initialPayment != null) initialPayment.amount.toString() else ""
        )
    }
    var paymentDate by remember(loan, initialPayment) {
        mutableLongStateOf(initialPayment?.timestamp ?: System.currentTimeMillis())
    }
    var selectedAccountId by remember(loan, initialPayment, accounts) {
        val initialAcc = initialPayment?.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: loan.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id ?: ""
        mutableStateOf(initialAcc)
    }
    var selectedCategoryId by remember(loan, initialPayment, matchingCategories) {
        val preferredLoanCat = if (isReceivedLoan) loan.expenseCategoryId else loan.incomeCategoryId
        val initialCat = initialPayment?.categoryId?.takeIf { id -> matchingCategories.any { it.id == id } }
            ?: preferredLoanCat?.takeIf { id -> matchingCategories.any { it.id == id } }
            ?: matchingCategories.firstOrNull {
                isReceivedLoan && it.name.equals("Pago de préstamos", ignoreCase = true)
            }?.id
            ?: matchingCategories.firstOrNull { it.name.contains("préstamo", ignoreCase = true) }?.id
            ?: matchingCategories.firstOrNull()?.id ?: ""
        mutableStateOf(initialCat)
    }
    var note by remember(loan, initialPayment) {
        mutableStateOf(initialPayment?.note ?: "")
    }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialPayment == null) "Registrar abono" else "Editar abono",
                    style = MaterialTheme.typography.titleLarge
                )
                if (initialPayment != null && onDeletePayment != null) {
                    IconButton(
                        onClick = {
                            onDeletePayment(initialPayment)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("delete_loan_payment_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar abono",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val maxSuggested = if (initialPayment != null) {
                    remainingAmount + initialPayment.amount
                } else {
                    remainingAmount
                }
                Text(
                    text = "${loan.personName} · Pendiente: ${FormatUtils.formatMoney(remainingAmount, currencySymbol)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val filtered = raw.replace(',', '.')
                        if (filtered.isEmpty() || filtered.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = filtered
                        }
                    },
                    label = { Text("Monto del abono ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loan_payment_amount_input")
                )

                if (maxSuggested > 0.0) {
                    TextButton(
                        onClick = {
                            amountText = String.format(java.util.Locale.US, "%.2f", maxSuggested)
                        }
                    ) {
                        Text("Completar saldo restante")
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loan_payment_date_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Fecha de abono: ${FormatUtils.formatDate(paymentDate)}")
                }

                Text(
                    text = if (isReceivedLoan) "Sale de la cuenta (pago)" else "Entra a la cuenta (cobro)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accounts, key = { "pay_acc_${it.id}" }) { acc ->
                        FilterChip(
                            selected = acc.id == selectedAccountId,
                            onClick = { selectedAccountId = acc.id },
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

                Text(
                    text = if (isReceivedLoan) "Categoría de gasto" else "Categoría de ingreso",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("loan_payment_categories_row")
                ) {
                    items(matchingCategories, key = { "pay_cat_${it.id}" }) { cat ->
                        FilterChip(
                            selected = cat.id == selectedCategoryId,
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

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota (opcional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amount = amountText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    onConfirmPayment(
                        initialPayment?.id.orEmpty(),
                        amount,
                        paymentDate,
                        selectedAccountId.takeIf { it.isNotBlank() },
                        selectedCategoryId.takeIf { it.isNotBlank() },
                        note
                    )
                    onDismiss()
                },
                enabled = amount > 0.0,
                modifier = Modifier.testTag("confirm_loan_payment_button")
            ) {
                Text(if (initialPayment == null) "Registrar" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = paymentDate)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { paymentDate = it }
                        showDatePicker = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvExportSheet(
    onDismiss: () -> Unit,
    onSaveToDevice: (CsvExportScope) -> Unit,
    onShareCsv: (CsvExportScope) -> Unit,
    onUploadCsvToDrive: (CsvExportScope) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedScope by remember { mutableStateOf(CsvExportScope.FULL_REPORT) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Exportar datos a CSV",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Selecciona qué información deseas incluir en el archivo compatible con Excel y Google Sheets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CsvExportScope.entries.forEach { scope ->
                    val isSelected = scope == selectedScope
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedScope = scope }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedScope = scope }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = scope.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onSaveToDevice(selectedScope)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("csv_save_device_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Guardar CSV en el dispositivo")
            }

            OutlinedButton(
                onClick = {
                    onShareCsv(selectedScope)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("csv_share_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartir archivo CSV")
            }

            OutlinedButton(
                onClick = {
                    onUploadCsvToDrive(selectedScope)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("csv_drive_upload_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Subir CSV a Google Drive")
            }
        }
    }
}
