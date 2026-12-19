package com.example.finora.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.finora.data.security.BiometricHelper
import com.example.finora.ui.screens.AssetsSavingsScreen
import com.example.finora.ui.screens.DashboardScreen
import com.example.finora.ui.screens.LockScreen
import com.example.finora.ui.screens.MoreSettingsScreen
import com.example.finora.ui.screens.PlanScreen
import com.example.finora.ui.screens.ReportsScreen
import com.example.finora.ui.screens.TransactionsScreen
import com.example.finora.ui.screens.WalletsScreen
import com.example.finora.ui.viewmodel.MainViewModel
import com.example.ui.theme.FinoraTheme

object FinoraRoutes {
    const val DASHBOARD = "dashboard"
    const val TRANSACTIONS = "transactions"
    const val WALLETS = "wallets"
    const val PLAN = "plan"
    const val MORE = "more"
    const val ASSETS_SAVINGS = "assets_savings"
    const val REPORTS = "reports"
}

private data class NavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topLevelItems = listOf(
    NavItem(FinoraRoutes.DASHBOARD, "Beranda", Icons.Filled.Home, Icons.Outlined.Home),
    NavItem(FinoraRoutes.TRANSACTIONS, "Transaksi", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    NavItem(FinoraRoutes.WALLETS, "Dompet", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavItem(FinoraRoutes.PLAN, "Rencana", Icons.Filled.EventNote, Icons.Outlined.EventNote),
    NavItem(FinoraRoutes.MORE, "Lainnya", Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz)
)

@Composable
fun FinoraAppRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedScope by viewModel.selectedScope.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val pendingRestore by viewModel.pendingRestoreSummary.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricAvailable = remember(context) { BiometricHelper.canUseBiometric(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    var pendingQuickTxType by remember { mutableStateOf<String?>(null) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully ignored if denied; app still works 100% offline */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    FinoraTheme(themeMode = state.themeMode) {
        if (isLocked && state.pinConfigured) {
            LockScreen(
                biometricAvailable = biometricAvailable && state.settings.biometricEnabled && activity != null,
                onUnlockWithPin = { viewModel.unlockWithPin(it) },
                onRequestBiometric = {
                    if (activity != null) {
                        BiometricHelper.showPrompt(
                            activity = activity,
                            onSuccess = { viewModel.unlockWithBiometricSuccess() },
                            onError = { viewModel.emitMessage(it) }
                        )
                    }
                }
            )
            return@FinoraTheme
        }

        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination
        val showChrome = currentDestination?.route in topLevelItems.map { it.route }

        fun navigateTop(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showChrome && !useRail) {
                        NavigationBar(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                            topLevelItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTop(item.route) },
                                    icon = {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (showChrome && useRail) {
                        NavigationRail {
                            topLevelItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTop(item.route) },
                                    icon = {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        if (state.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else {
                            NavHost(
                                navController = navController,
                                startDestination = FinoraRoutes.DASHBOARD,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                composable(FinoraRoutes.DASHBOARD) {
                                    DashboardScreen(
                                        state = state,
                                        selectedScope = selectedScope,
                                        onScopeChange = { viewModel.setScopeFilter(it) },
                                        onToggleHideBalances = { viewModel.toggleHideBalances() },
                                        onQuickAddTx = { txType ->
                                            if (state.activeWallets.isEmpty()) {
                                                viewModel.emitMessage("Tambahkan dompet terlebih dahulu")
                                                navigateTop(FinoraRoutes.WALLETS)
                                            } else {
                                                pendingQuickTxType = txType
                                                navigateTop(FinoraRoutes.TRANSACTIONS)
                                            }
                                        },
                                        onOpenWallets = { navigateTop(FinoraRoutes.WALLETS) },
                                        onOpenTransactions = { navigateTop(FinoraRoutes.TRANSACTIONS) },
                                        onOpenPlan = { navigateTop(FinoraRoutes.PLAN) },
                                        onOpenReports = { navController.navigate(FinoraRoutes.REPORTS) },
                                        onOpenAssetsSavings = { navController.navigate(FinoraRoutes.ASSETS_SAVINGS) }
                                    )
                                }
                                composable(FinoraRoutes.TRANSACTIONS) {
                                    TransactionsScreen(
                                        state = state,
                                        selectedScope = selectedScope,
                                        initialAddType = pendingQuickTxType,
                                        onConsumeInitialAddType = { pendingQuickTxType = null },
                                        mediaStorage = viewModel.mediaStorage,
                                        onScopeChange = { viewModel.setScopeFilter(it) },
                                        onSaveTransaction = { tx, oldPath -> viewModel.saveTransaction(tx, oldPath) },
                                        onDeleteTransaction = { viewModel.deleteTransaction(it) },
                                        onShowMessage = { viewModel.emitMessage(it) }
                                    )
                                }
                                composable(FinoraRoutes.WALLETS) {
                                    WalletsScreen(
                                        state = state,
                                        onSaveWallet = { viewModel.saveWallet(it) },
                                        onArchiveWallet = { id, arch -> viewModel.archiveWallet(id, arch) },
                                        onAdjustBalance = { id, target, reason -> viewModel.adjustWalletBalance(id, target, reason) }
                                    )
                                }
                                composable(FinoraRoutes.PLAN) {
                                    PlanScreen(
                                        state = state,
                                        onAddDebt = { d, rec -> viewModel.addDebt(d, rec) },
                                        onRecordDebtPayment = { id, w, p, i, t, n -> viewModel.recordDebtPayment(id, w, p, i, t, n) },
                                        onDeleteDebt = { viewModel.deleteDebt(it) },
                                        onSaveBudget = { viewModel.saveBudget(it) },
                                        onDeleteBudget = { viewModel.deleteBudget(it) },
                                        onCopyPrevBudgets = { viewModel.copyPreviousMonthBudgets(it) },
                                        onSaveRecurring = { viewModel.saveRecurring(it) },
                                        onToggleRecurring = { id, act -> viewModel.toggleRecurringActive(id, act) },
                                        onDeleteRecurring = { viewModel.deleteRecurring(it) },
                                        onRunRecurringNow = { viewModel.runRecurringNow() },
                                        onShowMessage = { viewModel.emitMessage(it) }
                                    )
                                }
                                composable(FinoraRoutes.MORE) {
                                    MoreSettingsScreen(
                                        state = state,
                                        biometricAvailable = biometricAvailable,
                                        pendingRestore = pendingRestore,
                                        onOpenAssetsSavings = { navController.navigate(FinoraRoutes.ASSETS_SAVINGS) },
                                        onOpenReports = { navController.navigate(FinoraRoutes.REPORTS) },
                                        onThemeChange = { viewModel.setThemeMode(it) },
                                        onSetPin = { viewModel.setOrChangePin(it) },
                                        onDisablePin = { pin, cb -> viewModel.disablePin(pin, cb) },
                                        onToggleBiometric = { viewModel.setBiometricEnabled(it) },
                                        onSetAutoLock = { viewModel.setAutoLockSeconds(it) },
                                        onAddCategory = { viewModel.addCategory(it) },
                                        onCreateBackupBytes = { pw, cb -> viewModel.createBackupBytes(pw, cb) },
                                        onInspectBackupBytes = { bytes, pw, needPw -> viewModel.inspectBackupBytes(bytes, pw, needPw) },
                                        onConfirmRestore = { pw -> viewModel.confirmRestore(pw) },
                                        onCancelRestore = { viewModel.clearPendingRestore() },
                                        onCreateXlsxBytes = { cb -> viewModel.createXlsxBytes(cb) },
                                        onShowMessage = { viewModel.emitMessage(it) }
                                    )
                                }
                                composable(FinoraRoutes.ASSETS_SAVINGS) {
                                    AssetsSavingsScreen(
                                        state = state,
                                        mediaStorage = viewModel.mediaStorage,
                                        onBack = { navController.popBackStack() },
                                        onSaveAsset = { a, rec, old -> viewModel.saveAsset(a, rec, old) },
                                        onRevalueAsset = { id, v, n -> viewModel.revalueAsset(id, v, n) },
                                        onArchiveAsset = { id, arch -> viewModel.archiveAsset(id, arch) },
                                        onSaveGoal = { viewModel.saveSavingsGoal(it) },
                                        onDeleteGoal = { viewModel.deleteSavingsGoal(it) },
                                        onSavingsContribute = { g, w, d, a, n -> viewModel.recordSavingsContribution(g, w, d, a, n) },
                                        onShowMessage = { viewModel.emitMessage(it) }
                                    )
                                }
                                composable(FinoraRoutes.REPORTS) {
                                    ReportsScreen(
                                        state = state,
                                        mediaStorage = viewModel.mediaStorage,
                                        onBack = { navController.popBackStack() },
                                        onExportPdf = { title, period, sum, txList, cb ->
                                            viewModel.createPdfReportFile(title, period, sum, txList, cb)
                                        },
                                        onCreateXlsxBytes = { cb -> viewModel.createXlsxBytes(cb) },
                                        onShowMessage = { viewModel.emitMessage(it) }
                                    )
                                }
                            }
                        }

                        if (isBusy) {
                            LinearProgressIndicator(modifier = Modifier.align(Alignment.TopCenter))
                        }
                    }
                }
            }
        }
    }
}
