package com.example.finora

import android.app.Application
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.finora.data.worker.DebtReminderWorker
import com.example.finora.data.worker.NotificationHelper
import com.example.finora.data.worker.RecurringTransactionWorker
import com.example.finora.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class FinoraApplication : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)

        appScope.launch {
            runCatching {
                container.repository.ensureDefaultsSeeded()
                container.repository.processDueRecurringTransactions()
            }
        }

        scheduleBackgroundWorkers()
    }

    private fun scheduleBackgroundWorkers() {
        val workManager = runCatching {
            WorkManager.getInstance(this)
        }.getOrElse {
            runCatching {
                WorkManager.initialize(this, workManagerConfiguration)
                WorkManager.getInstance(this)
            }.getOrNull()
        } ?: return

        val debtWork = PeriodicWorkRequestBuilder<DebtReminderWorker>(12, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(
            "finora_debt_reminder_work",
            ExistingPeriodicWorkPolicy.KEEP,
            debtWork
        )

        val recurringWork = PeriodicWorkRequestBuilder<RecurringTransactionWorker>(6, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(
            "finora_recurring_tx_work",
            ExistingPeriodicWorkPolicy.KEEP,
            recurringWork
        )
    }
}
