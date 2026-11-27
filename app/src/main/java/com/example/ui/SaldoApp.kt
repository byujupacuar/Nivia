package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.auth.GoogleAuthManager
import com.example.data.auth.GoogleSignInOutcome
import com.example.data.export.CsvExportScope
import com.example.data.model.AccountEntity
import com.example.data.model.CategoryEntity
import com.example.data.model.LoanPaymentEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FirestoreSaldoRepository
import com.example.data.repository.LocalOfflineSaldoRepository
import com.example.ui.components.AccountEditorDialog
import com.example.ui.components.BudgetLimitDialog
import com.example.ui.components.CategoryEditorDialog
import com.example.ui.components.CsvExportSheet
import com.example.ui.components.LoanEditorSheet
import com.example.ui.components.LoanPaymentDialog
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.model.DriveSyncAction
import com.example.ui.model.LoanItemUi
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.GoogleAuthWelcomeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SaldoTheme
import com.example.ui.viewmodel.SaldoUiEvent
import com.example.ui.viewmodel.SaldoViewModel
import com.example.util.NetworkConnectivityObserver
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.launch

private data class SaldoDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val SaldoDestinations = listOf(
    SaldoDestination("home", "Inicio", Icons.Rounded.Home, Icons.Outlined.Home),
    SaldoDestination("budgets", "Presup.", Icons.Rounded.PieChart, Icons.Outlined.PieChart),
    SaldoDestination("reports", "Reportes", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    SaldoDestination("loans", "Préstamos", Icons.Rounded.AccountBalance, Icons.Outlined.AccountBalance),
    SaldoDestination("settings", "Ajustes", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun SaldoApp(
    widthSizeClass: WindowWidthSizeClass,
    openAddTransactionSignal: Int = 0
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val appContext = context.applicationContext
    val authManager = remember { GoogleAuthManager() }
    val preferencesRepo = remember(appContext) { UserPreferencesRepository(appContext) }
    val localPrefs by preferencesRepo.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences()
    )

    val currentUser by authManager.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val scope = rememberCoroutineScope()
    val authSnackbarHost = remember { SnackbarHostState() }
    var isSigningInWelcome by remember { mutableStateOf(false) }

    LaunchedEffect(activity) {
        if (Firebase.auth.currentUser == null && activity != null) {
            when (val outcome = authManager.attemptAutoSignIn(activity)) {
                is GoogleSignInOutcome.Success -> {
                    preferencesRepo.saveGoogleUser(
                        email = outcome.profile.email,
                        displayName = outcome.profile.displayName,
                        photoUrl = outcome.profile.photoUrl
                    )
                }
                else -> Unit
            }
        }
    }

    val signedOutDark = when (localPrefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val user = currentUser
    if (user == null && !localPrefs.guestModeSkipped) {
        SaldoTheme(darkTheme = signedOutDark) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = authSnackbarHost) }
            ) { innerPadding ->
                GoogleAuthWelcomeScreen(
                    isSigningIn = isSigningInWelcome,
                    onSignInWithGoogle = {
                        if (activity == null) {
                            scope.launch {
                                authSnackbarHost.showSnackbar("No se pudo iniciar sesión desde esta pantalla.")
                            }
                            return@GoogleAuthWelcomeScreen
                        }
                        if (!NetworkConnectivityObserver.isCurrentlyOnline(appContext)) {
                            scope.launch {
                                authSnackbarHost.showSnackbar("Sin conexión a internet. Puedes continuar en modo local.")
                            }
                            return@GoogleAuthWelcomeScreen
                        }
                        if (isSigningInWelcome) return@GoogleAuthWelcomeScreen
                        scope.launch {
                            isSigningInWelcome = true
                            when (val outcome = authManager.signInInteractive(activity)) {
                                is GoogleSignInOutcome.Success -> {
                                    preferencesRepo.saveGoogleUser(
                                        email = outcome.profile.email,
                                        displayName = outcome.profile.displayName,
                                        photoUrl = outcome.profile.photoUrl
                                    )
                                }
                                is GoogleSignInOutcome.Cancelled -> Unit
                                is GoogleSignInOutcome.Error -> {
                                    authSnackbarHost.showSnackbar(outcome.message)
                                }
                            }
                            isSigningInWelcome = false
                        }
                    },
                    onContinueOffline = {
                        scope.launch {
                            preferencesRepo.setGuestModeSkipped(true)
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    } else if (user == null) {
        LocalOfflineSaldoApp(
            widthSizeClass = widthSizeClass,
            openAddTransactionSignal = openAddTransactionSignal,
            authManager = authManager,
            preferencesRepo = preferencesRepo,
            activity = activity
        )
    } else {
        key(user.uid) {
            AuthenticatedSaldoApp(
                firebaseUser = user,
                widthSizeClass = widthSizeClass,
                openAddTransactionSignal = openAddTransactionSignal,
                authManager = authManager,
                preferencesRepo = preferencesRepo,
                activity = activity
            )
        }
    }
}

@Composable
private fun LocalOfflineSaldoApp(
    widthSizeClass: WindowWidthSizeClass,
    openAddTransactionSignal: Int,
    authManager: GoogleAuthManager,
    preferencesRepo: UserPreferencesRepository,
    activity: Activity?
) {
    val appContext = LocalContext.current.applicationContext
    val onlineFlow = remember(appContext) {
        NetworkConnectivityObserver.observeIsOnline(appContext)
    }
    val repository = remember(appContext) {
        LocalOfflineSaldoRepository(appContext)
    }
    val viewModel: SaldoViewModel = viewModel(
        key = "local_offline_user",
        factory = viewModelFactory {
            initializer {
                SaldoViewModel(
                    appContext = appContext,
                    repository = repository,
                    preferencesRepo = preferencesRepo,
                    googleAuthManager = authManager,
                    userId = LocalOfflineSaldoRepository.LOCAL_USER_ID,
                    userEmail = null,
                    userDisplayName = "Modo local",
                    userPhotoUrl = null,
                    isOnlineFlow = onlineFlow,
                    isOfflineLocalMode = true
                )
            }
        }
    )

    SaldoAppScaffold(
        viewModel = viewModel,
        widthSizeClass = widthSizeClass,
        openAddTransactionSignal = openAddTransactionSignal,
        activity = activity
    )
}

@Composable
private fun AuthenticatedSaldoApp(
    firebaseUser: FirebaseUser,
    widthSizeClass: WindowWidthSizeClass,
    openAddTransactionSignal: Int,
    authManager: GoogleAuthManager,
    preferencesRepo: UserPreferencesRepository,
    activity: Activity?
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val onlineFlow = remember(appContext) {
        NetworkConnectivityObserver.observeIsOnline(appContext)
    }
    val db = remember(appContext) {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id)).also { instance ->
            try {
                instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
            } catch (_: IllegalStateException) {
                // Firestore settings already applied for this instance.
            }
        }
    }
    val repository = remember(firebaseUser.uid, db, appContext) {
        FirestoreSaldoRepository(
            db = db,
            userId = firebaseUser.uid,
            isOnlineProvider = { NetworkConnectivityObserver.isCurrentlyOnline(appContext) }
        )
    }
    val viewModel: SaldoViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                SaldoViewModel(
                    appContext = appContext,
                    repository = repository,
                    preferencesRepo = preferencesRepo,
                    googleAuthManager = authManager,
                    userId = firebaseUser.uid,
                    userEmail = firebaseUser.email,
                    userDisplayName = firebaseUser.displayName,
                    userPhotoUrl = firebaseUser.photoUrl?.toString(),
                    isOnlineFlow = onlineFlow,
                    isOfflineLocalMode = false
                )
            }
        }
    )

    SaldoAppScaffold(
        viewModel = viewModel,
        widthSizeClass = widthSizeClass,
        openAddTransactionSignal = openAddTransactionSignal,
        activity = activity
    )
}

@Composable
private fun SaldoAppScaffold(
    viewModel: SaldoViewModel,
    widthSizeClass: WindowWidthSizeClass,
    openAddTransactionSignal: Int,
    activity: Activity?
) {
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDarkTheme = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "home"

    var showTransactionSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var defaultTransactionType by remember { mutableStateOf(TransactionType.EXPENSE) }

    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }

    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var defaultCategoryType by remember { mutableStateOf(TransactionType.EXPENSE) }

    var editingBudgetCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    var showLoanSheet by remember { mutableStateOf(false) }
    var editingLoanItem by remember { mutableStateOf<LoanItemUi?>(null) }
    var payingLoanItem by remember { mutableStateOf<LoanItemUi?>(null) }
    var editingPaymentPair by remember { mutableStateOf<Pair<LoanItemUi, LoanPaymentEntity>?>(null) }

    var showCsvSheet by remember { mutableStateOf(false) }
    var pendingSaveCsvScope by remember { mutableStateOf(CsvExportScope.FULL_REPORT) }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleDriveResolutionResult(activity, result.resultCode, result.data)
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsvToUri(uri, pendingSaveCsvScope)
        }
    }

    val createWebHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            viewModel.exportWebCompanionToUri(uri)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncOnAppResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SaldoUiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is SaldoUiEvent.LaunchDriveConsent -> {
                    driveResolutionLauncher.launch(event.intentSenderRequest)
                }
                is SaldoUiEvent.ShareCsvFile -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        putExtra(Intent.EXTRA_SUBJECT, event.subject)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Compartir archivo CSV"))
                }
            }
        }
    }

    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact
    var lastHandledAddSignal by remember { mutableIntStateOf(0) }

    LaunchedEffect(openAddTransactionSignal) {
        if (openAddTransactionSignal > lastHandledAddSignal) {
            lastHandledAddSignal = openAddTransactionSignal
            editingTransaction = null
            defaultTransactionType = TransactionType.EXPENSE
            showTransactionSheet = true
        }
    }

    SaldoTheme(darkTheme = isDarkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        SaldoDestinations.forEach { dest ->
                            val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                it.route == dest.route
                            } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == "home" || currentRoute == "loans") {
                    FloatingActionButton(
                        onClick = {
                            if (currentRoute == "loans") {
                                editingLoanItem = null
                                showLoanSheet = true
                            } else {
                                editingTransaction = null
                                defaultTransactionType = TransactionType.EXPENSE
                                showTransactionSheet = true
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("main_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (currentRoute == "loans") "Nuevo préstamo" else "Nuevo movimiento"
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SaldoDestinations.forEach { dest ->
                            val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                it.route == dest.route
                            } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    if (uiState.isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (!uiState.isOnline || uiState.isOfflineLocalMode) {
                        val bannerText = when {
                            uiState.isOfflineLocalMode && uiState.isOnline ->
                                "Modo local activo · Toca Ajustes para iniciar sesión y sincronizar en Firebase"
                            uiState.isOfflineLocalMode ->
                                "Sin conexión · Guardando movimientos localmente en tu dispositivo"
                            uiState.hasPendingCloudSync ->
                                "Sin conexión · Cambios locales pendientes de sincronización"
                            else ->
                                "Sin conexión · Modo offline activo con datos guardados"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_status_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = "Sin conexión",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = bannerText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    uiState.firestoreError?.let { errorMsg ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = "home",
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable("home") {
                                HomeScreen(
                                    uiState = uiState,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkMode = { viewModel.toggleQuickDarkMode(isDarkTheme) },
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onTransactionFilterChange = viewModel::setTransactionFilter,
                                    onCategoryFilterToggle = viewModel::setCategoryFilter,
                                    onAccountFilterToggle = viewModel::setAccountFilter,
                                    onAddAccountClick = {
                                        editingAccount = null
                                        showAccountDialog = true
                                    },
                                    onEditAccountClick = { acc ->
                                        editingAccount = acc
                                        showAccountDialog = true
                                    },
                                    onAddTransactionClick = {
                                        editingTransaction = null
                                        defaultTransactionType = TransactionType.EXPENSE
                                        showTransactionSheet = true
                                    },
                                    onTransferClick = {
                                        editingTransaction = null
                                        defaultTransactionType = TransactionType.TRANSFER
                                        showTransactionSheet = true
                                    },
                                    onEditTransactionClick = { tx ->
                                        editingTransaction = tx
                                        defaultTransactionType = tx.typeEnum
                                        showTransactionSheet = true
                                    },
                                    onClearFilters = viewModel::clearTransactionFilters,
                                    onAccountBadgeClick = {
                                        navController.navigate("settings") {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }

                            composable("budgets") {
                                BudgetsScreen(
                                    uiState = uiState,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkMode = { viewModel.toggleQuickDarkMode(isDarkTheme) },
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onEditBudgetClick = { cat -> editingBudgetCategory = cat },
                                    onNewCategoryClick = {
                                        editingCategory = null
                                        defaultCategoryType = TransactionType.EXPENSE
                                        showCategoryDialog = true
                                    },
                                    onEditCategoryClick = { cat ->
                                        editingCategory = cat
                                        defaultCategoryType = cat.typeEnum
                                        showCategoryDialog = true
                                    }
                                )
                            }

                            composable("reports") {
                                ReportsScreen(
                                    uiState = uiState,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkMode = { viewModel.toggleQuickDarkMode(isDarkTheme) },
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onReportPresetChange = viewModel::setReportPreset,
                                    onCustomDateRangeChange = viewModel::setCustomReportDateRange
                                )
                            }

                            composable("loans") {
                                LoansScreen(
                                    uiState = uiState,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkMode = { viewModel.toggleQuickDarkMode(isDarkTheme) },
                                    onFilterChange = viewModel::setLoanFilter,
                                    onAddLoanClick = {
                                        editingLoanItem = null
                                        showLoanSheet = true
                                    },
                                    onEditLoanClick = { loanItem ->
                                        editingLoanItem = loanItem
                                        showLoanSheet = true
                                    },
                                    onRecordPaymentClick = { loanItem ->
                                        editingPaymentPair = null
                                        payingLoanItem = loanItem
                                    },
                                    onEditPaymentClick = { loanItem, payment ->
                                        payingLoanItem = null
                                        editingPaymentPair = loanItem to payment
                                    },
                                    onToggleSettledClick = viewModel::toggleLoanSettled
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    uiState = uiState,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkMode = { viewModel.toggleQuickDarkMode(isDarkTheme) },
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onCurrencyChange = viewModel::setCurrencySymbol,
                                    onAddAccountClick = {
                                        editingAccount = null
                                        showAccountDialog = true
                                    },
                                    onEditAccountClick = { acc ->
                                        editingAccount = acc
                                        showAccountDialog = true
                                    },
                                    onSignInGoogle = { viewModel.switchGoogleAccount(activity) },
                                    onSignOutGoogle = viewModel::signOutGoogle,
                                    onConnectDrive = {
                                        viewModel.triggerDriveAction(activity, DriveSyncAction.CONNECT_ONLY)
                                    },
                                    onUploadBackupToDrive = {
                                        viewModel.triggerDriveAction(activity, DriveSyncAction.UPLOAD_BACKUP)
                                    },
                                    onRestoreBackupFromDrive = {
                                        viewModel.triggerDriveAction(activity, DriveSyncAction.RESTORE_BACKUP)
                                    },
                                    onDisconnectDrive = viewModel::disconnectGoogleDrive,
                                    onOpenCsvSheet = { showCsvSheet = true },
                                    onAutoSyncToggle = { enabled ->
                                        viewModel.setAutoDriveSyncEnabled(enabled, activity)
                                    },
                                    onSyncNow = { viewModel.syncNow(activity) },
                                    onExportWebHtml = {
                                        createWebHtmlLauncher.launch("nivia_pc_web.html")
                                    },
                                    onUploadWebToDrive = {
                                        viewModel.triggerDriveAction(activity, DriveSyncAction.UPLOAD_WEB_COMPANION)
                                    },
                                    onSavePcWebUrl = viewModel::savePcWebUrl,
                                    onOpenPcWebUrl = { url ->
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            context.startActivity(intent)
                                        }.onFailure {
                                            viewModel.notifyUser("No se encontró un navegador para abrir la URL.")
                                        }
                                    },
                                    onCopyPcWebUrl = { url ->
                                        copyToClipboard(context, "Nivia Web URL", url)
                                        viewModel.notifyUser("URL copiada al portapapeles")
                                    },
                                    onSharePcWebUrl = { url ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Acceso a Nivia Web")
                                            putExtra(Intent.EXTRA_TEXT, "Abre Nivia Web desde tu PC: $url")
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Enviar enlace de Nivia Web a tu PC")
                                        )
                                    },
                                    onCopyWebClientId = {
                                        val clientId = context.getString(R.string.default_web_client_id)
                                        copyToClipboard(context, "Google OAuth Client ID", clientId)
                                        viewModel.notifyUser("Client ID Web copiado al portapapeles")
                                    },
                                    onReminderEnabledChange = viewModel::setMovementReminderEnabled,
                                    onReminderTimeChange = viewModel::setMovementReminderTime,
                                    onReminderSkipIfLoggedTodayChange = viewModel::setReminderSkipIfLoggedToday,
                                    onSendTestReminder = viewModel::sendTestMovementReminder
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showTransactionSheet) {
            TransactionEditorSheet(
                initialTransaction = editingTransaction,
                defaultType = defaultTransactionType,
                accounts = uiState.accounts.map { it.account },
                categories = uiState.categories,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { showTransactionSheet = false },
                onSave = { id, title, amount, type, categoryId, accountId, destinationAccountId, timestamp, notes ->
                    viewModel.saveTransaction(
                        id = id,
                        title = title,
                        amount = amount,
                        type = type,
                        categoryId = categoryId,
                        accountId = accountId,
                        destinationAccountId = destinationAccountId,
                        timestamp = timestamp,
                        notes = notes
                    )
                },
                onDelete = { id -> viewModel.deleteTransaction(id) },
                onRequestNewCategory = { type ->
                    editingCategory = null
                    defaultCategoryType = type
                    showCategoryDialog = true
                },
                onRequestNewAccount = {
                    editingAccount = null
                    showAccountDialog = true
                }
            )
        }

        if (showAccountDialog) {
            AccountEditorDialog(
                initialAccount = editingAccount,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { showAccountDialog = false },
                onSave = { id, name, accountType, initialBalance, colorHex, iconKey ->
                    viewModel.saveAccount(id, name, accountType, initialBalance, colorHex, iconKey)
                },
                onDelete = { acc -> viewModel.deleteAccount(acc) }
            )
        }

        if (showCategoryDialog) {
            CategoryEditorDialog(
                initialCategory = editingCategory,
                defaultType = defaultCategoryType,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { showCategoryDialog = false },
                onSave = { id, name, colorHex, iconKey, type, budget ->
                    viewModel.saveCategory(id, name, colorHex, iconKey, type, budget)
                },
                onDelete = { cat -> viewModel.deleteCategory(cat) }
            )
        }

        editingBudgetCategory?.let { cat ->
            BudgetLimitDialog(
                category = cat,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { editingBudgetCategory = null },
                onEditCategory = {
                    editingCategory = cat
                    defaultCategoryType = cat.typeEnum
                    showCategoryDialog = true
                },
                onSave = { newLimit -> viewModel.updateCategoryBudget(cat, newLimit) }
            )
        }

        if (showLoanSheet) {
            LoanEditorSheet(
                initialLoan = editingLoanItem?.loan,
                initialPaymentsCount = editingLoanItem?.payments?.size ?: 0,
                accounts = uiState.accounts.map { it.account },
                categories = uiState.categories,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { showLoanSheet = false },
                onSave = { id, personName, direction, principal, paid, createdAt, dueDate, accountId, incomeCategoryId, expenseCategoryId, transactionId, recordAccountMovement, notes ->
                    viewModel.saveLoan(
                        id = id,
                        personName = personName,
                        direction = direction,
                        principalAmount = principal,
                        paidAmount = paid,
                        createdAt = createdAt,
                        dueDate = dueDate,
                        accountId = accountId,
                        incomeCategoryId = incomeCategoryId,
                        expenseCategoryId = expenseCategoryId,
                        transactionId = transactionId,
                        recordAccountMovement = recordAccountMovement,
                        notes = notes
                    )
                },
                onDelete = { id -> viewModel.deleteLoan(id) }
            )
        }

        payingLoanItem?.let { item ->
            LoanPaymentDialog(
                loan = item.loan,
                initialPayment = null,
                remainingAmount = item.remainingAmount,
                accounts = uiState.accounts.map { it.account },
                categories = uiState.categories,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { payingLoanItem = null },
                onConfirmPayment = { paymentId, amount, timestamp, accountId, categoryId, note ->
                    viewModel.saveLoanPayment(
                        loan = item.loan,
                        paymentId = paymentId,
                        amount = amount,
                        timestamp = timestamp,
                        accountId = accountId,
                        categoryId = categoryId,
                        note = note
                    )
                }
            )
        }

        editingPaymentPair?.let { (item, payment) ->
            LoanPaymentDialog(
                loan = item.loan,
                initialPayment = payment,
                remainingAmount = item.remainingAmount,
                accounts = uiState.accounts.map { it.account },
                categories = uiState.categories,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { editingPaymentPair = null },
                onConfirmPayment = { paymentId, amount, timestamp, accountId, categoryId, note ->
                    viewModel.saveLoanPayment(
                        loan = item.loan,
                        paymentId = paymentId,
                        amount = amount,
                        timestamp = timestamp,
                        accountId = accountId,
                        categoryId = categoryId,
                        note = note
                    )
                },
                onDeletePayment = { target -> viewModel.deleteLoanPayment(target) }
            )
        }

        if (showCsvSheet) {
            CsvExportSheet(
                onDismiss = { showCsvSheet = false },
                onSaveToDevice = { scope ->
                    pendingSaveCsvScope = scope
                    val suggestedName = "${scope.filePrefix}_${uiState.selectedMonth.year}_${uiState.selectedMonth.month}.csv"
                    createCsvLauncher.launch(suggestedName)
                },
                onShareCsv = { scope ->
                    viewModel.shareCsv(scope)
                },
                onUploadCsvToDrive = { scope ->
                    viewModel.triggerDriveAction(activity, DriveSyncAction.UPLOAD_CSV, scope)
                }
            )
        }

        uiState.driveStatus.conflict?.let { conflict ->
            AlertDialog(
                onDismissRequest = viewModel::dismissDriveConflict,
                title = { Text("Conflicto de sincronización") },
                text = {
                    Text(
                        "Se encontraron cambios más recientes desde ${conflict.remoteDevice} " +
                            "(rev. ${conflict.remoteRevision}) en Google Drive mientras también tienes " +
                            "ediciones locales pendientes en este teléfono. ¿Qué versión deseas conservar?"
                    )
                },
                confirmButton = {
                    TextButton(onClick = viewModel::resolveDriveConflictUseRemote) {
                        Text("Usar versión de Drive")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { viewModel.resolveDriveConflictKeepLocal(activity) }) {
                        Text("Conservar teléfono")
                    }
                }
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}
