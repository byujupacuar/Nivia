package com.example.data.drive

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DriveFileItem(
    val id: String,
    val name: String,
    val modifiedTime: String? = null,
    val version: String? = null
)

@JsonClass(generateAdapter = true)
data class DriveFileListResponse(
    val files: List<DriveFileItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleUserInfo(
    val sub: String? = null,
    val email: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class BackupAccountDto(
    val id: Long,
    val name: String,
    val accountType: String,
    val initialBalance: Double,
    val colorHex: Long,
    val iconKey: String,
    val isDefault: Boolean,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class BackupCategoryDto(
    val id: Long,
    val name: String,
    val colorHex: Long,
    val iconKey: String,
    val type: String,
    val monthlyBudget: Double,
    val isDefault: Boolean,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class BackupTransactionDto(
    val id: Long,
    val title: String,
    val amount: Double,
    val type: String,
    val categoryId: Long? = null,
    val accountId: Long = 1L,
    val destinationAccountId: Long? = null,
    val timestamp: Long,
    val notes: String
)

@JsonClass(generateAdapter = true)
data class BackupLoanDto(
    val id: Long,
    val personName: String,
    val direction: String,
    val principalAmount: Double,
    val paidAmount: Double,
    val createdAt: Long,
    val dueDate: Long?,
    val notes: String,
    val isSettled: Boolean,
    val accountId: Long? = null,
    val incomeCategoryId: Long? = null,
    val expenseCategoryId: Long? = null,
    val transactionId: Long? = null
)

@JsonClass(generateAdapter = true)
data class BackupLoanPaymentDto(
    val id: Long,
    val loanId: Long,
    val amount: Double,
    val timestamp: Long,
    val note: String,
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val transactionId: Long? = null
)

@JsonClass(generateAdapter = true)
data class SaldoBackupPayload(
    val schemaVersion: Int = 5,
    val revision: Long = 1L,
    val exportedAt: Long,
    val updatedAt: Long = exportedAt,
    val lastModifiedBy: String = "Android",
    val currencySymbol: String = "$",
    val themeMode: String = "SYSTEM",
    val accounts: List<BackupAccountDto> = emptyList(),
    val categories: List<BackupCategoryDto>,
    val transactions: List<BackupTransactionDto>,
    val loans: List<BackupLoanDto>,
    val loanPayments: List<BackupLoanPaymentDto>
)
