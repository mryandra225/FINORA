package com.example.finora.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object FinanceScope {
    const val PERSONAL = "PERSONAL"
    const val BUSINESS = "BUSINESS"
    const val COMBINED = "COMBINED"

    fun label(scope: String): String = when (scope) {
        PERSONAL -> "Pribadi"
        BUSINESS -> "Usaha"
        else -> "Gabungan"
    }
}

object WalletType {
    const val CASH = "CASH"
    const val BANK = "BANK"
    const val EWALLET = "EWALLET"
    const val SAVINGS = "SAVINGS"
    const val BUSINESS_CASH = "BUSINESS_CASH"
    const val OTHER = "OTHER"

    val all: List<String> = listOf(CASH, BANK, EWALLET, SAVINGS, BUSINESS_CASH, OTHER)

    fun label(type: String): String = when (type) {
        CASH -> "Tunai"
        BANK -> "Bank"
        EWALLET -> "E-Wallet"
        SAVINGS -> "Tabungan"
        BUSINESS_CASH -> "Kas Usaha"
        else -> "Lainnya"
    }
}

object TransactionType {
    const val INCOME = "INCOME"
    const val EXPENSE = "EXPENSE"
    const val TRANSFER = "TRANSFER"
    const val ADJUSTMENT_IN = "ADJUSTMENT_IN"
    const val ADJUSTMENT_OUT = "ADJUSTMENT_OUT"
    const val DEBT_RECEIVED = "DEBT_RECEIVED"
    const val DEBT_PRINCIPAL_PAYMENT = "DEBT_PRINCIPAL_PAYMENT"
    const val DEBT_INTEREST_FEE = "DEBT_INTEREST_FEE"
    const val RECEIVABLE_DISBURSED = "RECEIVABLE_DISBURSED"
    const val RECEIVABLE_PRINCIPAL_RECEIPT = "RECEIVABLE_PRINCIPAL_RECEIPT"
    const val RECEIVABLE_INTEREST_INCOME = "RECEIVABLE_INTEREST_INCOME"
    const val ASSET_PURCHASE = "ASSET_PURCHASE"
    const val SAVINGS_DEPOSIT = "SAVINGS_DEPOSIT"
    const val SAVINGS_WITHDRAW = "SAVINGS_WITHDRAW"

    fun label(type: String): String = when (type) {
        INCOME -> "Pemasukan"
        EXPENSE -> "Pengeluaran"
        TRANSFER -> "Transfer"
        ADJUSTMENT_IN -> "Penyesuaian (+)"
        ADJUSTMENT_OUT -> "Penyesuaian (-)"
        DEBT_RECEIVED -> "Terima Pinjaman"
        DEBT_PRINCIPAL_PAYMENT -> "Bayar Pokok Utang"
        DEBT_INTEREST_FEE -> "Bunga/Biaya Utang"
        RECEIVABLE_DISBURSED -> "Beri Piutang"
        RECEIVABLE_PRINCIPAL_RECEIPT -> "Terima Pokok Piutang"
        RECEIVABLE_INTEREST_INCOME -> "Bunga Piutang"
        ASSET_PURCHASE -> "Pembelian Aset"
        SAVINGS_DEPOSIT -> "Setor Tabungan"
        SAVINGS_WITHDRAW -> "Tarik Tabungan"
        else -> type
    }
}

object CategoryKind {
    const val INCOME = "INCOME"
    const val EXPENSE = "EXPENSE"
}

object DebtKind {
    const val DEBT = "DEBT"
    const val RECEIVABLE = "RECEIVABLE"
}

object DebtStatus {
    const val ACTIVE = "ACTIVE"
    const val PARTIAL = "PARTIAL"
    const val PAID = "PAID"

    fun label(status: String): String = when (status) {
        ACTIVE -> "Belum Lunas"
        PARTIAL -> "Cicilan"
        PAID -> "Lunas"
        else -> status
    }
}

object RecurrenceFrequency {
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val YEARLY = "YEARLY"
    const val CUSTOM_DAYS = "CUSTOM_DAYS"

    val all: List<String> = listOf(DAILY, WEEKLY, MONTHLY, YEARLY, CUSTOM_DAYS)

    fun label(freq: String, intervalDays: Int = 1): String = when (freq) {
        DAILY -> "Harian"
        WEEKLY -> "Mingguan"
        MONTHLY -> "Bulanan"
        YEARLY -> "Tahunan"
        CUSTOM_DAYS -> "Setiap $intervalDays hari"
        else -> freq
    }
}

object SavingsDirection {
    const val DEPOSIT = "DEPOSIT"
    const val WITHDRAW = "WITHDRAW"
}

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val initialBalance: Long,
    val colorHex: Long,
    val iconKey: String,
    val note: String = "",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name", "kind"], unique = false)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    val scope: String = FinanceScope.COMBINED,
    val iconKey: String = "category",
    val colorHex: Long = 0xFF10B981,
    val isSystem: Boolean = false,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["destinationWalletId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("walletId"),
        Index("destinationWalletId"),
        Index("categoryId"),
        Index("occurredAt"),
        Index("scope"),
        Index("type"),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val scope: String,
    val amount: Long,
    val walletId: Long,
    val destinationWalletId: Long? = null,
    val categoryId: Long? = null,
    val title: String,
    val tags: String = "",
    val note: String = "",
    val occurredAt: Long,
    val attachmentPath: String? = null,
    val relatedDebtId: Long? = null,
    val relatedAssetId: Long? = null,
    val relatedSavingsId: Long? = null,
    val recurringScheduleId: Long? = null,
    val idempotencyKey: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "SYSTEM",
    val defaultScope: String = FinanceScope.COMBINED,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val lastBackgroundAt: Long = 0L,
    val hideBalances: Boolean = false,
    val lastBackupAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debts",
    indices = [Index("kind"), Index("dueDate"), Index("status")]
)
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val scope: String = FinanceScope.PERSONAL,
    val counterpartyName: String,
    val principalAmount: Long,
    val interestRateBps: Int = 0,
    val startDate: Long,
    val dueDate: Long,
    val walletId: Long? = null,
    val initialTransactionId: Long? = null,
    val note: String = "",
    val status: String = DebtStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debt_payments",
    foreignKeys = [
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("debtId"), Index("paidAt")]
)
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val walletId: Long,
    val principalPaid: Long,
    val interestOrFeePaid: Long = 0L,
    val paidAt: Long,
    val note: String = "",
    val transactionPrincipalId: Long? = null,
    val transactionInterestId: Long? = null
)

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["yearMonth", "scope", "categoryId"], unique = false)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val yearMonth: String,
    val scope: String,
    val categoryId: Long? = null,
    val limitAmount: Long,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recurring_transactions",
    indices = [Index("isActive"), Index("nextDueDate")]
)
data class RecurringTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: String,
    val scope: String,
    val amount: Long,
    val walletId: Long,
    val destinationWalletId: Long? = null,
    val categoryId: Long? = null,
    val frequency: String,
    val intervalDays: Int = 1,
    val startDate: Long,
    val endDate: Long? = null,
    val nextDueDate: Long,
    val isActive: Boolean = true,
    val reminderEnabled: Boolean = true,
    val note: String = "",
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recurring_execution_logs",
    foreignKeys = [
        ForeignKey(
            entity = RecurringTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("scheduleId"),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class RecurringExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val dueDateEpochDay: Long,
    val idempotencyKey: String,
    val generatedTransactionId: Long,
    val executedAt: Long
)

@Entity(
    tableName = "assets",
    indices = [Index("isArchived"), Index("scope")]
)
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val scope: String = FinanceScope.PERSONAL,
    val purchasePrice: Long,
    val purchaseDate: Long,
    val currentValue: Long,
    val location: String = "",
    val note: String = "",
    val photoPath: String? = null,
    val isArchived: Boolean = false,
    val purchaseWalletId: Long? = null,
    val purchaseTransactionId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "asset_value_history",
    foreignKeys = [
        ForeignKey(
            entity = AssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["assetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("assetId"), Index("recordedAt")]
)
data class AssetValueHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetId: Long,
    val recordedValue: Long,
    val recordedAt: Long,
    val note: String = ""
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Long,
    val targetDate: Long? = null,
    val scope: String = FinanceScope.PERSONAL,
    val colorHex: Long = 0xFF10B981,
    val iconKey: String = "savings",
    val note: String = "",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "savings_contributions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("goalId"), Index("occurredAt")]
)
data class SavingsContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val walletId: Long? = null,
    val direction: String,
    val amount: Long,
    val occurredAt: Long,
    val note: String = "",
    val transactionId: Long? = null
)
