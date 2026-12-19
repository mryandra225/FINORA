package com.example.finora.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.CategoryKind
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.storage.MediaStorageHelper
import com.example.finora.ui.components.ConfirmActionDialog
import com.example.finora.ui.components.EmptyStateView
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.MoneyInputField
import com.example.finora.ui.components.ScopeFilterBar
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.formatDate
import com.example.finora.ui.components.formatDateTime
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.components.parseRupiahDigits
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.TransferBlue
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun TransactionsScreen(
    state: FinoraUiState,
    selectedScope: String,
    initialAddType: String?,
    onConsumeInitialAddType: () -> Unit,
    mediaStorage: MediaStorageHelper,
    onScopeChange: (String) -> Unit,
    onSaveTransaction: (TransactionEntity, String?) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterWalletId by remember { mutableStateOf<Long?>(null) }
    var filterType by remember { mutableStateOf<String?>(null) }
    var filterDateRange by remember { mutableStateOf("ALL") } // ALL, TODAY, 7D, MONTH

    var showFormDialog by remember { mutableStateOf(false) }
    var formInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var detailTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var confirmDeleteTx by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(initialAddType) {
        if (initialAddType != null) {
            editingTx = null
            formInitialType = initialAddType
            showFormDialog = true
            onConsumeInitialAddType()
        }
    }

    val walletNames = state.wallets.associate { it.id to it.name }
    val categoryNames = state.categories.associate { it.id to it.name }
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val minTimestamp = when (filterDateRange) {
        "TODAY" -> LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        "7D" -> LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        "MONTH" -> LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        else -> Long.MIN_VALUE
    }

    val filtered = state.transactions.filter { tx ->
        val scopeMatch = selectedScope == FinanceScope.COMBINED || tx.scope == selectedScope
        val walletMatch = filterWalletId == null || tx.walletId == filterWalletId || tx.destinationWalletId == filterWalletId
        val typeMatch = filterType == null || tx.type == filterType
        val dateMatch = tx.occurredAt in minTimestamp..Long.MAX_VALUE
        val q = searchQuery.trim().lowercase()
        val searchMatch = q.isEmpty() ||
            tx.title.lowercase().contains(q) ||
            tx.note.lowercase().contains(q) ||
            tx.tags.lowercase().contains(q) ||
            (categoryNames[tx.categoryId]?.lowercase()?.contains(q) == true)
        scopeMatch && walletMatch && typeMatch && dateMatch && searchMatch
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (state.activeWallets.isEmpty()) {
                        onShowMessage("Tambahkan dompet terlebih dahulu sebelum mencatat transaksi")
                    } else {
                        editingTx = null
                        formInitialType = TransactionType.EXPENSE
                        showFormDialog = true
                    }
                },
                modifier = Modifier.testTag("fab_add_transaction")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah transaksi")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ScopeFilterBar(selectedScope = selectedScope, onSelect = onScopeChange)
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari judul, catatan, tag, atau kategori...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Hapus pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().testTag("tx_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ranges = listOf("ALL" to "Semua Waktu", "TODAY" to "Hari Ini", "7D" to "7 Hari", "MONTH" to "Bulan Ini")
                    items(ranges) { (k, label) ->
                        FilterChip(selected = filterDateRange == k, onClick = { filterDateRange = k }, label = { Text(label) })
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val types = listOf(
                        null to "Semua Jenis",
                        TransactionType.INCOME to "Pemasukan",
                        TransactionType.EXPENSE to "Pengeluaran",
                        TransactionType.TRANSFER to "Transfer"
                    )
                    items(types) { (k, label) ->
                        FilterChip(selected = filterType == k, onClick = { filterType = k }, label = { Text(label) })
                    }
                    items(state.wallets, key = { "wf_${it.id}" }) { w ->
                        FilterChip(
                            selected = filterWalletId == w.id,
                            onClick = { filterWalletId = if (filterWalletId == w.id) null else w.id },
                            label = { Text(w.name) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.ReceiptLong,
                        title = "Tidak Ada Transaksi",
                        subtitle = if (state.transactions.isEmpty())
                            "Catat pemasukan, pengeluaran, atau transfer antar-dompet Anda."
                        else
                            "Tidak ada transaksi yang cocok dengan filter saat ini.",
                        actionLabel = if (state.activeWallets.isNotEmpty()) "Tambah Transaksi" else null,
                        onAction = if (state.activeWallets.isNotEmpty()) {
                            { editingTx = null; formInitialType = TransactionType.EXPENSE; showFormDialog = true }
                        } else null
                    )
                }
            } else {
                items(filtered, key = { it.id }) { tx ->
                    val isIn = tx.type == TransactionType.INCOME ||
                        tx.type == TransactionType.ADJUSTMENT_IN ||
                        tx.type == TransactionType.DEBT_RECEIVED ||
                        tx.type == TransactionType.RECEIVABLE_PRINCIPAL_RECEIPT ||
                        tx.type == TransactionType.RECEIVABLE_INTEREST_INCOME ||
                        tx.type == TransactionType.SAVINGS_WITHDRAW
                    val isTransfer = tx.type == TransactionType.TRANSFER
                    val amtColor = when {
                        isTransfer -> TransferBlue
                        isIn -> IncomeGreen
                        else -> ExpenseRose
                    }
                    val sign = if (isTransfer) "" else if (isIn) "+" else "-"
                    val walletLabel = if (isTransfer && tx.destinationWalletId != null) {
                        "${walletNames[tx.walletId] ?: "-"} → ${walletNames[tx.destinationWalletId] ?: "-"}"
                    } else {
                        walletNames[tx.walletId] ?: "-"
                    }

                    FinoraCard(onClick = { detailTx = tx }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        tx.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!tx.attachmentPath.isNullOrBlank()) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Outlined.AttachFile,
                                            contentDescription = "Ada lampiran struk",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "$walletLabel · ${formatDateTime(tx.occurredAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(FinanceScope.label(tx.scope), MaterialTheme.colorScheme.secondary)
                                    val catName = categoryNames[tx.categoryId] ?: TransactionType.label(tx.type)
                                    StatusPill(catName, amtColor)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$sign${formatRupiah(tx.amount, hide = state.settings.hideBalances)}",
                                style = MoneyMediumStyle,
                                color = amtColor
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showFormDialog) {
        TransactionFormDialog(
            initial = editingTx,
            defaultType = formInitialType,
            wallets = state.activeWallets.ifEmpty { state.wallets },
            categories = state.categories,
            mediaStorage = mediaStorage,
            onSave = { tx, oldPath ->
                onSaveTransaction(tx, oldPath)
                showFormDialog = false
            },
            onDismiss = { showFormDialog = false },
            onShowMessage = onShowMessage
        )
    }

    detailTx?.let { tx ->
        TransactionDetailDialog(
            tx = tx,
            walletName = walletNames[tx.walletId] ?: "-",
            destWalletName = tx.destinationWalletId?.let { walletNames[it] },
            categoryName = tx.categoryId?.let { categoryNames[it] },
            onEdit = {
                detailTx = null
                editingTx = tx
                formInitialType = tx.type
                showFormDialog = true
            },
            onDelete = {
                detailTx = null
                confirmDeleteTx = tx
            },
            onDismiss = { detailTx = null }
        )
    }

    confirmDeleteTx?.let { tx ->
        ConfirmActionDialog(
            title = "Hapus Transaksi?",
            message = "Transaksi \"${tx.title}\" (${formatRupiah(tx.amount)}) akan dihapus dan saldo dompet akan diperbarui otomatis.",
            confirmLabel = "Hapus",
            onConfirm = {
                onDeleteTransaction(tx.id)
                confirmDeleteTx = null
            },
            onDismiss = { confirmDeleteTx = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionFormDialog(
    initial: TransactionEntity?,
    defaultType: String,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    mediaStorage: MediaStorageHelper,
    onSave: (TransactionEntity, String?) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val isEditableCoreType = initial == null ||
        initial.type == TransactionType.INCOME ||
        initial.type == TransactionType.EXPENSE ||
        initial.type == TransactionType.TRANSFER

    var type by remember { mutableStateOf(initial?.type ?: defaultType) }
    var scope by remember { mutableStateOf(initial?.scope ?: FinanceScope.PERSONAL) }
    var amountText by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var walletId by remember { mutableLongStateOf(initial?.walletId ?: wallets.firstOrNull()?.id ?: 0L) }
    var destWalletId by remember {
        mutableStateOf(initial?.destinationWalletId ?: wallets.firstOrNull { it.id != walletId }?.id)
    }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var tags by remember { mutableStateOf(initial?.tags ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var occurredAt by remember { mutableLongStateOf(initial?.occurredAt ?: System.currentTimeMillis()) }
    var attachmentPath by remember { mutableStateOf(initial?.attachmentPath) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val saved = mediaStorage.saveImageFromUri(uri, "receipts")
            if (saved != null) {
                attachmentPath = saved
                onShowMessage("Foto struk disimpan ke penyimpanan privat")
            } else {
                onShowMessage("Gagal menyimpan foto struk")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            val saved = mediaStorage.saveImageFromUri(Uri.fromFile(file), "receipts")
            file.delete()
            if (saved != null) {
                attachmentPath = saved
                onShowMessage("Foto struk dari kamera disimpan")
            }
        } else {
            file?.delete()
        }
        pendingCameraFile = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = mediaStorage.createCameraCaptureUri()
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            onShowMessage("Izin kamera diperlukan untuk memotret struk")
        }
    }

    val relevantCategories = categories.filter {
        when (type) {
            TransactionType.INCOME -> it.kind == CategoryKind.INCOME
            TransactionType.EXPENSE -> it.kind == CategoryKind.EXPENSE
            else -> false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Catat Transaksi" else "Ubah Transaksi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isEditableCoreType) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            TransactionType.INCOME to "Masuk",
                            TransactionType.EXPENSE to "Keluar",
                            TransactionType.TRANSFER to "Transfer"
                        ).forEach { (k, label) ->
                            FilterChip(
                                selected = type == k,
                                onClick = {
                                    type = k
                                    categoryId = null
                                    if (k == TransactionType.TRANSFER && destWalletId == walletId) {
                                        destWalletId = wallets.firstOrNull { it.id != walletId }?.id
                                    }
                                },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Scope PERSONAL vs BUSINESS
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scope == FinanceScope.PERSONAL,
                        onClick = { scope = FinanceScope.PERSONAL },
                        label = { Text("Pribadi") }
                    )
                    FilterChip(
                        selected = scope == FinanceScope.BUSINESS,
                        onClick = { scope = FinanceScope.BUSINESS },
                        label = { Text("Usaha") }
                    )
                }

                MoneyInputField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = "Nominal (IDR)",
                    modifier = Modifier.testTag("tx_amount_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul / Keterangan Singkat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_title_input")
                )

                Text(if (type == TransactionType.TRANSFER) "Dompet Asal" else "Dompet", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(wallets, key = { "w1_${it.id}" }) { w ->
                        FilterChip(
                            selected = walletId == w.id,
                            onClick = {
                                walletId = w.id
                                if (destWalletId == w.id) {
                                    destWalletId = wallets.firstOrNull { it.id != w.id }?.id
                                }
                            },
                            label = { Text(w.name) }
                        )
                    }
                }

                if (type == TransactionType.TRANSFER) {
                    Text("Dompet Tujuan", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(wallets.filter { it.id != walletId }, key = { "w2_${it.id}" }) { w ->
                            FilterChip(
                                selected = destWalletId == w.id,
                                onClick = { destWalletId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                } else if (relevantCategories.isNotEmpty()) {
                    Text("Kategori", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(relevantCategories, key = { "cat_${it.id}" }) { c ->
                            FilterChip(
                                selected = categoryId == c.id,
                                onClick = { categoryId = if (categoryId == c.id) null else c.id },
                                label = { Text(c.name) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                        Text(formatDate(occurredAt), maxLines = 1)
                    }
                    OutlinedButton(onClick = { showTimePicker = true }) {
                        val lt = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalTime()
                        Text("%02d:%02d".format(lt.hour, lt.minute))
                    }
                }

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tag (pisahkan koma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                // Attachment controls
                Text("Lampiran Foto Struk", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val (uri, file) = mediaStorage.createCameraCaptureUri()
                            pendingCameraFile = file
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }) {
                        Icon(Icons.Outlined.CameraAlt, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kamera")
                    }
                    OutlinedButton(onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Outlined.Image, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeri")
                    }
                }
                if (!attachmentPath.isNullOrBlank()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = File(attachmentPath!!),
                            contentDescription = "Pratinjau foto struk",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        IconButton(
                            onClick = { attachmentPath = null },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(50))
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Hapus foto", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = parseRupiahDigits(amountText)
                    if (amount <= 0L) {
                        onShowMessage("Nominal harus lebih dari Rp0")
                        return@Button
                    }
                    if (title.isBlank()) {
                        onShowMessage("Judul transaksi wajib diisi")
                        return@Button
                    }
                    if (type == TransactionType.TRANSFER && (destWalletId == null || destWalletId == walletId)) {
                        onShowMessage("Pilih dompet tujuan yang berbeda")
                        return@Button
                    }
                    val entity = (initial ?: TransactionEntity(
                        type = type,
                        scope = scope,
                        amount = amount,
                        walletId = walletId,
                        title = title.trim(),
                        occurredAt = occurredAt
                    )).copy(
                        type = type,
                        scope = scope,
                        amount = amount,
                        walletId = walletId,
                        destinationWalletId = if (type == TransactionType.TRANSFER) destWalletId else null,
                        categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                        title = title.trim(),
                        tags = tags.trim(),
                        note = note.trim(),
                        occurredAt = occurredAt,
                        attachmentPath = attachmentPath
                    )
                    onSave(entity, initial?.attachmentPath)
                },
                modifier = Modifier.testTag("save_tx_button")
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = occurredAt)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        val pickedDate = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
                        val oldTime = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalTime()
                        occurredAt = ZonedDateTime.of(pickedDate, oldTime, zone).toInstant().toEpochMilli()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Batal") } }
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val oldTime = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalTime()
        val state = rememberTimePickerState(initialHour = oldTime.hour, initialMinute = oldTime.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val date = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate()
                    occurredAt = ZonedDateTime.of(date, LocalTime.of(state.hour, state.minute), zone).toInstant().toEpochMilli()
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Batal") } },
            text = { TimePicker(state = state) }
        )
    }
}

@Composable
private fun TransactionDetailDialog(
    tx: TransactionEntity,
    walletName: String,
    destWalletName: String?,
    categoryName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tx.title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(formatRupiah(tx.amount), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Jenis: ${TransactionType.label(tx.type)}", style = MaterialTheme.typography.bodyMedium)
                Text("Lingkup: ${FinanceScope.label(tx.scope)}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (destWalletName != null) "Dompet: $walletName → $destWalletName" else "Dompet: $walletName",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!categoryName.isNullOrBlank()) {
                    Text("Kategori: $categoryName", style = MaterialTheme.typography.bodyMedium)
                }
                Text("Waktu: ${formatDateTime(tx.occurredAt)}", style = MaterialTheme.typography.bodyMedium)
                if (tx.tags.isNotBlank()) {
                    Text("Tag: ${tx.tags}", style = MaterialTheme.typography.bodyMedium)
                }
                if (tx.note.isNotBlank()) {
                    Text("Catatan: ${tx.note}", style = MaterialTheme.typography.bodyMedium)
                }
                if (!tx.attachmentPath.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Foto Struk", style = MaterialTheme.typography.labelLarge)
                    AsyncImage(
                        model = File(tx.attachmentPath),
                        contentDescription = "Foto struk transaksi",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ubah")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
