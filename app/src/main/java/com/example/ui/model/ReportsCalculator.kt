package com.example.ui.model

import com.example.data.model.CategoryEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.util.MonthYear

data class MovementReportSummary(
    val monthIncome: Double,
    val monthExpense: Double,
    val monthNetBalance: Double,
    val movementCount: Int,
    val expenseCount: Int,
    val incomeCount: Int,
    val transferCount: Int,
    val expenseSlices: List<CategorySliceUi>,
    val incomeSlices: List<CategorySliceUi>,
    val sixMonthSeries: List<MonthlyBarPoint>
)

/**
 * Computes all report figures exclusively from actual recorded movements
 * (`TransactionEntity`) within a month or arbitrary date range, never from
 * category monthly budget caps.
 */
object ReportsCalculator {

    fun calculate(
        selectedMonth: MonthYear,
        allTransactions: List<TransactionEntity>,
        categoryMap: Map<String, CategoryEntity>
    ): MovementReportSummary {
        return calculateForRange(
            startMillis = selectedMonth.startMillis(),
            endMillis = selectedMonth.endMillis(),
            anchorMonth = selectedMonth,
            allTransactions = allTransactions,
            categoryMap = categoryMap
        )
    }

    fun calculateForRange(
        startMillis: Long,
        endMillis: Long,
        anchorMonth: MonthYear = MonthYear.fromMillis(endMillis),
        allTransactions: List<TransactionEntity>,
        categoryMap: Map<String, CategoryEntity>
    ): MovementReportSummary {
        val rangeStart = minOf(startMillis, endMillis)
        val rangeEnd = maxOf(startMillis, endMillis)
        val txInRange = allTransactions.filter { it.timestamp in rangeStart..rangeEnd }

        val incomeTxs = txInRange.filter { it.typeEnum == TransactionType.INCOME }
        val expenseTxs = txInRange.filter { it.typeEnum == TransactionType.EXPENSE }
        val transferTxs = txInRange.filter { it.typeEnum == TransactionType.TRANSFER }

        val rangeIncome = incomeTxs.sumOf { it.amount }
        val rangeExpense = expenseTxs.sumOf { it.amount }

        val expenseSlices = buildCategorySlices(
            txs = expenseTxs,
            total = rangeExpense,
            type = TransactionType.EXPENSE,
            categoryMap = categoryMap
        )

        val incomeSlices = buildCategorySlices(
            txs = incomeTxs,
            total = rangeIncome,
            type = TransactionType.INCOME,
            categoryMap = categoryMap
        )

        val sixMonthSeries = (5 downTo 0).map { stepsBack ->
            val m = anchorMonth.previous(stepsBack)
            val s = m.startMillis()
            val e = m.endMillis()
            val mTx = allTransactions.filter { it.timestamp in s..e }
            MonthlyBarPoint(
                monthYear = m,
                incomeTotal = mTx.filter { it.typeEnum == TransactionType.INCOME }.sumOf { it.amount },
                expenseTotal = mTx.filter { it.typeEnum == TransactionType.EXPENSE }.sumOf { it.amount }
            )
        }

        return MovementReportSummary(
            monthIncome = rangeIncome,
            monthExpense = rangeExpense,
            monthNetBalance = rangeIncome - rangeExpense,
            movementCount = txInRange.size,
            expenseCount = expenseTxs.size,
            incomeCount = incomeTxs.size,
            transferCount = transferTxs.size,
            expenseSlices = expenseSlices,
            incomeSlices = incomeSlices,
            sixMonthSeries = sixMonthSeries
        )
    }

    private fun buildCategorySlices(
        txs: List<TransactionEntity>,
        total: Double,
        type: TransactionType,
        categoryMap: Map<String, CategoryEntity>
    ): List<CategorySliceUi> {
        if (total <= 0.0 || txs.isEmpty()) return emptyList()
        val grouped = txs.groupBy { it.categoryId ?: "__uncategorized__" }
        return grouped.entries.mapNotNull { (catId, list) ->
            val sum = list.sumOf { it.amount }
            if (sum <= 0.0) return@mapNotNull null
            val cat = categoryMap[catId] ?: CategoryEntity(
                id = catId,
                name = "Sin categoría",
                colorHex = if (type == TransactionType.INCOME) 0xFF059669 else 0xFF64748B,
                iconKey = "category",
                type = type.name
            )
            CategorySliceUi(
                category = cat,
                amount = sum,
                percentage = ((sum / total) * 100.0).toFloat()
            )
        }.sortedByDescending { it.amount }
    }
}
