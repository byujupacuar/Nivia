package com.example.data.repository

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
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class FirestoreSaldoRepository(
    private val db: FirebaseFirestore,
    private val userId: String,
    private val isOnlineProvider: () -> Boolean = { true }
) : SaldoRepository {

    private fun requireUserId(): String {
        require(userId.isNotBlank()) { "El usuario debe iniciar sesión." }
        return userId
    }

    private fun userDoc(): DocumentReference = db.collection("users").document(requireUserId())
    private fun accountsCol(): CollectionReference = userDoc().collection("accounts")
    private fun categoriesCol(): CollectionReference = userDoc().collection("categories")
    private fun transactionsCol(): CollectionReference = userDoc().collection("transactions")
    private fun loansCol(): CollectionReference = userDoc().collection("loans")
    private fun loanPaymentsCol(): CollectionReference = userDoc().collection("loan_payments")
    private fun settingsCol(): CollectionReference = userDoc().collection("settings")

    private val accountsPath get() = "users/$userId/accounts"
    private val categoriesPath get() = "users/$userId/categories"
    private val transactionsPath get() = "users/$userId/transactions"
    private val loansPath get() = "users/$userId/loans"
    private val loanPaymentsPath get() = "users/$userId/loan_payments"
    private val settingsPath get() = "users/$userId/settings"

    override val accountsFlow: Flow<FirestoreResourceState<List<AccountEntity>>> =
        accountsCol()
            .orderBy("name", Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map<_, FirestoreResourceState<List<AccountEntity>>> { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(AccountEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                }.sortedWith(compareByDescending<AccountEntity> { it.defaultAccount }.thenBy { it.name })
                FirestoreResourceState.Success(list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.LIST, accountsPath)
                emit(FirestoreResourceState.Error(msg, e))
            }

    override val categoriesFlow: Flow<FirestoreResourceState<List<CategoryEntity>>> =
        categoriesCol()
            .orderBy("name", Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map<_, FirestoreResourceState<List<CategoryEntity>>> { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(CategoryEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                }.sortedWith(compareBy<CategoryEntity> { it.type }.thenBy { it.name })
                FirestoreResourceState.Success(list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.LIST, categoriesPath)
                emit(FirestoreResourceState.Error(msg, e))
            }

    override val transactionsFlow: Flow<FirestoreResourceState<List<TransactionEntity>>> =
        transactionsCol()
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map<_, FirestoreResourceState<List<TransactionEntity>>> { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(TransactionEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                }
                FirestoreResourceState.Success(list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.LIST, transactionsPath)
                emit(FirestoreResourceState.Error(msg, e))
            }

    override val loansFlow: Flow<FirestoreResourceState<List<LoanEntity>>> =
        loansCol()
            .orderBy("loanDate", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map<_, FirestoreResourceState<List<LoanEntity>>> { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(LoanEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                }.sortedWith(compareBy<LoanEntity> { it.settled }.thenByDescending { it.loanDate })
                FirestoreResourceState.Success(list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.LIST, loansPath)
                emit(FirestoreResourceState.Error(msg, e))
            }

    override val loanPaymentsFlow: Flow<FirestoreResourceState<List<LoanPaymentEntity>>> =
        loanPaymentsCol()
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map<_, FirestoreResourceState<List<LoanPaymentEntity>>> { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(LoanPaymentEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                }
                FirestoreResourceState.Success(list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.LIST, loanPaymentsPath)
                emit(FirestoreResourceState.Error(msg, e))
            }

    override val settingsFlow: Flow<UserSettingsEntity?> =
        settingsCol()
            .document("preferences")
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserSettingsEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { if (it.id.isBlank()) it.copy(id = snap.id) else it }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.GET, "$settingsPath/preferences")
                emit(null)
            }

    override val hasPendingWritesFlow: Flow<Boolean> = combine(
        accountsCol().snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() }.catch { emit(false) },
        categoriesCol().snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() }.catch { emit(false) },
        transactionsCol().snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() }.catch { emit(false) },
        loansCol().snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() }.catch { emit(false) },
        loanPaymentsCol().snapshots(MetadataChanges.INCLUDE).map { it.metadata.hasPendingWrites() }.catch { emit(false) }
    ) { a, c, t, l, p -> a || c || t || l || p }.distinctUntilChanged()

    private suspend fun Task<Void>.awaitOfflineSafe() {
        if (!isOnlineProvider()) {
            // Firestore disk cache has already persisted the mutation locally and
            // triggered snapshot listeners; server ack resolves automatically upon reconnect.
            return
        }
        withTimeoutOrNull(2_000L) {
            await()
        }
    }

    private suspend fun Query.getOfflineFirst(): QuerySnapshot {
        if (!isOnlineProvider()) {
            return get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(3_000L) { get(Source.DEFAULT).await() } ?: get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    private suspend fun DocumentReference.getOfflineFirst(): DocumentSnapshot {
        if (!isOnlineProvider()) {
            return get(Source.CACHE).await()
        }
        return try {
            withTimeoutOrNull(3_000L) { get(Source.DEFAULT).await() } ?: get(Source.CACHE).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                get(Source.CACHE).await()
            } else {
                throw e
            }
        }
    }

    override suspend fun ensureDefaultsSeeded(): Result<Unit> = runFirestoreWrite(accountsPath) {
        val accSnap = accountsCol().limit(1).getOfflineFirst()
        val catSnap = categoriesCol().limit(1).getOfflineFirst()
        val settingsDoc = settingsCol().document("preferences").getOfflineFirst()

        val hasAccounts = !accSnap.isEmpty
        val hasCategories = !catSnap.isEmpty
        val hasSettings = settingsDoc.exists()

        if (!hasAccounts || !hasCategories || !hasSettings) {
            val batch = db.batch()
            if (!hasAccounts) {
                DefaultSaldoSeeds.defaultAccounts(userId).forEach { acc ->
                    batch.set(accountsCol().document(acc.id), accountCreateMap(acc))
                }
            }
            if (!hasCategories) {
                DefaultSaldoSeeds.defaultCategories(userId).forEach { cat ->
                    batch.set(categoriesCol().document(cat.id), categoryCreateMap(cat))
                }
            }
            if (!hasSettings) {
                batch.set(
                    settingsCol().document("preferences"),
                    settingsCreateMap(
                        currencySymbol = "$",
                        themeMode = "SYSTEM",
                        pcWebAppUrl = ""
                    )
                )
            }
            batch.commit().awaitOfflineSafe()
        } else {
            // Ensure loan categories exist even for older profiles
            val allCats = categoriesCol().getOfflineFirst().documents.mapNotNull { doc ->
                doc.toObject(CategoryEntity::class.java)
            }
            val missing = DefaultSaldoSeeds.defaultCategories(userId).filter { seed ->
                seed.id in setOf("default_cat_loan_granted", "default_cat_loan_received", "default_cat_loan_payment") &&
                    allCats.none { existing ->
                        existing.type == seed.type && existing.name.equals(seed.name, ignoreCase = true)
                    }
            }
            if (missing.isNotEmpty()) {
                val batch = db.batch()
                missing.forEach { cat ->
                    batch.set(categoriesCol().document(cat.id), categoryCreateMap(cat))
                }
                batch.commit().awaitOfflineSafe()
            }
        }
    }

    override suspend fun saveAccount(account: AccountEntity): Result<String> = runFirestoreWrite(accountsPath) {
        val clean = account.copy(
            userId = userId,
            name = account.name.trim().take(100),
            iconKey = account.iconKey.ifBlank { "wallet" }.take(60)
        )
        if (clean.id.isBlank()) {
            val docRef = accountsCol().document()
            docRef.set(accountCreateMap(clean)).awaitOfflineSafe()
            docRef.id
        } else {
            accountsCol().document(clean.id).update(accountUpdateMap(clean)).awaitOfflineSafe()
            clean.id
        }
    }

    override suspend fun deleteAccountSafely(account: AccountEntity): Result<Unit> = runFirestoreWrite("$accountsPath/${account.id}") {
        val allAccounts = fetchAllAccountsOnce()
        if (allAccounts.size <= 1) {
            throw IllegalStateException("Debe existir al menos una cuenta activa.")
        }
        val fallback = allAccounts.firstOrNull { it.id != account.id && it.defaultAccount }
            ?: allAccounts.first { it.id != account.id }

        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

        val srcTxSnap = transactionsCol().whereEqualTo("accountId", account.id).getOfflineFirst()
        srcTxSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("accountId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        val dstTxSnap = transactionsCol().whereEqualTo("destinationAccountId", account.id).getOfflineFirst()
        dstTxSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("destinationAccountId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        val loansSnap = loansCol().whereEqualTo("accountId", account.id).getOfflineFirst()
        loansSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("accountId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        val paymentsSnap = loanPaymentsCol().whereEqualTo("accountId", account.id).getOfflineFirst()
        paymentsSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("accountId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        ops.add { batch ->
            batch.delete(accountsCol().document(account.id))
        }
        commitInChunks(ops)
    }

    override suspend fun saveCategory(category: CategoryEntity): Result<String> = runFirestoreWrite(categoriesPath) {
        val cleanType = if (category.type == TransactionType.INCOME.name) TransactionType.INCOME.name else TransactionType.EXPENSE.name
        val clean = category.copy(
            userId = userId,
            name = category.name.trim().take(100),
            iconKey = category.iconKey.ifBlank { "category" }.take(60),
            type = cleanType,
            monthlyBudget = if (cleanType == TransactionType.EXPENSE.name) category.monthlyBudget.coerceAtLeast(0.0) else 0.0
        )
        if (clean.id.isBlank()) {
            val docRef = categoriesCol().document()
            docRef.set(categoryCreateMap(clean)).awaitOfflineSafe()
            docRef.id
        } else {
            categoriesCol().document(clean.id).update(categoryUpdateMap(clean)).awaitOfflineSafe()
            clean.id
        }
    }

    override suspend fun updateCategoryBudget(category: CategoryEntity, newBudget: Double): Result<Unit> =
        runFirestoreWrite("$categoriesPath/${category.id}") {
            categoriesCol().document(category.id).update(
                mapOf(
                    "monthlyBudget" to newBudget.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe()
        }

    override suspend fun deleteCategorySafely(category: CategoryEntity): Result<Unit> = runFirestoreWrite("$categoriesPath/${category.id}") {
        val matching = fetchAllCategoriesOnce().filter { it.type == category.type }
        if (matching.size <= 1) {
            throw IllegalStateException("Debe existir al menos una categoría de este tipo.")
        }
        val fallback = matching.firstOrNull { it.id != category.id && it.defaultCategory }
            ?: matching.first { it.id != category.id }

        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

        val txSnap = transactionsCol().whereEqualTo("categoryId", category.id).getOfflineFirst()
        txSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("categoryId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        if (category.type == TransactionType.INCOME.name) {
            val loanSnap = loansCol().whereEqualTo("incomeCategoryId", category.id).getOfflineFirst()
            loanSnap.documents.forEach { doc ->
                ops.add { batch ->
                    batch.update(doc.reference, mapOf("incomeCategoryId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
                }
            }
        } else {
            val loanSnap = loansCol().whereEqualTo("expenseCategoryId", category.id).getOfflineFirst()
            loanSnap.documents.forEach { doc ->
                ops.add { batch ->
                    batch.update(doc.reference, mapOf("expenseCategoryId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
                }
            }
        }
        val paymentSnap = loanPaymentsCol().whereEqualTo("categoryId", category.id).getOfflineFirst()
        paymentSnap.documents.forEach { doc ->
            ops.add { batch ->
                batch.update(doc.reference, mapOf("categoryId" to fallback.id, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        ops.add { batch ->
            batch.delete(categoriesCol().document(category.id))
        }
        commitInChunks(ops)
    }

    override suspend fun saveTransaction(transaction: TransactionEntity): Result<String> = runFirestoreWrite(transactionsPath) {
        saveTransactionInternal(transaction)
    }

    private suspend fun saveTransactionInternal(transaction: TransactionEntity): String {
        val clean = transaction.copy(
            userId = userId,
            title = transaction.title.trim().take(150),
            notes = transaction.notes.trim().take(500),
            timestamp = transaction.timestamp.coerceAtLeast(0L)
        )
        return if (clean.id.isBlank()) {
            val docRef = transactionsCol().document()
            docRef.set(transactionCreateMap(clean)).awaitOfflineSafe()
            docRef.id
        } else {
            transactionsCol().document(clean.id).update(transactionUpdateMap(clean)).awaitOfflineSafe()
            clean.id
        }
    }

    override suspend fun deleteTransaction(id: String): Result<Unit> = runFirestoreWrite("$transactionsPath/$id") {
        if (id.isNotBlank()) {
            transactionsCol().document(id).delete().awaitOfflineSafe()
        }
    }

    override suspend fun saveLoan(
        loan: LoanEntity,
        recordAccountMovement: Boolean
    ): Result<String> = runFirestoreWrite(loansPath) {
        val accounts = fetchAllAccountsOnce()
        val categories = fetchAllCategoriesOnce()
        val safeAccountId = loan.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id
        val isReceived = loan.directionEnum == LoanDirection.RECEIVED

        val safeIncomeCategoryId = if (isReceived) {
            loan.incomeCategoryId?.takeIf { id ->
                categories.any { it.id == id && it.typeEnum == TransactionType.INCOME }
            } ?: categories.firstOrNull {
                it.typeEnum == TransactionType.INCOME && it.name.equals("Préstamo recibido", ignoreCase = true)
            }?.id ?: categories.firstOrNull {
                it.typeEnum == TransactionType.INCOME && it.name.contains("Préstamo", ignoreCase = true)
            }?.id ?: categories.firstOrNull { it.typeEnum == TransactionType.INCOME }?.id
        } else null

        val safeExpenseCategoryId = if (!isReceived) {
            loan.expenseCategoryId?.takeIf { id ->
                categories.any { it.id == id && it.typeEnum == TransactionType.EXPENSE }
            } ?: categories.firstOrNull {
                it.typeEnum == TransactionType.EXPENSE && it.name.equals("Préstamo otorgado", ignoreCase = true)
            }?.id ?: categories.firstOrNull {
                it.typeEnum == TransactionType.EXPENSE && it.name.contains("préstamo", ignoreCase = true)
            }?.id ?: categories.firstOrNull { it.typeEnum == TransactionType.EXPENSE }?.id
        } else null

        val existingLoan = if (loan.id.isNotBlank()) {
            loansCol().document(loan.id).getOfflineFirst().toObject(LoanEntity::class.java)
        } else null
        val existingPayments = if (loan.id.isNotBlank()) {
            loanPaymentsCol().whereEqualTo("loanId", loan.id).getOfflineFirst().documents.mapNotNull {
                it.toObject(LoanPaymentEntity::class.java)
            }
        } else emptyList()

        val effectivePaid = if (existingPayments.isNotEmpty()) {
            existingPayments.sumOf { it.amount }.coerceAtLeast(0.0)
        } else {
            loan.paidAmount.coerceIn(0.0, loan.principalAmount)
        }

        val existingTxId = loan.transactionId?.takeIf { it.isNotBlank() }
            ?: existingLoan?.transactionId?.takeIf { it.isNotBlank() }

        val updatedTxId: String? = if (recordAccountMovement && safeAccountId != null) {
            val txType = if (isReceived) TransactionType.INCOME else TransactionType.EXPENSE
            val txCategoryId = if (isReceived) safeIncomeCategoryId else safeExpenseCategoryId
            if (txCategoryId != null) {
                val txTitle = if (isReceived) {
                    "Préstamo recibido: ${loan.personName.trim()}"
                } else {
                    "Préstamo otorgado: ${loan.personName.trim()}"
                }
                val txEntity = TransactionEntity(
                    id = existingTxId.orEmpty(),
                    userId = userId,
                    title = txTitle.take(150),
                    amount = loan.principalAmount,
                    type = txType.name,
                    categoryId = txCategoryId,
                    accountId = safeAccountId,
                    timestamp = loan.loanDate.coerceAtLeast(0L),
                    notes = loan.notes.trim().take(500)
                )
                saveTransactionInternal(txEntity)
            } else existingTxId
        } else {
            if (!existingTxId.isNullOrBlank()) {
                transactionsCol().document(existingTxId).delete().awaitOfflineSafe()
            }
            null
        }

        val settled = effectivePaid >= loan.principalAmount - 0.005
        val normalized = loan.copy(
            userId = userId,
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

        if (normalized.id.isBlank()) {
            val docRef = loansCol().document()
            docRef.set(loanCreateMap(normalized)).awaitOfflineSafe()
            docRef.id
        } else {
            loansCol().document(normalized.id).update(loanUpdateMap(normalized)).awaitOfflineSafe()
            normalized.id
        }
    }

    override suspend fun saveLoanPayment(
        loan: LoanEntity,
        paymentId: String,
        amount: Double,
        timestamp: Long,
        accountId: String?,
        categoryId: String?,
        note: String
    ): Result<Unit> = runFirestoreWrite(loanPaymentsPath) {
        if (amount <= 0.0) throw IllegalArgumentException("El abono debe ser mayor a cero.")
        val accounts = fetchAllAccountsOnce()
        val categories = fetchAllCategoriesOnce()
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

        val oldPayment = if (paymentId.isNotBlank()) {
            loanPaymentsCol().document(paymentId).getOfflineFirst().toObject(LoanPaymentEntity::class.java)
        } else null

        val txTitle = if (isReceivedLoan) {
            "Pago préstamo: ${loan.personName}"
        } else {
            "Cobro préstamo: ${loan.personName}"
        }

        val linkedTxId: String? = if (safeAccountId != null && safeCategoryId != null) {
            val tx = TransactionEntity(
                id = oldPayment?.transactionId.orEmpty(),
                userId = userId,
                title = txTitle.take(150),
                amount = amount,
                type = txType.name,
                categoryId = safeCategoryId,
                accountId = safeAccountId,
                timestamp = timestamp.coerceAtLeast(0L),
                notes = note.trim().take(500)
            )
            saveTransactionInternal(tx)
        } else {
            oldPayment?.transactionId
        }

        val paymentEntity = LoanPaymentEntity(
            id = paymentId,
            userId = userId,
            loanId = loan.id,
            amount = amount,
            timestamp = timestamp.coerceAtLeast(0L),
            note = note.trim().take(500),
            accountId = safeAccountId,
            categoryId = safeCategoryId,
            transactionId = linkedTxId
        )

        if (paymentId.isBlank()) {
            val docRef = loanPaymentsCol().document()
            docRef.set(loanPaymentCreateMap(paymentEntity)).awaitOfflineSafe()
        } else {
            loanPaymentsCol().document(paymentId).update(loanPaymentUpdateMap(paymentEntity)).awaitOfflineSafe()
        }

        val freshLoan = loansCol().document(loan.id).getOfflineFirst().toObject(LoanEntity::class.java) ?: loan
        val allPaymentsForLoan = loanPaymentsCol().whereEqualTo("loanId", loan.id).getOfflineFirst().documents.mapNotNull {
            it.toObject(LoanPaymentEntity::class.java)
        }
        val newPaid = if (allPaymentsForLoan.isNotEmpty()) {
            allPaymentsForLoan.sumOf { it.amount }.coerceIn(0.0, freshLoan.principalAmount)
        } else {
            val delta = if (oldPayment != null) amount - oldPayment.amount else amount
            (freshLoan.paidAmount + delta).coerceIn(0.0, freshLoan.principalAmount)
        }
        val settled = newPaid >= freshLoan.principalAmount - 0.005
        loansCol().document(loan.id).update(
            mapOf(
                "paidAmount" to newPaid,
                "settled" to settled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).awaitOfflineSafe()
    }

    override suspend fun deleteLoanPayment(payment: LoanPaymentEntity): Result<Unit> =
        runFirestoreWrite("$loanPaymentsPath/${payment.id}") {
            if (!payment.transactionId.isNullOrBlank()) {
                transactionsCol().document(payment.transactionId).delete().awaitOfflineSafe()
            }
            if (payment.id.isNotBlank()) {
                loanPaymentsCol().document(payment.id).delete().awaitOfflineSafe()
            }
            val freshLoan = loansCol().document(payment.loanId).getOfflineFirst().toObject(LoanEntity::class.java)
                ?: return@runFirestoreWrite
            val newPaid = (freshLoan.paidAmount - payment.amount).coerceAtLeast(0.0)
            val settled = newPaid >= freshLoan.principalAmount - 0.005
            loansCol().document(payment.loanId).update(
                mapOf(
                    "paidAmount" to newPaid,
                    "settled" to settled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe()
        }

    override suspend fun toggleLoanSettled(loan: LoanEntity): Result<Unit> = runFirestoreWrite("$loansPath/${loan.id}") {
        val nextSettled = !loan.settled
        val nextPaid = if (nextSettled) {
            loan.principalAmount
        } else {
            val payments = loanPaymentsCol().whereEqualTo("loanId", loan.id).getOfflineFirst().documents.mapNotNull {
                it.toObject(LoanPaymentEntity::class.java)
            }
            if (payments.isNotEmpty()) {
                payments.sumOf { it.amount }.coerceAtMost(loan.principalAmount)
            } else {
                loan.paidAmount.coerceAtMost(loan.principalAmount)
            }
        }
        loansCol().document(loan.id).update(
            mapOf(
                "settled" to nextSettled,
                "paidAmount" to nextPaid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).awaitOfflineSafe()
    }

    override suspend fun deleteLoan(loanId: String): Result<Unit> = runFirestoreWrite("$loansPath/$loanId") {
        val loanSnap = loansCol().document(loanId).getOfflineFirst()
        val loan = loanSnap.toObject(LoanEntity::class.java)
        val paymentsSnap = loanPaymentsCol().whereEqualTo("loanId", loanId).getOfflineFirst()
        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

        paymentsSnap.documents.forEach { doc ->
            val p = doc.toObject(LoanPaymentEntity::class.java)
            val paymentTxId = p?.transactionId
            if (!paymentTxId.isNullOrBlank()) {
                ops.add { batch -> batch.delete(transactionsCol().document(paymentTxId)) }
            }
            ops.add { batch -> batch.delete(doc.reference) }
        }
        val loanTxId = loan?.transactionId
        if (!loanTxId.isNullOrBlank()) {
            ops.add { batch -> batch.delete(transactionsCol().document(loanTxId)) }
        }
        ops.add { batch -> batch.delete(loansCol().document(loanId)) }
        commitInChunks(ops)
    }

    override suspend fun saveUserSettings(
        currencySymbol: String?,
        themeMode: String?,
        pcWebAppUrl: String?
    ): Result<Unit> = runFirestoreWrite("$settingsPath/preferences") {
        val ref = settingsCol().document("preferences")
        val snap = ref.getOfflineFirst()
        if (!snap.exists()) {
            ref.set(
                settingsCreateMap(
                    currencySymbol = (currencySymbol ?: "$").take(10),
                    themeMode = themeMode ?: "SYSTEM",
                    pcWebAppUrl = (pcWebAppUrl ?: "").take(500)
                )
            ).awaitOfflineSafe()
        } else {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (currencySymbol != null) updates["currencySymbol"] = currencySymbol.take(10)
            if (themeMode != null) updates["themeMode"] = themeMode
            if (pcWebAppUrl != null) updates["pcWebAppUrl"] = pcWebAppUrl.take(500)
            ref.update(updates).awaitOfflineSafe()
        }
    }

    override suspend fun fetchAllAccountsOnce(): List<AccountEntity> =
        accountsCol().getOfflineFirst().documents.mapNotNull { doc ->
            doc.toObject(AccountEntity::class.java)?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }

    override suspend fun fetchAllCategoriesOnce(): List<CategoryEntity> =
        categoriesCol().getOfflineFirst().documents.mapNotNull { doc ->
            doc.toObject(CategoryEntity::class.java)?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }

    override suspend fun fetchAllTransactionsOnce(): List<TransactionEntity> =
        transactionsCol().orderBy("timestamp", Query.Direction.DESCENDING).getOfflineFirst().documents.mapNotNull { doc ->
            doc.toObject(TransactionEntity::class.java)?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }

    override suspend fun fetchAllLoansOnce(): List<LoanEntity> =
        loansCol().orderBy("loanDate", Query.Direction.DESCENDING).getOfflineFirst().documents.mapNotNull { doc ->
            doc.toObject(LoanEntity::class.java)?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }

    override suspend fun fetchAllLoanPaymentsOnce(): List<LoanPaymentEntity> =
        loanPaymentsCol().orderBy("timestamp", Query.Direction.DESCENDING).getOfflineFirst().documents.mapNotNull { doc ->
            doc.toObject(LoanPaymentEntity::class.java)?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }

    override suspend fun buildBackupPayload(
        revision: Long,
        currencySymbol: String,
        themeMode: String,
        lastModifiedBy: String
    ): SaldoBackupPayload {
        val accounts = fetchAllAccountsOnce()
        val categories = fetchAllCategoriesOnce()
        val transactions = fetchAllTransactionsOnce()
        val loans = fetchAllLoansOnce()
        val payments = fetchAllLoanPaymentsOnce()
        val now = System.currentTimeMillis()

        val accIdToLong = accounts.mapIndexed { idx, acc -> acc.id to (idx + 1).toLong() }.toMap()
        val catIdToLong = categories.mapIndexed { idx, cat -> cat.id to (idx + 1).toLong() }.toMap()
        val txIdToLong = transactions.mapIndexed { idx, tx -> tx.id to (idx + 1).toLong() }.toMap()
        val loanIdToLong = loans.mapIndexed { idx, l -> l.id to (idx + 1).toLong() }.toMap()

        return SaldoBackupPayload(
            schemaVersion = 5,
            revision = revision,
            exportedAt = now,
            updatedAt = now,
            lastModifiedBy = lastModifiedBy,
            currencySymbol = currencySymbol,
            themeMode = themeMode,
            accounts = accounts.map {
                BackupAccountDto(
                    id = accIdToLong[it.id] ?: 1L,
                    name = it.name,
                    accountType = it.accountType,
                    initialBalance = it.initialBalance,
                    colorHex = it.colorHex,
                    iconKey = it.iconKey,
                    isDefault = it.defaultAccount,
                    createdAt = it.createdAt?.toDate()?.time ?: now
                )
            },
            categories = categories.map {
                BackupCategoryDto(
                    id = catIdToLong[it.id] ?: 1L,
                    name = it.name,
                    colorHex = it.colorHex,
                    iconKey = it.iconKey,
                    type = it.type,
                    monthlyBudget = it.monthlyBudget,
                    isDefault = it.defaultCategory,
                    createdAt = it.createdAt?.toDate()?.time ?: now
                )
            },
            transactions = transactions.map {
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
            loans = loans.map {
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
            loanPayments = payments.mapIndexed { idx, it ->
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

    override suspend fun restoreFromBackup(payload: SaldoBackupPayload): Result<Unit> = runFirestoreWrite("users/$userId") {
        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

        // Clear existing collections
        listOf(accountsCol(), categoriesCol(), transactionsCol(), loansCol(), loanPaymentsCol()).forEach { col ->
            col.getOfflineFirst().documents.forEach { doc ->
                ops.add { batch -> batch.delete(doc.reference) }
            }
        }

        val accIdMap = mutableMapOf<Long, String>()
        val sourceAccounts = if (payload.accounts.isNotEmpty()) {
            payload.accounts
        } else {
            DefaultSaldoSeeds.defaultAccounts(userId).mapIndexed { idx, acc ->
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
        sourceAccounts.forEach { dto ->
            val docId = "acc_${dto.id}"
            accIdMap[dto.id] = docId
            val entity = AccountEntity(
                id = docId,
                userId = userId,
                name = dto.name.take(100).ifBlank { "Cuenta" },
                accountType = AccountType.entries.firstOrNull { it.name == dto.accountType }?.name ?: AccountType.CASH.name,
                initialBalance = dto.initialBalance,
                colorHex = dto.colorHex,
                iconKey = dto.iconKey.take(60).ifBlank { "wallet" },
                defaultAccount = dto.isDefault
            )
            ops.add { batch -> batch.set(accountsCol().document(docId), accountCreateMap(entity)) }
        }
        val fallbackAccId = accIdMap.values.first()

        val catIdMap = mutableMapOf<Long, String>()
        payload.categories.forEach { dto ->
            val docId = "cat_${dto.id}"
            catIdMap[dto.id] = docId
            val typeName = if (dto.type == TransactionType.INCOME.name) TransactionType.INCOME.name else TransactionType.EXPENSE.name
            val entity = CategoryEntity(
                id = docId,
                userId = userId,
                name = dto.name.take(100).ifBlank { "Categoría" },
                colorHex = dto.colorHex,
                iconKey = dto.iconKey.take(60).ifBlank { "category" },
                type = typeName,
                monthlyBudget = if (typeName == TransactionType.EXPENSE.name) dto.monthlyBudget.coerceAtLeast(0.0) else 0.0,
                defaultCategory = dto.isDefault
            )
            ops.add { batch -> batch.set(categoriesCol().document(docId), categoryCreateMap(entity)) }
        }

        val txIdMap = mutableMapOf<Long, String>()
        payload.transactions.forEach { dto ->
            val docId = "tx_${dto.id}"
            txIdMap[dto.id] = docId
            val type = TransactionType.entries.firstOrNull { it.name == dto.type } ?: TransactionType.EXPENSE
            val entity = TransactionEntity(
                id = docId,
                userId = userId,
                title = dto.title.take(150).ifBlank { "Movimiento" },
                amount = dto.amount.coerceAtLeast(0.01),
                type = type.name,
                categoryId = if (type == TransactionType.TRANSFER) null else dto.categoryId?.let { catIdMap[it] },
                accountId = accIdMap[dto.accountId] ?: fallbackAccId,
                destinationAccountId = if (type == TransactionType.TRANSFER) dto.destinationAccountId?.let { accIdMap[it] } ?: fallbackAccId else null,
                timestamp = dto.timestamp.coerceAtLeast(0L),
                notes = dto.notes.take(500)
            )
            ops.add { batch -> batch.set(transactionsCol().document(docId), transactionCreateMap(entity)) }
        }

        val loanIdMap = mutableMapOf<Long, String>()
        payload.loans.forEach { dto ->
            val docId = "loan_${dto.id}"
            loanIdMap[dto.id] = docId
            val entity = LoanEntity(
                id = docId,
                userId = userId,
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
            ops.add { batch -> batch.set(loansCol().document(docId), loanCreateMap(entity)) }
        }

        payload.loanPayments.forEach { dto ->
            val mappedLoanId = loanIdMap[dto.loanId] ?: return@forEach
            val docId = "pay_${dto.id}"
            val entity = LoanPaymentEntity(
                id = docId,
                userId = userId,
                loanId = mappedLoanId,
                amount = dto.amount.coerceAtLeast(0.01),
                timestamp = dto.timestamp.coerceAtLeast(0L),
                note = dto.note.take(500),
                accountId = dto.accountId?.let { accIdMap[it] },
                categoryId = dto.categoryId?.let { catIdMap[it] },
                transactionId = dto.transactionId?.let { txIdMap[it] }
            )
            ops.add { batch -> batch.set(loanPaymentsCol().document(docId), loanPaymentCreateMap(entity)) }
        }

        commitInChunks(ops)
    }

    private suspend fun commitInChunks(ops: List<(com.google.firebase.firestore.WriteBatch) -> Unit>) {
        ops.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().awaitOfflineSafe()
        }
    }

    private suspend inline fun <T> runFirestoreWrite(
        path: String,
        crossinline block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, FirestoreOperationType.WRITE, path)
            Result.failure(Exception(msg, e))
        }
    }

    private fun accountCreateMap(a: AccountEntity): Map<String, Any?> = mapOf(
        "userId" to userId,
        "name" to a.name,
        "accountType" to a.accountType,
        "initialBalance" to a.initialBalance,
        "colorHex" to a.colorHex,
        "iconKey" to a.iconKey,
        "defaultAccount" to a.defaultAccount,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun accountUpdateMap(a: AccountEntity): Map<String, Any?> = mapOf(
        "name" to a.name,
        "accountType" to a.accountType,
        "initialBalance" to a.initialBalance,
        "colorHex" to a.colorHex,
        "iconKey" to a.iconKey,
        "defaultAccount" to a.defaultAccount,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun categoryCreateMap(c: CategoryEntity): Map<String, Any?> = mapOf(
        "userId" to userId,
        "name" to c.name,
        "colorHex" to c.colorHex,
        "iconKey" to c.iconKey,
        "type" to c.type,
        "monthlyBudget" to c.monthlyBudget,
        "defaultCategory" to c.defaultCategory,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun categoryUpdateMap(c: CategoryEntity): Map<String, Any?> = mapOf(
        "name" to c.name,
        "colorHex" to c.colorHex,
        "iconKey" to c.iconKey,
        "type" to c.type,
        "monthlyBudget" to c.monthlyBudget,
        "defaultCategory" to c.defaultCategory,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun transactionCreateMap(t: TransactionEntity): Map<String, Any?> = mapOf(
        "userId" to userId,
        "title" to t.title,
        "amount" to t.amount,
        "type" to t.type,
        "categoryId" to t.categoryId,
        "accountId" to t.accountId,
        "destinationAccountId" to t.destinationAccountId,
        "timestamp" to t.timestamp,
        "notes" to t.notes,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun transactionUpdateMap(t: TransactionEntity): Map<String, Any?> = mapOf(
        "title" to t.title,
        "amount" to t.amount,
        "type" to t.type,
        "categoryId" to t.categoryId,
        "accountId" to t.accountId,
        "destinationAccountId" to t.destinationAccountId,
        "timestamp" to t.timestamp,
        "notes" to t.notes,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun loanCreateMap(l: LoanEntity): Map<String, Any?> = mapOf(
        "userId" to userId,
        "personName" to l.personName,
        "direction" to l.direction,
        "principalAmount" to l.principalAmount,
        "paidAmount" to l.paidAmount,
        "loanDate" to l.loanDate,
        "dueDate" to l.dueDate,
        "notes" to l.notes,
        "settled" to l.settled,
        "accountId" to l.accountId,
        "incomeCategoryId" to l.incomeCategoryId,
        "expenseCategoryId" to l.expenseCategoryId,
        "transactionId" to l.transactionId,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun loanUpdateMap(l: LoanEntity): Map<String, Any?> = mapOf(
        "personName" to l.personName,
        "direction" to l.direction,
        "principalAmount" to l.principalAmount,
        "paidAmount" to l.paidAmount,
        "loanDate" to l.loanDate,
        "dueDate" to l.dueDate,
        "notes" to l.notes,
        "settled" to l.settled,
        "accountId" to l.accountId,
        "incomeCategoryId" to l.incomeCategoryId,
        "expenseCategoryId" to l.expenseCategoryId,
        "transactionId" to l.transactionId,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun loanPaymentCreateMap(p: LoanPaymentEntity): Map<String, Any?> = mapOf(
        "userId" to userId,
        "loanId" to p.loanId,
        "amount" to p.amount,
        "timestamp" to p.timestamp,
        "note" to p.note,
        "accountId" to p.accountId,
        "categoryId" to p.categoryId,
        "transactionId" to p.transactionId,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun loanPaymentUpdateMap(p: LoanPaymentEntity): Map<String, Any?> = mapOf(
        "loanId" to p.loanId,
        "amount" to p.amount,
        "timestamp" to p.timestamp,
        "note" to p.note,
        "accountId" to p.accountId,
        "categoryId" to p.categoryId,
        "transactionId" to p.transactionId,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun settingsCreateMap(
        currencySymbol: String,
        themeMode: String,
        pcWebAppUrl: String
    ): Map<String, Any?> = mapOf(
        "userId" to userId,
        "currencySymbol" to currencySymbol,
        "themeMode" to themeMode,
        "pcWebAppUrl" to pcWebAppUrl,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
