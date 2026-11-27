package com.example.ui.model

import com.example.data.model.AccountEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.preferences.ThemeMode
import com.example.util.MonthYear
import java.text.Normalizer
import java.util.Locale

data class AccountItemUi(
    val account: AccountEntity,
    val currentBalance: Double,
    val monthIncome: Double,
    val monthExpense: Double
)

data class TransactionItemUi(
    val transaction: TransactionEntity,
    val category: CategoryEntity?,
    val account: AccountEntity?,
    val destinationAccount: AccountEntity? = null
)

enum class BudgetHealth {
    NO_LIMIT,
    HEALTHY,
    CAUTION,
    EXCEEDED
}

data class CategoryBudgetUi(
    val category: CategoryEntity,
    val spentAmount: Double,
    val remainingAmount: Double,
    val progressRatio: Float,
    val health: BudgetHealth
)

data class CategorySliceUi(
    val category: CategoryEntity,
    val amount: Double,
    val percentage: Float
)

data class MonthlyBarPoint(
    val monthYear: MonthYear,
    val incomeTotal: Double,
    val expenseTotal: Double
)

data class LoanItemUi(
    val loan: LoanEntity,
    val remainingAmount: Double,
    val progressRatio: Float,
    val payments: List<LoanPaymentEntity>,
    val accountName: String? = null,
    val incomeCategoryName: String? = null,
    val expenseCategoryName: String? = null
)

enum class LoanFilter(val label: String) {
    ALL("Todos"),
    GRANTED("Otorgados"),
    RECEIVED("Recibidos"),
    SETTLED("Saldados")
}

enum class TransactionFilter(val label: String) {
    ALL("Todos"),
    EXPENSES("Gastos"),
    INCOMES("Ingresos"),
    TRANSFERS("Transferencias")
}

enum class DriveSyncAction {
    CONNECT_ONLY,
    UPLOAD_BACKUP,
    RESTORE_BACKUP,
    UPLOAD_CSV,
    UPLOAD_WEB_COMPANION
}

data class DriveSyncConflictUi(
    val remoteRevision: Long,
    val remoteUpdatedAt: Long,
    val remoteDevice: String,
    val localUpdatedAt: Long,
    val remotePayload: com.example.data.drive.SaldoBackupPayload
)

data class DriveStatusUi(
    val connectedEmail: String? = null,
    val lastSyncAt: Long? = null,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val autoSyncEnabled: Boolean = false,
    val hasPendingChanges: Boolean = false,
    val lastKnownRevision: Long = 0L,
    val conflict: DriveSyncConflictUi? = null,
    val pcWebUrl: String = ""
)

data class GoogleAuthUiState(
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val isSigningIn: Boolean = false
) {
    val isSignedIn: Boolean get() = !uid.isNullOrBlank()
}

enum class ReportPeriodPreset(val label: String) {
    MONTH("Por mes"),
    LAST_7_DAYS("7 días"),
    LAST_30_DAYS("30 días"),
    THIS_YEAR("Este año"),
    CUSTOM("Rango")
}

data class ReminderSettingsUi(
    val enabled: Boolean = false,
    val hour: Int = 20,
    val minute: Int = 0,
    val skipIfLoggedToday: Boolean = true
)

data class SaldoUiState(
    val isLoading: Boolean = false,
    val firestoreError: String? = null,
    val isOnline: Boolean = true,
    val isOfflineLocalMode: Boolean = false,
    val hasPendingCloudSync: Boolean = false,
    val selectedMonth: MonthYear = MonthYear.current(),
    val reportPreset: ReportPeriodPreset = ReportPeriodPreset.MONTH,
    val reportStartMillis: Long = MonthYear.current().startMillis(),
    val reportEndMillis: Long = MonthYear.current().endMillis(),
    val reportPeriodLabel: String = MonthYear.current().formattedTitle(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = "$",
    val searchQuery: String = "",
    val transactionFilter: TransactionFilter = TransactionFilter.ALL,
    val selectedCategoryFilterId: String? = null,
    val selectedAccountFilterId: String? = null,
    val loanFilter: LoanFilter = LoanFilter.ALL,
    val accounts: List<AccountItemUi> = emptyList(),
    val totalAccountsBalance: Double = 0.0,
    val categories: List<CategoryEntity> = emptyList(),
    val monthTransactions: List<TransactionItemUi> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val monthIncome: Double = 0.0,
    val monthExpense: Double = 0.0,
    val monthNetBalance: Double = 0.0,
    val monthMovementCount: Int = 0,
    val monthExpenseCount: Int = 0,
    val monthIncomeCount: Int = 0,
    val monthTransferCount: Int = 0,
    val totalBudgeted: Double = 0.0,
    val totalSpentInBudgeted: Double = 0.0,
    val categoryBudgets: List<CategoryBudgetUi> = emptyList(),
    val categorySlices: List<CategorySliceUi> = emptyList(),
    val incomeCategorySlices: List<CategorySliceUi> = emptyList(),
    val sixMonthSeries: List<MonthlyBarPoint> = emptyList(),
    val loans: List<LoanItemUi> = emptyList(),
    val totalToCollect: Double = 0.0,
    val totalToPay: Double = 0.0,
    val driveStatus: DriveStatusUi = DriveStatusUi(),
    val googleAuth: GoogleAuthUiState = GoogleAuthUiState(),
    val reminderSettings: ReminderSettingsUi = ReminderSettingsUi()
) {
    val hasActiveTransactionFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            transactionFilter != TransactionFilter.ALL ||
            selectedCategoryFilterId != null ||
            selectedAccountFilterId != null
}

object TransactionSearchMatcher {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    fun matches(
        transaction: TransactionEntity,
        categoryName: String?,
        sourceAccountName: String?,
        destinationAccountName: String?,
        query: String
    ): Boolean {
        val normalizedQuery = normalize(query.trim())
        if (normalizedQuery.isEmpty()) return true
        val tokens = normalizedQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true

        val categoryLabel = if (transaction.typeEnum == TransactionType.TRANSFER) {
            "Transferencia"
        } else {
            categoryName.orEmpty()
        }

        val fields = listOf(
            normalize(transaction.title),
            normalize(transaction.notes),
            normalize(categoryLabel),
            normalize(sourceAccountName.orEmpty()),
            normalize(destinationAccountName.orEmpty())
        )

        return tokens.all { token ->
            fields.any { field -> field.contains(token) }
        }
    }
}
