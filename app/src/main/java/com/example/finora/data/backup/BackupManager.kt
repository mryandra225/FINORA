package com.example.finora.data.backup

import androidx.room.withTransaction
import com.example.finora.data.local.AppSettingsEntity
import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.AssetValueHistoryEntity
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtPaymentEntity
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.local.RecurringExecutionLogEntity
import com.example.finora.data.local.RecurringTransactionEntity
import com.example.finora.data.local.SavingsContributionEntity
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.storage.MediaStorageHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val formatVersion: Int,
    val dbVersion: Int,
    val createdAt: Long,
    val encrypted: Boolean,
    val integrityValid: Boolean,
    val walletCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val debtCount: Int,
    val budgetCount: Int,
    val recurringCount: Int,
    val assetCount: Int,
    val savingsGoalCount: Int,
    val attachmentCount: Int
)

/**
 * Full database & attachment ZIP backup/restore manager.
 * Contains:
 * - manifest.json (metadata, dbVersion, table counts, SHA-256 checksum)
 * - backup.json (all Room tables preserving IDs & foreign keys)
 * - attachments/receipts/... & attachments/assets/...
 */
class BackupManager(
    private val database: FinoraDatabase,
    private val mediaStorage: MediaStorageHelper? = null
) {
    companion object {
        const val FORMAT_VERSION = 1
        private const val ENTRY_MANIFEST = "manifest.json"
        private const val ENTRY_BACKUP = "backup.json"
    }

    suspend fun createBackupArchive(encryptionPassword: String? = null): ByteArray {
        val wallets = database.walletDao().getAllNow()
        val categories = database.categoryDao().getAllNow()
        val transactions = database.transactionDao().getAllNow()
        val settings = database.settingsDao().getNow() ?: AppSettingsEntity()
        val debts = database.debtDao().getAllNow()
        val debtPayments = database.debtPaymentDao().getAllNow()
        val budgets = database.budgetDao().getAllNow()
        val recurring = database.recurringDao().getAllNow()
        val recurringLogs = database.recurringDao().getAllLogsNow()
        val assets = database.assetDao().getAllNow()
        val assetHistory = database.assetDao().getAllHistoryNow()
        val savingsGoals = database.savingsDao().getAllGoalsNow()
        val savingsContribs = database.savingsDao().getAllContributionsNow()

        val root = JSONObject().apply {
            put("wallets", JSONArray().apply { wallets.forEach { put(it.toJson()) } })
            put("categories", JSONArray().apply { categories.forEach { put(it.toJson()) } })
            put("transactions", JSONArray().apply { transactions.forEach { put(it.toJson()) } })
            put("settings", settings.toJsonSafe()) // Never exports plaintext passwords (PIN hash/salt omitted for safe cross-device restore)
            put("debts", JSONArray().apply { debts.forEach { put(it.toJson()) } })
            put("debtPayments", JSONArray().apply { debtPayments.forEach { put(it.toJson()) } })
            put("budgets", JSONArray().apply { budgets.forEach { put(it.toJson()) } })
            put("recurring", JSONArray().apply { recurring.forEach { put(it.toJson()) } })
            put("recurringLogs", JSONArray().apply { recurringLogs.forEach { put(it.toJson()) } })
            put("assets", JSONArray().apply { assets.forEach { put(it.toJson()) } })
            put("assetHistory", JSONArray().apply { assetHistory.forEach { put(it.toJson()) } })
            put("savingsGoals", JSONArray().apply { savingsGoals.forEach { put(it.toJson()) } })
            put("savingsContributions", JSONArray().apply { savingsContribs.forEach { put(it.toJson()) } })
        }

        val backupJsonBytes = root.toString(2).toByteArray(Charsets.UTF_8)
        val sha256 = sha256Hex(backupJsonBytes)

        val attachmentEntries = collectAttachments(transactions, assets)
        val manifest = JSONObject().apply {
            put("app", "FINORA")
            put("formatVersion", FORMAT_VERSION)
            put("dbVersion", FinoraDatabase.DATABASE_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("encrypted", !encryptionPassword.isNullOrBlank())
            put("sha256BackupJson", sha256)
            put("attachmentCount", attachmentEntries.size)
            put("counts", JSONObject().apply {
                put("wallets", wallets.size)
                put("categories", categories.size)
                put("transactions", transactions.size)
                put("debts", debts.size)
                put("debtPayments", debtPayments.size)
                put("budgets", budgets.size)
                put("recurring", recurring.size)
                put("assets", assets.size)
                put("savingsGoals", savingsGoals.size)
            })
        }

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry(ENTRY_MANIFEST))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry(ENTRY_BACKUP))
                zos.write(backupJsonBytes)
                zos.closeEntry()

                for ((entryPath, file) in attachmentEntries) {
                    zos.putNextEntry(ZipEntry(entryPath))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }

        database.settingsDao().upsert(settings.copy(lastBackupAt = System.currentTimeMillis()))

        return if (!encryptionPassword.isNullOrBlank()) {
            BackupCrypto.encrypt(zipBytes, encryptionPassword)
        } else {
            zipBytes
        }
    }

    fun inspectBackup(archiveBytes: ByteArray, password: String? = null): BackupSummary {
        val isEnc = BackupCrypto.isEncrypted(archiveBytes)
        val zipBytes = if (isEnc) {
            BackupCrypto.decrypt(archiveBytes, password.orEmpty())
        } else {
            archiveBytes
        }

        val entries = unzipAll(zipBytes)
        val manifestBytes = entries[ENTRY_MANIFEST]
            ?: throw IllegalArgumentException("File backup tidak valid: manifest.json tidak ditemukan.")
        val backupBytes = entries[ENTRY_BACKUP]
            ?: throw IllegalArgumentException("File backup tidak valid: backup.json tidak ditemukan.")

        val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
        val formatVersion = manifest.optInt("formatVersion", 0)
        val dbVersion = manifest.optInt("dbVersion", 0)
        if (formatVersion <= 0 || formatVersion > FORMAT_VERSION) {
            throw IllegalArgumentException("Versi format backup ($formatVersion) tidak didukung.")
        }
        if (dbVersion <= 0 || dbVersion > FinoraDatabase.DATABASE_VERSION) {
            throw IllegalArgumentException("Versi database backup ($dbVersion) lebih baru dari aplikasi ini.")
        }

        val expectedSha = manifest.optString("sha256BackupJson", "")
        val actualSha = sha256Hex(backupBytes)
        val integrityValid = expectedSha.isNotEmpty() && expectedSha == actualSha

        val backupJson = JSONObject(String(backupBytes, Charsets.UTF_8))
        val attachmentCount = entries.keys.count { it.startsWith("attachments/") }

        return BackupSummary(
            formatVersion = formatVersion,
            dbVersion = dbVersion,
            createdAt = manifest.optLong("createdAt", 0L),
            encrypted = isEnc,
            integrityValid = integrityValid,
            walletCount = backupJson.optJSONArray("wallets")?.length() ?: 0,
            categoryCount = backupJson.optJSONArray("categories")?.length() ?: 0,
            transactionCount = backupJson.optJSONArray("transactions")?.length() ?: 0,
            debtCount = backupJson.optJSONArray("debts")?.length() ?: 0,
            budgetCount = backupJson.optJSONArray("budgets")?.length() ?: 0,
            recurringCount = backupJson.optJSONArray("recurring")?.length() ?: 0,
            assetCount = backupJson.optJSONArray("assets")?.length() ?: 0,
            savingsGoalCount = backupJson.optJSONArray("savingsGoals")?.length() ?: 0,
            attachmentCount = attachmentCount
        )
    }

    /**
     * Restores the entire database and attachments transactionally so no duplicates or broken FK links occur.
     */
    suspend fun restoreBackup(archiveBytes: ByteArray, password: String? = null): BackupSummary {
        val summary = inspectBackup(archiveBytes, password)
        require(summary.integrityValid) { "Integritas backup gagal (checksum SHA-256 tidak cocok)." }

        val zipBytes = if (BackupCrypto.isEncrypted(archiveBytes)) {
            BackupCrypto.decrypt(archiveBytes, password.orEmpty())
        } else {
            archiveBytes
        }
        val entries = unzipAll(zipBytes)
        val root = JSONObject(String(entries.getValue(ENTRY_BACKUP), Charsets.UTF_8))

        // Restore attachment files first and build a mapping from backup filename -> new local path
        val restoredPaths = HashMap<String, String>()
        if (mediaStorage != null) {
            for ((entryName, bytes) in entries) {
                if (entryName.startsWith("attachments/receipts/")) {
                    val fileName = File(entryName).name
                    restoredPaths[fileName] = mediaStorage.saveAttachmentBytes(fileName, bytes, "receipts")
                } else if (entryName.startsWith("attachments/assets/")) {
                    val fileName = File(entryName).name
                    restoredPaths[fileName] = mediaStorage.saveAttachmentBytes(fileName, bytes, "assets")
                }
            }
        }

        val wallets = root.optJSONArray("wallets").toList { it.toWallet() }
        val categories = root.optJSONArray("categories").toList { it.toCategory() }
        val transactions = root.optJSONArray("transactions").toList { json ->
            val tx = json.toTransaction()
            val mappedPath = tx.attachmentPath?.let { restoredPaths[File(it).name] ?: it }
            tx.copy(attachmentPath = mappedPath)
        }
        val debts = root.optJSONArray("debts").toList { it.toDebt() }
        val debtPayments = root.optJSONArray("debtPayments").toList { it.toDebtPayment() }
        val budgets = root.optJSONArray("budgets").toList { it.toBudget() }
        val recurring = root.optJSONArray("recurring").toList { it.toRecurring() }
        val recurringLogs = root.optJSONArray("recurringLogs").toList { it.toRecurringLog() }
        val assets = root.optJSONArray("assets").toList { json ->
            val a = json.toAsset()
            val mappedPath = a.photoPath?.let { restoredPaths[File(it).name] ?: it }
            a.copy(photoPath = mappedPath)
        }
        val assetHistory = root.optJSONArray("assetHistory").toList { it.toAssetHistory() }
        val savingsGoals = root.optJSONArray("savingsGoals").toList { it.toSavingsGoal() }
        val savingsContribs = root.optJSONArray("savingsContributions").toList { it.toSavingsContribution() }

        database.withTransaction {
            // Clear child tables first to satisfy Foreign Keys
            database.savingsDao().deleteAllContributions()
            database.savingsDao().deleteAllGoals()
            database.assetDao().deleteAllHistory()
            database.assetDao().deleteAll()
            database.recurringDao().deleteAllLogs()
            database.recurringDao().deleteAll()
            database.debtPaymentDao().deleteAll()
            database.debtDao().deleteAll()
            database.budgetDao().deleteAll()
            database.transactionDao().deleteAll()
            database.categoryDao().deleteAll()
            database.walletDao().deleteAll()

            // Insert parent tables first to preserve all relationships & original IDs
            if (wallets.isNotEmpty()) database.walletDao().insertAll(wallets)
            if (categories.isNotEmpty()) database.categoryDao().insertAll(categories)
            if (transactions.isNotEmpty()) database.transactionDao().insertAllReplace(transactions)
            if (debts.isNotEmpty()) database.debtDao().insertAll(debts)
            if (debtPayments.isNotEmpty()) database.debtPaymentDao().insertAll(debtPayments)
            if (budgets.isNotEmpty()) database.budgetDao().insertAll(budgets)
            if (recurring.isNotEmpty()) database.recurringDao().insertAll(recurring)
            if (recurringLogs.isNotEmpty()) database.recurringDao().insertLogsAll(recurringLogs)
            if (assets.isNotEmpty()) database.assetDao().insertAll(assets)
            if (assetHistory.isNotEmpty()) database.assetDao().insertHistoryAll(assetHistory)
            if (savingsGoals.isNotEmpty()) database.savingsDao().insertGoalsAll(savingsGoals)
            if (savingsContribs.isNotEmpty()) database.savingsDao().insertContributionsAll(savingsContribs)

            // Preserve existing PIN/biometric security settings on this device
            val currentSettings = database.settingsDao().getNow() ?: AppSettingsEntity()
            val backupSettings = root.optJSONObject("settings")
            if (backupSettings != null) {
                database.settingsDao().upsert(
                    currentSettings.copy(
                        themeMode = backupSettings.optString("themeMode", currentSettings.themeMode),
                        defaultScope = backupSettings.optString("defaultScope", currentSettings.defaultScope),
                        hideBalances = backupSettings.optBoolean("hideBalances", currentSettings.hideBalances),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        return summary
    }

    private fun collectAttachments(
        transactions: List<TransactionEntity>,
        assets: List<AssetEntity>
    ): List<Pair<String, File>> {
        val result = ArrayList<Pair<String, File>>()
        val seen = HashSet<String>()
        transactions.mapNotNull { it.attachmentPath }.forEach { path ->
            val file = File(path)
            if (file.exists() && file.isFile && seen.add("r_${file.name}")) {
                result.add("attachments/receipts/${file.name}" to file)
            }
        }
        assets.mapNotNull { it.photoPath }.forEach { path ->
            val file = File(path)
            if (file.exists() && file.isFile && seen.add("a_${file.name}")) {
                result.add("attachments/assets/${file.name}" to file)
            }
        }
        return result
    }

    private fun unzipAll(zipBytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && !entry.name.contains("..")) {
                    val baos = ByteArrayOutputStream()
                    zis.copyTo(baos)
                    map[entry.name] = baos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { mapper(getJSONObject(it)) }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) getLong(key) else null

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null

    // ===== JSON Serializers =====
    private fun WalletEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("type", type); put("initialBalance", initialBalance)
        put("colorHex", colorHex); put("iconKey", iconKey); put("note", note)
        put("isArchived", isArchived); put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun CategoryEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("kind", kind); put("scope", scope)
        put("iconKey", iconKey); put("colorHex", colorHex); put("isSystem", isSystem); put("isArchived", isArchived)
    }

    private fun TransactionEntity.toJson() = JSONObject().apply {
        put("id", id); put("type", type); put("scope", scope); put("amount", amount)
        put("walletId", walletId); put("destinationWalletId", destinationWalletId ?: JSONObject.NULL)
        put("categoryId", categoryId ?: JSONObject.NULL); put("title", title); put("tags", tags)
        put("note", note); put("occurredAt", occurredAt)
        put("attachmentPath", attachmentPath ?: JSONObject.NULL)
        put("relatedDebtId", relatedDebtId ?: JSONObject.NULL)
        put("relatedAssetId", relatedAssetId ?: JSONObject.NULL)
        put("relatedSavingsId", relatedSavingsId ?: JSONObject.NULL)
        put("recurringScheduleId", recurringScheduleId ?: JSONObject.NULL)
        put("idempotencyKey", idempotencyKey ?: JSONObject.NULL)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun AppSettingsEntity.toJsonSafe() = JSONObject().apply {
        put("themeMode", themeMode); put("defaultScope", defaultScope); put("hideBalances", hideBalances)
    }

    private fun DebtEntity.toJson() = JSONObject().apply {
        put("id", id); put("kind", kind); put("scope", scope); put("counterpartyName", counterpartyName)
        put("principalAmount", principalAmount); put("interestRateBps", interestRateBps)
        put("startDate", startDate); put("dueDate", dueDate); put("walletId", walletId ?: JSONObject.NULL)
        put("initialTransactionId", initialTransactionId ?: JSONObject.NULL)
        put("note", note); put("status", status); put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun DebtPaymentEntity.toJson() = JSONObject().apply {
        put("id", id); put("debtId", debtId); put("walletId", walletId)
        put("principalPaid", principalPaid); put("interestOrFeePaid", interestOrFeePaid)
        put("paidAt", paidAt); put("note", note)
        put("transactionPrincipalId", transactionPrincipalId ?: JSONObject.NULL)
        put("transactionInterestId", transactionInterestId ?: JSONObject.NULL)
    }

    private fun BudgetEntity.toJson() = JSONObject().apply {
        put("id", id); put("yearMonth", yearMonth); put("scope", scope)
        put("categoryId", categoryId ?: JSONObject.NULL); put("limitAmount", limitAmount)
        put("note", note); put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun RecurringTransactionEntity.toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("type", type); put("scope", scope)
        put("amount", amount); put("walletId", walletId)
        put("destinationWalletId", destinationWalletId ?: JSONObject.NULL)
        put("categoryId", categoryId ?: JSONObject.NULL); put("frequency", frequency)
        put("intervalDays", intervalDays); put("startDate", startDate)
        put("endDate", endDate ?: JSONObject.NULL); put("nextDueDate", nextDueDate)
        put("isActive", isActive); put("reminderEnabled", reminderEnabled)
        put("note", note); put("tags", tags); put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun RecurringExecutionLogEntity.toJson() = JSONObject().apply {
        put("id", id); put("scheduleId", scheduleId); put("dueDateEpochDay", dueDateEpochDay)
        put("idempotencyKey", idempotencyKey); put("generatedTransactionId", generatedTransactionId)
        put("executedAt", executedAt)
    }

    private fun AssetEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("category", category); put("scope", scope)
        put("purchasePrice", purchasePrice); put("purchaseDate", purchaseDate); put("currentValue", currentValue)
        put("location", location); put("note", note); put("photoPath", photoPath ?: JSONObject.NULL)
        put("isArchived", isArchived); put("purchaseWalletId", purchaseWalletId ?: JSONObject.NULL)
        put("purchaseTransactionId", purchaseTransactionId ?: JSONObject.NULL)
        put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun AssetValueHistoryEntity.toJson() = JSONObject().apply {
        put("id", id); put("assetId", assetId); put("recordedValue", recordedValue)
        put("recordedAt", recordedAt); put("note", note)
    }

    private fun SavingsGoalEntity.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("targetAmount", targetAmount)
        put("targetDate", targetDate ?: JSONObject.NULL); put("scope", scope)
        put("colorHex", colorHex); put("iconKey", iconKey); put("note", note)
        put("isArchived", isArchived); put("createdAt", createdAt); put("updatedAt", updatedAt)
    }

    private fun SavingsContributionEntity.toJson() = JSONObject().apply {
        put("id", id); put("goalId", goalId); put("walletId", walletId ?: JSONObject.NULL)
        put("direction", direction); put("amount", amount); put("occurredAt", occurredAt)
        put("note", note); put("transactionId", transactionId ?: JSONObject.NULL)
    }

    // ===== JSON Deserializers =====
    private fun JSONObject.toWallet() = WalletEntity(
        id = getLong("id"), name = getString("name"), type = getString("type"),
        initialBalance = getLong("initialBalance"), colorHex = getLong("colorHex"),
        iconKey = getString("iconKey"), note = optString("note", ""),
        isArchived = optBoolean("isArchived", false),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toCategory() = CategoryEntity(
        id = getLong("id"), name = getString("name"), kind = getString("kind"),
        scope = optString("scope", "COMBINED"), iconKey = optString("iconKey", "category"),
        colorHex = optLong("colorHex", 0xFF10B981),
        isSystem = optBoolean("isSystem", false), isArchived = optBoolean("isArchived", false)
    )

    private fun JSONObject.toTransaction() = TransactionEntity(
        id = getLong("id"), type = getString("type"), scope = getString("scope"),
        amount = getLong("amount"), walletId = getLong("walletId"),
        destinationWalletId = optLongOrNull("destinationWalletId"),
        categoryId = optLongOrNull("categoryId"), title = getString("title"),
        tags = optString("tags", ""), note = optString("note", ""),
        occurredAt = getLong("occurredAt"),
        attachmentPath = optStringOrNull("attachmentPath"),
        relatedDebtId = optLongOrNull("relatedDebtId"),
        relatedAssetId = optLongOrNull("relatedAssetId"),
        relatedSavingsId = optLongOrNull("relatedSavingsId"),
        recurringScheduleId = optLongOrNull("recurringScheduleId"),
        idempotencyKey = optStringOrNull("idempotencyKey"),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toDebt() = DebtEntity(
        id = getLong("id"), kind = getString("kind"), scope = optString("scope", "PERSONAL"),
        counterpartyName = getString("counterpartyName"), principalAmount = getLong("principalAmount"),
        interestRateBps = optInt("interestRateBps", 0), startDate = getLong("startDate"),
        dueDate = getLong("dueDate"), walletId = optLongOrNull("walletId"),
        initialTransactionId = optLongOrNull("initialTransactionId"),
        note = optString("note", ""), status = optString("status", "ACTIVE"),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toDebtPayment() = DebtPaymentEntity(
        id = getLong("id"), debtId = getLong("debtId"), walletId = getLong("walletId"),
        principalPaid = getLong("principalPaid"), interestOrFeePaid = optLong("interestOrFeePaid", 0L),
        paidAt = getLong("paidAt"), note = optString("note", ""),
        transactionPrincipalId = optLongOrNull("transactionPrincipalId"),
        transactionInterestId = optLongOrNull("transactionInterestId")
    )

    private fun JSONObject.toBudget() = BudgetEntity(
        id = getLong("id"), yearMonth = getString("yearMonth"), scope = getString("scope"),
        categoryId = optLongOrNull("categoryId"), limitAmount = getLong("limitAmount"),
        note = optString("note", ""),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toRecurring() = RecurringTransactionEntity(
        id = getLong("id"), title = getString("title"), type = getString("type"),
        scope = getString("scope"), amount = getLong("amount"), walletId = getLong("walletId"),
        destinationWalletId = optLongOrNull("destinationWalletId"),
        categoryId = optLongOrNull("categoryId"), frequency = getString("frequency"),
        intervalDays = optInt("intervalDays", 1), startDate = getLong("startDate"),
        endDate = optLongOrNull("endDate"), nextDueDate = getLong("nextDueDate"),
        isActive = optBoolean("isActive", true), reminderEnabled = optBoolean("reminderEnabled", true),
        note = optString("note", ""), tags = optString("tags", ""),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toRecurringLog() = RecurringExecutionLogEntity(
        id = getLong("id"), scheduleId = getLong("scheduleId"),
        dueDateEpochDay = getLong("dueDateEpochDay"), idempotencyKey = getString("idempotencyKey"),
        generatedTransactionId = getLong("generatedTransactionId"), executedAt = getLong("executedAt")
    )

    private fun JSONObject.toAsset() = AssetEntity(
        id = getLong("id"), name = getString("name"), category = getString("category"),
        scope = optString("scope", "PERSONAL"), purchasePrice = getLong("purchasePrice"),
        purchaseDate = getLong("purchaseDate"), currentValue = getLong("currentValue"),
        location = optString("location", ""), note = optString("note", ""),
        photoPath = optStringOrNull("photoPath"), isArchived = optBoolean("isArchived", false),
        purchaseWalletId = optLongOrNull("purchaseWalletId"),
        purchaseTransactionId = optLongOrNull("purchaseTransactionId"),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toAssetHistory() = AssetValueHistoryEntity(
        id = getLong("id"), assetId = getLong("assetId"), recordedValue = getLong("recordedValue"),
        recordedAt = getLong("recordedAt"), note = optString("note", "")
    )

    private fun JSONObject.toSavingsGoal() = SavingsGoalEntity(
        id = getLong("id"), name = getString("name"), targetAmount = getLong("targetAmount"),
        targetDate = optLongOrNull("targetDate"), scope = optString("scope", "PERSONAL"),
        colorHex = optLong("colorHex", 0xFF10B981), iconKey = optString("iconKey", "savings"),
        note = optString("note", ""), isArchived = optBoolean("isArchived", false),
        createdAt = optLong("createdAt", 0L), updatedAt = optLong("updatedAt", 0L)
    )

    private fun JSONObject.toSavingsContribution() = SavingsContributionEntity(
        id = getLong("id"), goalId = getLong("goalId"), walletId = optLongOrNull("walletId"),
        direction = getString("direction"), amount = getLong("amount"),
        occurredAt = getLong("occurredAt"), note = optString("note", ""),
        transactionId = optLongOrNull("transactionId")
    )
}
