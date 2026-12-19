package com.example.finora.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.repository.FinanceCalculator
import java.util.concurrent.TimeUnit

class DebtReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val db = FinoraDatabase.getInstance(applicationContext)
            val debts = db.debtDao().getAllNow()
            val payments = db.debtPaymentDao().getAllNow()
            val now = System.currentTimeMillis()
            val threeDays = TimeUnit.DAYS.toMillis(3)

            var notified = 0
            for (debt in debts) {
                if (debt.status == DebtStatus.PAID) continue
                val progress = FinanceCalculator.calculateDebtProgress(debt, payments)
                if (progress.remainingPrincipal <= 0L) continue

                val delta = debt.dueDate - now
                if (delta <= threeDays) {
                    val label = if (debt.kind == DebtKind.DEBT) "Utang ke" else "Piutang dari"
                    val statusText = if (delta < 0L) "sudah melewati jatuh tempo" else "segera jatuh tempo"
                    NotificationHelper.showNotification(
                        context = applicationContext,
                        channelId = NotificationHelper.CHANNEL_DEBT,
                        notificationId = 1000 + debt.id.toInt(),
                        title = "Pengingat $label ${debt.counterpartyName}",
                        body = "$label ${debt.counterpartyName} $statusText. Sisa: Rp${formatPlainRupiah(progress.remainingPrincipal)}."
                    )
                    notified++
                }
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    private fun formatPlainRupiah(amount: Long): String {
        val raw = amount.toString()
        val sb = StringBuilder()
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            sb.append(raw[i])
            count++
            if (count % 3 == 0 && i != 0) sb.append('.')
        }
        return sb.reverse().toString()
    }
}
