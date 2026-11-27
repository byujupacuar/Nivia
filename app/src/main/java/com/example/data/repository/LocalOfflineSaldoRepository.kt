package com.example.data.repository

import android.content.Context
import com.example.data.drive.BackupAccountDto
import com.example.data.drive.BackupCategoryDto
import com.example.data.drive.BackupLoanDto
import com.example.data.drive.BackupLoanPaymentDto
import com.example.data.drive.BackupTransactionDto
import com.example.data.drive.SaldoBackupPayload
import com.example.data.model.AccountEntity
import com.example.data.model.AccountType
import com.example.data.model.CategoryEntity
import com.example.data.model.DefaultSaldoSeeds
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.UserSettingsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Fully functional device-local repository used when the user launches the app
 * offline without signing in yet. All reads/writes persist immediately to
 * `nivia_offline_local.json` inside `filesDir`.
 */
class LocalOfflineSaldoRepository(
    context: Context
) : SaldoRepository {

    private val storageFile = File(context.applicationContext.filesDir, "nivia_offline_local.json")
    private val mutex = Mutex()
    private val localUserId = LOCAL_USER_ID

    companion object {
        const val LOCAL_USER_ID = "local_offline_user"
    }

    private data class StoreSnapshot(
        val accounts: List<AccountEntity> = emptyList(),
        val categories: List<CategoryEntity> = emptyList(),
        val transactions: List<TransactionEntity> = emptyList(),
        val loans: List<LoanEntity> = emptyList(),
        val loanPayments: List<LoanPaymentEntity> = emptyList(),
        val settings: UserSettingsEntity? = null
    )

    private val storeState = MutableStateFlow(readSnapshotFromDisk())

    override val accountsFlow: Flow<FirestoreResourceState<List<AccountEntity>>> =
        storeState.map { snap ->
            FirestoreResourceState.Success(
                snap.accounts.sortedWith(compareByDescending<AccountEntity> { it.defaultAccount }.thenBy { it.name })
            )
        }

    override val categoriesFlow: Flow<FirestoreResourceState<List<CategoryEntity>>> =
        storeState.map { snap ->
            FirestoreResourceState.Success(
                snap.categories.sortedWith(compareBy<CategoryEntity> { it.type }.thenBy { it.name })
            )
        }

    override val transactionsFlow: Flow<FirestoreResourceState<List<TransactionEntity>>> =
        storeState.map { snap ->
            FirestoreResourceState.Success(snap.transactions.sortedByDescending { it.timestamp })
        }

    override val loansFlow: Flow<FirestoreResourceState<List<LoanEntity>>> =
        storeState.map { snap ->
            FirestoreResourceState.Success(
                snap.loans.sortedWith(compareBy<LoanEntity> { it.settled }.thenByDescending { it.loanDate })
            )
        }

    override val loanPaymentsFlow: Flow<FirestoreResourceState<List<LoanPaymentEntity>>> =
        storeState.map { snap ->
            FirestoreResourceState.Success(snap.loanPayments.sortedByDescending { it.timestamp })
        }

    override val settingsFlow: Flow<UserSettingsEntity?> =
        storeState.map { it.settings }

    override val hasPendingWritesFlow: Flow<Boolean> = flowOf(false)

    private suspend fun updateStore(transform: (StoreSnapshot) -> StoreSnapshot) {
        mutex.withLock {
            val next = transform(storeState.value)
            storeState.value = next
            withContext(Dispatchers.IO) {
                writeSnapshotToDisk(next)
            }
        }
    }

    override suspend fun ensureDefaultsSeeded(): Result<Unit> = runCatching {
        updateStore { cur ->
            val accounts = cur.accounts.ifEmpty { DefaultSaldoSeeds.defaultAccounts(localUserId) }
            val seededCats = DefaultSaldoSeeds.defaultCategories(localUserId)
            val categories = if (cur.categories.isEmpty()) {
                seededCats
            } else {
                val missing = seededCats.filter { seed ->
                    seed.id in setOf("default_cat_loan_granted", "default_cat_loan_received", "default_cat_loan_payment") &&
                        cur.categories.none { it.type == seed.type && it.name.equals(seed.name, ignoreCase = true) }
                }
                cur.categories + missing
            }
            val settings = cur.settings ?: UserSettingsEntity(
                id = "preferences",
                userId = localUserId,
                currencySymbol = "$",
                themeMode = "SYSTEM",
                pcWebAppUrl = ""
            )
            cur.copy(accounts = accounts, categories = categories, settings = settings)
        }
    }

    override suspend fun saveAccount(account: AccountEntity): Result<String> = runCatching {
        val docId = account.id.ifBlank { "acc_${UUID.randomUUID().toString().take(8)}" }
        val clean = account.copy(
            id = docId,
            userId = localUserId,
            name = account.name.trim().take(100),
            iconKey = account.iconKey.ifBlank { "wallet" }.take(60)
        )
        updateStore { cur ->
            val updated = if (cur.accounts.any { it.id == docId }) {
                cur.accounts.map { if (it.id == docId) clean else it }
            } else {
                cur.accounts + clean
            }
            cur.copy(accounts = updated)
        }
        docId
    }

    override suspend fun deleteAccountSafely(account: AccountEntity): Result<Unit> = runCatching {
        val cur = storeState.value
        if (cur.accounts.size <= 1) {
            throw IllegalStateException("Debe existir al menos una cuenta activa.")
        }
        val fallback = cur.accounts.firstOrNull { it.id != account.id && it.defaultAccount }
            ?: cur.accounts.first { it.id != account.id }

        updateStore { state ->
            state.copy(
                accounts = state.accounts.filterNot { it.id == account.id },
                transactions = state.transactions.map { tx ->
                    tx.copy(
                        accountId = if (tx.accountId == account.id) fallback.id else tx.accountId,
                        destinationAccountId = if (tx.destinationAccountId == account.id) fallback.id else tx.destinationAccountId
                    )
                },
                loans = state.loans.map { loan ->
                    loan.copy(accountId = if (loan.accountId == account.id) fallback.id else loan.accountId)
                },
                loanPayments = state.loanPayments.map { pay ->
                    pay.copy(accountId = if (pay.accountId == account.id) fallback.id else pay.accountId)
                }
            )
        }
    }

    override suspend fun saveCategory(category: CategoryEntity): Result<String> = runCatching {
        val cleanType = if (category.type == TransactionType.INCOME.name) TransactionType.INCOME.name else TransactionType.EXPENSE.name
        val docId = category.id.ifBlank { "cat_${UUID.randomUUID().toString().take(8)}" }
        val clean = category.copy(
            id = docId,
            userId = localUserId,
            name = category.name.trim().take(100),
            iconKey = category.iconKey.ifBlank { "category" }.take(60),
            type = cleanType,
            monthlyBudget = if (cleanType == TransactionType.EXPENSE.name) category.monthlyBudget.coerceAtLeast(0.0) else 0.0
        )
        updateStore { cur ->
            val updated = if (cur.categories.any { it.id == docId }) {
                cur.categories.map { if (it.id == docId) clean else it }
            } else {
                cur.categories + clean
            }
            cur.copy(categories = updated)
        }
        docId
    }

    override suspend fun updateCategoryBudget(category: CategoryEntity, newBudget: Double): Result<Unit> = runCatching {
        updateStore { cur ->
            cur.copy(
                categories = cur.categories.map {
                    if (it.id == category.id) it.copy(monthlyBudget = newBudget.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    override suspend fun deleteCategorySafely(category: CategoryEntity): Result<Unit> = runCatching {
        val cur = storeState.value
        val matching = cur.categories.filter { it.type == category.type }
        if (matching.size <= 1) {
            throw IllegalStateException("Debe existir al menos una categoría de este tipo.")
        }
        val fallback = matching.firstOrNull { it.id != category.id && it.defaultCategory }
            ?: matching.first { it.id != category.id }

        updateStore { state ->
            state.copy(
                categories = state.categories.filterNot { it.id == category.id },
                transactions = state.transactions.map { tx ->
                    if (tx.categoryId == category.id) tx.copy(categoryId = fallback.id) else tx
                },
                loans = state.loans.map { loan ->
                    if (category.type == TransactionType.INCOME.name && loan.incomeCategoryId == category.id) {
                        loan.copy(incomeCategoryId = fallback.id)
                    } else if (category.type == TransactionType.EXPENSE.name && loan.expenseCategoryId == category.id) {
                        loan.copy(expenseCategoryId = fallback.id)
                    } else loan
                },
                loanPayments = state.loanPayments.map { pay ->
                    if (pay.categoryId == category.id) pay.copy(categoryId = fallback.id) else pay
                }
            )
        }
    }

    override suspend fun saveTransaction(transaction: TransactionEntity): Result<String> = runCatching {
        val docId = transaction.id.ifBlank { "tx_${UUID.randomUUID().toString().take(8)}" }
        val clean = transaction.copy(
            id = docId,
            userId = localUserId,
            title = transaction.title.trim().take(150),
            notes = transaction.notes.trim().take(500),
            timestamp = transaction.timestamp.coerceAtLeast(0L)
        )
        updateStore { cur ->
            val updated = if (cur.transactions.any { it.id == docId }) {
                cur.transactions.map { if (it.id == docId) clean else it }
            } else {
                cur.transactions + clean
            }
            cur.copy(transactions = updated)
        }
        docId
    }

    override suspend fun deleteTransaction(id: String): Result<Unit> = runCatching {
        updateStore { cur ->
            cur.copy(transactions = cur.transactions.filterNot { it.id == id })
        }
    }

    override suspend fun saveLoan(loan: LoanEntity, recordAccountMovement: Boolean): Result<String> = runCatching {
        val docId = loan.id.ifBlank { "loan_${UUID.randomUUID().toString().take(8)}" }
        updateStore { cur ->
            val accounts = cur.accounts
            val categories = cur.categories
            val safeAccountId = loan.accountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull()?.id
            val isReceived = loan.directionEnum == LoanDirection.RECEIVED

            val safeIncomeCategoryId = if (isReceived) {
                loan.incomeCategoryId?.takeIf { id ->
                    categories.any { it.id == id && it.typeEnum == TransactionType.INCOME }
                } ?: categories.firstOrNull {
                    it.typeEnum == TransactionType.INCOME && it.name.equals("Préstamo recibido", ignoreCase = true)
                }?.id ?: categories.firstOrNull { it.typeEnum == TransactionType.INCOME }?.id
            } else null

            val safeExpenseCategoryId = if (!isReceived) {
                loan.expenseCategoryId?.takeIf { id ->
                    categories.any { it.id == id && it.typeEnum == TransactionType.EXPENSE }
                } ?: categories.firstOrNull {
                    it.typeEnum == TransactionType.EXPENSE && it.name.equals("Préstamo otorgado", ignoreCase = true)
                }?.id ?: categories.firstOrNull { it.typeEnum == TransactionType.EXPENSE }?.id
            } else null

            val existingLoan = cur.loans.firstOrNull { it.id == docId }
            val existingPayments = cur.loanPayments.filter { it.loanId == docId }
            val effectivePaid = if (existingPayments.isNotEmpty()) {
                existingPayments.sumOf { it.amount }.coerceAtLeast(0.0)
            } else {
                loan.paidAmount.coerceIn(0.0, loan.principalAmount)
            }

            val existingTxId = loan.transactionId?.takeIf { it.isNotBlank() }
                ?: existingLoan?.transactionId?.takeIf { it.isNotBlank() }

            var nextTransactions = cur.transactions
            val updatedTxId: String? = if (recordAccountMovement && safeAccountId != null) {
                val txType = if (isReceived) TransactionType.INCOME else TransactionType.EXPENSE
                val txCategoryId = if (isReceived) safeIncomeCategoryId else safeExpenseCategoryId
                if (txCategoryId != null) {
                    val txId = existingTxId ?: "tx_${UUID.randomUUID().toString().take(8)}"
                    val txTitle = if (isReceived) {
                        "Préstamo recibido: ${loan.personName.trim()}"
                    } else {
                        "Préstamo otorgado: ${loan.personName.trim()}"
                    }
                    val txEntity = TransactionEntity(
                        id = txId,
                        userId = localUserId,
                        title = txTitle.take(150),
                        amount = loan.principalAmount,
                        type = txType.name,
                        categoryId = txCategoryId,
                        accountId = safeAccountId,
                        timestamp = loan.loanDate.coerceAtLeast(0L),
                        notes = loan.notes.trim().take(500)
                    )
                    nextTransactions = if (nextTransactions.any { it.id == txId }) {
                        nextTransactions.map { if (it.id == txId) txEntity else it }
                    } else {
                        nextTransactions + txEntity
                    }
                    txId
                } else existingTxId
            } else {
                if (!existingTxId.isNullOrBlank()) {
                    nextTransactions = nextTransactions.filterNot { it.id == existingTxId }
                }
                null
            }

            val settled = effectivePaid >= loan.principalAmount - 0.005
            val normalized = loan.copy(
                id = docId,
                userId = localUserId,
                personName = loan.personName.trim().take(120),
                paidAmount = effectivePaid,
                loanDate = loan.loanDate.coerceAtLeast(0L),
                notes = loan.notes.trim().take(500),
                settled = settled,
                accountId = safeAccountId,
                incomeCategoryId = safeIncomeCategoryId,
                expenseCategoryId = safeExpenseCategoryId,
                transactionId = updatedTxId
            )

            val nextLoans = if (cur.loans.any { it.id == docId }) {
                cur.loans.map { if (it.id == docId) normalized else it }
            } else {
                cur.loans + normalized
            }
            cur.copy(loans = nextLoans, transactions = nextTransactions)
        }
        docId
    }

    override suspend fun saveLoanPayment(
        loan: LoanEntity,
        paymentId: String,
        amount: Double,
        timestamp: Long,
        accountId: String?,
        categoryId: String?,
        note: String
    ): Result<Unit> = runCatching {
        if (amount <= 0.0) throw IllegalArgumentException("El abono debe ser mayor a cero.")
        updateStore { cur ->
            val accounts = cur.accounts
            val categories = cur.categories
            val isReceivedLoan = loan.directionEnum == LoanDirection.RECEIVED
            val txType = if (isReceivedLoan) TransactionType.EXPENSE else TransactionType.INCOME

            val safeAccountId = accountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: loan.accountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull()?.id

            val preferredLoanCatId = if (isReceivedLoan) loan.expenseCategoryId else loan.incomeCategoryId
            val safeCategoryId = categoryId?.takeIf { id -> categories.any { it.id == id && it.typeEnum == txType } }
                ?: preferredLoanCatId?.takeIf { id -> categories.any { it.id == id && it.typeEnum == txType } }
                ?: categories.firstOrNull {
                    it.typeEnum == txType && it.name.equals("Pago de préstamos", ignoreCase = true)
                }?.id
                ?: categories.firstOrNull { it.typeEnum == txType && it.name.contains("préstamo", ignoreCase = true) }?.id
                ?: categories.firstOrNull { it.typeEnum == txType }?.id

            val oldPayment = paymentId.takeIf { it.isNotBlank() }?.let { pid ->
                cur.loanPayments.firstOrNull { it.id == pid }
            }
            val finalPayId = paymentId.ifBlank { "pay_${UUID.randomUUID().toString().take(8)}" }

            val txTitle = if (isReceivedLoan) {
                "Pago préstamo: ${loan.personName}"
            } else {
                "Cobro préstamo: ${loan.personName}"
            }

            var nextTransactions = cur.transactions
            val linkedTxId: String? = if (safeAccountId != null && safeCategoryId != null) {
                val txId = oldPayment?.transactionId?.takeIf { it.isNotBlank() }
                    ?: "tx_${UUID.randomUUID().toString().take(8)}"
                val tx = TransactionEntity(
                    id = txId,
                    userId = localUserId,
                    title = txTitle.take(150),
                    amount = amount,
                    type = txType.name,
                    categoryId = safeCategoryId,
                    accountId = safeAccountId,
                    timestamp = timestamp.coerceAtLeast(0L),
                    notes = note.trim().take(500)
                )
                nextTransactions = if (nextTransactions.any { it.id == txId }) {
                    nextTransactions.map { if (it.id == txId) tx else it }
                } else {
                    nextTransactions + tx
                }
                txId
            } else oldPayment?.transactionId

            val paymentEntity = LoanPaymentEntity(
                id = finalPayId,
                userId = localUserId,
                loanId = loan.id,
                amount = amount,
                timestamp = timestamp.coerceAtLeast(0L),
                note = note.trim().take(500),
                accountId = safeAccountId,
                categoryId = safeCategoryId,
                transactionId = linkedTxId
            )

            val nextPayments = if (cur.loanPayments.any { it.id == finalPayId }) {
                cur.loanPayments.map { if (it.id == finalPayId) paymentEntity else it }
            } else {
                cur.loanPayments + paymentEntity
            }

            val allPaymentsForLoan = nextPayments.filter { it.loanId == loan.id }
            val newPaid = allPaymentsForLoan.sumOf { it.amount }.coerceIn(0.0, loan.principalAmount)
            val settled = newPaid >= loan.principalAmount - 0.005

            val nextLoans = cur.loans.map {
                if (it.id == loan.id) it.copy(paidAmount = newPaid, settled = settled) else it
            }

            cur.copy(
                transactions = nextTransactions,
                loanPayments = nextPayments,
                loans = nextLoans
            )
        }
    }

    override suspend fun deleteLoanPayment(payment: LoanPaymentEntity): Result<Unit> = runCatching {
        updateStore { cur ->
            val nextTx = if (!payment.transactionId.isNullOrBlank()) {
                cur.transactions.filterNot { it.id == payment.transactionId }
            } else cur.transactions
            val nextPayments = cur.loanPayments.filterNot { it.id == payment.id }
            val nextLoans = cur.loans.map { loan ->
                if (loan.id == payment.loanId) {
                    val newPaid = (loan.paidAmount - payment.amount).coerceAtLeast(0.0)
                    loan.copy(paidAmount = newPaid, settled = newPaid >= loan.principalAmount - 0.005)
                } else loan
            }
            cur.copy(transactions = nextTx, loanPayments = nextPayments, loans = nextLoans)
        }
    }

    override suspend fun toggleLoanSettled(loan: LoanEntity): Result<Unit> = runCatching {
        updateStore { cur ->
            val nextSettled = !loan.settled
            val nextPaid = if (nextSettled) {
                loan.principalAmount
            } else {
                val pays = cur.loanPayments.filter { it.loanId == loan.id }
                if (pays.isNotEmpty()) pays.sumOf { it.amount }.coerceAtMost(loan.principalAmount)
                else loan.paidAmount.coerceAtMost(loan.principalAmount)
            }
            cur.copy(
                loans = cur.loans.map {
                    if (it.id == loan.id) it.copy(settled = nextSettled, paidAmount = nextPaid) else it
                }
            )
        }
    }

    override suspend fun deleteLoan(loanId: String): Result<Unit> = runCatching {
        updateStore { cur ->
            val loan = cur.loans.firstOrNull { it.id == loanId }
            val payments = cur.loanPayments.filter { it.loanId == loanId }
            val txIds = buildSet {
                loan?.transactionId?.takeIf { it.isNotBlank() }?.let { add(it) }
                payments.mapNotNull { it.transactionId?.takeIf { tid -> tid.isNotBlank() } }.forEach { add(it) }
            }
            cur.copy(
                loans = cur.loans.filterNot { it.id == loanId },
                loanPayments = cur.loanPayments.filterNot { it.loanId == loanId },
                transactions = cur.transactions.filterNot { it.id in txIds }
            )
        }
    }

    override suspend fun saveUserSettings(
        currencySymbol: String?,
        themeMode: String?,
        pcWebAppUrl: String?
    ): Result<Unit> = runCatching {
        updateStore { cur ->
            val base = cur.settings ?: UserSettingsEntity(id = "preferences", userId = localUserId)
            cur.copy(
                settings = base.copy(
                    currencySymbol = currencySymbol?.take(10) ?: base.currencySymbol,
                    themeMode = themeMode ?: base.themeMode,
                    pcWebAppUrl = pcWebAppUrl?.take(500) ?: base.pcWebAppUrl
                )
            )
        }
    }

    override suspend fun fetchAllAccountsOnce(): List<AccountEntity> = storeState.value.accounts
    override suspend fun fetchAllCategoriesOnce(): List<CategoryEntity> = storeState.value.categories
    override suspend fun fetchAllTransactionsOnce(): List<TransactionEntity> = storeState.value.transactions
    override suspend fun fetchAllLoansOnce(): List<LoanEntity> = storeState.value.loans
    override suspend fun fetchAllLoanPaymentsOnce(): List<LoanPaymentEntity> = storeState.value.loanPayments

    override suspend fun buildBackupPayload(
        revision: Long,
        currencySymbol: String,
        themeMode: String,
        lastModifiedBy: String
    ): SaldoBackupPayload {
        val snap = storeState.value
        val now = System.currentTimeMillis()
        val accIdToLong = snap.accounts.mapIndexed { idx, acc -> acc.id to (idx + 1).toLong() }.toMap()
        val catIdToLong = snap.categories.mapIndexed { idx, cat -> cat.id to (idx + 1).toLong() }.toMap()
        val txIdToLong = snap.transactions.mapIndexed { idx, tx -> tx.id to (idx + 1).toLong() }.toMap()
        val loanIdToLong = snap.loans.mapIndexed { idx, l -> l.id to (idx + 1).toLong() }.toMap()

        return SaldoBackupPayload(
            schemaVersion = 5,
            revision = revision,
            exportedAt = now,
            updatedAt = now,
            lastModifiedBy = lastModifiedBy,
            currencySymbol = currencySymbol,
            themeMode = themeMode,
            accounts = snap.accounts.map {
                BackupAccountDto(
                    id = accIdToLong[it.id] ?: 1L,
                    name = it.name,
                    accountType = it.accountType,
                    initialBalance = it.initialBalance,
                    colorHex = it.colorHex,
                    iconKey = it.iconKey,
                    isDefault = it.defaultAccount,
                    createdAt = now
                )
            },
            categories = snap.categories.map {
                BackupCategoryDto(
                    id = catIdToLong[it.id] ?: 1L,
                    name = it.name,
                    colorHex = it.colorHex,
                    iconKey = it.iconKey,
                    type = it.type,
                    monthlyBudget = it.monthlyBudget,
                    isDefault = it.defaultCategory,
                    createdAt = now
                )
            },
            transactions = snap.transactions.map {
                BackupTransactionDto(
                    id = txIdToLong[it.id] ?: 1L,
                    title = it.title,
                    amount = it.amount,
                    type = it.type,
                    categoryId = it.categoryId?.let { cid -> catIdToLong[cid] },
                    accountId = accIdToLong[it.accountId] ?: 1L,
                    destinationAccountId = it.destinationAccountId?.let { did -> accIdToLong[did] },
                    timestamp = it.timestamp,
                    notes = it.notes
                )
            },
            loans = snap.loans.map {
                BackupLoanDto(
                    id = loanIdToLong[it.id] ?: 1L,
                    personName = it.personName,
                    direction = it.direction,
                    principalAmount = it.principalAmount,
                    paidAmount = it.paidAmount,
                    createdAt = it.loanDate,
                    dueDate = it.dueDate,
                    notes = it.notes,
                    isSettled = it.settled,
                    accountId = it.accountId?.let { aid -> accIdToLong[aid] },
                    incomeCategoryId = it.incomeCategoryId?.let { cid -> catIdToLong[cid] },
                    expenseCategoryId = it.expenseCategoryId?.let { cid -> catIdToLong[cid] },
                    transactionId = it.transactionId?.let { tid -> txIdToLong[tid] }
                )
            },
            loanPayments = snap.loanPayments.mapIndexed { idx, it ->
                BackupLoanPaymentDto(
                    id = (idx + 1).toLong(),
                    loanId = loanIdToLong[it.loanId] ?: 1L,
                    amount = it.amount,
                    timestamp = it.timestamp,
                    note = it.note,
                    accountId = it.accountId?.let { aid -> accIdToLong[aid] },
                    categoryId = it.categoryId?.let { cid -> catIdToLong[cid] },
                    transactionId = it.transactionId?.let { tid -> txIdToLong[tid] }
                )
            }
        )
    }

    override suspend fun restoreFromBackup(payload: SaldoBackupPayload): Result<Unit> = runCatching {
        val accIdMap = mutableMapOf<Long, String>()
        val sourceAccounts = if (payload.accounts.isNotEmpty()) {
            payload.accounts
        } else {
            DefaultSaldoSeeds.defaultAccounts(localUserId).mapIndexed { idx, acc ->
                BackupAccountDto(
                    id = (idx + 1).toLong(),
                    name = acc.name,
                    accountType = acc.accountType,
                    initialBalance = acc.initialBalance,
                    colorHex = acc.colorHex,
                    iconKey = acc.iconKey,
                    isDefault = acc.defaultAccount,
                    createdAt = System.currentTimeMillis()
                )
            }
        }
        val accounts = sourceAccounts.map { dto ->
            val docId = "acc_${dto.id}"
            accIdMap[dto.id] = docId
            AccountEntity(
                id = docId,
                userId = localUserId,
                name = dto.name.take(100).ifBlank { "Cuenta" },
                accountType = AccountType.entries.firstOrNull { it.name == dto.accountType }?.name ?: AccountType.CASH.name,
                initialBalance = dto.initialBalance,
                colorHex = dto.colorHex,
                iconKey = dto.iconKey.take(60).ifBlank { "wallet" },
                defaultAccount = dto.isDefault
            )
        }
        val fallbackAccId = accounts.first().id

        val catIdMap = mutableMapOf<Long, String>()
        val categories = payload.categories.map { dto ->
            val docId = "cat_${dto.id}"
            catIdMap[dto.id] = docId
            val typeName = if (dto.type == TransactionType.INCOME.name) TransactionType.INCOME.name else TransactionType.EXPENSE.name
            CategoryEntity(
                id = docId,
                userId = localUserId,
                name = dto.name.take(100).ifBlank { "Categoría" },
                colorHex = dto.colorHex,
                iconKey = dto.iconKey.take(60).ifBlank { "category" },
                type = typeName,
                monthlyBudget = if (typeName == TransactionType.EXPENSE.name) dto.monthlyBudget.coerceAtLeast(0.0) else 0.0,
                defaultCategory = dto.isDefault
            )
        }

        val txIdMap = mutableMapOf<Long, String>()
        val transactions = payload.transactions.map { dto ->
            val docId = "tx_${dto.id}"
            txIdMap[dto.id] = docId
            val type = TransactionType.entries.firstOrNull { it.name == dto.type } ?: TransactionType.EXPENSE
            TransactionEntity(
                id = docId,
                userId = localUserId,
                title = dto.title.take(150).ifBlank { "Movimiento" },
                amount = dto.amount.coerceAtLeast(0.01),
                type = type.name,
                categoryId = if (type == TransactionType.TRANSFER) null else dto.categoryId?.let { catIdMap[it] },
                accountId = accIdMap[dto.accountId] ?: fallbackAccId,
                destinationAccountId = if (type == TransactionType.TRANSFER) dto.destinationAccountId?.let { accIdMap[it] } ?: fallbackAccId else null,
                timestamp = dto.timestamp.coerceAtLeast(0L),
                notes = dto.notes.take(500)
            )
        }

        val loanIdMap = mutableMapOf<Long, String>()
        val loans = payload.loans.map { dto ->
            val docId = "loan_${dto.id}"
            loanIdMap[dto.id] = docId
            LoanEntity(
                id = docId,
                userId = localUserId,
                personName = dto.personName.take(120).ifBlank { "Persona" },
                direction = LoanDirection.entries.firstOrNull { it.name == dto.direction }?.name ?: LoanDirection.GRANTED.name,
                principalAmount = dto.principalAmount.coerceAtLeast(0.01),
                paidAmount = dto.paidAmount.coerceAtLeast(0.0),
                loanDate = dto.createdAt.coerceAtLeast(0L),
                dueDate = dto.dueDate?.coerceAtLeast(0L),
                notes = dto.notes.take(500),
                settled = dto.isSettled,
                accountId = dto.accountId?.let { accIdMap[it] },
                incomeCategoryId = dto.incomeCategoryId?.let { catIdMap[it] },
                expenseCategoryId = dto.expenseCategoryId?.let { catIdMap[it] },
                transactionId = dto.transactionId?.let { txIdMap[it] }
            )
        }

        val payments = payload.loanPayments.mapNotNull { dto ->
            val mappedLoanId = loanIdMap[dto.loanId] ?: return@mapNotNull null
            LoanPaymentEntity(
                id = "pay_${dto.id}",
                userId = localUserId,
                loanId = mappedLoanId,
                amount = dto.amount.coerceAtLeast(0.01),
                timestamp = dto.timestamp.coerceAtLeast(0L),
                note = dto.note.take(500),
                accountId = dto.accountId?.let { accIdMap[it] },
                categoryId = dto.categoryId?.let { catIdMap[it] },
                transactionId = dto.transactionId?.let { txIdMap[it] }
            )
        }

        updateStore { cur ->
            cur.copy(
                accounts = accounts,
                categories = categories,
                transactions = transactions,
                loans = loans,
                loanPayments = payments
            )
        }
    }

    private fun readSnapshotFromDisk(): StoreSnapshot {
        if (!storageFile.exists()) return StoreSnapshot()
        return try {
            val root = JSONObject(storageFile.readText())
            val accArr = root.optJSONArray("accounts") ?: JSONArray()
            val accounts = (0 until accArr.length()).map { i ->
                val o = accArr.getJSONObject(i)
                AccountEntity(
                    id = o.optString("id"),
                    userId = localUserId,
                    name = o.optString("name", "Cuenta"),
                    accountType = o.optString("accountType", AccountType.CASH.name),
                    initialBalance = o.optDouble("initialBalance", 0.0),
                    colorHex = o.optLong("colorHex", 0xFF059669),
                    iconKey = o.optString("iconKey", "wallet"),
                    defaultAccount = o.optBoolean("defaultAccount", false)
                )
            }
            val catArr = root.optJSONArray("categories") ?: JSONArray()
            val categories = (0 until catArr.length()).map { i ->
                val o = catArr.getJSONObject(i)
                CategoryEntity(
                    id = o.optString("id"),
                    userId = localUserId,
                    name = o.optString("name", "Categoría"),
                    colorHex = o.optLong("colorHex", 0xFF059669),
                    iconKey = o.optString("iconKey", "category"),
                    type = o.optString("type", TransactionType.EXPENSE.name),
                    monthlyBudget = o.optDouble("monthlyBudget", 0.0),
                    defaultCategory = o.optBoolean("defaultCategory", false)
                )
            }
            val txArr = root.optJSONArray("transactions") ?: JSONArray()
            val transactions = (0 until txArr.length()).map { i ->
                val o = txArr.getJSONObject(i)
                TransactionEntity(
                    id = o.optString("id"),
                    userId = localUserId,
                    title = o.optString("title", "Movimiento"),
                    amount = o.optDouble("amount", 0.0),
                    type = o.optString("type", TransactionType.EXPENSE.name),
                    categoryId = o.optString("categoryId").takeIf { it.isNotBlank() && !o.isNull("categoryId") },
                    accountId = o.optString("accountId"),
                    destinationAccountId = o.optString("destinationAccountId").takeIf { it.isNotBlank() && !o.isNull("destinationAccountId") },
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            }
            val loanArr = root.optJSONArray("loans") ?: JSONArray()
            val loans = (0 until loanArr.length()).map { i ->
                val o = loanArr.getJSONObject(i)
                LoanEntity(
                    id = o.optString("id"),
                    userId = localUserId,
                    personName = o.optString("personName", "Persona"),
                    direction = o.optString("direction", LoanDirection.GRANTED.name),
                    principalAmount = o.optDouble("principalAmount", 0.0),
                    paidAmount = o.optDouble("paidAmount", 0.0),
                    loanDate = o.optLong("loanDate", System.currentTimeMillis()),
                    dueDate = if (o.isNull("dueDate")) null else o.optLong("dueDate"),
                    notes = o.optString("notes", ""),
                    settled = o.optBoolean("settled", false),
                    accountId = o.optString("accountId").takeIf { it.isNotBlank() && !o.isNull("accountId") },
                    incomeCategoryId = o.optString("incomeCategoryId").takeIf { it.isNotBlank() && !o.isNull("incomeCategoryId") },
                    expenseCategoryId = o.optString("expenseCategoryId").takeIf { it.isNotBlank() && !o.isNull("expenseCategoryId") },
                    transactionId = o.optString("transactionId").takeIf { it.isNotBlank() && !o.isNull("transactionId") }
                )
            }
            val payArr = root.optJSONArray("loanPayments") ?: JSONArray()
            val loanPayments = (0 until payArr.length()).map { i ->
                val o = payArr.getJSONObject(i)
                LoanPaymentEntity(
                    id = o.optString("id"),
                    userId = localUserId,
                    loanId = o.optString("loanId"),
                    amount = o.optDouble("amount", 0.0),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    note = o.optString("note", ""),
                    accountId = o.optString("accountId").takeIf { it.isNotBlank() && !o.isNull("accountId") },
                    categoryId = o.optString("categoryId").takeIf { it.isNotBlank() && !o.isNull("categoryId") },
                    transactionId = o.optString("transactionId").takeIf { it.isNotBlank() && !o.isNull("transactionId") }
                )
            }
            val settingsObj = root.optJSONObject("settings")
            val settings = settingsObj?.let {
                UserSettingsEntity(
                    id = "preferences",
                    userId = localUserId,
                    currencySymbol = it.optString("currencySymbol", "$"),
                    themeMode = it.optString("themeMode", "SYSTEM"),
                    pcWebAppUrl = it.optString("pcWebAppUrl", "")
                )
            }
            StoreSnapshot(accounts, categories, transactions, loans, loanPayments, settings)
        } catch (_: Exception) {
            StoreSnapshot()
        }
    }

    private fun writeSnapshotToDisk(snap: StoreSnapshot) {
        val root = JSONObject()
        root.put("accounts", JSONArray().apply {
            snap.accounts.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("accountType", a.accountType)
                    put("initialBalance", a.initialBalance)
                    put("colorHex", a.colorHex)
                    put("iconKey", a.iconKey)
                    put("defaultAccount", a.defaultAccount)
                })
            }
        })
        root.put("categories", JSONArray().apply {
            snap.categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("colorHex", c.colorHex)
                    put("iconKey", c.iconKey)
                    put("type", c.type)
                    put("monthlyBudget", c.monthlyBudget)
                    put("defaultCategory", c.defaultCategory)
                })
            }
        })
        root.put("transactions", JSONArray().apply {
            snap.transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("amount", t.amount)
                    put("type", t.type)
                    put("categoryId", t.categoryId ?: JSONObject.NULL)
                    put("accountId", t.accountId)
                    put("destinationAccountId", t.destinationAccountId ?: JSONObject.NULL)
                    put("timestamp", t.timestamp)
                    put("notes", t.notes)
                })
            }
        })
        root.put("loans", JSONArray().apply {
            snap.loans.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("personName", l.personName)
                    put("direction", l.direction)
                    put("principalAmount", l.principalAmount)
                    put("paidAmount", l.paidAmount)
                    put("loanDate", l.loanDate)
                    put("dueDate", l.dueDate ?: JSONObject.NULL)
                    put("notes", l.notes)
                    put("settled", l.settled)
                    put("accountId", l.accountId ?: JSONObject.NULL)
                    put("incomeCategoryId", l.incomeCategoryId ?: JSONObject.NULL)
                    put("expenseCategoryId", l.expenseCategoryId ?: JSONObject.NULL)
                    put("transactionId", l.transactionId ?: JSONObject.NULL)
                })
            }
        })
        root.put("loanPayments", JSONArray().apply {
            snap.loanPayments.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("loanId", p.loanId)
                    put("amount", p.amount)
                    put("timestamp", p.timestamp)
                    put("note", p.note)
                    put("accountId", p.accountId ?: JSONObject.NULL)
                    put("categoryId", p.categoryId ?: JSONObject.NULL)
                    put("transactionId", p.transactionId ?: JSONObject.NULL)
                })
            }
        })
        snap.settings?.let { s ->
            root.put("settings", JSONObject().apply {
                put("currencySymbol", s.currencySymbol)
                put("themeMode", s.themeMode)
                put("pcWebAppUrl", s.pcWebAppUrl)
            })
        }
        storageFile.writeText(root.toString())
    }
}
