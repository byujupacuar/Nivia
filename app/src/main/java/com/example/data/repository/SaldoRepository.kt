package com.example.data.repository

import com.example.data.drive.SaldoBackupPayload
import com.example.data.model.AccountEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.UserSettingsEntity
import kotlinx.coroutines.flow.Flow

interface SaldoRepository {
    val accountsFlow: Flow<FirestoreResourceState<List<AccountEntity>>>
    val categoriesFlow: Flow<FirestoreResourceState<List<CategoryEntity>>>
    val transactionsFlow: Flow<FirestoreResourceState<List<TransactionEntity>>>
    val loansFlow: Flow<FirestoreResourceState<List<LoanEntity>>>
    val loanPaymentsFlow: Flow<FirestoreResourceState<List<LoanPaymentEntity>>>
    val settingsFlow: Flow<UserSettingsEntity?>
    val hasPendingWritesFlow: Flow<Boolean>

    suspend fun ensureDefaultsSeeded(): Result<Unit>
    suspend fun saveAccount(account: AccountEntity): Result<String>
    suspend fun deleteAccountSafely(account: AccountEntity): Result<Unit>
    suspend fun saveCategory(category: CategoryEntity): Result<String>
    suspend fun updateCategoryBudget(category: CategoryEntity, newBudget: Double): Result<Unit>
    suspend fun deleteCategorySafely(category: CategoryEntity): Result<Unit>
    suspend fun saveTransaction(transaction: TransactionEntity): Result<String>
    suspend fun deleteTransaction(id: String): Result<Unit>
    suspend fun saveLoan(loan: LoanEntity, recordAccountMovement: Boolean = true): Result<String>
    suspend fun saveLoanPayment(
        loan: LoanEntity,
        paymentId: String = "",
        amount: Double,
        timestamp: Long,
        accountId: String?,
        categoryId: String?,
        note: String
    ): Result<Unit>
    suspend fun deleteLoanPayment(payment: LoanPaymentEntity): Result<Unit>
    suspend fun toggleLoanSettled(loan: LoanEntity): Result<Unit>
    suspend fun deleteLoan(loanId: String): Result<Unit>
    suspend fun saveUserSettings(
        currencySymbol: String? = null,
        themeMode: String? = null,
        pcWebAppUrl: String? = null
    ): Result<Unit>

    suspend fun fetchAllAccountsOnce(): List<AccountEntity>
    suspend fun fetchAllCategoriesOnce(): List<CategoryEntity>
    suspend fun fetchAllTransactionsOnce(): List<TransactionEntity>
    suspend fun fetchAllLoansOnce(): List<LoanEntity>
    suspend fun fetchAllLoanPaymentsOnce(): List<LoanPaymentEntity>

    suspend fun buildBackupPayload(
        revision: Long = 1L,
        currencySymbol: String = "$",
        themeMode: String = "SYSTEM",
        lastModifiedBy: String = "Android"
    ): SaldoBackupPayload

    suspend fun restoreFromBackup(payload: SaldoBackupPayload): Result<Unit>
}
