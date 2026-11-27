package com.example.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.AccountEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.util.FormatUtils
import com.example.util.MonthYear
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class CsvExportScope(val title: String, val filePrefix: String) {
    MONTH_TRANSACTIONS("Movimientos del mes", "saldo_movimientos_mes"),
    ALL_TRANSACTIONS("Todos los movimientos", "saldo_movimientos_completo"),
    LOANS("Préstamos recibidos y otorgados", "saldo_prestamos"),
    FULL_REPORT("Reporte integral (Cuentas, Movimientos, Presupuestos y Préstamos)", "saldo_reporte_integral")
}

object CsvExporter {

    fun buildCsvContent(
        scope: CsvExportScope,
        monthYear: MonthYear,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        loans: List<LoanEntity>,
        currencySymbol: String,
        startMillis: Long? = null,
        endMillis: Long? = null,
        periodLabel: String? = null
    ): String {
        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val sb = StringBuilder()
        sb.append('\uFEFF')

        val effectiveStart = startMillis ?: monthYear.startMillis()
        val effectiveEnd = endMillis ?: monthYear.endMillis()
        val effectiveLabel = periodLabel?.takeIf { it.isNotBlank() } ?: monthYear.formattedTitle()

        when (scope) {
            CsvExportScope.MONTH_TRANSACTIONS -> {
                val filtered = transactions.filter { it.timestamp in effectiveStart..effectiveEnd }
                appendTransactionsSection(sb, filtered, accountMap, categoryMap, currencySymbol)
            }
            CsvExportScope.ALL_TRANSACTIONS -> {
                appendTransactionsSection(sb, transactions, accountMap, categoryMap, currencySymbol)
            }
            CsvExportScope.LOANS -> {
                appendLoansSection(sb, loans, currencySymbol)
            }
            CsvExportScope.FULL_REPORT -> {
                val rangeTx = transactions.filter { it.timestamp in effectiveStart..effectiveEnd }

                sb.appendLine(row("SECCIÓN", "CUENTAS"))
                appendAccountsSection(sb, accounts, transactions, currencySymbol)
                sb.appendLine()

                sb.appendLine(row("SECCIÓN", "MOVIMIENTOS ($effectiveLabel)"))
                appendTransactionsSection(sb, rangeTx, accountMap, categoryMap, currencySymbol)
                sb.appendLine()

                sb.appendLine(row("SECCIÓN", "PRESUPUESTOS POR CATEGORÍA ($effectiveLabel)"))
                appendBudgetsSection(sb, categories, rangeTx, currencySymbol)
                sb.appendLine()

                sb.appendLine(row("SECCIÓN", "PRÉSTAMOS RECIBIDOS Y OTORGADOS"))
                appendLoansSection(sb, loans, currencySymbol)
            }
        }
        return sb.toString()
    }

    private fun appendAccountsSection(
        sb: StringBuilder,
        accounts: List<AccountEntity>,
        allTransactions: List<TransactionEntity>,
        currencySymbol: String
    ) {
        sb.appendLine(row("ID", "Cuenta", "Tipo", "Moneda", "Saldo Inicial", "Saldo Actual"))
        accounts.forEach { acc ->
            val income = allTransactions
                .filter { it.typeEnum == TransactionType.INCOME && it.accountId == acc.id }
                .sumOf { it.amount }
            val expense = allTransactions
                .filter { it.typeEnum == TransactionType.EXPENSE && it.accountId == acc.id }
                .sumOf { it.amount }
            val transferIn = allTransactions
                .filter { it.typeEnum == TransactionType.TRANSFER && it.destinationAccountId == acc.id }
                .sumOf { it.amount }
            val transferOut = allTransactions
                .filter { it.typeEnum == TransactionType.TRANSFER && it.accountId == acc.id }
                .sumOf { it.amount }
            val current = acc.initialBalance + income + transferIn - expense - transferOut
            sb.appendLine(
                row(
                    acc.id,
                    acc.name,
                    acc.accountTypeEnum.label,
                    currencySymbol,
                    String.format(Locale.US, "%.2f", acc.initialBalance),
                    String.format(Locale.US, "%.2f", current)
                )
            )
        }
    }

    private fun appendTransactionsSection(
        sb: StringBuilder,
        transactions: List<TransactionEntity>,
        accountMap: Map<String, AccountEntity>,
        categoryMap: Map<String, CategoryEntity>,
        currencySymbol: String
    ) {
        sb.appendLine(row("ID", "Fecha", "Tipo", "Cuenta", "Categoría", "Concepto", "Moneda", "Monto", "Notas"))
        transactions.forEach { tx ->
            val srcName = accountMap[tx.accountId]?.name ?: "Cuenta principal"
            val dstName = tx.destinationAccountId?.let { accountMap[it]?.name }
            val accountDisplay = if (tx.typeEnum == TransactionType.TRANSFER && dstName != null) {
                "$srcName -> $dstName"
            } else {
                srcName
            }
            val catName = if (tx.typeEnum == TransactionType.TRANSFER) {
                "Transferencia"
            } else {
                tx.categoryId?.let { categoryMap[it]?.name } ?: "Sin categoría"
            }
            val typeLabel = when (tx.typeEnum) {
                TransactionType.EXPENSE -> "Gasto"
                TransactionType.INCOME -> "Ingreso"
                TransactionType.TRANSFER -> "Transferencia"
            }
            sb.appendLine(
                row(
                    tx.id,
                    FormatUtils.formatIsoDate(tx.timestamp),
                    typeLabel,
                    accountDisplay,
                    catName,
                    tx.title,
                    currencySymbol,
                    String.format(Locale.US, "%.2f", tx.amount),
                    tx.notes
                )
            )
        }
    }

    private fun appendBudgetsSection(
        sb: StringBuilder,
        categories: List<CategoryEntity>,
        monthTransactions: List<TransactionEntity>,
        currencySymbol: String
    ) {
        sb.appendLine(row("Categoría", "Moneda", "Presupuesto Mensual", "Gastado", "Disponible", "Uso %"))
        val spentByCat = monthTransactions
            .filter { it.typeEnum == TransactionType.EXPENSE && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        categories.filter { it.typeEnum == TransactionType.EXPENSE }.forEach { cat ->
            val spent = spentByCat[cat.id] ?: 0.0
            val budget = cat.monthlyBudget
            val remaining = if (budget > 0.0) budget - spent else 0.0
            val pct = if (budget > 0.0) (spent / budget) * 100.0 else 0.0
            sb.appendLine(
                row(
                    cat.name,
                    currencySymbol,
                    String.format(Locale.US, "%.2f", budget),
                    String.format(Locale.US, "%.2f", spent),
                    String.format(Locale.US, "%.2f", remaining),
                    String.format(Locale.US, "%.1f%%", pct)
                )
            )
        }
    }

    private fun appendLoansSection(
        sb: StringBuilder,
        loans: List<LoanEntity>,
        currencySymbol: String
    ) {
        sb.appendLine(row("ID", "Persona", "Dirección", "Moneda", "Monto Total", "Abonado", "Pendiente", "Estado", "Fecha Registro", "Vencimiento", "Notas"))
        loans.forEach { loan ->
            val directionLabel = if (loan.directionEnum == LoanDirection.GRANTED) "Otorgado (Me deben)" else "Recibido (Debo)"
            val remaining = (loan.principalAmount - loan.paidAmount).coerceAtLeast(0.0)
            val status = if (loan.settled || remaining <= 0.0) "Saldado" else "Pendiente"
            val dueStr = loan.dueDate?.let { FormatUtils.formatIsoDate(it) } ?: ""
            sb.appendLine(
                row(
                    loan.id,
                    loan.personName,
                    directionLabel,
                    currencySymbol,
                    String.format(Locale.US, "%.2f", loan.principalAmount),
                    String.format(Locale.US, "%.2f", loan.paidAmount),
                    String.format(Locale.US, "%.2f", remaining),
                    status,
                    FormatUtils.formatIsoDate(loan.loanDate),
                    dueStr,
                    loan.notes
                )
            )
        }
    }

    fun writeCsvToUri(context: Context, uri: Uri, csvContent: String): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                    writer.write(csvContent)
                    writer.flush()
                }
            } != null
        } catch (_: Exception) {
            false
        }
    }

    fun createShareableCsvUri(context: Context, fileName: String, csvContent: String): Uri? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(exportDir, safeName)
            file.writeText(csvContent, StandardCharsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    private fun row(vararg fields: String): String {
        return fields.joinToString(",") { escapeCsvField(it) }
    }

    private fun escapeCsvField(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
