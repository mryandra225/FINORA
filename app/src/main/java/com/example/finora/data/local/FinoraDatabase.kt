package com.example.finora.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        AppSettingsEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class,
        BudgetEntity::class,
        RecurringTransactionEntity::class,
        RecurringExecutionLogEntity::class,
        AssetEntity::class,
        AssetValueHistoryEntity::class,
        SavingsGoalEntity::class,
        SavingsContributionEntity::class
    ],
    version = FinoraDatabase.DATABASE_VERSION,
    exportSchema = false
)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun settingsDao(): AppSettingsDao
    abstract fun debtDao(): DebtDao
    abstract fun debtPaymentDao(): DebtPaymentDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun assetDao(): AssetDao
    abstract fun savingsDao(): SavingsDao

    companion object {
        const val DATABASE_NAME = "finora_finance.db"
        const val DATABASE_VERSION = 1

        /**
         * Explicit forward-only migration array.
         * Never use fallbackToDestructiveMigration() so user financial records are never wiped on updates.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            // Future migrations (e.g., MIGRATION_1_2) are registered here without losing user data.
        )

        @Volatile
        private var INSTANCE: FinoraDatabase? = null

        fun getInstance(context: Context): FinoraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinoraDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Seed default AppSettings row (id=1). No dummy financial transactions or wallets!
                            db.execSQL(
                                """
                                INSERT OR IGNORE INTO app_settings
                                (id, themeMode, defaultScope, pinHash, pinSalt, biometricEnabled, autoLockSeconds, lastBackgroundAt, hideBalances, lastBackupAt, updatedAt)
                                VALUES (1, 'SYSTEM', 'COMBINED', NULL, NULL, 0, 60, 0, 0, 0, ${System.currentTimeMillis()})
                                """.trimIndent()
                            )
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
