package com.example.finora.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.finora.data.backup.BackupManager
import com.example.finora.data.backup.BackupSummary
import com.example.finora.data.export.ExcelXlsxExporter
import com.example.finora.data.export.PdfReportGenerator
import com.example.finora.data.local.AppSettingsEntity
import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.AssetValueHistoryEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtPaymentEntity
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.RecurringExecutionLogEntity
import com.example.finora.data.local.RecurringTransactionEntity
import com.example.finora.data.local.SavingsContributionEntity
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.repository.BudgetProgress
import com.example.finora.data.repository.DebtProgress
import com.example.finora.data.repository.FinanceCalculator
import com.example.finora.data.repository.FinoraRepository
import com.example.finora.data.repository.NetWorthSummary
import com.example.finora.data.repository.PeriodSummary
import com.example.finora.data.repository.SavingsProgress
import com.example.finora.data.security.SecurityManager
import com.example.finora.data.storage.MediaStorageHelper
import com.example.finora.di.AppContainer
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.time.ZoneId

data class FinoraUiState(
    val isLoading: Boolean = true,
    val wallets: List<WalletEntity> = emptyList(),
    val walletBalances: Map<Long, Long> = emptyMap(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val debtPayments: List<DebtPaymentEntity> = emptyList(),
    val debtProgressList: List<DebtProgress> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val budgetProgressList: List<BudgetProgress> = emptyList(),
    val recurringSchedules: List<RecurringTransactionEntity> = emptyList(),
    val recurringLogs: List<RecurringExecutionLogEntity> = emptyList(),
    val assets: List<AssetEntity> = emptyList(),
    val assetHistory: List<AssetValueHistoryEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val savingsContributions: List<SavingsContributionEntity> = emptyList(),
    val savingsProgressList: List<SavingsProgress> = emptyList(),
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val netWorth: NetWorthSummary = NetWorthSummary(0, 0, 0, 0, 0, 0),
    val currentMonthSummary: PeriodSummary = PeriodSummary(0, 0, 0, 0, 0)
) {
    val activeWallets: List<WalletEntity> get() = wallets.filter { !it.isArchived }
    val archivedWallets: List<WalletEntity> get() = wallets.filter { it.isArchived }
    val themeMode: ThemeMode
        get() = when (settings.themeMode) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    val pinConfigured: Boolean get() = !settings.pinHash.isNullOrBlank() && !settings.pinSalt.isNullOrBlank()
}

private data class CoreDataBundle(
    val wallets: List<WalletEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val settings: AppSettingsEntity
)

private data class PlanDataBundle(
    val debts: List<DebtEntity>,
    val debtPayments: List<DebtPaymentEntity>,
    val budgets: List<BudgetEntity>,
    val recurring: List<RecurringTransactionEntity>,
    val recurringLogs: List<RecurringExecutionLogEntity>
)

private data class WealthDataBundle(
    val assets: List<AssetEntity>,
    val assetHistory: List<AssetValueHistoryEntity>,
    val goals: List<SavingsGoalEntity>,
    val contributions: List<SavingsContributionEntity>
)

class MainViewModel(
    private val repository: FinoraRepository,
    val mediaStorage: MediaStorageHelper,
    val securityManager: SecurityManager,
    private val backupManager: BackupManager
) : ViewModel() {

    private val _selectedScope = MutableStateFlow(FinanceScope.COMBINED)
    val selectedScope: StateFlow<String> = _selectedScope.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _pendingRestoreSummary = MutableStateFlow<Pair<ByteArray, BackupSummary>?>(null)
    val pendingRestoreSummary: StateFlow<Pair<ByteArray, BackupSummary>?> = _pendingRestoreSummary.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var initialLockChecked = false

    private val coreFlow = combine(
        repository.wallets,
        repository.categories,
        repository.transactions,
        repository.settings
    ) { wallets, categories, txns, settings ->
        CoreDataBundle(wallets, categories, txns, settings)
    }

    private val planFlow = combine(
        repository.debts,
        repository.debtPayments,
        repository.budgets,
        repository.recurringSchedules,
        repository.recurringLogs
    ) { debts, debtPayments, budgets, recurring, logs ->
        PlanDataBundle(debts, debtPayments, budgets, recurring, logs)
    }

    private val wealthFlow = combine(
        repository.assets,
        repository.assetHistory,
        repository.savingsGoals,
        repository.savingsContributions
    ) { assets, assetHistory, goals, contributions ->
        WealthDataBundle(assets, assetHistory, goals, contributions)
    }

    val uiState: StateFlow<FinoraUiState> = combine(
        coreFlow,
        planFlow,
        wealthFlow,
        _selectedScope
    ) { core, plan, wealth, scope ->
        val balances = FinanceCalculator.calculateAllWalletBalances(core.wallets, core.transactions)
        val ym = YearMonth.now()
        val zone = ZoneId.systemDefault()
        val monthStart = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val monthEnd = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

        val summary = FinanceCalculator.calculatePeriodSummary(core.transactions, scope, monthStart, monthEnd)
        val debtProgress = plan.debts.map { FinanceCalculator.calculateDebtProgress(it, plan.debtPayments) }
        val budgetProgress = plan.budgets.map { FinanceCalculator.calculateBudgetProgress(it, core.transactions, zone) }
        val savingsProgress = wealth.goals.map { FinanceCalculator.calculateSavingsProgress(it, wealth.contributions) }
        val netWorth = FinanceCalculator.calculateNetWorth(
            walletBalances = balances,
            assets = wealth.assets,
            savingsGoals = wealth.goals,
            savingsContributions = wealth.contributions,
            debts = plan.debts,
            debtPayments = plan.debtPayments
        )

        FinoraUiState(
            isLoading = false,
            wallets = core.wallets,
            walletBalances = balances,
            categories = core.categories,
            transactions = core.transactions,
            debts = plan.debts,
            debtPayments = plan.debtPayments,
            debtProgressList = debtProgress,
            budgets = plan.budgets,
            budgetProgressList = budgetProgress,
            recurringSchedules = plan.recurring,
            recurringLogs = plan.recurringLogs,
            assets = wealth.assets,
            assetHistory = wealth.assetHistory,
            savingsGoals = wealth.goals,
            savingsContributions = wealth.contributions,
            savingsProgressList = savingsProgress,
            settings = core.settings,
            netWorth = netWorth,
            currentMonthSummary = summary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FinoraUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
            val s = repository.getSettingsNow()
            _selectedScope.value = s.defaultScope
            if (!initialLockChecked) {
                initialLockChecked = true
                if (!s.pinHash.isNullOrBlank()) {
                    _isLocked.value = true
                }
            }
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun setScopeFilter(scope: String) {
        _selectedScope.value = scope
    }

    // ==================== SECURITY & LOCK ====================

    fun onAppBackgrounded() {
        viewModelScope.launch {
            val s = repository.getSettingsNow()
            if (!s.pinHash.isNullOrBlank()) {
                repository.updateSettings { it.copy(lastBackgroundAt = System.currentTimeMillis()) }
            }
        }
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            val s = repository.getSettingsNow()
            val pinSet = !s.pinHash.isNullOrBlank() && !s.pinSalt.isNullOrBlank()
            if (securityManager.shouldAutoLock(pinSet, s.autoLockSeconds, s.lastBackgroundAt)) {
                _isLocked.value = true
            }
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val s = uiState.value.settings
        val ok = securityManager.verifyPin(pin, s.pinHash, s.pinSalt)
        if (ok) _isLocked.value = false
        return ok
    }

    fun unlockWithBiometricSuccess() {
        _isLocked.value = false
    }

    fun setOrChangePin(newPin: String) {
        runSafe("PIN berhasil disimpan") {
            require(newPin.length in 4..6 && newPin.all { it.isDigit() }) { "PIN harus 4–6 angka" }
            val (hash, salt) = securityManager.hashPin(newPin)
            repository.updateSettings { it.copy(pinHash = hash, pinSalt = salt, lastBackgroundAt = System.currentTimeMillis()) }
        }
    }

    fun disablePin(currentPin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val s = repository.getSettingsNow()
            if (!securityManager.verifyPin(currentPin, s.pinHash, s.pinSalt)) {
                emitMessage("PIN saat ini salah")
                onResult(false)
                return@launch
            }
            repository.updateSettings { it.copy(pinHash = null, pinSalt = null, biometricEnabled = false) }
            _isLocked.value = false
            emitMessage("PIN aplikasi dinonaktifkan")
            onResult(true)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        runSafe(if (enabled) "Biometrik diaktifkan" else "Biometrik dinonaktifkan") {
            repository.updateSettings { it.copy(biometricEnabled = enabled) }
        }
    }

    fun setAutoLockSeconds(seconds: Int) {
        runSafe("Auto-lock diperbarui") {
            repository.updateSettings { it.copy(autoLockSeconds = seconds) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = mode.name) }
        }
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(hideBalances = !it.hideBalances) }
        }
    }

    // ==================== WALLETS ====================

    fun saveWallet(wallet: WalletEntity) {
        runSafe(if (wallet.id == 0L) "Dompet ditambahkan" else "Dompet diperbarui") {
            if (wallet.id == 0L) repository.addWallet(wallet) else repository.updateWallet(wallet)
        }
    }

    fun archiveWallet(walletId: Long, archived: Boolean) {
        runSafe(if (archived) "Dompet diarsipkan (riwayat tetap aman)" else "Dompet diaktifkan kembali") {
            repository.setWalletArchived(walletId, archived)
        }
    }

    fun adjustWalletBalance(walletId: Long, targetBalance: Long, reason: String) {
        runSafe("Penyesuaian saldo tercatat") {
            repository.adjustWalletBalance(walletId, targetBalance, reason)
        }
    }

    // ==================== CATEGORIES ====================

    fun addCategory(category: CategoryEntity) {
        runSafe("Kategori ditambahkan") {
            repository.addCategory(category)
        }
    }

    fun archiveCategory(id: Long) {
        runSafe("Kategori diarsipkan") {
            repository.archiveCategory(id)
        }
    }

    // ==================== TRANSACTIONS ====================

    fun saveTransaction(tx: TransactionEntity, oldAttachmentPath: String? = null) {
        runSafe(if (tx.id == 0L) "Transaksi tersimpan" else "Transaksi diperbarui") {
            if (tx.id == 0L) repository.addTransaction(tx)
            else repository.updateTransaction(tx, oldAttachmentPath)
        }
    }

    fun deleteTransaction(txId: Long) {
        runSafe("Transaksi dihapus & saldo diperbarui") {
            repository.deleteTransaction(txId)
        }
    }

    // ==================== DEBTS & RECEIVABLES ====================

    fun addDebt(debt: DebtEntity, recordCashMovement: Boolean) {
        runSafe("Catatan berhasil disimpan") {
            repository.addDebt(debt, recordCashMovement)
        }
    }

    fun recordDebtPayment(
        debtId: Long,
        walletId: Long,
        principalPaid: Long,
        interestOrFeePaid: Long,
        paidAt: Long,
        note: String
    ) {
        runSafe("Pembayaran berhasil dicatat") {
            repository.recordDebtPayment(debtId, walletId, principalPaid, interestOrFeePaid, paidAt, note)
        }
    }

    fun deleteDebt(debtId: Long) {
        runSafe("Catatan dihapus") {
            repository.deleteDebt(debtId)
        }
    }

    // ==================== BUDGETS ====================

    fun saveBudget(budget: BudgetEntity) {
        runSafe("Anggaran disimpan") {
            repository.upsertBudget(budget)
        }
    }

    fun deleteBudget(budgetId: Long) {
        runSafe("Anggaran dihapus") {
            repository.deleteBudget(budgetId)
        }
    }

    fun copyPreviousMonthBudgets(targetYearMonth: String) {
        viewModelScope.launch {
            runCatching { repository.copyPreviousMonthBudgets(targetYearMonth) }
                .onSuccess { count ->
                    emitMessage(
                        if (count > 0) "$count anggaran disalin dari bulan sebelumnya"
                        else "Tidak ada anggaran baru untuk disalin"
                    )
                }
                .onFailure { emitMessage(it.message ?: "Gagal menyalin anggaran") }
        }
    }

    // ==================== RECURRING ====================

    fun saveRecurring(schedule: RecurringTransactionEntity) {
        runSafe("Jadwal berulang disimpan") {
            repository.upsertRecurring(schedule)
        }
    }

    fun toggleRecurringActive(id: Long, active: Boolean) {
        runSafe(if (active) "Jadwal diaktifkan" else "Jadwal dinonaktifkan") {
            repository.setRecurringActive(id, active)
        }
    }

    fun deleteRecurring(id: Long) {
        runSafe("Jadwal berulang dihapus") {
            repository.deleteRecurring(id)
        }
    }

    fun runRecurringNow() {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { repository.processDueRecurringTransactions() }
                .onSuccess { count ->
                    emitMessage(
                        if (count > 0) "$count transaksi berulang diproses"
                        else "Belum ada jadwal yang jatuh tempo"
                    )
                }
                .onFailure { emitMessage(it.message ?: "Gagal memproses jadwal") }
            _isBusy.value = false
        }
    }

    // ==================== ASSETS & SAVINGS ====================

    fun saveAsset(asset: AssetEntity, recordPurchaseTx: Boolean, oldPhotoPath: String? = null) {
        runSafe(if (asset.id == 0L) "Aset ditambahkan" else "Aset diperbarui") {
            if (asset.id == 0L) repository.addAsset(asset, recordPurchaseTx)
            else repository.updateAsset(asset, oldPhotoPath)
        }
    }

    fun revalueAsset(assetId: Long, newValue: Long, note: String) {
        runSafe("Nilai aset diperbarui") {
            repository.recordAssetRevaluation(assetId, newValue, note)
        }
    }

    fun archiveAsset(assetId: Long, archived: Boolean) {
        runSafe(if (archived) "Aset diarsipkan" else "Aset diaktifkan kembali") {
            repository.archiveAsset(assetId, archived)
        }
    }

    fun saveSavingsGoal(goal: SavingsGoalEntity) {
        runSafe(if (goal.id == 0L) "Target tabungan dibuat" else "Target tabungan diperbarui") {
            if (goal.id == 0L) repository.addSavingsGoal(goal)
            else repository.updateSavingsGoal(goal)
        }
    }

    fun deleteSavingsGoal(goalId: Long) {
        runSafe("Target tabungan dihapus") {
            repository.deleteSavingsGoal(goalId)
        }
    }

    fun recordSavingsContribution(
        goalId: Long,
        walletId: Long?,
        direction: String,
        amount: Long,
        note: String
    ) {
        runSafe("Mutasi tabungan berhasil") {
            repository.recordSavingsContribution(goalId, walletId, direction, amount, note)
        }
    }

    // ==================== EXPORT PDF & XLSX ====================

    fun createPdfReportFile(
        reportTitle: String,
        periodLabel: String,
        summary: PeriodSummary,
        transactions: List<TransactionEntity>,
        onReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val state = uiState.value
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = PdfReportGenerator.generateReportPdf(
                        reportTitle = reportTitle,
                        periodLabel = periodLabel,
                        summary = summary,
                        netWorth = state.netWorth,
                        transactions = transactions,
                        wallets = state.wallets,
                        categories = state.categories
                    )
                    val safeName = "FINORA_${System.currentTimeMillis()}.pdf"
                    val file = File(mediaStorage.exportsCacheDir(), safeName)
                    file.writeBytes(bytes)
                    file
                }
            }
            _isBusy.value = false
            result.onSuccess { onReady(it) }
                .onFailure { emitMessage("Gagal membuat PDF: ${it.message}") }
        }
    }

    fun createXlsxBytes(onReady: (ByteArray) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val state = uiState.value
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    ExcelXlsxExporter.exportToBytes(
                        wallets = state.wallets,
                        categories = state.categories,
                        transactions = state.transactions,
                        debts = state.debts,
                        debtPayments = state.debtPayments,
                        budgets = state.budgets,
                        assets = state.assets,
                        savingsGoals = state.savingsGoals,
                        savingsContributions = state.savingsContributions
                    )
                }
            }
            _isBusy.value = false
            res.onSuccess(onReady)
                .onFailure { emitMessage("Gagal membuat XLSX: ${it.message}") }
        }
    }

    fun createBackupBytes(password: String?, onReady: (ByteArray) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                runCatching { backupManager.createBackupArchive(password?.takeIf { it.isNotBlank() }) }
            }
            _isBusy.value = false
            res.onSuccess(onReady)
                .onFailure { emitMessage("Gagal membuat backup: ${it.message}") }
        }
    }

    fun inspectBackupBytes(bytes: ByteArray, password: String?, onNeedPassword: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            if (com.example.finora.data.backup.BackupCrypto.isEncrypted(bytes) && password.isNullOrBlank()) {
                _isBusy.value = false
                onNeedPassword()
                return@launch
            }
            val res = withContext(Dispatchers.IO) {
                runCatching { backupManager.inspectBackup(bytes, password) }
            }
            _isBusy.value = false
            res.onSuccess { summary ->
                _pendingRestoreSummary.value = bytes to summary
            }.onFailure {
                emitMessage(it.message ?: "File backup tidak valid")
            }
        }
    }

    fun clearPendingRestore() {
        _pendingRestoreSummary.value = null
    }

    fun confirmRestore(password: String?) {
        val pending = _pendingRestoreSummary.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                runCatching { backupManager.restoreBackup(pending.first, password) }
            }
            _isBusy.value = false
            _pendingRestoreSummary.value = null
            res.onSuccess { summary ->
                emitMessage("Restore berhasil (${summary.walletCount} dompet, ${summary.transactionCount} transaksi)")
            }.onFailure {
                emitMessage("Restore gagal: ${it.message}")
            }
        }
    }

    private fun runSafe(successMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { emitMessage(successMessage) }
                .onFailure { emitMessage(it.message ?: "Terjadi kesalahan") }
        }
    }
}

class FinoraViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(
                repository = container.repository,
                mediaStorage = container.mediaStorage,
                securityManager = container.securityManager,
                backupManager = container.backupManager
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
