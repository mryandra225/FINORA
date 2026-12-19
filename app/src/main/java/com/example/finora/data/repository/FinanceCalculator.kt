package com.example.finora.data.repository

import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtPaymentEntity
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.RecurrenceFrequency
import com.example.finora.data.local.SavingsContributionEntity
import com.example.finora.data.local.SavingsDirection
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Pure Long-based financial calculation engine.
 * NO Float or Double is ever used for rupiah monetary amounts.
 */
object FinanceCalculator {

    fun calculateWalletBalance(
        wallet: WalletEntity,
        transactions: List<TransactionEntity>
    ): Long {
        var balance = wallet.initialBalance
        for (tx in transactions) {
            if (tx.walletId == wallet.id) {
                balance += when (tx.type) {
                    TransactionType.INCOME,
                    TransactionType.ADJUSTMENT_IN,
                    TransactionType.DEBT_RECEIVED,
                    TransactionType.RECEIVABLE_PRINCIPAL_RECEIPT,
                    TransactionType.RECEIVABLE_INTEREST_INCOME,
                    TransactionType.SAVINGS_WITHDRAW -> tx.amount

                    TransactionType.EXPENSE,
                    TransactionType.TRANSFER,
                    TransactionType.ADJUSTMENT_OUT,
                    TransactionType.DEBT_PRINCIPAL_PAYMENT,
                    TransactionType.DEBT_INTEREST_FEE,
                    TransactionType.RECEIVABLE_DISBURSED,
                    TransactionType.ASSET_PURCHASE,
                    TransactionType.SAVINGS_DEPOSIT -> -tx.amount

                    else -> 0L
                }
            }
            if (tx.type == TransactionType.TRANSFER && tx.destinationWalletId == wallet.id) {
                balance += tx.amount
            }
        }
        return balance
    }

    fun calculateAllWalletBalances(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>
    ): Map<Long, Long> {
        val deltas = HashMap<Long, Long>()
        for (tx in transactions) {
            val outDelta = when (tx.type) {
                TransactionType.INCOME,
                TransactionType.ADJUSTMENT_IN,
                TransactionType.DEBT_RECEIVED,
                TransactionType.RECEIVABLE_PRINCIPAL_RECEIPT,
                TransactionType.RECEIVABLE_INTEREST_INCOME,
                TransactionType.SAVINGS_WITHDRAW -> tx.amount

                TransactionType.EXPENSE,
                TransactionType.TRANSFER,
                TransactionType.ADJUSTMENT_OUT,
                TransactionType.DEBT_PRINCIPAL_PAYMENT,
                TransactionType.DEBT_INTEREST_FEE,
                TransactionType.RECEIVABLE_DISBURSED,
                TransactionType.ASSET_PURCHASE,
                TransactionType.SAVINGS_DEPOSIT -> -tx.amount

                else -> 0L
            }
            deltas[tx.walletId] = (deltas[tx.walletId] ?: 0L) + outDelta
            if (tx.type == TransactionType.TRANSFER && tx.destinationWalletId != null) {
                deltas[tx.destinationWalletId] = (deltas[tx.destinationWalletId] ?: 0L) + tx.amount
            }
        }
        return wallets.associate { wallet ->
            wallet.id to (wallet.initialBalance + (deltas[wallet.id] ?: 0L))
        }
    }

    /**
     * Operational income strictly excludes transfers, loan principals, receivable principal receipts, and savings withdrawals.
     * Interest received on receivables IS counted as income.
     */
    fun isOperationalIncome(tx: TransactionEntity): Boolean {
        return tx.type == TransactionType.INCOME || tx.type == TransactionType.RECEIVABLE_INTEREST_INCOME
    }

    /**
     * Operational expense strictly excludes transfers, loan principal payments, receivable disbursements, asset purchases, and savings deposits.
     * Debt interest/fees ARE counted as financing expense.
     */
    fun isOperationalExpense(tx: TransactionEntity): Boolean {
        return tx.type == TransactionType.EXPENSE || tx.type == TransactionType.DEBT_INTEREST_FEE
    }

    fun calculatePeriodSummary(
        transactions: List<TransactionEntity>,
        scopeFilter: String = FinanceScope.COMBINED,
        startMillis: Long? = null,
        endMillis: Long? = null
    ): PeriodSummary {
        var totalIncome = 0L
        var totalExpense = 0L
        var totalTransfer = 0L
        var count = 0

        for (tx in transactions) {
            if (startMillis != null && tx.occurredAt < startMillis) continue
            if (endMillis != null && tx.occurredAt > endMillis) continue
            if (scopeFilter != FinanceScope.COMBINED && tx.scope != scopeFilter) continue

            count++
            when {
                isOperationalIncome(tx) -> totalIncome += tx.amount
                isOperationalExpense(tx) -> totalExpense += tx.amount
                tx.type == TransactionType.TRANSFER -> totalTransfer += tx.amount
            }
        }
        return PeriodSummary(
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashFlow = totalIncome - totalExpense,
            totalTransfer = totalTransfer,
            transactionCount = count
        )
    }

    fun calculateDebtProgress(
        debt: DebtEntity,
        payments: List<DebtPaymentEntity>
    ): DebtProgress {
        var principalPaid = 0L
        var interestPaid = 0L
        for (p in payments) {
            if (p.debtId == debt.id) {
                principalPaid += p.principalPaid
                interestPaid += p.interestOrFeePaid
            }
        }
        val remaining = (debt.principalAmount - principalPaid).coerceAtLeast(0L)
        val status = when {
            remaining == 0L -> DebtStatus.PAID
            principalPaid > 0L -> DebtStatus.PARTIAL
            else -> DebtStatus.ACTIVE
        }
        val percentPaid = if (debt.principalAmount <= 0L) 100 else {
            ((principalPaid * 100L) / debt.principalAmount).coerceIn(0L, 100L).toInt()
        }
        return DebtProgress(
            debt = debt,
            principalPaid = principalPaid,
            interestPaid = interestPaid,
            remainingPrincipal = remaining,
            status = status,
            percentPaid = percentPaid
        )
    }

    fun calculateBudgetProgress(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BudgetProgress {
        val ym = runCatching { YearMonth.parse(budget.yearMonth) }.getOrNull()
        val spent = if (ym == null) 0L else {
            val start = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val end = ym.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            transactions.asSequence()
                .filter { tx ->
                    tx.occurredAt in start..end &&
                        isOperationalExpense(tx) &&
                        (budget.scope == FinanceScope.COMBINED || tx.scope == budget.scope) &&
                        (budget.categoryId == null || tx.categoryId == budget.categoryId)
                }
                .sumOf { it.amount }
        }
        val remaining = budget.limitAmount - spent
        val usagePercent = if (budget.limitAmount <= 0L) 0 else {
            ((spent * 100L) / budget.limitAmount).toInt().coerceAtLeast(0)
        }
        val alertLevel = when {
            usagePercent >= 100 -> BudgetAlertLevel.EXCEEDED_100
            usagePercent >= 90 -> BudgetAlertLevel.CRITICAL_90
            usagePercent >= 80 -> BudgetAlertLevel.WARNING_80
            else -> BudgetAlertLevel.NORMAL
        }
        return BudgetProgress(
            budget = budget,
            spentAmount = spent,
            remainingAmount = remaining,
            usagePercent = usagePercent,
            alertLevel = alertLevel
        )
    }

    fun calculateSavingsProgress(
        goal: SavingsGoalEntity,
        contributions: List<SavingsContributionEntity>
    ): SavingsProgress {
        var current = 0L
        for (c in contributions) {
            if (c.goalId == goal.id) {
                current += if (c.direction == SavingsDirection.DEPOSIT) c.amount else -c.amount
            }
        }
        val safeCurrent = current.coerceAtLeast(0L)
        val percent = if (goal.targetAmount <= 0L) 100 else {
            ((safeCurrent * 100L) / goal.targetAmount).coerceIn(0L, 100L).toInt()
        }
        val isReached = safeCurrent >= goal.targetAmount && goal.targetAmount > 0L
        return SavingsProgress(
            goal = goal,
            currentAmount = safeCurrent,
            remainingAmount = (goal.targetAmount - safeCurrent).coerceAtLeast(0L),
            progressPercent = percent,
            isReached = isReached
        )
    }

    /**
     * Net Worth strictly prevents double counting:
     * - Wallet balance already reflects deductions made for savings deposits & asset purchases.
     * - Adding savingsTotal back restores earmarked liquid savings once (never twice).
     * - Adding assetValue adds current asset valuations once.
     * - Adding remaining receivables and subtracting remaining debts reflects true equity.
     */
    fun calculateNetWorth(
        walletBalances: Map<Long, Long>,
        assets: List<AssetEntity>,
        savingsGoals: List<SavingsGoalEntity>,
        savingsContributions: List<SavingsContributionEntity>,
        debts: List<DebtEntity>,
        debtPayments: List<DebtPaymentEntity>
    ): NetWorthSummary {
        val totalWalletCash = walletBalances.values.sum()
        val totalSavings = savingsGoals
            .filter { !it.isArchived }
            .sumOf { calculateSavingsProgress(it, savingsContributions).currentAmount }
        val totalAssets = assets.filter { !it.isArchived }.sumOf { it.currentValue }

        var totalDebtRemaining = 0L
        var totalReceivableRemaining = 0L
        for (d in debts) {
            val rem = calculateDebtProgress(d, debtPayments).remainingPrincipal
            if (d.kind == DebtKind.DEBT) totalDebtRemaining += rem
            else totalReceivableRemaining += rem
        }

        val netWorth = totalWalletCash + totalSavings + totalAssets + totalReceivableRemaining - totalDebtRemaining
        return NetWorthSummary(
            totalWalletCash = totalWalletCash,
            totalSavings = totalSavings,
            totalAssets = totalAssets,
            totalReceivables = totalReceivableRemaining,
            totalDebts = totalDebtRemaining,
            netWorth = netWorth
        )
    }

    fun nextDueDateMillis(
        currentDueMillis: Long,
        frequency: String,
        intervalDays: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val currentZdt = Instant.ofEpochMilli(currentDueMillis).atZone(zoneId)
        val nextZdt = when (frequency) {
            RecurrenceFrequency.DAILY -> currentZdt.plusDays(1)
            RecurrenceFrequency.WEEKLY -> currentZdt.plusWeeks(1)
            RecurrenceFrequency.MONTHLY -> currentZdt.plusMonths(1)
            RecurrenceFrequency.YEARLY -> currentZdt.plusYears(1)
            RecurrenceFrequency.CUSTOM_DAYS -> currentZdt.plusDays(intervalDays.coerceAtLeast(1).toLong())
            else -> currentZdt.plusMonths(1)
        }
        return nextZdt.toInstant().toEpochMilli()
    }

    fun epochDayOf(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate().toEpochDay()
    }

    fun buildIdempotencyKey(scheduleId: Long, dueDateEpochDay: Long): String {
        return "REC_${scheduleId}_$dueDateEpochDay"
    }

    fun currentYearMonth(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return YearMonth.now(zoneId).toString()
    }

    fun previousYearMonth(yearMonth: String): String {
        return runCatching { YearMonth.parse(yearMonth).minusMonths(1).toString() }
            .getOrDefault(currentYearMonth())
    }

    fun startOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun endOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
    }
}

enum class BudgetAlertLevel { NORMAL, WARNING_80, CRITICAL_90, EXCEEDED_100 }

data class PeriodSummary(
    val totalIncome: Long,
    val totalExpense: Long,
    val netCashFlow: Long,
    val totalTransfer: Long,
    val transactionCount: Int
)

data class DebtProgress(
    val debt: DebtEntity,
    val principalPaid: Long,
    val interestPaid: Long,
    val remainingPrincipal: Long,
    val status: String,
    val percentPaid: Int
)

data class BudgetProgress(
    val budget: BudgetEntity,
    val spentAmount: Long,
    val remainingAmount: Long,
    val usagePercent: Int,
    val alertLevel: BudgetAlertLevel
)

data class SavingsProgress(
    val goal: SavingsGoalEntity,
    val currentAmount: Long,
    val remainingAmount: Long,
    val progressPercent: Int,
    val isReached: Boolean
)

data class NetWorthSummary(
    val totalWalletCash: Long,
    val totalSavings: Long,
    val totalAssets: Long,
    val totalReceivables: Long,
    val totalDebts: Long,
    val netWorth: Long
)
