package com.example.finora

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.finora.data.backup.BackupCrypto
import com.example.finora.data.backup.BackupManager
import com.example.finora.data.export.ExcelXlsxExporter
import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.CategoryKind
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.local.RecurrenceFrequency
import com.example.finora.data.local.RecurringTransactionEntity
import com.example.finora.data.local.SavingsDirection
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.local.WalletType
import com.example.finora.data.repository.BudgetAlertLevel
import com.example.finora.data.repository.FinanceCalculator
import com.example.finora.data.repository.FinoraRepository
import com.example.finora.data.security.SecurityManager
import com.example.finora.data.storage.MediaStorageHelper
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.time.YearMonth
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinoraFinanceTest {

    private lateinit var context: Context
    private lateinit var db: FinoraDatabase
    private lateinit var mediaStorage: MediaStorageHelper
    private lateinit var repo: FinoraRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mediaStorage = MediaStorageHelper(context)
        repo = FinoraRepository(db, mediaStorage)
        backupManager = BackupManager(db, mediaStorage)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ==================== TAHAP 2: WALLET & DAO ====================

    @Test
    fun `wallet balance calculation and archive preserve history`() = runTest {
        val walletId = repo.addWallet(
            WalletEntity(name = "BCA", type = WalletType.BANK, initialBalance = 1_000_000L, colorHex = 0xFF0284C7, iconKey = "bank")
        )
        repo.addTransaction(
            TransactionEntity(
                type = TransactionType.INCOME, scope = FinanceScope.PERSONAL,
                amount = 500_000L, walletId = walletId, title = "Gaji Tambahan", occurredAt = 1000L
            )
        )
        repo.setWalletArchived(walletId, true)

        val wallet = db.walletDao().getById(walletId)!!
        assertTrue(wallet.isArchived)
        val txs = db.transactionDao().getAllNow()
        assertEquals(1, txs.size)
        assertEquals(1_500_000L, FinanceCalculator.calculateWalletBalance(wallet, txs))

        // Adjustment with mandatory reason
        repo.adjustWalletBalance(walletId, 1_450_000L, "Biaya admin bank")
        val updatedTxs = db.transactionDao().getAllNow()
        assertEquals(1_450_000L, FinanceCalculator.calculateWalletBalance(wallet, updatedTxs))
    }

    // ==================== TAHAP 3: TRANSACTIONS, TRANSFER, EDIT, DELETE, ATTACHMENT ====================

    @Test
    fun `income expense transfer edit delete and orphan attachment cleanup`() = runTest {
        val w1 = repo.addWallet(WalletEntity(name = "Tunai", type = WalletType.CASH, initialBalance = 500_000L, colorHex = 0xFF10B981, iconKey = "cash"))
        val w2 = repo.addWallet(WalletEntity(name = "Kas Usaha", type = WalletType.BUSINESS_CASH, initialBalance = 200_000L, colorHex = 0xFFD97706, iconKey = "cash"))

        val fakeReceipt = File(mediaStorage.receiptsDir(), "test_receipt.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val incId = repo.addTransaction(
            TransactionEntity(type = TransactionType.INCOME, scope = FinanceScope.BUSINESS, amount = 300_000L, walletId = w2, title = "Penjualan", occurredAt = 1000L)
        )
        val expId = repo.addTransaction(
            TransactionEntity(
                type = TransactionType.EXPENSE, scope = FinanceScope.PERSONAL,
                amount = 100_000L, walletId = w1, title = "Makan Siang", occurredAt = 2000L,
                attachmentPath = fakeReceipt.absolutePath
            )
        )
        // Atomic transfer — NOT income or expense!
        repo.addTransaction(
            TransactionEntity(
                type = TransactionType.TRANSFER, scope = FinanceScope.COMBINED,
                amount = 150_000L, walletId = w1, destinationWalletId = w2, title = "Setor Modal", occurredAt = 3000L
            )
        )

        var balances = FinanceCalculator.calculateAllWalletBalances(db.walletDao().getAllNow(), db.transactionDao().getAllNow())
        assertEquals(250_000L, balances[w1]) // 500k - 100k - 150k
        assertEquals(650_000L, balances[w2]) // 200k + 300k + 150k

        // Verify Transfer excluded from P&L
        val summary = FinanceCalculator.calculatePeriodSummary(db.transactionDao().getAllNow())
        assertEquals(300_000L, summary.totalIncome)
        assertEquals(100_000L, summary.totalExpense)
        assertEquals(200_000L, summary.netCashFlow)
        assertEquals(150_000L, summary.totalTransfer)

        // Edit income
        val oldInc = db.transactionDao().getById(incId)!!
        repo.updateTransaction(oldInc.copy(amount = 400_000L))
        balances = FinanceCalculator.calculateAllWalletBalances(db.walletDao().getAllNow(), db.transactionDao().getAllNow())
        assertEquals(750_000L, balances[w2])

        // Delete expense with attachment -> orphan file removed & wallet refunded
        repo.deleteTransaction(expId)
        assertFalse(fakeReceipt.exists())
        balances = FinanceCalculator.calculateAllWalletBalances(db.walletDao().getAllNow(), db.transactionDao().getAllNow())
        assertEquals(350_000L, balances[w1])
    }

    // ==================== TAHAP 4: DEBT & RECEIVABLE ====================

    @Test
    fun `partial and full debt payment separates principal from interest`() = runTest {
        val w = repo.addWallet(WalletEntity(name = "Bank", type = WalletType.BANK, initialBalance = 1_000_000L, colorHex = 0xFF0284C7, iconKey = "bank"))
        val debtId = repo.addDebt(
            DebtEntity(
                kind = DebtKind.DEBT, scope = FinanceScope.BUSINESS,
                counterpartyName = "Supplier A", principalAmount = 1_000_000L,
                startDate = 1000L, dueDate = 999999L, walletId = w
            ),
            recordCashMovement = true
        )

        // Cash increases by 1M (now 2M), operational income remains 0!
        var summary = FinanceCalculator.calculatePeriodSummary(db.transactionDao().getAllNow())
        assertEquals(0L, summary.totalIncome)
        var bal = FinanceCalculator.calculateWalletBalance(db.walletDao().getById(w)!!, db.transactionDao().getAllNow())
        assertEquals(2_000_000L, bal)

        // Partial payment: 400k principal + 25k interest
        repo.recordDebtPayment(debtId, w, principalPaid = 400_000L, interestOrFeePaid = 25_000L)
        var progress = FinanceCalculator.calculateDebtProgress(db.debtDao().getById(debtId)!!, db.debtPaymentDao().getAllNow())
        assertEquals(600_000L, progress.remainingPrincipal)
        assertEquals(25_000L, progress.interestPaid)
        assertEquals(DebtStatus.PARTIAL, progress.status)

        // Verify principal is NOT operational expense; ONLY interest 25k is!
        summary = FinanceCalculator.calculatePeriodSummary(db.transactionDao().getAllNow())
        assertEquals(25_000L, summary.totalExpense)

        // Full payoff: remaining 600k principal
        repo.recordDebtPayment(debtId, w, principalPaid = 600_000L, interestOrFeePaid = 0L)
        progress = FinanceCalculator.calculateDebtProgress(db.debtDao().getById(debtId)!!, db.debtPaymentDao().getAllNow())
        assertEquals(0L, progress.remainingPrincipal)
        assertEquals(DebtStatus.PAID, progress.status)

        bal = FinanceCalculator.calculateWalletBalance(db.walletDao().getById(w)!!, db.transactionDao().getAllNow())
        assertEquals(975_000L, bal) // 2M - 400k - 25k - 600k
    }

    // ==================== TAHAP 5: BUDGETS & RECURRING IDEMPOTENCY ====================

    @Test
    fun `budget alert levels and recurring duplicate prevention`() = runTest {
        val catId = repo.addCategory(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        val w = repo.addWallet(WalletEntity(name = "Tunai", type = WalletType.CASH, initialBalance = 5_000_000L, colorHex = 0xFF10B981, iconKey = "cash"))
        val ym = YearMonth.now().toString()
        val prevYm = FinanceCalculator.previousYearMonth(ym)

        repo.upsertBudget(BudgetEntity(yearMonth = prevYm, scope = FinanceScope.PERSONAL, categoryId = catId, limitAmount = 1_000_000L))
        val copied = repo.copyPreviousMonthBudgets(ym)
        assertEquals(1, copied)

        val now = System.currentTimeMillis()
        repo.addTransaction(TransactionEntity(type = TransactionType.EXPENSE, scope = FinanceScope.PERSONAL, amount = 850_000L, walletId = w, categoryId = catId, title = "Makan", occurredAt = now))
        val budget = db.budgetDao().getByMonth(ym).first()
        var bp = FinanceCalculator.calculateBudgetProgress(budget, db.transactionDao().getAllNow())
        assertEquals(85, bp.usagePercent)
        assertEquals(BudgetAlertLevel.WARNING_80, bp.alertLevel)

        repo.addTransaction(TransactionEntity(type = TransactionType.EXPENSE, scope = FinanceScope.PERSONAL, amount = 100_000L, walletId = w, categoryId = catId, title = "Makan 2", occurredAt = now))
        bp = FinanceCalculator.calculateBudgetProgress(budget, db.transactionDao().getAllNow())
        assertEquals(BudgetAlertLevel.CRITICAL_90, bp.alertLevel)

        // Recurring idempotency test: running twice MUST create only 1 transaction!
        repo.upsertRecurring(
            RecurringTransactionEntity(
                title = "Internet", type = TransactionType.EXPENSE, scope = FinanceScope.PERSONAL,
                amount = 300_000L, walletId = w, frequency = RecurrenceFrequency.MONTHLY,
                startDate = now, nextDueDate = now, isActive = true
            )
        )
        val firstRun = repo.processDueRecurringTransactions(now)
        val secondRun = repo.processDueRecurringTransactions(now)
        assertEquals(1, firstRun)
        assertEquals(0, secondRun)
        assertEquals(1, db.recurringDao().getAllLogsNow().size)
    }

    // ==================== TAHAP 6: ASSETS, SAVINGS & NET WORTH (NO DOUBLE COUNTING) ====================

    @Test
    fun `asset purchase and savings deposit do not double count net worth`() = runTest {
        val w = repo.addWallet(WalletEntity(name = "Bank", type = WalletType.BANK, initialBalance = 10_000_000L, colorHex = 0xFF10B981, iconKey = "bank"))

        // Buy asset 3M from wallet -> cash becomes 7M, asset = 3M -> Net Worth stays 10M!
        val assetId = repo.addAsset(
            AssetEntity(
                name = "Laptop Usaha", category = "Peralatan", scope = FinanceScope.BUSINESS,
                purchasePrice = 3_000_000L, purchaseDate = 1000L, currentValue = 3_000_000L,
                purchaseWalletId = w
            ),
            recordPurchaseTransaction = true
        )

        // Create savings goal and deposit 2M from wallet -> cash becomes 5M, savings = 2M -> Net Worth stays 10M!
        val goalId = repo.addSavingsGoal(SavingsGoalEntity(name = "Dana Darurat", targetAmount = 4_000_000L))
        repo.recordSavingsContribution(goalId, w, SavingsDirection.DEPOSIT, 2_000_000L, "Setoran awal")

        val balances = FinanceCalculator.calculateAllWalletBalances(db.walletDao().getAllNow(), db.transactionDao().getAllNow())
        assertEquals(5_000_000L, balances[w])

        val sp = FinanceCalculator.calculateSavingsProgress(db.savingsDao().getGoalById(goalId)!!, db.savingsDao().getAllContributionsNow())
        assertEquals(50, sp.progressPercent)
        assertFalse(sp.isReached)

        val nw = FinanceCalculator.calculateNetWorth(
            balances, db.assetDao().getAllNow(), db.savingsDao().getAllGoalsNow(),
            db.savingsDao().getAllContributionsNow(), db.debtDao().getAllNow(), db.debtPaymentDao().getAllNow()
        )
        assertEquals(10_000_000L, nw.netWorth) // ZERO double counting!

        // Operational expense must still be 0!
        val summary = FinanceCalculator.calculatePeriodSummary(db.transactionDao().getAllNow())
        assertEquals(0L, summary.totalExpense)

        // Revalue asset to 3.5M -> Net Worth becomes 10.5M
        repo.recordAssetRevaluation(assetId, 3_500_000L, "Apresiasi")
        val nw2 = FinanceCalculator.calculateNetWorth(
            balances, db.assetDao().getAllNow(), db.savingsDao().getAllGoalsNow(),
            db.savingsDao().getAllContributionsNow(), db.debtDao().getAllNow(), db.debtPaymentDao().getAllNow()
        )
        assertEquals(10_500_000L, nw2.netWorth)
    }

    // ==================== TAHAP 8 & 9: BACKUP ENCRYPTION, RESTORE, XLSX & PIN ====================

    @Test
    fun `encrypted backup restore integrity xlsx 10 sheets and pin hash verification`() = runTest {
        val w = repo.addWallet(WalletEntity(name = "Utama", type = WalletType.BANK, initialBalance = 750_000L, colorHex = 0xFF0F766E, iconKey = "bank"))
        repo.addTransaction(TransactionEntity(type = TransactionType.INCOME, scope = FinanceScope.PERSONAL, amount = 250_000L, walletId = w, title = "Bonus", occurredAt = 1000L))

        val encBytes = backupManager.createBackupArchive("Rahasia123")
        assertTrue(BackupCrypto.isEncrypted(encBytes))

        // Wrong password must fail
        var failedWrongPw = false
        try {
            backupManager.inspectBackup(encBytes, "Salah999")
        } catch (e: IllegalArgumentException) {
            failedWrongPw = true
        }
        assertTrue(failedWrongPw)

        // Valid inspection
        val summary = backupManager.inspectBackup(encBytes, "Rahasia123")
        assertTrue(summary.integrityValid)
        assertEquals(1, summary.walletCount)
        assertEquals(1, summary.transactionCount)

        // Clear DB and restore
        db.transactionDao().deleteAll()
        db.walletDao().deleteAll()
        assertEquals(0, db.walletDao().getAllNow().size)

        backupManager.restoreBackup(encBytes, "Rahasia123")
        assertEquals(1, db.walletDao().getAllNow().size)
        assertEquals(1, db.transactionDao().getAllNow().size)
        val restoredBal = FinanceCalculator.calculateWalletBalance(db.walletDao().getById(w)!!, db.transactionDao().getAllNow())
        assertEquals(1_000_000L, restoredBal)

        // Excel XLSX must contain 10 worksheets
        val xlsxBytes = ExcelXlsxExporter.exportToBytes(
            db.walletDao().getAllNow(), db.categoryDao().getAllNow(), db.transactionDao().getAllNow(),
            db.debtDao().getAllNow(), db.debtPaymentDao().getAllNow(), db.budgetDao().getAllNow(),
            db.assetDao().getAllNow(), db.savingsDao().getAllGoalsNow(), db.savingsDao().getAllContributionsNow()
        )
        var sheetCount = 0
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name.startsWith("xl/worksheets/sheet")) sheetCount++
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        assertEquals(10, sheetCount)

        // Security PIN hashing
        val sec = SecurityManager()
        val (hash, salt) = sec.hashPin("4829")
        assertNotNull(hash)
        assertTrue(sec.verifyPin("4829", hash, salt))
        assertFalse(sec.verifyPin("0000", hash, salt))
    }
}
