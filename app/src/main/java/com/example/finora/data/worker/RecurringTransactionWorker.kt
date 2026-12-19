package com.example.finora.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.repository.BudgetAlertLevel
import com.example.finora.data.repository.FinanceCalculator
import com.example.finora.data.repository.FinoraRepository

class RecurringTransactionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val db = FinoraDatabase.getInstance(applicationContext)
            val repo = FinoraRepository(db)
            val created = repo.processDueRecurringTransactions()
            if (created > 0) {
                NotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = NotificationHelper.CHANNEL_RECURRING,
                    notificationId = 2001,
                    title = "Transaksi Berulang Tercatat",
                    body = "$created transaksi berulang telah diproses dan dicatat secara otomatis."
                )
            }

            // Also check active monthly budget warnings (80%, 90%, 100%)
            val ym = FinanceCalculator.currentYearMonth()
            val budgets = db.budgetDao().getByMonth(ym)
            val txns = db.transactionDao().getAllNow()
            for (b in budgets) {
                val p = FinanceCalculator.calculateBudgetProgress(b, txns)
                if (p.alertLevel != BudgetAlertLevel.NORMAL) {
                    val levelText = when (p.alertLevel) {
                        BudgetAlertLevel.EXCEEDED_100 -> "100% (melebihi batas)"
                        BudgetAlertLevel.CRITICAL_90 -> "90% (kritis)"
                        BudgetAlertLevel.WARNING_80 -> "80% (peringatan)"
                        else -> ""
                    }
                    NotificationHelper.showNotification(
                        context = applicationContext,
                        channelId = NotificationHelper.CHANNEL_BUDGET,
                        notificationId = 3000 + b.id.toInt(),
                        title = "Peringatan Anggaran $ym",
                        body = "Penggunaan anggaran mencapai ${p.usagePercent}% ($levelText)."
                    )
                }
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
