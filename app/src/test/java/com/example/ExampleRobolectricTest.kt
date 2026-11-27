package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.drive.GoogleDriveSyncManager
import com.example.data.export.CsvExportScope
import com.example.data.export.CsvExporter
import com.example.data.model.AccountEntity
import com.example.data.model.AccountType
import com.example.data.model.CategoryEntity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.example.data.model.DefaultSaldoSeeds
import com.example.data.model.LoanDirection
import com.example.data.model.LoanEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.reminder.MovementReminderScheduler
import com.example.data.repository.LocalOfflineSaldoRepository
import com.example.data.web.WebCompanionGenerator
import com.example.ui.components.LoanEditorSheet
import com.example.ui.components.LoanPaymentDialog
import com.example.ui.model.AccountItemUi
import com.example.ui.model.BudgetHealth
import com.example.ui.model.CategoryBudgetUi
import com.example.ui.model.DriveStatusUi
import com.example.ui.model.ReminderSettingsUi
import com.example.ui.model.ReportPeriodPreset
import com.example.ui.model.ReportsCalculator
import com.example.ui.model.SaldoUiState
import com.example.ui.model.TransactionItemUi
import com.example.ui.model.TransactionSearchMatcher
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.GoogleAuthWelcomeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SaldoTheme
import com.example.ui.viewmodel.SaldoViewModel
import com.example.util.CurrencyCatalog
import com.example.util.DateRangeUtils
import com.example.util.FormatUtils
import com.example.util.MonthYear
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches Nivia`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Nivia", appName)
    }

    @Test
    fun `csv exporter builds valid utf8 csv with single-record transfers and formula neutralization`() {
        val month = MonthYear(2026, 11)
        val bank = AccountEntity(
            id = "acc_1",
            name = "Banco BBVA",
            accountType = AccountType.BANK.name,
            initialBalance = 1000.0
        )
        val cash = AccountEntity(
            id = "acc_2",
            name = "Efectivo",
            accountType = AccountType.CASH.name,
            initialBalance = 100.0
        )
        val cat = CategoryEntity(
            id = "cat_1",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 500.0
        )
        val expenseTx = TransactionEntity(
            id = "tx_10",
            title = "=SUM(A1:A2)",
            amount = 42.50,
            type = TransactionType.EXPENSE.name,
            categoryId = "cat_1",
            accountId = "acc_1",
            timestamp = month.startMillis() + 3600_000L,
            notes = "Almuerzo"
        )
        val transferTx = TransactionEntity(
            id = "tx_11",
            title = "Retiro cajero",
            amount = 200.0,
            type = TransactionType.TRANSFER.name,
            categoryId = null,
            accountId = "acc_1",
            destinationAccountId = "acc_2",
            timestamp = month.startMillis() + 7200_000L,
            notes = ""
        )
        val loan = LoanEntity(
            id = "loan_3",
            personName = "Ana",
            direction = LoanDirection.GRANTED.name,
            principalAmount = 200.0,
            paidAmount = 50.0
        )

        val csv = CsvExporter.buildCsvContent(
            scope = CsvExportScope.FULL_REPORT,
            monthYear = month,
            accounts = listOf(bank, cash),
            categories = listOf(cat),
            transactions = listOf(expenseTx, transferTx),
            loans = listOf(loan),
            currencySymbol = "$"
        )

        assertTrue(csv.startsWith("\uFEFF"))
        // Bank: 1000 - 42.50 - 200 = 757.50
        assertTrue(csv.contains("\"757.50\""))
        // Cash: 100 + 200 = 300.00
        assertTrue(csv.contains("\"300.00\""))
        // Single transfer row
        assertTrue(csv.contains("\"Transferencia\",\"Banco BBVA -> Efectivo\",\"Transferencia\",\"Retiro cajero\""))
        assertTrue(csv.contains("\"'=SUM(A1:A2)\""))
        assertTrue(csv.contains("\"Ana\""))
        assertTrue(csv.contains("\"150.00\""))
    }

    @Test
    fun `transaction search matcher filters by description notes category and accounts`() {
        val coffeeTx = TransactionEntity(
            id = "tx_1",
            title = "Café espresso",
            amount = 65.0,
            type = TransactionType.EXPENSE.name,
            categoryId = "cat_1",
            accountId = "acc_2",
            notes = "Reunión de trabajo"
        )
        val transferTx = TransactionEntity(
            id = "tx_2",
            title = "Traspaso mensual",
            amount = 500.0,
            type = TransactionType.TRANSFER.name,
            categoryId = null,
            accountId = "acc_1",
            destinationAccountId = "acc_2"
        )

        // Description (accent-insensitive) and notes
        assertTrue(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "cafe"))
        assertTrue(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "reunion"))
        // Category (accent-insensitive)
        assertTrue(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "alimentacion"))
        // Account name
        assertTrue(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "efectivo"))
        // Transfer matched by destination account, source account, and Transferencia label
        assertTrue(TransactionSearchMatcher.matches(transferTx, null, "Banco BBVA", "Efectivo", "efectivo"))
        assertTrue(TransactionSearchMatcher.matches(transferTx, null, "Banco BBVA", "Efectivo", "bbva"))
        assertTrue(TransactionSearchMatcher.matches(transferTx, null, "Banco BBVA", "Efectivo", "transferencia"))
        // Multi-token match across account + description
        assertTrue(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "efectivo cafe"))
        // Non-matching query
        assertFalse(TransactionSearchMatcher.matches(coffeeTx, "Alimentación", "Efectivo", null, "supermercado"))
    }

    @Test
    fun `home screen search bar filters transaction history by description category and account`() {
        val month = MonthYear(2026, 11)
        val bank = AccountEntity(id = "acc_1", name = "Banco BBVA", accountType = AccountType.BANK.name, initialBalance = 1000.0)
        val cash = AccountEntity(id = "acc_2", name = "Efectivo", accountType = AccountType.CASH.name, initialBalance = 300.0)
        val foodCat = CategoryEntity(
            id = "cat_1",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name
        )
        val transportCat = CategoryEntity(
            id = "cat_2",
            name = "Transporte",
            colorHex = 0xFF0284C7,
            iconKey = "directions_car",
            type = TransactionType.EXPENSE.name
        )

        val allItems = listOf(
            TransactionItemUi(
                transaction = TransactionEntity(
                    id = "101",
                    title = "Desayuno café",
                    amount = 85.0,
                    type = TransactionType.EXPENSE.name,
                    categoryId = "cat_1",
                    accountId = "acc_2",
                    timestamp = month.startMillis() + 1000L
                ),
                category = foodCat,
                account = cash
            ),
            TransactionItemUi(
                transaction = TransactionEntity(
                    id = "102",
                    title = "Gasolina",
                    amount = 600.0,
                    type = TransactionType.EXPENSE.name,
                    categoryId = "cat_2",
                    accountId = "acc_1",
                    timestamp = month.startMillis() + 2000L
                ),
                category = transportCat,
                account = bank
            )
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                var query by remember { mutableStateOf("") }
                val filtered = allItems.filter { item ->
                    TransactionSearchMatcher.matches(
                        transaction = item.transaction,
                        categoryName = item.category?.name,
                        sourceAccountName = item.account?.name,
                        destinationAccountName = item.destinationAccount?.name,
                        query = query
                    )
                }
                HomeScreen(
                    uiState = SaldoUiState(
                        selectedMonth = month,
                        searchQuery = query,
                        accounts = listOf(
                            AccountItemUi(bank, 400.0, 0.0, 600.0),
                            AccountItemUi(cash, 215.0, 0.0, 85.0)
                        ),
                        categories = listOf(foodCat, transportCat),
                        monthTransactions = filtered
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onSearchChange = { query = it },
                    onTransactionFilterChange = {},
                    onCategoryFilterToggle = {},
                    onAccountFilterToggle = {},
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onAddTransactionClick = {},
                    onTransferClick = {},
                    onEditTransactionClick = {},
                    onClearFilters = { query = "" }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_export_csv").assertDoesNotExist()
        composeRule.onNodeWithTag("quick_backup_drive").assertDoesNotExist()
        composeRule.onNodeWithTag("home_drive_sync_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_search_input").assertIsDisplayed()
        composeRule.onNodeWithText("Movimientos (2)").assertIsDisplayed()

        // Filter by account name ("BBVA") -> shows Gasolina only
        composeRule.onNodeWithTag("home_search_input").performTextInput("BBVA")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Movimientos (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("tx_row_102"))
        composeRule.onNodeWithTag("tx_row_102").assertIsDisplayed()
        composeRule.onNodeWithTag("tx_row_101").assertDoesNotExist()

        // Clear search -> restores both
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("clear_search_button"))
        composeRule.onNodeWithTag("clear_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Movimientos (2)").assertIsDisplayed()

        // Filter by category ("alimentacion") -> shows Desayuno café only
        composeRule.onNodeWithTag("home_search_input").performTextInput("alimentacion")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Movimientos (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("tx_row_101"))
        composeRule.onNodeWithTag("tx_row_101").assertIsDisplayed()
        composeRule.onNodeWithTag("tx_row_102").assertDoesNotExist()
    }

    @Test
    fun `currency catalog includes bolivianos dolares y pesos chilenos and formats amounts cleanly`() {
        val codes = CurrencyCatalog.options.map { it.code }
        assertTrue(codes.containsAll(listOf("BOB", "USD", "CLP")))

        assertEquals("Bs. 1,250.50", FormatUtils.formatMoney(1250.5, "Bs."))
        assertEquals("-Bs. 80.00", FormatUtils.formatMoney(-80.0, "Bs."))
        assertEquals("$1,250.50", FormatUtils.formatMoney(1250.5, "$"))
        assertEquals("+CLP$15,000.00", FormatUtils.formatMoney(15000.0, "CLP$", showSign = true))
    }

    @Test
    fun `reports calculator computes strictly from movements and ignores category monthly budgets`() {
        val month = MonthYear(2026, 11)
        val foodCat = CategoryEntity(
            id = "cat_food",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 9999.0
        )
        val salaryCat = CategoryEntity(
            id = "cat_salary",
            name = "Salario",
            colorHex = 0xFF0284C7,
            iconKey = "work",
            type = TransactionType.INCOME.name,
            monthlyBudget = 5000.0
        )
        val categoryMap = mapOf(foodCat.id to foodCat, salaryCat.id to salaryCat)

        // Zero movements -> 0 income, 0 expense, empty slices even though monthlyBudget = 9999.0
        val emptySummary = ReportsCalculator.calculate(
            selectedMonth = month,
            allTransactions = emptyList(),
            categoryMap = categoryMap
        )
        assertEquals(0.0, emptySummary.monthIncome, 0.001)
        assertEquals(0.0, emptySummary.monthExpense, 0.001)
        assertEquals(0.0, emptySummary.monthNetBalance, 0.001)
        assertEquals(0, emptySummary.movementCount)
        assertTrue(emptySummary.expenseSlices.isEmpty())
        assertTrue(emptySummary.incomeSlices.isEmpty())

        // With recorded movements -> reflects actual movements (not budgets) and ignores transfers
        val txs = listOf(
            TransactionEntity(
                id = "t1",
                title = "Sueldo",
                amount = 1500.0,
                type = TransactionType.INCOME.name,
                categoryId = salaryCat.id,
                accountId = "acc_1",
                timestamp = month.startMillis() + 1000L
            ),
            TransactionEntity(
                id = "t2",
                title = "Supermercado",
                amount = 300.0,
                type = TransactionType.EXPENSE.name,
                categoryId = foodCat.id,
                accountId = "acc_1",
                timestamp = month.startMillis() + 2000L
            ),
            TransactionEntity(
                id = "t3",
                title = "Traspaso",
                amount = 500.0,
                type = TransactionType.TRANSFER.name,
                categoryId = null,
                accountId = "acc_1",
                destinationAccountId = "acc_2",
                timestamp = month.startMillis() + 3000L
            )
        )

        val summary = ReportsCalculator.calculate(
            selectedMonth = month,
            allTransactions = txs,
            categoryMap = categoryMap
        )
        assertEquals(1500.0, summary.monthIncome, 0.001)
        assertEquals(300.0, summary.monthExpense, 0.001)
        assertEquals(1200.0, summary.monthNetBalance, 0.001)
        assertEquals(3, summary.movementCount)
        assertEquals(1, summary.incomeCount)
        assertEquals(1, summary.expenseCount)
        assertEquals(1, summary.transferCount)
        assertEquals(1, summary.expenseSlices.size)
        assertEquals(300.0, summary.expenseSlices.first().amount, 0.001)
        assertEquals(1, summary.incomeSlices.size)
        assertEquals(1500.0, summary.incomeSlices.first().amount, 0.001)
        assertEquals(6, summary.sixMonthSeries.size)
        assertEquals(1500.0, summary.sixMonthSeries.last().incomeTotal, 0.001)
        assertEquals(300.0, summary.sixMonthSeries.last().expenseTotal, 0.001)
    }

    @Test
    fun `reports screen shows movement kpis and toggles between expenses and incomes slices`() {
        val month = MonthYear(2026, 11)
        val foodCat = CategoryEntity(
            id = "cat_food",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name
        )
        val salaryCat = CategoryEntity(
            id = "cat_salary",
            name = "Salario",
            colorHex = 0xFF0284C7,
            iconKey = "work",
            type = TransactionType.INCOME.name
        )
        val txs = listOf(
            TransactionEntity(
                id = "t1",
                title = "Nómina",
                amount = 2000.0,
                type = TransactionType.INCOME.name,
                categoryId = salaryCat.id,
                accountId = "acc_1",
                timestamp = month.startMillis() + 1000L
            ),
            TransactionEntity(
                id = "t2",
                title = "Cena",
                amount = 400.0,
                type = TransactionType.EXPENSE.name,
                categoryId = foodCat.id,
                accountId = "acc_1",
                timestamp = month.startMillis() + 2000L
            )
        )
        val report = ReportsCalculator.calculate(
            selectedMonth = month,
            allTransactions = txs,
            categoryMap = mapOf(foodCat.id to foodCat, salaryCat.id to salaryCat)
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                ReportsScreen(
                    uiState = SaldoUiState(
                        selectedMonth = month,
                        currencySymbol = "$",
                        monthIncome = report.monthIncome,
                        monthExpense = report.monthExpense,
                        monthNetBalance = report.monthNetBalance,
                        monthMovementCount = report.movementCount,
                        monthExpenseCount = report.expenseCount,
                        monthIncomeCount = report.incomeCount,
                        monthTransferCount = report.transferCount,
                        categorySlices = report.expenseSlices,
                        incomeCategorySlices = report.incomeSlices,
                        sixMonthSeries = report.sixMonthSeries
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_movements_subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("report_kpi_income").assertIsDisplayed()
        composeRule.onNodeWithTag("report_kpi_expense").assertIsDisplayed()
        composeRule.onNodeWithTag("report_kpi_net").assertIsDisplayed()
        composeRule.onNodeWithTag("report_kpi_rate").assertIsDisplayed()
        composeRule.onNodeWithTag("reports_donut_chart").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Gasto total").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("report_tab_incomes").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ingresos por categoría").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ingreso total").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `budgets screen displays monthly progress bar comparing spending against limit for each category`() {
        val month = MonthYear(2026, 11)
        val foodCat = CategoryEntity(
            id = "1",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 500.0
        )
        val leisureCat = CategoryEntity(
            id = "2",
            name = "Ocio",
            colorHex = 0xFFEA580C,
            iconKey = "movie",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 200.0
        )

        val budgets = listOf(
            CategoryBudgetUi(
                category = foodCat,
                spentAmount = 300.0,
                remainingAmount = 200.0,
                progressRatio = 0.6f,
                health = BudgetHealth.HEALTHY
            ),
            CategoryBudgetUi(
                category = leisureCat,
                spentAmount = 250.0,
                remainingAmount = -50.0,
                progressRatio = 1.0f,
                health = BudgetHealth.EXCEEDED
            )
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                BudgetsScreen(
                    uiState = SaldoUiState(
                        selectedMonth = month,
                        currencySymbol = "$",
                        categories = listOf(foodCat, leisureCat),
                        totalBudgeted = 700.0,
                        totalSpentInBudgeted = 550.0,
                        categoryBudgets = budgets
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onEditBudgetClick = {},
                    onNewCategoryClick = {},
                    onEditCategoryClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("overall_budget_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_card_1"))
        composeRule.onNodeWithTag("budget_progress_1").assertIsDisplayed()
        composeRule.onNodeWithText("En rango · 60%").assertIsDisplayed()

        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_card_2"))
        composeRule.onNodeWithTag("budget_progress_2").assertIsDisplayed()
        composeRule.onNodeWithText("Excedido · 125%").assertIsDisplayed()

        // Filter to Exceeded only -> leisure stays, food is hidden
        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_filter_exceeded"))
        composeRule.onNodeWithTag("budget_filter_exceeded").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("budget_card_2").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_card_1").assertDoesNotExist()
    }

    @Test
    fun `settings screen currency combo box selects bolivianos and pesos chilenos`() {
        var currentCurrency = "$"
        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                var selectedCurrency by remember { mutableStateOf("$") }
                SettingsScreen(
                    uiState = SaldoUiState(currencySymbol = selectedCurrency),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onThemeModeChange = {},
                    onCurrencyChange = {
                        selectedCurrency = it
                        currentCurrency = it
                    },
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onConnectDrive = {},
                    onUploadBackupToDrive = {},
                    onRestoreBackupFromDrive = {},
                    onDisconnectDrive = {},
                    onOpenCsvSheet = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("currency_dropdown_field"))
        composeRule.onNodeWithTag("currency_dropdown_field").assertIsDisplayed()
        composeRule.onNodeWithTag("currency_dropdown_field").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("currency_option_bob").performClick()
        composeRule.waitForIdle()
        assertEquals("Bs.", currentCurrency)

        composeRule.onNodeWithTag("currency_dropdown_field").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("currency_option_clp").performClick()
        composeRule.waitForIdle()
        assertEquals("CLP$", currentCurrency)
    }

    @Test
    fun `web companion html includes oauth client id drive sync and full CRUD views`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clientId = "1054330896665-testclient.apps.googleusercontent.com"
        val html = WebCompanionGenerator.buildHtml(context, clientId)
        assertTrue(html.contains(clientId))
        assertTrue(html.contains("saldo_backup_v1.json"))
        assertTrue(html.contains("https://accounts.google.com/gsi/client"))
        assertTrue(html.contains("https://www.googleapis.com/drive/v3/files"))
        assertTrue(html.contains("Presupuestos"))
        assertTrue(html.contains("Préstamos"))
        assertTrue(html.contains("Bolivianos"))
        assertTrue(html.contains("https://cdn.jsdelivr.net/npm/d3@7"))
        assertTrue(html.contains("d3.pie()"))
        assertTrue(html.contains("Distribución porcentual de gastos mensuales"))
        assertTrue(html.contains("firebase-auth.js"))
        assertTrue(html.contains("firebase-firestore.js"))
        assertTrue(html.contains("ai-studio-android-saldo-726827e6-4604-45d3-bc76-4693b04a2a37"))
        assertTrue(html.contains("onSnapshot"))
        assertTrue(html.contains("GoogleAuthProvider"))
    }

    @Test
    fun `settings screen shows auto sync switch and pc web companion actions`() {
        var autoSyncToggled: Boolean? = null
        var webExportClicked = false
        var webUploadClicked = false

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                SettingsScreen(
                    uiState = SaldoUiState(
                        driveStatus = DriveStatusUi(
                            connectedEmail = "usuario@ejemplo.com",
                            autoSyncEnabled = false,
                            lastKnownRevision = 4L
                        )
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onThemeModeChange = {},
                    onCurrencyChange = {},
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onConnectDrive = {},
                    onUploadBackupToDrive = {},
                    onRestoreBackupFromDrive = {},
                    onDisconnectDrive = {},
                    onOpenCsvSheet = {},
                    onAutoSyncToggle = { autoSyncToggled = it },
                    onExportWebHtml = { webExportClicked = true },
                    onUploadWebToDrive = { webUploadClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("drive_auto_sync_switch"))
        composeRule.onNodeWithTag("drive_auto_sync_switch").assertIsDisplayed().performClick()
        assertEquals(true, autoSyncToggled)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_export_web_html_button"))
        composeRule.onNodeWithTag("pc_export_web_html_button").assertIsDisplayed().performClick()
        assertTrue(webExportClicked)

        composeRule.onNodeWithTag("pc_upload_web_drive_button").assertIsDisplayed().performClick()
        assertTrue(webUploadClicked)
    }

    @Test
    fun `web url normalizer prepends https and validates hosts`() {
        assertEquals(
            "https://nivia-web.onrender.com",
            SaldoViewModel.normalizeWebUrl("nivia-web.onrender.com")
        )
        assertEquals(
            "https://mi-nivia.onrender.com",
            SaldoViewModel.normalizeWebUrl("  https://mi-nivia.onrender.com  ")
        )
        assertEquals(
            "http://localhost:8080",
            SaldoViewModel.normalizeWebUrl("http://localhost:8080")
        )
        assertNull(SaldoViewModel.normalizeWebUrl(""))
        assertNull(SaldoViewModel.normalizeWebUrl("url con espacios"))
        assertNull(SaldoViewModel.normalizeWebUrl("sinpuntovalido"))
    }

    @Test
    fun `settings screen saves render url and shows quick open copy share and client id actions`() {
        var savedDraft = ""
        var openedUrl = ""
        var copiedUrl = ""
        var sharedUrl = ""
        var copiedClientId = false

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                var persistedUrl by remember { mutableStateOf("") }
                SettingsScreen(
                    uiState = SaldoUiState(
                        driveStatus = DriveStatusUi(pcWebUrl = persistedUrl)
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onThemeModeChange = {},
                    onCurrencyChange = {},
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onConnectDrive = {},
                    onUploadBackupToDrive = {},
                    onRestoreBackupFromDrive = {},
                    onDisconnectDrive = {},
                    onOpenCsvSheet = {},
                    onSavePcWebUrl = {
                        savedDraft = it
                        persistedUrl = SaldoViewModel.normalizeWebUrl(it) ?: it
                    },
                    onOpenPcWebUrl = { openedUrl = it },
                    onCopyPcWebUrl = { copiedUrl = it },
                    onSharePcWebUrl = { sharedUrl = it },
                    onCopyWebClientId = { copiedClientId = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_web_url_input"))
        composeRule.onNodeWithTag("pc_open_web_url_button").assertDoesNotExist()

        composeRule.onNodeWithTag("pc_web_url_input").performTextInput("nivia-app.onrender.com")
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_save_web_url_button"))
        composeRule.onNodeWithTag("pc_save_web_url_button").performClick()
        composeRule.waitForIdle()

        assertEquals("nivia-app.onrender.com", savedDraft)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_open_web_url_button"))
        composeRule.onNodeWithTag("pc_open_web_url_button").assertIsDisplayed().performClick()
        assertEquals("https://nivia-app.onrender.com", openedUrl)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_copy_web_url_button"))
        composeRule.onNodeWithTag("pc_copy_web_url_button").assertIsDisplayed().performClick()
        assertEquals("https://nivia-app.onrender.com", copiedUrl)

        composeRule.onNodeWithTag("pc_share_web_url_button").assertIsDisplayed().performClick()
        assertEquals("https://nivia-app.onrender.com", sharedUrl)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("pc_copy_client_id_button"))
        composeRule.onNodeWithTag("pc_copy_client_id_button").assertIsDisplayed().performClick()
        assertTrue(copiedClientId)
    }

    @Test
    fun `render blueprint and static site files are present and valid`() {
        val renderYaml = listOf(File("render.yaml"), File("../render.yaml")).firstOrNull { it.exists() }
        val webIndex = listOf(File("web/index.html"), File("../web/index.html")).firstOrNull { it.exists() }
        assertNotNull("render.yaml should exist at repo root", renderYaml)
        assertNotNull("web/index.html should exist at repo root", webIndex)

        val yamlText = renderYaml!!.readText()
        assertTrue(yamlText.contains("runtime: static"))
        assertTrue(yamlText.contains("staticPublishPath: ./web"))

        val htmlText = webIndex!!.readText()
        assertFalse(htmlText.contains("__DEFAULT_CLIENT_ID__"))
        assertTrue(htmlText.contains("1054330896665-aap560l2ea8si1om49veqcq9055b1kfb.apps.googleusercontent.com"))
        assertTrue(htmlText.contains("showOriginDiagnostic"))
        assertTrue(htmlText.contains("saldo_backup_v1.json"))
        assertTrue(htmlText.contains("https://cdn.jsdelivr.net/npm/d3@7"))
        assertTrue(htmlText.contains("mountReportsD3Chart"))
        assertTrue(htmlText.contains("firebase-auth.js"))
        assertTrue(htmlText.contains("firebase-firestore.js"))
        assertTrue(htmlText.contains("ai-studio-android-saldo-726827e6-4604-45d3-bc76-4693b04a2a37"))
        assertTrue(htmlText.contains("signInWithPopup"))
        assertFalse(htmlText.contains("signInAnonymously"))
    }

    @Test
    fun `default categories include prestamo otorgado, pago de prestamos, and prestamo recibido`() {
        val defaults = DefaultSaldoSeeds.defaultCategories("user_1")
        assertTrue(defaults.any { it.name == "Préstamo otorgado" && it.typeEnum == TransactionType.EXPENSE })
        assertTrue(defaults.any { it.name == "Pago de préstamos" && it.typeEnum == TransactionType.EXPENSE })
        assertTrue(defaults.any { it.name == "Préstamo recibido" && it.typeEnum == TransactionType.INCOME })
    }

    @Test
    fun `categories tab separates expense and income sections and filters by type`() {
        val expenseCat = CategoryEntity(
            id = "10",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name
        )
        val grantedCat = CategoryEntity(
            id = "11",
            name = "Préstamo otorgado",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.EXPENSE.name
        )
        val incomeCat = CategoryEntity(
            id = "20",
            name = "Préstamo recibido",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.INCOME.name
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                BudgetsScreen(
                    uiState = SaldoUiState(
                        categories = listOf(expenseCat, grantedCat, incomeCat)
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onEditBudgetClick = {},
                    onNewCategoryClick = {},
                    onEditCategoryClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_categories").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("categories_expense_header").assertIsDisplayed()
        composeRule.onNodeWithTag("category_manage_card_10").assertIsDisplayed()
        composeRule.onNodeWithTag("category_manage_card_11").assertIsDisplayed()

        composeRule.onNodeWithTag("budgets_lazy_column")
            .performScrollToNode(hasTestTag("categories_income_header"))
        composeRule.onNodeWithTag("categories_income_header").assertIsDisplayed()
        composeRule.onNodeWithTag("budgets_lazy_column")
            .performScrollToNode(hasTestTag("category_manage_card_20"))
        composeRule.onNodeWithTag("category_manage_card_20").assertIsDisplayed()

        // Filter Ingresos only -> hides Gastos section
        composeRule.onNodeWithTag("budgets_lazy_column")
            .performScrollToNode(hasTestTag("cat_type_filter_income"))
        composeRule.onNodeWithTag("cat_type_filter_income").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("categories_income_header").assertIsDisplayed()
        composeRule.onNodeWithTag("categories_expense_header").assertDoesNotExist()
        composeRule.onNodeWithTag("category_manage_card_10").assertDoesNotExist()

        // Filter Gastos only -> hides Ingresos section
        composeRule.onNodeWithTag("cat_type_filter_expense").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("categories_expense_header").assertIsDisplayed()
        composeRule.onNodeWithTag("categories_income_header").assertDoesNotExist()
        composeRule.onNodeWithTag("category_manage_card_20").assertDoesNotExist()
    }

    @Test
    fun `loan editor hides expense category for received loans and hides income category for granted loans`() {
        val account = AccountEntity(id = "1", name = "Efectivo", accountType = AccountType.CASH.name)
        val incLoanCat = CategoryEntity(
            id = "2",
            name = "Préstamo recibido",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.INCOME.name
        )
        val expLoanCat = CategoryEntity(
            id = "3",
            name = "Préstamo otorgado",
            colorHex = 0xFF7C3AED,
            iconKey = "money",
            type = TransactionType.EXPENSE.name
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                LoanEditorSheet(
                    initialLoan = null,
                    accounts = listOf(account),
                    categories = listOf(incLoanCat, expLoanCat),
                    currencySymbol = "$",
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        // Default is RECEIVED -> only income category section exists
        composeRule.onNodeWithTag("loan_income_category_section").assertIsDisplayed()
        composeRule.onNodeWithTag("loan_expense_category_section").assertDoesNotExist()

        // Switch to GRANTED -> only expense category section exists
        composeRule.onNodeWithTag("loan_direction_granted").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loan_expense_category_section").assertIsDisplayed()
        composeRule.onNodeWithTag("loan_income_category_section").assertDoesNotExist()
    }

    @Test
    fun `loan payment dialog lets user choose expense category when paying a received loan`() {
        val account = AccountEntity(id = "1", name = "Efectivo", accountType = AccountType.CASH.name)
        val payLoanCat = CategoryEntity(
            id = "5",
            name = "Pago de préstamos",
            colorHex = 0xFF0284C7,
            iconKey = "bank",
            type = TransactionType.EXPENSE.name
        )
        val loan = LoanEntity(
            id = "9",
            personName = "Pedro",
            direction = LoanDirection.RECEIVED.name,
            principalAmount = 300.0,
            paidAmount = 0.0,
            incomeCategoryId = "4",
            expenseCategoryId = null
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                LoanPaymentDialog(
                    loan = loan,
                    remainingAmount = 300.0,
                    accounts = listOf(account),
                    categories = listOf(payLoanCat),
                    currencySymbol = "$",
                    onDismiss = {},
                    onConfirmPayment = { _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Categoría de gasto").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("loan_payment_categories_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pago de préstamos").assertIsDisplayed()
    }

    @Test
    fun `movement reminder scheduler computes next trigger and settings card exposes reminder controls`() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 26, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayFuture = MovementReminderScheduler.computeNextTriggerMillis(20, 30, baseCal.timeInMillis)
        val futureCal = Calendar.getInstance().apply { timeInMillis = todayFuture }
        assertEquals(26, futureCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, futureCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, futureCal.get(Calendar.MINUTE))

        val tomorrowNext = MovementReminderScheduler.computeNextTriggerMillis(10, 0, baseCal.timeInMillis)
        val tomorrowCal = Calendar.getInstance().apply { timeInMillis = tomorrowNext }
        assertEquals(27, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, tomorrowCal.get(Calendar.HOUR_OF_DAY))

        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        var toggledEnabled: Boolean? = null
        var toggledSkip: Boolean? = null
        var testedAlert = false

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                SettingsScreen(
                    uiState = SaldoUiState(
                        reminderSettings = ReminderSettingsUi(
                            enabled = false,
                            hour = 20,
                            minute = 0,
                            skipIfLoggedToday = true
                        )
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onThemeModeChange = {},
                    onCurrencyChange = {},
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onConnectDrive = {},
                    onUploadBackupToDrive = {},
                    onRestoreBackupFromDrive = {},
                    onDisconnectDrive = {},
                    onOpenCsvSheet = {},
                    onReminderEnabledChange = { toggledEnabled = it },
                    onReminderSkipIfLoggedTodayChange = { toggledSkip = it },
                    onSendTestReminder = { testedAlert = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("reminder_enabled_switch"))
        composeRule.onNodeWithTag("reminder_enabled_switch").assertIsDisplayed().performClick()
        assertEquals(true, toggledEnabled)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("reminder_time_button"))
        composeRule.onNodeWithTag("reminder_time_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_test_button").assertIsDisplayed().performClick()
        assertTrue(testedAlert)

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("reminder_skip_logged_switch"))
        composeRule.onNodeWithTag("reminder_skip_logged_switch").assertIsDisplayed().performClick()
        assertEquals(false, toggledSkip)
    }

    @Test
    fun `google drive sync manager parses 403 accessNotConfigured access_denied 401 and play services errors`() {
        val apiDisabledJson = """{"error":{"code":403,"message":"Google Drive API has not been used in project 123 before or it is disabled.","errors":[{"reason":"accessNotConfigured"}]}}"""
        val apiDisabledMsg = GoogleDriveSyncManager.parseDriveHttpError(403, apiDisabledJson, "subir respaldo")
        assertTrue(apiDisabledMsg.contains("403: accessNotConfigured"))

        val deniedJson = """{"error":{"code":403,"message":"Insufficient Permission","errors":[{"reason":"insufficientPermissions"}]}}"""
        val deniedMsg = GoogleDriveSyncManager.parseDriveHttpError(403, deniedJson, "subir respaldo")
        assertTrue(deniedMsg.contains("403 / access_denied"))

        val expiredMsg = GoogleDriveSyncManager.parseDriveHttpError(401, null, "descargar")
        assertTrue(expiredMsg.contains("401"))

        val devErrMsg = GoogleDriveSyncManager.mapPlayServicesError(ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR)))
        assertTrue(devErrMsg.contains("código 10"))

        val deniedPlayMsg = GoogleDriveSyncManager.mapPlayServicesError(ApiException(Status(12500, "access_denied")))
        assertTrue(deniedPlayMsg.contains("403 / access_denied"))

        val cancelledMsg = GoogleDriveSyncManager.mapPlayServicesError(ApiException(Status(12501)))
        assertTrue(cancelledMsg.contains("cancelada"))
    }

    @Test
    fun `settings screen shows drive error banner and retry button even when prior sync exists`() {
        var retried = false
        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                SettingsScreen(
                    uiState = SaldoUiState(
                        driveStatus = DriveStatusUi(
                            connectedEmail = "usuario@ejemplo.com",
                            lastSyncAt = 1_760_000_000_000L,
                            lastKnownRevision = 3L,
                            statusMessage = "Permiso denegado por Google Drive (403 / access_denied)."
                        )
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onThemeModeChange = {},
                    onCurrencyChange = {},
                    onAddAccountClick = {},
                    onEditAccountClick = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onConnectDrive = { retried = true },
                    onUploadBackupToDrive = {},
                    onRestoreBackupFromDrive = {},
                    onDisconnectDrive = {},
                    onOpenCsvSheet = {},
                    onSyncNow = { retried = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("drive_error_banner"))
        composeRule.onNodeWithTag("drive_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("drive_retry_button").assertIsDisplayed().performClick()
        assertTrue(retried)
    }

    @Test
    fun `budgets screen compares actual spending against budget with Ahorro and Sobrepasado badges`() {
        val month = MonthYear(2026, 11)
        val foodCat = CategoryEntity(
            id = "1",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 500.0
        )
        val leisureCat = CategoryEntity(
            id = "2",
            name = "Ocio",
            colorHex = 0xFFEA580C,
            iconKey = "movie",
            type = TransactionType.EXPENSE.name,
            monthlyBudget = 200.0
        )
        val budgets = listOf(
            CategoryBudgetUi(
                category = foodCat,
                spentAmount = 300.0,
                remainingAmount = 200.0,
                progressRatio = 0.6f,
                health = BudgetHealth.HEALTHY
            ),
            CategoryBudgetUi(
                category = leisureCat,
                spentAmount = 250.0,
                remainingAmount = -50.0,
                progressRatio = 1.0f,
                health = BudgetHealth.EXCEEDED
            )
        )

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                BudgetsScreen(
                    uiState = SaldoUiState(
                        selectedMonth = month,
                        currencySymbol = "$",
                        categories = listOf(foodCat, leisureCat),
                        totalBudgeted = 700.0,
                        totalSpentInBudgeted = 550.0,
                        categoryBudgets = budgets
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onEditBudgetClick = {},
                    onNewCategoryClick = {},
                    onEditCategoryClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("overall_budget_outcome_badge").assertIsDisplayed()

        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_comparison_1"))
        composeRule.onNodeWithTag("budget_comparison_1").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_outcome_badge_1").assertIsDisplayed()
        composeRule.onNodeWithText("Ahorro · $200.00").assertIsDisplayed()

        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_comparison_2"))
        composeRule.onNodeWithTag("budget_comparison_2").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_outcome_badge_2").assertIsDisplayed()
        composeRule.onNodeWithText("Sobrepasado · $50.00").assertIsDisplayed()

        composeRule.onNodeWithTag("budgets_lazy_column").performScrollToNode(hasTestTag("budget_filter_saved"))
        composeRule.onNodeWithTag("budget_filter_saved").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("budget_card_1").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_card_2").assertDoesNotExist()
    }

    @Test
    fun `reports calculator computes arbitrary multi-month date ranges and reports screen renders preset and range controls`() {
        val jan = MonthYear(2026, 1)
        val feb = MonthYear(2026, 2)
        val foodCat = CategoryEntity(
            id = "cat_food",
            name = "Alimentación",
            colorHex = 0xFF059669,
            iconKey = "restaurant",
            type = TransactionType.EXPENSE.name
        )
        val salaryCat = CategoryEntity(
            id = "cat_sal",
            name = "Salario",
            colorHex = 0xFF0284C7,
            iconKey = "work",
            type = TransactionType.INCOME.name
        )
        val txs = listOf(
            TransactionEntity(
                id = "t1",
                title = "Salario Enero",
                amount = 1000.0,
                type = TransactionType.INCOME.name,
                categoryId = salaryCat.id,
                accountId = "acc_1",
                timestamp = jan.startMillis() + 5000L
            ),
            TransactionEntity(
                id = "t2",
                title = "Cena Enero",
                amount = 150.0,
                type = TransactionType.EXPENSE.name,
                categoryId = foodCat.id,
                accountId = "acc_1",
                timestamp = jan.startMillis() + 8000L
            ),
            TransactionEntity(
                id = "t3",
                title = "Super Febrero",
                amount = 250.0,
                type = TransactionType.EXPENSE.name,
                categoryId = foodCat.id,
                accountId = "acc_1",
                timestamp = feb.startMillis() + 8000L
            )
        )

        val summary = ReportsCalculator.calculateForRange(
            startMillis = jan.startMillis(),
            endMillis = feb.endMillis(),
            anchorMonth = feb,
            allTransactions = txs,
            categoryMap = mapOf(foodCat.id to foodCat, salaryCat.id to salaryCat)
        )
        assertEquals(1000.0, summary.monthIncome, 0.01)
        assertEquals(400.0, summary.monthExpense, 0.01)
        assertEquals(600.0, summary.monthNetBalance, 0.01)
        assertEquals(3, summary.movementCount)

        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                ReportsScreen(
                    uiState = SaldoUiState(
                        selectedMonth = feb,
                        reportPreset = ReportPeriodPreset.CUSTOM,
                        reportStartMillis = jan.startMillis(),
                        reportEndMillis = feb.endMillis(),
                        reportPeriodLabel = DateRangeUtils.formatRangeLabel(jan.startMillis(), feb.endMillis()),
                        monthIncome = summary.monthIncome,
                        monthExpense = summary.monthExpense,
                        monthNetBalance = summary.monthNetBalance,
                        monthMovementCount = summary.movementCount,
                        monthExpenseCount = summary.expenseCount,
                        monthIncomeCount = summary.incomeCount,
                        monthTransferCount = summary.transferCount,
                        categorySlices = summary.expenseSlices,
                        incomeCategorySlices = summary.incomeSlices,
                        sixMonthSeries = summary.sixMonthSeries
                    ),
                    isDarkTheme = false,
                    onToggleDarkMode = {},
                    onPreviousMonth = {},
                    onNextMonth = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_preset_last_7_days").assertIsDisplayed()
        composeRule.onNodeWithTag("report_preset_custom").assertIsDisplayed()
        composeRule.onNodeWithTag("report_range_start_button").assertIsDisplayed()
        composeRule.onNodeWithTag("report_range_end_button").assertIsDisplayed()
    }

    @Test
    fun `local offline repository seeds defaults and persists data across instances and welcome offers offline mode`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.filesDir, "nivia_offline_local.json").delete()

        val repo = LocalOfflineSaldoRepository(context)
        assertTrue(repo.ensureDefaultsSeeded().isSuccess)

        val seededAccounts = repo.accountsFlow.first().dataOrNull().orEmpty()
        val seededCategories = repo.categoriesFlow.first().dataOrNull().orEmpty()
        assertTrue(seededAccounts.isNotEmpty())
        assertTrue(seededCategories.isNotEmpty())

        val txId = repo.saveTransaction(
            editingTransaction = null,
            title = "Compra offline",
            amount = 42.5,
            type = TransactionType.EXPENSE,
            categoryId = seededCategories.first().id,
            accountId = seededAccounts.first().id,
            destinationAccountId = null,
            timestamp = 1_760_000_000_000L,
            notes = "Sin internet"
        ).getOrThrow()

        val reloadedRepo = LocalOfflineSaldoRepository(context)
        val txs = reloadedRepo.transactionsFlow.first().dataOrNull().orEmpty()
        assertTrue(txs.any { it.id == txId && it.title == "Compra offline" && it.amount == 42.5 })

        var offlineChosen = false
        composeRule.setContent {
            SaldoTheme(darkTheme = false) {
                GoogleAuthWelcomeScreen(
                    isSigningIn = false,
                    onSignInWithGoogle = {},
                    onContinueOffline = { offlineChosen = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("welcome_offline_mode_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(offlineChosen)
    }

    @Test
    fun `web index and sw include offline persistent cache, Ahorro Sobrepasado indicators, and date-range reports`() {
        val webIndex = listOf(File("web/index.html"), File("../web/index.html")).firstOrNull { it.exists() }
        val webSw = listOf(File("web/sw.js"), File("../web/sw.js")).firstOrNull { it.exists() }
        assertNotNull(webIndex)
        assertNotNull(webSw)

        val htmlText = webIndex!!.readText()
        assertTrue(htmlText.contains("persistentLocalCache"))
        assertTrue(htmlText.contains("offlineBanner"))
        assertTrue(htmlText.contains("Ahorro"))
        assertTrue(htmlText.contains("Sobrepasado"))
        assertTrue(htmlText.contains("setReportPreset"))
        assertTrue(htmlText.contains("setReportCustomRange"))
        assertTrue(htmlText.contains("navigator.serviceWorker.register"))

        val swText = webSw!!.readText()
        assertTrue(swText.contains("nivia-web-cache"))
        assertTrue(swText.contains("./index.html"))
    }
}
