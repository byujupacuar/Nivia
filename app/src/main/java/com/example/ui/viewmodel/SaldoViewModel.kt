package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.auth.GoogleAuthManager
import com.example.data.auth.GoogleSignInOutcome
import com.example.data.drive.DriveAuthOutcome
import com.example.data.drive.DriveDownloadOutcome
import com.example.data.drive.DriveFileItem
import com.example.data.drive.DriveResolutionOutcome
import com.example.data.drive.GoogleDriveSyncManager
import com.example.data.drive.SaldoBackupPayload
import com.example.data.export.CsvExportScope
import com.example.data.export.CsvExporter
import com.example.data.model.AccountEntity
import com.example.data.model.AccountType
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.UserSettingsEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.reminder.MovementReminderScheduler
import com.example.data.repository.FirestoreResourceState
import com.example.data.repository.SaldoRepository
import com.example.data.web.WebCompanionGenerator
import com.example.ui.model.AccountItemUi
import com.example.ui.model.BudgetHealth
import com.example.ui.model.CategoryBudgetUi
import com.example.ui.model.DriveStatusUi
import com.example.ui.model.DriveSyncAction
import com.example.ui.model.DriveSyncConflictUi
import com.example.ui.model.GoogleAuthUiState
import com.example.ui.model.LoanFilter
import com.example.ui.model.LoanItemUi
import com.example.ui.model.ReminderSettingsUi
import com.example.ui.model.ReportPeriodPreset
import com.example.ui.model.ReportsCalculator
import com.example.ui.model.SaldoUiState
import com.example.ui.model.TransactionFilter
import com.example.ui.model.TransactionItemUi
import com.example.ui.model.TransactionSearchMatcher
import com.example.util.DateRangeUtils
import com.example.util.MonthYear
import com.example.util.NetworkConnectivityObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

sealed class SaldoUiEvent {
    data class ShowMessage(val message: String) : SaldoUiEvent()
    data class LaunchDriveConsent(val intentSenderRequest: IntentSenderRequest) : SaldoUiEvent()
    data class ShareCsvFile(val uri: Uri, val subject: String) : SaldoUiEvent()
}

private data class FilterState(
    val selectedMonth: MonthYear = MonthYear.current(),
    val reportPreset: ReportPeriodPreset = ReportPeriodPreset.MONTH,
    val customReportStartMillis: Long? = null,
    val customReportEndMillis: Long? = null,
    val searchQuery: String = "",
    val transactionFilter: TransactionFilter = TransactionFilter.ALL,
    val selectedCategoryFilterId: String? = null,
    val selectedAccountFilterId: String? = null,
    val loanFilter: LoanFilter = LoanFilter.ALL,
    val isDriveSyncing: Boolean = false,
    val driveStatusMessage: String? = null,
    val driveConflict: DriveSyncConflictUi? = null,
    val isSigningInGoogle: Boolean = false
)

private data class ViewMetaState(
    val isOnline: Boolean,
    val hasPendingWrites: Boolean,
    val filters: FilterState
)

private data class ComputedReportRange(
    val startMillis: Long,
    val endMillis: Long,
    val label: String,
    val anchorMonth: MonthYear
)

class SaldoViewModel(
    private val appContext: Context,
    private val repository: SaldoRepository,
    private val preferencesRepo: UserPreferencesRepository,
    private val googleAuthManager: GoogleAuthManager,
    private val userId: String,
    private val userEmail: String?,
    private val userDisplayName: String?,
    private val userPhotoUrl: String?,
    private val isOnlineFlow: Flow<Boolean> = flowOf(true),
    private val isOfflineLocalMode: Boolean = false
) : ViewModel() {

    private val driveSyncManager = GoogleDriveSyncManager()
    private val filterState = MutableStateFlow(FilterState())
    private val onlineState = isOnlineFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = NetworkConnectivityObserver.isCurrentlyOnline(appContext)
    )
    private val _events = MutableSharedFlow<SaldoUiEvent>()
    val events: SharedFlow<SaldoUiEvent> = _events.asSharedFlow()

    private var pendingDriveAction: DriveSyncAction? = null
    private var pendingCsvScope: CsvExportScope = CsvExportScope.FULL_REPORT
    private var autoSyncJob: Job? = null
    private var lastAutoResumeCheckAt: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded().onFailure { err ->
                emitMessage(err.message ?: "No se pudo inicializar tus datos.")
            }
        }
    }

    private val baseDataFlow = combine(
        repository.accountsFlow,
        repository.categoriesFlow,
        repository.transactionsFlow,
        repository.loansFlow,
        repository.loanPaymentsFlow
    ) { accounts, categories, transactions, loans, loanPayments ->
        PentaResource(accounts, categories, transactions, loans, loanPayments)
    }

    private val metaFlow = combine(
        isOnlineFlow,
        repository.hasPendingWritesFlow,
        filterState
    ) { isOnline, hasPendingWrites, filters ->
        ViewMetaState(
            isOnline = isOnline,
            hasPendingWrites = hasPendingWrites,
            filters = filters
        )
    }

    val uiState: StateFlow<SaldoUiState> = combine(
        baseDataFlow,
        repository.settingsFlow,
        preferencesRepo.preferencesFlow,
        metaFlow
    ) { resources, cloudSettings, prefs, meta ->
        val filters = meta.filters
        val states = listOf(
            resources.accounts,
            resources.categories,
            resources.transactions,
            resources.loans,
            resources.loanPayments
        )
        val isLoading = states.any { it is FirestoreResourceState.Loading }
        val firstError = states.filterIsInstance<FirestoreResourceState.Error>().firstOrNull()?.message

        val accounts = (resources.accounts as? FirestoreResourceState.Success)?.data.orEmpty()
        val categories = (resources.categories as? FirestoreResourceState.Success)?.data.orEmpty()
        val transactions = (resources.transactions as? FirestoreResourceState.Success)?.data.orEmpty()
        val loans = (resources.loans as? FirestoreResourceState.Success)?.data.orEmpty()
        val loanPayments = (resources.loanPayments as? FirestoreResourceState.Success)?.data.orEmpty()

        val activeCurrency = cloudSettings?.currencySymbol?.takeIf { it.isNotBlank() } ?: prefs.currencySymbol
        val activeTheme = cloudSettings?.themeMode?.let { str ->
            ThemeMode.entries.firstOrNull { it.name == str }
        } ?: prefs.themeMode
        val activeWebUrl = cloudSettings?.pcWebAppUrl?.takeIf { it.isNotBlank() } ?: prefs.pcWebAppUrl

        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val monthStart = filters.selectedMonth.startMillis()
        val monthEnd = filters.selectedMonth.endMillis()
        val txInMonth = transactions.filter { it.timestamp in monthStart..monthEnd }

        val accountItems = accounts.map { account ->
            val allIn = transactions.filter {
                (it.typeEnum == TransactionType.INCOME && it.accountId == account.id) ||
                    (it.typeEnum == TransactionType.TRANSFER && it.destinationAccountId == account.id)
            }.sumOf { it.amount }
            val allOut = transactions.filter {
                (it.typeEnum == TransactionType.EXPENSE && it.accountId == account.id) ||
                    (it.typeEnum == TransactionType.TRANSFER && it.accountId == account.id)
            }.sumOf { it.amount }
            val mIn = txInMonth.filter {
                (it.typeEnum == TransactionType.INCOME && it.accountId == account.id) ||
                    (it.typeEnum == TransactionType.TRANSFER && it.destinationAccountId == account.id)
            }.sumOf { it.amount }
            val mOut = txInMonth.filter {
                (it.typeEnum == TransactionType.EXPENSE && it.accountId == account.id) ||
                    (it.typeEnum == TransactionType.TRANSFER && it.accountId == account.id)
            }.sumOf { it.amount }
            AccountItemUi(
                account = account,
                currentBalance = account.initialBalance + allIn - allOut,
                monthIncome = mIn,
                monthExpense = mOut
            )
        }
        val totalAccountsBalance = accountItems.sumOf { it.currentBalance }

        val filteredTx = txInMonth.filter { tx ->
            val matchesType = when (filters.transactionFilter) {
                TransactionFilter.ALL -> true
                TransactionFilter.EXPENSES -> tx.typeEnum == TransactionType.EXPENSE
                TransactionFilter.INCOMES -> tx.typeEnum == TransactionType.INCOME
                TransactionFilter.TRANSFERS -> tx.typeEnum == TransactionType.TRANSFER
            }
            val matchesCategory = filters.selectedCategoryFilterId == null ||
                tx.categoryId == filters.selectedCategoryFilterId
            val matchesAccount = filters.selectedAccountFilterId == null ||
                tx.accountId == filters.selectedAccountFilterId ||
                tx.destinationAccountId == filters.selectedAccountFilterId
            val matchesQuery = TransactionSearchMatcher.matches(
                transaction = tx,
                categoryName = tx.categoryId?.let { categoryMap[it]?.name },
                sourceAccountName = accountMap[tx.accountId]?.name,
                destinationAccountName = tx.destinationAccountId?.let { accountMap[it]?.name },
                query = filters.searchQuery
            )
            matchesType && matchesCategory && matchesAccount && matchesQuery
        }.map { tx ->
            TransactionItemUi(
                transaction = tx,
                category = tx.categoryId?.let { categoryMap[it] },
                account = accountMap[tx.accountId],
                destinationAccount = tx.destinationAccountId?.let { accountMap[it] }
            )
        }

        val spentByCategory = txInMonth
            .filter { it.typeEnum == TransactionType.EXPENSE && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val expenseCategories = categories.filter { it.typeEnum == TransactionType.EXPENSE }
        val categoryBudgets = expenseCategories.map { cat ->
            val spent = spentByCategory[cat.id] ?: 0.0
            val budget = cat.monthlyBudget
            val ratio = if (budget > 0.0) (spent / budget).toFloat() else 0f
            val health = when {
                budget <= 0.0 -> BudgetHealth.NO_LIMIT
                ratio >= 1.0f -> BudgetHealth.EXCEEDED
                ratio >= 0.75f -> BudgetHealth.CAUTION
                else -> BudgetHealth.HEALTHY
            }
            CategoryBudgetUi(
                category = cat,
                spentAmount = spent,
                remainingAmount = budget - spent,
                progressRatio = ratio.coerceIn(0f, 1f),
                health = health
            )
        }.sortedWith(
            compareByDescending<CategoryBudgetUi> { it.category.monthlyBudget > 0.0 }
                .thenByDescending { it.spentAmount }
        )

        val totalBudgeted = expenseCategories.filter { it.monthlyBudget > 0.0 }.sumOf { it.monthlyBudget }
        val totalSpentInBudgeted = expenseCategories
            .filter { it.monthlyBudget > 0.0 }
            .sumOf { spentByCategory[it.id] ?: 0.0 }

        // Reports strictly computed from actual recorded movements (never budgets)
        val nowMillis = System.currentTimeMillis()
        val computedRange = when (filters.reportPreset) {
            ReportPeriodPreset.MONTH -> ComputedReportRange(
                startMillis = filters.selectedMonth.startMillis(),
                endMillis = filters.selectedMonth.endMillis(),
                label = filters.selectedMonth.formattedTitle(),
                anchorMonth = filters.selectedMonth
            )
            ReportPeriodPreset.LAST_7_DAYS -> {
                val (s, e) = DateRangeUtils.lastNDaysRange(7, nowMillis)
                ComputedReportRange(
                    startMillis = s,
                    endMillis = e,
                    label = "Últimos 7 días · ${DateRangeUtils.formatRangeLabel(s, e)}",
                    anchorMonth = MonthYear.fromMillis(e)
                )
            }
            ReportPeriodPreset.LAST_30_DAYS -> {
                val (s, e) = DateRangeUtils.lastNDaysRange(30, nowMillis)
                ComputedReportRange(
                    startMillis = s,
                    endMillis = e,
                    label = "Últimos 30 días · ${DateRangeUtils.formatRangeLabel(s, e)}",
                    anchorMonth = MonthYear.fromMillis(e)
                )
            }
            ReportPeriodPreset.THIS_YEAR -> {
                val (s, e) = DateRangeUtils.thisYearRange(nowMillis)
                val year = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
                ComputedReportRange(
                    startMillis = s,
                    endMillis = e,
                    label = "Año $year · ${DateRangeUtils.formatRangeLabel(s, e)}",
                    anchorMonth = MonthYear.fromMillis(e)
                )
            }
            ReportPeriodPreset.CUSTOM -> {
                val fallback = DateRangeUtils.lastNDaysRange(30, nowMillis)
                val (s, e) = DateRangeUtils.normalizeRange(
                    filters.customReportStartMillis ?: fallback.first,
                    filters.customReportEndMillis ?: fallback.second
                )
                ComputedReportRange(
                    startMillis = s,
                    endMillis = e,
                    label = DateRangeUtils.formatRangeLabel(s, e),
                    anchorMonth = MonthYear.fromMillis(e)
                )
            }
        }

        val reportSummary = ReportsCalculator.calculateForRange(
            startMillis = computedRange.startMillis,
            endMillis = computedRange.endMillis,
            anchorMonth = computedRange.anchorMonth,
            allTransactions = transactions,
            categoryMap = categoryMap
        )

        val paymentsByLoan = loanPayments.groupBy { it.loanId }
        val allLoanItems = loans.map { loan ->
            val remaining = (loan.principalAmount - loan.paidAmount).coerceAtLeast(0.0)
            val ratio = if (loan.principalAmount > 0.0) {
                (loan.paidAmount / loan.principalAmount).toFloat().coerceIn(0f, 1f)
            } else 0f
            LoanItemUi(
                loan = loan,
                remainingAmount = remaining,
                progressRatio = ratio,
                payments = paymentsByLoan[loan.id].orEmpty(),
                accountName = loan.accountId?.let { accountMap[it]?.name },
                incomeCategoryName = loan.incomeCategoryId?.let { categoryMap[it]?.name },
                expenseCategoryName = loan.expenseCategoryId?.let { categoryMap[it]?.name }
            )
        }

        val totalToCollect = allLoanItems
            .filter { !it.loan.settled && it.loan.directionEnum == LoanDirection.GRANTED }
            .sumOf { it.remainingAmount }
        val totalToPay = allLoanItems
            .filter { !it.loan.settled && it.loan.directionEnum == LoanDirection.RECEIVED }
            .sumOf { it.remainingAmount }

        val filteredLoans = allLoanItems.filter { item ->
            when (filters.loanFilter) {
                LoanFilter.ALL -> !item.loan.settled
                LoanFilter.GRANTED -> !item.loan.settled && item.loan.directionEnum == LoanDirection.GRANTED
                LoanFilter.RECEIVED -> !item.loan.settled && item.loan.directionEnum == LoanDirection.RECEIVED
                LoanFilter.SETTLED -> item.loan.settled
            }
        }

        SaldoUiState(
            isLoading = isLoading,
            firestoreError = firstError,
            isOnline = meta.isOnline,
            isOfflineLocalMode = isOfflineLocalMode,
            hasPendingCloudSync = meta.hasPendingWrites || (prefs.hasPendingLocalChanges && prefs.autoDriveSyncEnabled),
            selectedMonth = filters.selectedMonth,
            reportPreset = filters.reportPreset,
            reportStartMillis = computedRange.startMillis,
            reportEndMillis = computedRange.endMillis,
            reportPeriodLabel = computedRange.label,
            themeMode = activeTheme,
            currencySymbol = activeCurrency,
            searchQuery = filters.searchQuery,
            transactionFilter = filters.transactionFilter,
            selectedCategoryFilterId = filters.selectedCategoryFilterId,
            selectedAccountFilterId = filters.selectedAccountFilterId,
            loanFilter = filters.loanFilter,
            accounts = accountItems,
            totalAccountsBalance = totalAccountsBalance,
            categories = categories,
            monthTransactions = filteredTx,
            allTransactions = transactions,
            monthIncome = reportSummary.monthIncome,
            monthExpense = reportSummary.monthExpense,
            monthNetBalance = reportSummary.monthNetBalance,
            monthMovementCount = reportSummary.movementCount,
            monthExpenseCount = reportSummary.expenseCount,
            monthIncomeCount = reportSummary.incomeCount,
            monthTransferCount = reportSummary.transferCount,
            totalBudgeted = totalBudgeted,
            totalSpentInBudgeted = totalSpentInBudgeted,
            categoryBudgets = categoryBudgets,
            categorySlices = reportSummary.expenseSlices,
            incomeCategorySlices = reportSummary.incomeSlices,
            sixMonthSeries = reportSummary.sixMonthSeries,
            loans = filteredLoans,
            totalToCollect = totalToCollect,
            totalToPay = totalToPay,
            driveStatus = DriveStatusUi(
                connectedEmail = prefs.driveEmail,
                lastSyncAt = prefs.lastDriveSyncAt,
                isSyncing = filters.isDriveSyncing,
                statusMessage = filters.driveStatusMessage,
                autoSyncEnabled = prefs.autoDriveSyncEnabled,
                hasPendingChanges = prefs.hasPendingLocalChanges,
                lastKnownRevision = prefs.lastKnownDriveRevision,
                conflict = filters.driveConflict,
                pcWebUrl = activeWebUrl
            ),
            googleAuth = if (isOfflineLocalMode) {
                GoogleAuthUiState(
                    uid = null,
                    isSigningIn = filters.isSigningInGoogle
                )
            } else {
                GoogleAuthUiState(
                    uid = userId,
                    email = userEmail ?: prefs.googleEmail,
                    displayName = userDisplayName ?: prefs.googleDisplayName,
                    photoUrl = userPhotoUrl ?: prefs.googlePhotoUrl,
                    isSigningIn = filters.isSigningInGoogle
                )
            },
            reminderSettings = ReminderSettingsUi(
                enabled = prefs.reminderEnabled,
                hour = prefs.reminderHour,
                minute = prefs.reminderMinute,
                skipIfLoggedToday = prefs.reminderSkipIfLoggedToday
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SaldoUiState(isLoading = true)
    )

    fun previousMonth() {
        filterState.value = filterState.value.copy(selectedMonth = filterState.value.selectedMonth.previous())
    }

    fun nextMonth() {
        filterState.value = filterState.value.copy(selectedMonth = filterState.value.selectedMonth.next())
    }

    fun setReportPreset(preset: ReportPeriodPreset) {
        val current = filterState.value
        if (preset == ReportPeriodPreset.CUSTOM &&
            (current.customReportStartMillis == null || current.customReportEndMillis == null)
        ) {
            val (s, e) = when (current.reportPreset) {
                ReportPeriodPreset.MONTH -> current.selectedMonth.startMillis() to current.selectedMonth.endMillis()
                ReportPeriodPreset.LAST_7_DAYS -> DateRangeUtils.lastNDaysRange(7)
                ReportPeriodPreset.LAST_30_DAYS -> DateRangeUtils.lastNDaysRange(30)
                ReportPeriodPreset.THIS_YEAR -> DateRangeUtils.thisYearRange()
                ReportPeriodPreset.CUSTOM -> DateRangeUtils.lastNDaysRange(30)
            }
            filterState.value = current.copy(
                reportPreset = preset,
                customReportStartMillis = s,
                customReportEndMillis = e
            )
        } else {
            filterState.value = current.copy(reportPreset = preset)
        }
    }

    fun setCustomReportDateRange(startMillis: Long, endMillis: Long) {
        val (s, e) = DateRangeUtils.normalizeRange(startMillis, endMillis)
        filterState.value = filterState.value.copy(
            reportPreset = ReportPeriodPreset.CUSTOM,
            customReportStartMillis = s,
            customReportEndMillis = e
        )
    }

    fun setSearchQuery(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun setTransactionFilter(filter: TransactionFilter) {
        filterState.value = filterState.value.copy(transactionFilter = filter)
    }

    fun setCategoryFilter(categoryId: String?) {
        filterState.value = filterState.value.copy(
            selectedCategoryFilterId = if (filterState.value.selectedCategoryFilterId == categoryId) null else categoryId
        )
    }

    fun setAccountFilter(accountId: String?) {
        filterState.value = filterState.value.copy(
            selectedAccountFilterId = if (filterState.value.selectedAccountFilterId == accountId) null else accountId
        )
    }

    fun clearTransactionFilters() {
        filterState.value = filterState.value.copy(
            searchQuery = "",
            transactionFilter = TransactionFilter.ALL,
            selectedCategoryFilterId = null,
            selectedAccountFilterId = null
        )
    }

    fun setLoanFilter(filter: LoanFilter) {
        filterState.value = filterState.value.copy(loanFilter = filter)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepo.setThemeMode(mode)
            repository.saveUserSettings(themeMode = mode.name)
            markDirtyAndScheduleAutoSync()
        }
    }

    fun toggleQuickDarkMode(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch {
            preferencesRepo.setCurrencySymbol(symbol)
            repository.saveUserSettings(currencySymbol = symbol)
            markDirtyAndScheduleAutoSync()
        }
    }

    fun saveAccount(
        id: String = "",
        name: String,
        accountType: AccountType,
        initialBalance: Double,
        colorHex: Long,
        iconKey: String
    ) {
        if (name.isBlank()) {
            emitMessage("El nombre de la cuenta no puede estar vacío.")
            return
        }
        viewModelScope.launch {
            val res = repository.saveAccount(
                AccountEntity(
                    id = id,
                    userId = userId,
                    name = name.trim(),
                    accountType = accountType.name,
                    initialBalance = initialBalance,
                    colorHex = colorHex,
                    iconKey = iconKey,
                    defaultAccount = false
                )
            )
            res.onSuccess {
                emitMessage(if (id.isBlank()) "Cuenta creada" else "Cuenta actualizada")
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo guardar la cuenta")
            }
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            val res = repository.deleteAccountSafely(account)
            res.onSuccess {
                if (filterState.value.selectedAccountFilterId == account.id) {
                    filterState.value = filterState.value.copy(selectedAccountFilterId = null)
                }
                emitMessage("Cuenta eliminada")
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo eliminar la cuenta")
            }
        }
    }

    fun saveTransaction(
        id: String = "",
        title: String,
        amount: Double,
        type: TransactionType,
        categoryId: String?,
        accountId: String,
        destinationAccountId: String? = null,
        timestamp: Long,
        notes: String
    ) {
        if (amount <= 0.0) {
            emitMessage("Ingresa un monto mayor a cero.")
            return
        }
        if (type == TransactionType.TRANSFER) {
            if (destinationAccountId.isNullOrBlank() || destinationAccountId == accountId) {
                emitMessage("Selecciona una cuenta destino diferente a la cuenta origen.")
                return
            }
        } else if (title.isBlank() || categoryId.isNullOrBlank()) {
            emitMessage("Ingresa un concepto válido y selecciona una categoría.")
            return
        }
        viewModelScope.launch {
            val safeAccountId = accountId.ifBlank {
                uiState.value.accounts.firstOrNull()?.account?.id.orEmpty()
            }
            if (safeAccountId.isBlank()) {
                emitMessage("Crea al menos una cuenta primero.")
                return@launch
            }
            val finalTitle = if (type == TransactionType.TRANSFER && title.isBlank()) {
                "Transferencia"
            } else {
                title.trim()
            }
            val res = repository.saveTransaction(
                TransactionEntity(
                    id = id,
                    userId = userId,
                    title = finalTitle,
                    amount = amount,
                    type = type.name,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    accountId = safeAccountId,
                    destinationAccountId = if (type == TransactionType.TRANSFER) destinationAccountId else null,
                    timestamp = timestamp,
                    notes = notes.trim()
                )
            )
            res.onSuccess {
                preferencesRepo.recordTransactionLoggedAt(timestamp)
                val baseMsg = when {
                    id.isNotBlank() -> "Movimiento actualizado"
                    type == TransactionType.TRANSFER -> "Transferencia registrada"
                    else -> "Movimiento guardado"
                }
                val offlineSuffix = when {
                    isOfflineLocalMode -> " (guardado localmente)"
                    !onlineState.value -> " (offline · se sincronizará al reconectar)"
                    else -> ""
                }
                emitMessage(baseMsg + offlineSuffix)
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo guardar el movimiento")
            }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
                .onSuccess {
                    emitMessage("Movimiento eliminado")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo eliminar el movimiento")
                }
        }
    }

    fun saveCategory(
        id: String = "",
        name: String,
        colorHex: Long,
        iconKey: String,
        type: TransactionType,
        monthlyBudget: Double
    ) {
        if (name.isBlank()) {
            emitMessage("El nombre de la categoría no puede estar vacío.")
            return
        }
        viewModelScope.launch {
            repository.saveCategory(
                CategoryEntity(
                    id = id,
                    userId = userId,
                    name = name.trim(),
                    colorHex = colorHex,
                    iconKey = iconKey,
                    type = type.name,
                    monthlyBudget = monthlyBudget.coerceAtLeast(0.0),
                    defaultCategory = false
                )
            ).onSuccess {
                emitMessage(if (id.isBlank()) "Categoría creada" else "Categoría actualizada")
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo guardar la categoría")
            }
        }
    }

    fun updateCategoryBudget(category: CategoryEntity, budget: Double) {
        viewModelScope.launch {
            repository.updateCategoryBudget(category, budget)
                .onSuccess {
                    emitMessage("Presupuesto actualizado para ${category.name}")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo actualizar el presupuesto")
                }
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategorySafely(category)
                .onSuccess {
                    if (filterState.value.selectedCategoryFilterId == category.id) {
                        filterState.value = filterState.value.copy(selectedCategoryFilterId = null)
                    }
                    emitMessage("Categoría eliminada")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo eliminar la categoría")
                }
        }
    }

    fun saveLoan(
        id: String = "",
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
    ) {
        if (personName.isBlank() || principalAmount <= 0.0) {
            emitMessage("Ingresa el nombre de la persona y un monto válido.")
            return
        }
        viewModelScope.launch {
            repository.saveLoan(
                loan = LoanEntity(
                    id = id,
                    userId = userId,
                    personName = personName.trim(),
                    direction = direction.name,
                    principalAmount = principalAmount,
                    paidAmount = paidAmount.coerceIn(0.0, principalAmount),
                    loanDate = createdAt,
                    dueDate = dueDate,
                    notes = notes.trim(),
                    settled = paidAmount >= principalAmount - 0.005,
                    accountId = accountId,
                    incomeCategoryId = incomeCategoryId,
                    expenseCategoryId = expenseCategoryId,
                    transactionId = transactionId
                ),
                recordAccountMovement = recordAccountMovement
            ).onSuccess {
                if (recordAccountMovement) {
                    preferencesRepo.recordTransactionLoggedAt(createdAt)
                }
                emitMessage(if (id.isBlank()) "Préstamo registrado" else "Préstamo actualizado")
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo guardar el préstamo")
            }
        }
    }

    fun saveLoanPayment(
        loan: LoanEntity,
        paymentId: String = "",
        amount: Double,
        timestamp: Long,
        accountId: String?,
        categoryId: String?,
        note: String
    ) {
        if (amount <= 0.0) {
            emitMessage("El abono debe ser mayor a cero.")
            return
        }
        viewModelScope.launch {
            repository.saveLoanPayment(
                loan = loan,
                paymentId = paymentId,
                amount = amount,
                timestamp = timestamp,
                accountId = accountId,
                categoryId = categoryId,
                note = note
            ).onSuccess {
                preferencesRepo.recordTransactionLoggedAt(timestamp)
                emitMessage(if (paymentId.isBlank()) "Abono registrado" else "Abono actualizado")
                markDirtyAndScheduleAutoSync()
            }.onFailure { err ->
                emitMessage(err.message ?: "No se pudo registrar el abono")
            }
        }
    }

    fun deleteLoanPayment(payment: LoanPaymentEntity) {
        viewModelScope.launch {
            repository.deleteLoanPayment(payment)
                .onSuccess {
                    emitMessage("Abono eliminado")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo eliminar el abono")
                }
        }
    }

    fun toggleLoanSettled(loan: LoanEntity) {
        viewModelScope.launch {
            repository.toggleLoanSettled(loan)
                .onSuccess {
                    emitMessage(if (!loan.settled) "Préstamo marcado como saldado" else "Préstamo reabierto")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo actualizar el préstamo")
                }
        }
    }

    fun deleteLoan(loanId: String) {
        viewModelScope.launch {
            repository.deleteLoan(loanId)
                .onSuccess {
                    emitMessage("Préstamo eliminado")
                    markDirtyAndScheduleAutoSync()
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "No se pudo eliminar el préstamo")
                }
        }
    }

    fun switchGoogleAccount(activity: Activity?) {
        if (activity == null) {
            emitMessage("No se pudo acceder a la actividad para cambiar de cuenta.")
            return
        }
        if (!onlineState.value && !NetworkConnectivityObserver.isCurrentlyOnline(appContext)) {
            emitMessage("Necesitas conexión a internet para iniciar sesión con Google.")
            return
        }
        viewModelScope.launch {
            filterState.value = filterState.value.copy(isSigningInGoogle = true)
            when (val outcome = googleAuthManager.signInInteractive(activity)) {
                is GoogleSignInOutcome.Success -> {
                    preferencesRepo.saveGoogleUser(
                        email = outcome.profile.email,
                        displayName = outcome.profile.displayName,
                        photoUrl = outcome.profile.photoUrl
                    )
                    filterState.value = filterState.value.copy(isSigningInGoogle = false)
                    emitMessage("Sesión iniciada como ${outcome.profile.displayName}")
                }
                is GoogleSignInOutcome.Cancelled -> {
                    filterState.value = filterState.value.copy(isSigningInGoogle = false)
                }
                is GoogleSignInOutcome.Error -> {
                    filterState.value = filterState.value.copy(isSigningInGoogle = false)
                    emitMessage(outcome.message)
                }
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            if (!isOfflineLocalMode) {
                googleAuthManager.signOut(appContext)
            }
            preferencesRepo.clearGoogleUser(keepInApp = false)
        }
    }

    fun exportCsvToUri(uri: Uri, scope: CsvExportScope) {
        viewModelScope.launch {
            val content = buildCompleteCsv(scope)
            val ok = CsvExporter.writeCsvToUri(appContext, uri, content)
            emitMessage(if (ok) "CSV exportado correctamente" else "No se pudo guardar el archivo CSV")
        }
    }

    fun shareCsv(scope: CsvExportScope) {
        viewModelScope.launch {
            val content = buildCompleteCsv(scope)
            val state = uiState.value
            val fileName = "${scope.filePrefix}_${state.selectedMonth.year}_${state.selectedMonth.month}.csv"
            val uri = CsvExporter.createShareableCsvUri(appContext, fileName, content)
            if (uri != null) {
                _events.emit(SaldoUiEvent.ShareCsvFile(uri, "Nivia - ${scope.title}"))
            } else {
                emitMessage("Error al preparar el archivo CSV")
            }
        }
    }

    private suspend fun buildCompleteCsv(scope: CsvExportScope): String {
        val state = uiState.value
        val accounts = repository.fetchAllAccountsOnce()
        val categories = repository.fetchAllCategoriesOnce()
        val transactions = repository.fetchAllTransactionsOnce()
        val loans = repository.fetchAllLoansOnce()
        return CsvExporter.buildCsvContent(
            scope = scope,
            monthYear = filterState.value.selectedMonth,
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            loans = loans,
            currencySymbol = state.currencySymbol,
            startMillis = state.reportStartMillis,
            endMillis = state.reportEndMillis,
            periodLabel = state.reportPeriodLabel
        )
    }

    fun exportWebCompanionToUri(uri: Uri) {
        viewModelScope.launch {
            val clientId = appContext.getString(R.string.default_web_client_id)
            val html = WebCompanionGenerator.buildHtml(appContext, clientId)
            val ok = CsvExporter.writeCsvToUri(appContext, uri, html)
            emitMessage(
                if (ok) "Nivia Web guardado correctamente" else "No se pudo guardar el archivo HTML"
            )
        }
    }

    fun savePcWebUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch {
                preferencesRepo.setPcWebAppUrl("")
                repository.saveUserSettings(pcWebAppUrl = "")
                emitMessage("URL web eliminada")
            }
            return
        }
        val normalized = normalizeWebUrl(trimmed)
        if (normalized == null) {
            emitMessage("Ingresa una URL válida, por ejemplo https://nivia-web.onrender.com")
            return
        }
        viewModelScope.launch {
            preferencesRepo.setPcWebAppUrl(normalized)
            repository.saveUserSettings(pcWebAppUrl = normalized)
            emitMessage("URL de Nivia Web guardada")
        }
    }

    fun notifyUser(message: String) {
        emitMessage(message)
    }

    fun setMovementReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setMovementReminderEnabled(enabled)
            if (enabled) {
                val prefs = preferencesRepo.preferencesFlow.first()
                MovementReminderScheduler.ensureChannel(appContext)
                MovementReminderScheduler.scheduleDailyReminder(
                    context = appContext,
                    hour = prefs.reminderHour,
                    minute = prefs.reminderMinute
                )
                val formatted = String.format(Locale.getDefault(), "%02d:%02d", prefs.reminderHour, prefs.reminderMinute)
                emitMessage("Recordatorio diario activado para las $formatted")
            } else {
                MovementReminderScheduler.cancelDailyReminder(appContext)
                emitMessage("Recordatorio diario desactivado")
            }
        }
    }

    fun setMovementReminderTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        viewModelScope.launch {
            preferencesRepo.setMovementReminderTime(safeHour, safeMinute)
            val prefs = preferencesRepo.preferencesFlow.first()
            if (prefs.reminderEnabled) {
                MovementReminderScheduler.scheduleDailyReminder(
                    context = appContext,
                    hour = safeHour,
                    minute = safeMinute
                )
            }
            val formatted = String.format(Locale.getDefault(), "%02d:%02d", safeHour, safeMinute)
            emitMessage("Hora del recordatorio actualizada: $formatted")
        }
    }

    fun setReminderSkipIfLoggedToday(skip: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setReminderSkipIfLoggedToday(skip)
        }
    }

    fun sendTestMovementReminder() {
        val sent = MovementReminderScheduler.showMovementReminderNotification(appContext, isTest = true)
        if (sent) {
            emitMessage("Alerta de prueba enviada a tus notificaciones")
        } else {
            emitMessage("Activa el permiso de notificaciones para enviar la alerta de prueba.")
        }
    }

    fun setAutoDriveSyncEnabled(enabled: Boolean, activity: Activity?) {
        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            preferencesRepo.setAutoDriveSyncEnabled(enabled)
            if (enabled) {
                if (prefs.driveEmail.isNullOrBlank()) {
                    if (activity != null) {
                        triggerDriveAction(activity, DriveSyncAction.CONNECT_ONLY)
                    } else {
                        emitMessage("Conecta tu cuenta de Google Drive para activar el respaldo.")
                    }
                } else {
                    syncWithDrive(activity ?: appContext, userInitiated = activity != null)
                }
            } else {
                autoSyncJob?.cancel()
                filterState.value = filterState.value.copy(
                    driveStatusMessage = "Respaldo en Drive pausado (Firebase activo)"
                )
            }
        }
    }

    fun syncOnAppResume() {
        val now = System.currentTimeMillis()
        if (now - lastAutoResumeCheckAt < 10_000L) return
        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            if (prefs.autoDriveSyncEnabled && !prefs.driveEmail.isNullOrBlank() && !filterState.value.isDriveSyncing) {
                lastAutoResumeCheckAt = now
                syncWithDrive(appContext, userInitiated = false)
            }
        }
    }

    fun syncNow(activity: Activity?) {
        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            if (prefs.driveEmail.isNullOrBlank()) {
                if (activity != null) {
                    triggerDriveAction(activity, DriveSyncAction.CONNECT_ONLY)
                } else {
                    emitMessage("Conecta tu cuenta de Google Drive primero.")
                }
            } else {
                syncWithDrive(activity ?: appContext, userInitiated = true)
            }
        }
    }

    fun resolveDriveConflictUseRemote() {
        val conflict = filterState.value.driveConflict ?: return
        viewModelScope.launch {
            filterState.value = filterState.value.copy(
                isDriveSyncing = true,
                driveConflict = null,
                driveStatusMessage = "Aplicando versión de Drive..."
            )
            applyRemotePayload(conflict.remotePayload, fileItem = null, email = null)
            filterState.value = filterState.value.copy(
                isDriveSyncing = false,
                driveStatusMessage = "Sincronizado desde ${conflict.remoteDevice} (rev. ${conflict.remoteRevision})"
            )
            emitMessage("Datos actualizados con la versión de Google Drive")
        }
    }

    fun resolveDriveConflictKeepLocal(activity: Activity?) {
        val conflict = filterState.value.driveConflict ?: return
        filterState.value = filterState.value.copy(driveConflict = null)
        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            val ctx: Context = activity ?: appContext
            when (val outcome = driveSyncManager.requestDriveAuthorization(ctx)) {
                is DriveAuthOutcome.Authorized -> {
                    forceUploadLocalPayload(
                        token = outcome.accessToken,
                        nextRevision = maxOf(conflict.remoteRevision, prefs.lastKnownDriveRevision) + 1L,
                        userInitiated = true
                    )
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    val pendingIntent = outcome.authorizationResult.pendingIntent
                    if (activity != null && pendingIntent != null) {
                        pendingDriveAction = DriveSyncAction.UPLOAD_BACKUP
                        val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        _events.emit(SaldoUiEvent.LaunchDriveConsent(request))
                    } else {
                        finishDriveError("Se requiere autorizar Google Drive en Ajustes.")
                    }
                }
                is DriveAuthOutcome.Error -> finishDriveError(outcome.message)
            }
        }
    }

    fun dismissDriveConflict() {
        filterState.value = filterState.value.copy(driveConflict = null)
    }

    private suspend fun markDirtyAndScheduleAutoSync() {
        val now = System.currentTimeMillis()
        preferencesRepo.markLocalChangesPending(now)
        if (!onlineState.value) return
        val prefs = preferencesRepo.preferencesFlow.first()
        if (prefs.autoDriveSyncEnabled && !prefs.driveEmail.isNullOrBlank()) {
            autoSyncJob?.cancel()
            autoSyncJob = viewModelScope.launch {
                delay(2_500L)
                if (onlineState.value) {
                    syncWithDrive(appContext, userInitiated = false)
                }
            }
        }
    }

    private suspend fun syncWithDrive(context: Context, userInitiated: Boolean) {
        if (!onlineState.value && !NetworkConnectivityObserver.isCurrentlyOnline(appContext)) {
            if (userInitiated) {
                finishDriveError("Sin conexión a internet. Tus datos locales están a salvo y podrás sincronizar Drive al reconectar.")
            }
            return
        }
        if (filterState.value.isDriveSyncing) return
        filterState.value = filterState.value.copy(
            isDriveSyncing = true,
            driveStatusMessage = "Sincronizando respaldo con Google Drive..."
        )
        when (val outcome = driveSyncManager.requestDriveAuthorization(context)) {
            is DriveAuthOutcome.Authorized -> performSmartSyncWithToken(outcome.accessToken, userInitiated)
            is DriveAuthOutcome.NeedsResolution -> {
                val pendingIntent = outcome.authorizationResult.pendingIntent
                if (userInitiated && context is Activity && pendingIntent != null) {
                    pendingDriveAction = DriveSyncAction.CONNECT_ONLY
                    val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    _events.emit(SaldoUiEvent.LaunchDriveConsent(request))
                } else {
                    filterState.value = filterState.value.copy(
                        isDriveSyncing = false,
                        driveStatusMessage = "Toca Sincronizar ahora en Ajustes para reautorizar Drive"
                    )
                }
            }
            is DriveAuthOutcome.Error -> {
                if (userInitiated) finishDriveError(outcome.message)
                else filterState.value = filterState.value.copy(
                    isDriveSyncing = false,
                    driveStatusMessage = "Pendiente de conexión para respaldar en Drive"
                )
            }
        }
    }

    fun triggerDriveAction(
        activity: Activity?,
        action: DriveSyncAction,
        csvScope: CsvExportScope = CsvExportScope.FULL_REPORT
    ) {
        if (activity == null) {
            emitMessage("No se pudo acceder a la actividad para iniciar Google Drive.")
            return
        }
        if (!onlineState.value && !NetworkConnectivityObserver.isCurrentlyOnline(appContext)) {
            emitMessage("Sin conexión a internet para conectar con Google Drive.")
            return
        }
        pendingDriveAction = action
        pendingCsvScope = csvScope

        viewModelScope.launch {
            filterState.value = filterState.value.copy(
                isDriveSyncing = true,
                driveStatusMessage = "Conectando con Google Drive..."
            )
            when (val outcome = driveSyncManager.requestDriveAuthorization(activity)) {
                is DriveAuthOutcome.Authorized -> executeDriveActionWithToken(outcome.accessToken, action)
                is DriveAuthOutcome.NeedsResolution -> {
                    val pendingIntent = outcome.authorizationResult.pendingIntent
                    if (pendingIntent != null) {
                        val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        _events.emit(SaldoUiEvent.LaunchDriveConsent(request))
                    } else {
                        finishDriveError("Se requiere autorización adicional de Google.")
                    }
                }
                is DriveAuthOutcome.Error -> finishDriveError(outcome.message)
            }
        }
    }

    fun handleDriveResolutionResult(activity: Activity?, resultCode: Int, data: Intent?) {
        val action = pendingDriveAction ?: DriveSyncAction.CONNECT_ONLY
        if (activity == null) {
            pendingDriveAction = null
            finishDriveError("No se pudo acceder a la actividad para completar la autorización de Drive.")
            return
        }
        val resolution = driveSyncManager.extractTokenResultFromIntent(activity, data)
        if (resultCode != Activity.RESULT_OK) {
            pendingDriveAction = null
            val message = when (resolution) {
                is DriveResolutionOutcome.Error -> resolution.message
                is DriveResolutionOutcome.Token -> "Autorización de Google Drive cancelada."
            }
            finishDriveError(message)
            return
        }
        when (resolution) {
            is DriveResolutionOutcome.Token -> {
                viewModelScope.launch {
                    executeDriveActionWithToken(resolution.accessToken, action)
                }
            }
            is DriveResolutionOutcome.Error -> {
                pendingDriveAction = null
                finishDriveError(resolution.message)
            }
        }
    }

    fun disconnectGoogleDrive() {
        autoSyncJob?.cancel()
        viewModelScope.launch {
            preferencesRepo.clearDriveConnection()
            filterState.value = filterState.value.copy(
                driveStatusMessage = "Cuenta desconectada",
                driveConflict = null
            )
            emitMessage("Google Drive desconectado")
        }
    }

    private suspend fun executeDriveActionWithToken(token: String, action: DriveSyncAction) {
        try {
            val prefs = preferencesRepo.preferencesFlow.first()
            val email = driveSyncManager.fetchUserEmail(token) ?: prefs.driveEmail

            when (action) {
                DriveSyncAction.CONNECT_ONLY -> {
                    preferencesRepo.updateDriveMetadata(
                        email = email,
                        fileId = prefs.driveBackupFileId,
                        syncAt = prefs.lastDriveSyncAt,
                        autoSyncEnabled = true
                    )
                    performSmartSyncWithToken(token, userInitiated = true, resolvedEmail = email)
                }
                DriveSyncAction.UPLOAD_BACKUP -> {
                    forceUploadLocalPayload(
                        token = token,
                        nextRevision = prefs.lastKnownDriveRevision + 1L,
                        userInitiated = true,
                        resolvedEmail = email
                    )
                }
                DriveSyncAction.RESTORE_BACKUP -> {
                    filterState.value = filterState.value.copy(driveStatusMessage = "Descargando respaldo de Drive...")
                    val res = driveSyncManager.downloadBackupJson(token, prefs.driveBackupFileId)
                    res.onSuccess { (fileItem, payload) ->
                        applyRemotePayload(payload, fileItem, email)
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveStatusMessage = "Datos restaurados desde Drive (rev. ${payload.revision})"
                        )
                        emitMessage("Respaldo restaurado en Firebase (${payload.transactions.size} movimientos)")
                    }.onFailure { err ->
                        finishDriveError(err.message ?: "No se pudo restaurar desde Drive")
                    }
                }
                DriveSyncAction.UPLOAD_CSV -> {
                    filterState.value = filterState.value.copy(driveStatusMessage = "Subiendo CSV a Google Drive...")
                    val csv = buildCompleteCsv(pendingCsvScope)
                    val month = filterState.value.selectedMonth
                    val fileName = "${pendingCsvScope.filePrefix}_${month.year}_${month.month}.csv"
                    val res = driveSyncManager.uploadCsvFile(token, fileName, csv)
                    res.onSuccess {
                        val now = System.currentTimeMillis()
                        preferencesRepo.updateDriveMetadata(email = email, fileId = prefs.driveBackupFileId, syncAt = now)
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveStatusMessage = "CSV guardado en Google Drive"
                        )
                        emitMessage("Archivo $fileName guardado en Google Drive")
                    }.onFailure { err ->
                        finishDriveError(err.message ?: "Error al subir CSV a Drive")
                    }
                }
                DriveSyncAction.UPLOAD_WEB_COMPANION -> {
                    filterState.value = filterState.value.copy(driveStatusMessage = "Subiendo Nivia Web a Google Drive...")
                    val clientId = appContext.getString(R.string.default_web_client_id)
                    val html = WebCompanionGenerator.buildHtml(appContext, clientId)
                    val res = driveSyncManager.uploadWebCompanionHtml(token, html)
                    res.onSuccess {
                        val now = System.currentTimeMillis()
                        preferencesRepo.updateDriveMetadata(email = email, fileId = prefs.driveBackupFileId, syncAt = now)
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveStatusMessage = "nivia_pc_web.html guardado en Google Drive"
                        )
                        emitMessage("nivia_pc_web.html subido a tu Google Drive")
                    }.onFailure { err ->
                        finishDriveError(err.message ?: "Error al subir Nivia Web a Drive")
                    }
                }
            }
        } finally {
            pendingDriveAction = null
        }
    }

    private suspend fun performSmartSyncWithToken(
        token: String,
        userInitiated: Boolean,
        resolvedEmail: String? = null
    ) {
        val prefs = preferencesRepo.preferencesFlow.first()
        val email = resolvedEmail ?: driveSyncManager.fetchUserEmail(token) ?: prefs.driveEmail
        val dlOutcome = driveSyncManager.downloadBackupOrNotFound(token, prefs.driveBackupFileId)
        dlOutcome.onFailure { err ->
            if (userInitiated) finishDriveError(err.message ?: "Error al consultar Google Drive")
            else filterState.value = filterState.value.copy(
                isDriveSyncing = false,
                driveStatusMessage = "Sin conexión para sincronizar Drive"
            )
            return
        }

        when (val outcome = dlOutcome.getOrThrow()) {
            DriveDownloadOutcome.NotFound -> {
                forceUploadLocalPayload(
                    token = token,
                    nextRevision = maxOf(1L, prefs.lastKnownDriveRevision + 1L),
                    userInitiated = userInitiated,
                    resolvedEmail = email
                )
            }
            is DriveDownloadOutcome.Found -> {
                val remote = outcome.payload
                val fileItem = outcome.fileItem
                val remoteRev = remote.revision
                val knownRev = prefs.lastKnownDriveRevision
                val remoteNewer = remoteRev > knownRev ||
                    (remoteRev == knownRev && remote.updatedAt > (prefs.lastDriveSyncAt ?: 0L) && remote.lastModifiedBy != "Android")

                when {
                    remoteNewer && prefs.hasPendingLocalChanges -> {
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveConflict = DriveSyncConflictUi(
                                remoteRevision = remoteRev,
                                remoteUpdatedAt = remote.updatedAt,
                                remoteDevice = remote.lastModifiedBy,
                                localUpdatedAt = prefs.localChangeTimestamp,
                                remotePayload = remote
                            ),
                            driveStatusMessage = "Conflicto detectado con versión de ${remote.lastModifiedBy}"
                        )
                    }
                    remoteNewer -> {
                        applyRemotePayload(remote, fileItem, email)
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveStatusMessage = "Actualizado desde ${remote.lastModifiedBy} (rev. $remoteRev)"
                        )
                        if (userInitiated) emitMessage("Sincronizado desde ${remote.lastModifiedBy}")
                    }
                    prefs.hasPendingLocalChanges || knownRev == 0L -> {
                        forceUploadLocalPayload(
                            token = token,
                            nextRevision = maxOf(remoteRev, knownRev) + 1L,
                            userInitiated = userInitiated,
                            resolvedEmail = email,
                            knownFileId = fileItem.id
                        )
                    }
                    else -> {
                        val now = System.currentTimeMillis()
                        preferencesRepo.updateDriveMetadata(
                            email = email,
                            fileId = fileItem.id,
                            syncAt = now,
                            revision = remoteRev,
                            modifiedTime = fileItem.modifiedTime,
                            clearPendingChanges = true
                        )
                        filterState.value = filterState.value.copy(
                            isDriveSyncing = false,
                            driveStatusMessage = "Al día (rev. $remoteRev)"
                        )
                        if (userInitiated) emitMessage("Tu cuenta ya está sincronizada con Drive")
                    }
                }
            }
        }
    }

    private suspend fun forceUploadLocalPayload(
        token: String,
        nextRevision: Long,
        userInitiated: Boolean,
        resolvedEmail: String? = null,
        knownFileId: String? = null
    ) {
        val prefs = preferencesRepo.preferencesFlow.first()
        val email = resolvedEmail ?: prefs.driveEmail
        val payload = repository.buildBackupPayload(
            revision = nextRevision,
            currencySymbol = uiState.value.currencySymbol,
            themeMode = uiState.value.themeMode.name,
            lastModifiedBy = "Android"
        )
        val res = driveSyncManager.uploadBackupJson(
            accessToken = token,
            payload = payload,
            knownFileId = knownFileId ?: prefs.driveBackupFileId
        )
        res.onSuccess { fileItem ->
            val now = System.currentTimeMillis()
            preferencesRepo.updateDriveMetadata(
                email = email,
                fileId = fileItem.id,
                syncAt = now,
                revision = nextRevision,
                modifiedTime = fileItem.modifiedTime,
                clearPendingChanges = true
            )
            filterState.value = filterState.value.copy(
                isDriveSyncing = false,
                driveStatusMessage = "Respaldado (rev. $nextRevision)"
            )
            if (userInitiated) emitMessage("Respaldo guardado en Google Drive")
        }.onFailure { err ->
            if (userInitiated) finishDriveError(err.message ?: "Error al subir respaldo")
            else filterState.value = filterState.value.copy(
                isDriveSyncing = false,
                driveStatusMessage = "Cambios pendientes de respaldo"
            )
        }
    }

    private suspend fun applyRemotePayload(
        payload: SaldoBackupPayload,
        fileItem: DriveFileItem?,
        email: String?
    ) {
        repository.restoreFromBackup(payload)
        if (payload.currencySymbol.isNotBlank()) {
            preferencesRepo.setCurrencySymbol(payload.currencySymbol)
        }
        ThemeMode.entries.firstOrNull { it.name == payload.themeMode }?.let { mode ->
            preferencesRepo.setThemeMode(mode)
        }
        repository.saveUserSettings(
            currencySymbol = payload.currencySymbol.takeIf { it.isNotBlank() },
            themeMode = ThemeMode.entries.firstOrNull { it.name == payload.themeMode }?.name
        )
        val now = System.currentTimeMillis()
        preferencesRepo.updateDriveMetadata(
            email = email,
            fileId = fileItem?.id,
            syncAt = now,
            revision = payload.revision,
            modifiedTime = fileItem?.modifiedTime,
            clearPendingChanges = true
        )
    }

    private fun finishDriveError(msg: String) {
        filterState.value = filterState.value.copy(
            isDriveSyncing = false,
            driveStatusMessage = msg
        )
        emitMessage(msg)
    }

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _events.emit(SaldoUiEvent.ShowMessage(message))
        }
    }

    private data class PentaResource(
        val accounts: FirestoreResourceState<List<AccountEntity>>,
        val categories: FirestoreResourceState<List<CategoryEntity>>,
        val transactions: FirestoreResourceState<List<TransactionEntity>>,
        val loans: FirestoreResourceState<List<LoanEntity>>,
        val loanPayments: FirestoreResourceState<List<LoanPaymentEntity>>
    )

    companion object {
        fun normalizeWebUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
            val withScheme = if (
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val parsed = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return null
            val host = parsed.host?.trim().orEmpty()
            val scheme = parsed.scheme?.lowercase().orEmpty()
            if (scheme !in setOf("http", "https")) return null
            if (host.isEmpty()) return null
            if (host != "localhost" && !host.contains(".")) return null
            return withScheme
        }
    }
}
