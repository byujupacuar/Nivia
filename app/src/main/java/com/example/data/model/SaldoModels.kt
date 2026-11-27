package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class LoanDirection {
    GRANTED,  // Préstamo otorgado (te deben)
    RECEIVED  // Préstamo recibido (debes)
}

enum class AccountType(val label: String, val defaultIconKey: String) {
    CASH("Efectivo", "wallet"),
    BANK("Banco", "bank"),
    CARD("Tarjeta", "card"),
    SAVINGS("Ahorros", "savings"),
    OTHER("Otra", "money")
}

@Keep
@IgnoreExtraProperties
data class AccountEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val accountType: String = AccountType.CASH.name,
    val initialBalance: Double = 0.0,
    val colorHex: Long = 0xFF059669,
    val iconKey: String = "wallet",
    val defaultAccount: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val accountTypeEnum: AccountType
        get() = AccountType.entries.firstOrNull { it.name == accountType } ?: AccountType.CASH

    @get:Exclude
    val isDefault: Boolean
        get() = defaultAccount
}

@Keep
@IgnoreExtraProperties
data class CategoryEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: Long = 0xFF059669,
    val iconKey: String = "category",
    val type: String = TransactionType.EXPENSE.name,
    val monthlyBudget: Double = 0.0,
    val defaultCategory: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val typeEnum: TransactionType
        get() = TransactionType.entries.firstOrNull { it.name == type } ?: TransactionType.EXPENSE

    @get:Exclude
    val isDefault: Boolean
        get() = defaultCategory
}

@Keep
@IgnoreExtraProperties
data class TransactionEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val type: String = TransactionType.EXPENSE.name,
    val categoryId: String? = null,
    val accountId: String = "",
    val destinationAccountId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val typeEnum: TransactionType
        get() = TransactionType.entries.firstOrNull { it.name == type } ?: TransactionType.EXPENSE
}

@Keep
@IgnoreExtraProperties
data class LoanEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personName: String = "",
    val direction: String = LoanDirection.GRANTED.name,
    val principalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val loanDate: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val notes: String = "",
    val settled: Boolean = false,
    val accountId: String? = null,
    val incomeCategoryId: String? = null,
    val expenseCategoryId: String? = null,
    val transactionId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val directionEnum: LoanDirection
        get() = LoanDirection.entries.firstOrNull { it.name == direction } ?: LoanDirection.GRANTED

    @get:Exclude
    val isSettled: Boolean
        get() = settled
}

@Keep
@IgnoreExtraProperties
data class LoanPaymentEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val loanId: String = "",
    val amount: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis(),
    val note: String = "",
    val accountId: String? = null,
    val categoryId: String? = null,
    val transactionId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSettingsEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val currencySymbol: String = "$",
    val themeMode: String = "SYSTEM",
    val pcWebAppUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DefaultSaldoSeeds {
    fun defaultAccounts(userId: String = ""): List<AccountEntity> = listOf(
        AccountEntity(
            id = "default_acc_cash",
            userId = userId,
            name = "Efectivo",
            accountType = AccountType.CASH.name,
            initialBalance = 0.0,
            colorHex = 0xFF059669,
            iconKey = "wallet",
            defaultAccount = true
        ),
        AccountEntity(
            id = "default_acc_bank",
            userId = userId,
            name = "Banco principal",
            accountType = AccountType.BANK.name,
            initialBalance = 0.0,
            colorHex = 0xFF0284C7,
            iconKey = "bank",
            defaultAccount = true
        ),
        AccountEntity(
            id = "default_acc_savings",
            userId = userId,
            name = "Ahorros",
            accountType = AccountType.SAVINGS.name,
            initialBalance = 0.0,
            colorHex = 0xFF7C3AED,
            iconKey = "savings",
            defaultAccount = false
        )
    )

    fun defaultCategories(userId: String = ""): List<CategoryEntity> = listOf(
        CategoryEntity(
            id = "default_cat_food",
            userId = userId,
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_transport",
            userId = userId,
            name = "Transporte",
            colorHex = 0xFF0284C7,
            iconKey = "car",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_home",
            userId = userId,
            name = "Vivienda",
            colorHex = 0xFF7C3AED,
            iconKey = "home",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_utilities",
            userId = userId,
            name = "Servicios",
            colorHex = 0xFFD97706,
            iconKey = "bolt",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_health",
            userId = userId,
            name = "Salud",
            colorHex = 0xFFE11D48,
            iconKey = "medical",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_leisure",
            userId = userId,
            name = "Ocio",
            colorHex = 0xFFEA580C,
            iconKey = "movie",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_shopping",
            userId = userId,
            name = "Compras",
            colorHex = 0xFFDB2777,
            iconKey = "shopping",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_loan_granted",
            userId = userId,
            name = "Préstamo otorgado",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = false
        ),
        CategoryEntity(
            id = "default_cat_loan_payment",
            userId = userId,
            name = "Pago de préstamos",
            colorHex = 0xFF0284C7,
            iconKey = "bank",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = false
        ),
        CategoryEntity(
            id = "default_cat_other_expense",
            userId = userId,
            name = "Otros gastos",
            colorHex = 0xFF475569,
            iconKey = "category",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_salary",
            userId = userId,
            name = "Salario",
            colorHex = 0xFF059669,
            iconKey = "work",
            type = TransactionType.INCOME.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        ),
        CategoryEntity(
            id = "default_cat_loan_received",
            userId = userId,
            name = "Préstamo recibido",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.INCOME.name,
            monthlyBudget = 0.0,
            defaultCategory = false
        ),
        CategoryEntity(
            id = "default_cat_other_income",
            userId = userId,
            name = "Otros ingresos",
            colorHex = 0xFF0D9488,
            iconKey = "money",
            type = TransactionType.INCOME.name,
            monthlyBudget = 0.0,
            defaultCategory = true
        )
    )
}
