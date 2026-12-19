package com.example.finora.data.repository

import androidx.room.withTransaction
import com.example.finora.data.local.AppSettingsEntity
import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.AssetValueHistoryEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtPaymentEntity
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.DefaultCategories
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.local.RecurringExecutionLogEntity
import com.example.finora.data.local.RecurringTransactionEntity
import com.example.finora.data.local.SavingsContributionEntity
import com.example.finora.data.local.SavingsDirection
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.storage.MediaStorageHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FinoraRepository(
    private val database: FinoraDatabase,
    private val mediaStorage: MediaStorageHelper? = null
) {
    private val walletDao = database.walletDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val settingsDao = database.settingsDao()
    private val debtDao = database.debtDao()
    private val debtPaymentDao = database.debtPaymentDao()
    private val budgetDao = database.budgetDao()
    private val recurringDao = database.recurringDao()
    private val assetDao = database.assetDao()
    private val savingsDao = database.savingsDao()

    val wallets: Flow<List<WalletEntity>> = walletDao.observeAll()
    val categories: Flow<List<CategoryEntity>> = categoryDao.observeActive()
    val transactions: Flow<List<TransactionEntity>> = transactionDao.observeAll()
    val settings: Flow<AppSettingsEntity> = settingsDao.observe().map { it ?: AppSettingsEntity() }
    val debts: Flow<List<DebtEntity>> = debtDao.observeAll()
    val debtPayments: Flow<List<DebtPaymentEntity>> = debtPaymentDao.observeAll()
    val budgets: Flow<List<BudgetEntity>> = budgetDao.observeAll()
    val recurringSchedules: Flow<List<RecurringTransactionEntity>> = recurringDao.observeAll()
    val recurringLogs: Flow<List<RecurringExecutionLogEntity>> = recurringDao.observeLogs()
    val assets: Flow<List<AssetEntity>> = assetDao.observeAll()
    val assetHistory: Flow<List<AssetValueHistoryEntity>> = assetDao.observeHistory()
    val savingsGoals: Flow<List<SavingsGoalEntity>> = savingsDao.observeGoals()
    val savingsContributions: Flow<List<SavingsContributionEntity>> = savingsDao.observeContributions()

    /**
     * Ensures structural default categories and settings exist.
     * Never inserts fake wallets or financial transactions.
     */
    suspend fun ensureDefaultsSeeded() {
        database.withTransaction {
            if (categoryDao.count() == 0) {
                categoryDao.insertAll(DefaultCategories.items)
            }
            if (settingsDao.getNow() == null) {
                settingsDao.upsert(AppSettingsEntity())
            }
        }
    }

    // ==================== WALLETS ====================

    suspend fun addWallet(wallet: WalletEntity): Long {
        require(wallet.name.isNotBlank()) { "Nama dompet tidak boleh kosong" }
        val now = System.currentTimeMillis()
        return walletDao.insert(wallet.copy(name = wallet.name.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun updateWallet(wallet: WalletEntity) {
        require(wallet.name.isNotBlank()) { "Nama dompet tidak boleh kosong" }
        walletDao.update(wallet.copy(name = wallet.name.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun setWalletArchived(walletId: Long, archived: Boolean) {
        walletDao.setArchived(walletId, archived, System.currentTimeMillis())
    }

    /**
     * Adjusts a wallet's balance atomically by inserting an ADJUSTMENT_IN or ADJUSTMENT_OUT record
     * with a mandatory audit reason. Does NOT pollute operational P&L.
     */
    suspend fun adjustWalletBalance(
        walletId: Long,
        targetBalance: Long,
        reason: String,
        scope: String = FinanceScope.PERSONAL
    ): Long {
        require(reason.isNotBlank()) { "Alasan penyesuaian saldo wajib diisi" }
        return database.withTransaction {
            val wallet = walletDao.getById(walletId) ?: error("Dompet tidak ditemukan")
            val allTx = transactionDao.getAllNow()
            val currentBalance = FinanceCalculator.calculateWalletBalance(wallet, allTx)
            val diff = targetBalance - currentBalance
            if (diff == 0L) return@withTransaction -1L

            val type = if (diff > 0L) TransactionType.ADJUSTMENT_IN else TransactionType.ADJUSTMENT_OUT
            val now = System.currentTimeMillis()
            transactionDao.insert(
                TransactionEntity(
                    type = type,
                    scope = scope,
                    amount = kotlin.math.abs(diff),
                    walletId = walletId,
                    title = "Penyesuaian Saldo",
                    note = reason.trim(),
                    occurredAt = now,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    // ==================== CATEGORIES ====================

    suspend fun addCategory(category: CategoryEntity): Long {
        require(category.name.isNotBlank()) { "Nama kategori wajib diisi" }
        return categoryDao.insert(category.copy(name = category.name.trim()))
    }

    suspend fun archiveCategory(categoryId: Long) {
        categoryDao.setArchived(categoryId, true)
    }

    // ==================== TRANSACTIONS & TRANSFERS ====================

    suspend fun addTransaction(tx: TransactionEntity): Long {
        validateTransaction(tx)
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val id = transactionDao.insert(tx.copy(createdAt = now, updatedAt = now))
            walletDao.getById(tx.walletId)?.let {
                walletDao.update(it.copy(updatedAt = now))
            }
            if (tx.destinationWalletId != null) {
                walletDao.getById(tx.destinationWalletId)?.let {
                    walletDao.update(it.copy(updatedAt = now))
                }
            }
            id
        }
    }

    suspend fun updateTransaction(tx: TransactionEntity, oldAttachmentPath: String? = null) {
        validateTransaction(tx)
        database.withTransaction {
            val existing = transactionDao.getById(tx.id) ?: error("Transaksi tidak ditemukan")
            val previousPath = oldAttachmentPath ?: existing.attachmentPath
            transactionDao.update(tx.copy(createdAt = existing.createdAt, updatedAt = System.currentTimeMillis()))
            if (!previousPath.isNullOrBlank() && previousPath != tx.attachmentPath) {
                cleanupOrphanAttachment(previousPath)
            }
        }
    }

    suspend fun deleteTransaction(transactionId: Long) {
        val pathToDelete: String? = database.withTransaction {
            val existing = transactionDao.getById(transactionId) ?: return@withTransaction null
            transactionDao.deleteById(transactionId)
            existing.attachmentPath
        }
        if (!pathToDelete.isNullOrBlank()) {
            cleanupOrphanAttachment(pathToDelete)
        }
    }

    private suspend fun cleanupOrphanAttachment(path: String) {
        val txCount = transactionDao.countByAttachmentPath(path)
        val assetCount = assetDao.countByPhotoPath(path)
        if (txCount == 0 && assetCount == 0) {
            mediaStorage?.deleteFileIfExists(path)
        }
    }

    private suspend fun validateTransaction(tx: TransactionEntity) {
        require(tx.amount > 0L) { "Nominal harus lebih dari Rp0" }
        require(tx.title.isNotBlank()) { "Judul transaksi wajib diisi" }
        require(walletDao.getById(tx.walletId) != null) { "Dompet asal tidak ditemukan" }
        if (tx.type == TransactionType.TRANSFER) {
            require(tx.destinationWalletId != null) { "Dompet tujuan wajib dipilih" }
            require(tx.destinationWalletId != tx.walletId) { "Dompet asal dan tujuan tidak boleh sama" }
            require(walletDao.getById(tx.destinationWalletId) != null) { "Dompet tujuan tidak ditemukan" }
        }
    }

    // ==================== DEBTS & RECEIVABLES ====================

    /**
     * Adds a debt or receivable. Optionally records initial cash movement in a wallet using
     * DEBT_RECEIVED or RECEIVABLE_DISBURSED (never operational income/expense!).
     */
    suspend fun addDebt(debt: DebtEntity, recordCashMovement: Boolean = false): Long {
        require(debt.counterpartyName.isNotBlank()) { "Nama pihak wajib diisi" }
        require(debt.principalAmount > 0L) { "Nominal pokok harus lebih dari Rp0" }
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val initialTxId = if (recordCashMovement && debt.walletId != null) {
                val txType = if (debt.kind == DebtKind.DEBT) {
                    TransactionType.DEBT_RECEIVED
                } else {
                    TransactionType.RECEIVABLE_DISBURSED
                }
                val title = if (debt.kind == DebtKind.DEBT) {
                    "Pinjaman dari ${debt.counterpartyName}"
                } else {
                    "Piutang kepada ${debt.counterpartyName}"
                }
                transactionDao.insert(
                    TransactionEntity(
                        type = txType,
                        scope = debt.scope,
                        amount = debt.principalAmount,
                        walletId = debt.walletId,
                        title = title,
                        note = debt.note,
                        occurredAt = debt.startDate,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                null
            }

            val debtId = debtDao.insert(
                debt.copy(
                    counterpartyName = debt.counterpartyName.trim(),
                    initialTransactionId = initialTxId,
                    status = DebtStatus.ACTIVE,
                    createdAt = now,
                    updatedAt = now
                )
            )
            if (initialTxId != null) {
                transactionDao.getById(initialTxId)?.let {
                    transactionDao.update(it.copy(relatedDebtId = debtId))
                }
            }
            debtId
        }
    }

    /**
     * Records partial or full payment for a Debt or receipt for a Receivable atomically.
     * STRICT ACCOUNTING:
     * - Principal reduces debt/receivable & wallet balance without affecting operational P&L.
     * - Interest/fee is recorded as a SEPARATE transaction entry.
     */
    suspend fun recordDebtPayment(
        debtId: Long,
        walletId: Long,
        principalPaid: Long,
        interestOrFeePaid: Long = 0L,
        paidAt: Long = System.currentTimeMillis(),
        note: String = ""
    ): Long {
        require(principalPaid > 0L || interestOrFeePaid > 0L) { "Nominal pembayaran harus lebih dari Rp0" }
        require(principalPaid >= 0L && interestOrFeePaid >= 0L) { "Nominal tidak boleh negatif" }
        return database.withTransaction {
            val debt = debtDao.getById(debtId) ?: error("Catatan utang/piutang tidak ditemukan")
            require(walletDao.getById(walletId) != null) { "Dompet tidak ditemukan" }

            val existingPayments = debtPaymentDao.getByDebtId(debtId)
            val alreadyPaid = existingPayments.sumOf { it.principalPaid }
            val remaining = (debt.principalAmount - alreadyPaid).coerceAtLeast(0L)
            require(principalPaid <= remaining) { "Pembayaran pokok melebihi sisa sebesar Rp$remaining" }

            val now = System.currentTimeMillis()
            val principalTxId = if (principalPaid > 0L) {
                val txType = if (debt.kind == DebtKind.DEBT) {
                    TransactionType.DEBT_PRINCIPAL_PAYMENT
                } else {
                    TransactionType.RECEIVABLE_PRINCIPAL_RECEIPT
                }
                val title = if (debt.kind == DebtKind.DEBT) {
                    "Bayar Pokok Utang - ${debt.counterpartyName}"
                } else {
                    "Terima Pokok Piutang - ${debt.counterpartyName}"
                }
                transactionDao.insert(
                    TransactionEntity(
                        type = txType,
                        scope = debt.scope,
                        amount = principalPaid,
                        walletId = walletId,
                        title = title,
                        note = note.trim(),
                        occurredAt = paidAt,
                        relatedDebtId = debtId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else null

            val interestTxId = if (interestOrFeePaid > 0L) {
                val txType = if (debt.kind == DebtKind.DEBT) {
                    TransactionType.DEBT_INTEREST_FEE
                } else {
                    TransactionType.RECEIVABLE_INTEREST_INCOME
                }
                val title = if (debt.kind == DebtKind.DEBT) {
                    "Bunga/Biaya Utang - ${debt.counterpartyName}"
                } else {
                    "Bunga Piutang - ${debt.counterpartyName}"
                }
                transactionDao.insert(
                    TransactionEntity(
                        type = txType,
                        scope = debt.scope,
                        amount = interestOrFeePaid,
                        walletId = walletId,
                        title = title,
                        note = note.trim(),
                        occurredAt = paidAt,
                        relatedDebtId = debtId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else null

            val paymentId = debtPaymentDao.insert(
                DebtPaymentEntity(
                    debtId = debtId,
                    walletId = walletId,
                    principalPaid = principalPaid,
                    interestOrFeePaid = interestOrFeePaid,
                    paidAt = paidAt,
                    note = note.trim(),
                    transactionPrincipalId = principalTxId,
                    transactionInterestId = interestTxId
                )
            )

            val newRemaining = remaining - principalPaid
            val newStatus = when {
                newRemaining == 0L -> DebtStatus.PAID
                alreadyPaid + principalPaid > 0L -> DebtStatus.PARTIAL
                else -> DebtStatus.ACTIVE
            }
            debtDao.update(debt.copy(status = newStatus, updatedAt = now))
            paymentId
        }
    }

    suspend fun deleteDebt(debtId: Long) {
        debtDao.deleteById(debtId)
    }

    // ==================== BUDGETS ====================

    suspend fun upsertBudget(budget: BudgetEntity): Long {
        require(budget.limitAmount > 0L) { "Batas anggaran harus lebih dari Rp0" }
        val now = System.currentTimeMillis()
        return budgetDao.insert(budget.copy(updatedAt = now, createdAt = if (budget.id == 0L) now else budget.createdAt))
    }

    suspend fun deleteBudget(budgetId: Long) {
        budgetDao.deleteById(budgetId)
    }

    /**
     * Copies budgets from the previous month into targetYearMonth without creating duplicates
     * for the same (scope, categoryId) tuple.
     */
    suspend fun copyPreviousMonthBudgets(targetYearMonth: String): Int {
        val prevMonth = FinanceCalculator.previousYearMonth(targetYearMonth)
        return database.withTransaction {
            val sourceBudgets = budgetDao.getByMonth(prevMonth)
            val existing = budgetDao.getByMonth(targetYearMonth)
            val existingKeys = existing.map { "${it.scope}_${it.categoryId ?: "ALL"}" }.toSet()
            val now = System.currentTimeMillis()
            var copied = 0
            for (b in sourceBudgets) {
                val key = "${b.scope}_${b.categoryId ?: "ALL"}"
                if (key !in existingKeys) {
                    budgetDao.insert(
                        b.copy(
                            id = 0,
                            yearMonth = targetYearMonth,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    copied++
                }
            }
            copied
        }
    }

    // ==================== RECURRING TRANSACTIONS (IDEMPOTENT) ====================

    suspend fun upsertRecurring(schedule: RecurringTransactionEntity): Long {
        require(schedule.title.isNotBlank()) { "Judul transaksi berulang wajib diisi" }
        require(schedule.amount > 0L) { "Nominal harus lebih dari Rp0" }
        val now = System.currentTimeMillis()
        return recurringDao.insert(schedule.copy(updatedAt = now, createdAt = if (schedule.id == 0L) now else schedule.createdAt))
    }

    suspend fun setRecurringActive(scheduleId: Long, active: Boolean) {
        val existing = recurringDao.getById(scheduleId) ?: return
        recurringDao.update(existing.copy(isActive = active, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteRecurring(scheduleId: Long) {
        recurringDao.deleteById(scheduleId)
    }

    /**
     * Executes all due recurring schedules strictly idempotently using a UNIQUE idempotencyKey
     * stored in both recurring_execution_logs and transactions.
     * Running this multiple times on the same day will NEVER create duplicate transactions.
     */
    suspend fun processDueRecurringTransactions(nowMillis: Long = System.currentTimeMillis()): Int {
        return database.withTransaction {
            val dueSchedules = recurringDao.getDueActive(nowMillis)
            var createdCount = 0
            for (schedule in dueSchedules) {
                var nextDue = schedule.nextDueDate
                var active = schedule.isActive
                var guard = 0
                // Process at most 12 missed occurrences per run to avoid runaway loops
                while (active && nextDue <= nowMillis && guard < 12) {
                    guard++
                    if (schedule.endDate != null && nextDue > schedule.endDate) {
                        active = false
                        break
                    }
                    val dueEpochDay = FinanceCalculator.epochDayOf(nextDue)
                    val idempotencyKey = FinanceCalculator.buildIdempotencyKey(schedule.id, dueEpochDay)

                    val alreadyLogged = recurringDao.getLogByKey(idempotencyKey) != null
                    val alreadyTx = transactionDao.getByIdempotencyKey(idempotencyKey) != null

                    if (!alreadyLogged && !alreadyTx) {
                        val txId = transactionDao.insert(
                            TransactionEntity(
                                type = schedule.type,
                                scope = schedule.scope,
                                amount = schedule.amount,
                                walletId = schedule.walletId,
                                destinationWalletId = schedule.destinationWalletId,
                                categoryId = schedule.categoryId,
                                title = schedule.title,
                                tags = schedule.tags,
                                note = buildString {
                                    append("Otomatis dari jadwal berulang")
                                    if (schedule.note.isNotBlank()) append(": ${schedule.note}")
                                },
                                occurredAt = nextDue,
                                recurringScheduleId = schedule.id,
                                idempotencyKey = idempotencyKey,
                                createdAt = nowMillis,
                                updatedAt = nowMillis
                            )
                        )
                        recurringDao.insertLog(
                            RecurringExecutionLogEntity(
                                scheduleId = schedule.id,
                                dueDateEpochDay = dueEpochDay,
                                idempotencyKey = idempotencyKey,
                                generatedTransactionId = txId,
                                executedAt = nowMillis
                            )
                        )
                        createdCount++
                    }

                    nextDue = FinanceCalculator.nextDueDateMillis(nextDue, schedule.frequency, schedule.intervalDays)
                    if (schedule.endDate != null && nextDue > schedule.endDate) {
                        active = false
                    }
                }
                recurringDao.update(
                    schedule.copy(
                        nextDueDate = nextDue,
                        isActive = active,
                        updatedAt = nowMillis
                    )
                )
            }
            createdCount
        }
    }

    // ==================== ASSETS ====================

    /**
     * Adds an asset. If purchaseWalletId is provided and recordPurchaseTransaction = true,
     * records an ASSET_PURCHASE transaction so cash converts into asset equity WITHOUT
     * counting as operational consumption expense or double-counting Net Worth.
     */
    suspend fun addAsset(asset: AssetEntity, recordPurchaseTransaction: Boolean = false): Long {
        require(asset.name.isNotBlank()) { "Nama aset wajib diisi" }
        require(asset.purchasePrice >= 0L && asset.currentValue >= 0L) { "Nilai aset tidak boleh negatif" }
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val purchaseTxId = if (recordPurchaseTransaction && asset.purchaseWalletId != null && asset.purchasePrice > 0L) {
                transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.ASSET_PURCHASE,
                        scope = asset.scope,
                        amount = asset.purchasePrice,
                        walletId = asset.purchaseWalletId,
                        title = "Pembelian Aset: ${asset.name}",
                        note = asset.note,
                        occurredAt = asset.purchaseDate,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else null

            val assetId = assetDao.insert(
                asset.copy(
                    name = asset.name.trim(),
                    purchaseTransactionId = purchaseTxId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            if (purchaseTxId != null) {
                transactionDao.getById(purchaseTxId)?.let {
                    transactionDao.update(it.copy(relatedAssetId = assetId))
                }
            }
            assetDao.insertHistory(
                AssetValueHistoryEntity(
                    assetId = assetId,
                    recordedValue = asset.currentValue,
                    recordedAt = asset.purchaseDate,
                    note = "Nilai awal saat dicatat"
                )
            )
            assetId
        }
    }

    suspend fun updateAsset(asset: AssetEntity, oldPhotoPath: String? = null) {
        require(asset.name.isNotBlank()) { "Nama aset wajib diisi" }
        database.withTransaction {
            val existing = assetDao.getById(asset.id) ?: error("Aset tidak ditemukan")
            val now = System.currentTimeMillis()
            assetDao.update(asset.copy(name = asset.name.trim(), updatedAt = now))
            if (existing.currentValue != asset.currentValue) {
                assetDao.insertHistory(
                    AssetValueHistoryEntity(
                        assetId = asset.id,
                        recordedValue = asset.currentValue,
                        recordedAt = now,
                        note = "Pembaruan valuasi aset"
                    )
                )
            }
            val prevPhoto = oldPhotoPath ?: existing.photoPath
            if (!prevPhoto.isNullOrBlank() && prevPhoto != asset.photoPath) {
                cleanupOrphanAttachment(prevPhoto)
            }
        }
    }

    suspend fun recordAssetRevaluation(assetId: Long, newValue: Long, note: String) {
        require(newValue >= 0L) { "Nilai aset tidak boleh negatif" }
        database.withTransaction {
            val asset = assetDao.getById(assetId) ?: error("Aset tidak ditemukan")
            val now = System.currentTimeMillis()
            assetDao.update(asset.copy(currentValue = newValue, updatedAt = now))
            assetDao.insertHistory(
                AssetValueHistoryEntity(
                    assetId = assetId,
                    recordedValue = newValue,
                    recordedAt = now,
                    note = note.ifBlank { "Penilaian ulang aset" }
                )
            )
        }
    }

    suspend fun archiveAsset(assetId: Long, archived: Boolean) {
        val asset = assetDao.getById(assetId) ?: return
        assetDao.update(asset.copy(isArchived = archived, updatedAt = System.currentTimeMillis()))
    }

    // ==================== SAVINGS GOALS ====================

    suspend fun addSavingsGoal(goal: SavingsGoalEntity): Long {
        require(goal.name.isNotBlank()) { "Nama target tabungan wajib diisi" }
        require(goal.targetAmount > 0L) { "Nominal target harus lebih dari Rp0" }
        val now = System.currentTimeMillis()
        return savingsDao.insertGoal(goal.copy(name = goal.name.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun updateSavingsGoal(goal: SavingsGoalEntity) {
        require(goal.name.isNotBlank()) { "Nama target tabungan wajib diisi" }
        require(goal.targetAmount > 0L) { "Nominal target harus lebih dari Rp0" }
        savingsDao.updateGoal(goal.copy(name = goal.name.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSavingsGoal(goalId: Long) {
        savingsDao.deleteGoalById(goalId)
    }

    /**
     * Adds or withdraws funds from a savings goal.
     * If walletId is linked, creates a SAVINGS_DEPOSIT / SAVINGS_WITHDRAW transaction atomically
     * so total cash + savings remains invariant (zero double counting in Net Worth!).
     */
    suspend fun recordSavingsContribution(
        goalId: Long,
        walletId: Long?,
        direction: String,
        amount: Long,
        note: String = "",
        occurredAt: Long = System.currentTimeMillis()
    ): Long {
        require(amount > 0L) { "Nominal harus lebih dari Rp0" }
        return database.withTransaction {
            val goal = savingsDao.getGoalById(goalId) ?: error("Target tabungan tidak ditemukan")
            if (direction == SavingsDirection.WITHDRAW) {
                val allContribs = savingsDao.getAllContributionsNow()
                val current = FinanceCalculator.calculateSavingsProgress(goal, allContribs).currentAmount
                require(amount <= current) { "Saldo tabungan tidak cukup (tersedia Rp$current)" }
            }
            val now = System.currentTimeMillis()
            val txId = if (walletId != null) {
                require(walletDao.getById(walletId) != null) { "Dompet tidak ditemukan" }
                val txType = if (direction == SavingsDirection.DEPOSIT) {
                    TransactionType.SAVINGS_DEPOSIT
                } else {
                    TransactionType.SAVINGS_WITHDRAW
                }
                val title = if (direction == SavingsDirection.DEPOSIT) {
                    "Setor Tabungan: ${goal.name}"
                } else {
                    "Tarik Tabungan: ${goal.name}"
                }
                transactionDao.insert(
                    TransactionEntity(
                        type = txType,
                        scope = goal.scope,
                        amount = amount,
                        walletId = walletId,
                        title = title,
                        note = note.trim(),
                        occurredAt = occurredAt,
                        relatedSavingsId = goalId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else null

            savingsDao.insertContribution(
                SavingsContributionEntity(
                    goalId = goalId,
                    walletId = walletId,
                    direction = direction,
                    amount = amount,
                    occurredAt = occurredAt,
                    note = note.trim(),
                    transactionId = txId
                )
            )
        }
    }

    // ==================== SETTINGS ====================

    suspend fun getSettingsNow(): AppSettingsEntity {
        return settingsDao.getNow() ?: AppSettingsEntity()
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        val current = getSettingsNow()
        settingsDao.upsert(transform(current).copy(id = 1, updatedAt = System.currentTimeMillis()))
    }
}
