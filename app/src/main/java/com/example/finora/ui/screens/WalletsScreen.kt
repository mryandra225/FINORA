package com.example.finora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletEntity
import com.example.finora.data.local.WalletType
import com.example.finora.ui.components.EmptyStateView
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.MoneyInputField
import com.example.finora.ui.components.MoneyText
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.WalletBadgeDot
import com.example.finora.ui.components.formatDateTime
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.components.parseRupiahDigits
import com.example.finora.ui.components.walletTypeIcon
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.WalletPresetColors

@Composable
fun WalletsScreen(
    state: FinoraUiState,
    onSaveWallet: (WalletEntity) -> Unit,
    onArchiveWallet: (Long, Boolean) -> Unit,
    onAdjustBalance: (Long, Long, String) -> Unit
) {
    var showArchived by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<WalletEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var detailWallet by remember { mutableStateOf<WalletEntity?>(null) }
    var adjustWallet by remember { mutableStateOf<WalletEntity?>(null) }

    val displayed = if (showArchived) state.wallets else state.activeWallets
    val totalCash = state.netWorth.totalWalletCash

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingWallet = null; showAddDialog = true },
                modifier = Modifier.testTag("fab_add_wallet")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah dompet")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FinoraCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Text(
                        "Total Saldo Seluruh Dompet",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    MoneyText(
                        amount = totalCash,
                        hide = state.settings.hideBalances,
                        style = MoneyLargeStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Tampilkan dompet yang diarsipkan (${state.archivedWallets.size})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                    }
                }
            }

            if (displayed.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        title = "Belum Ada Dompet",
                        subtitle = "Buat dompet Tunai, Bank, E-Wallet, Tabungan, atau Kas Usaha pertama Anda.",
                        actionLabel = "Tambah Dompet",
                        onAction = { editingWallet = null; showAddDialog = true }
                    )
                }
            } else {
                items(displayed, key = { it.id }) { wallet ->
                    val currentBal = state.walletBalances[wallet.id] ?: wallet.initialBalance
                    val txCount = state.transactions.count {
                        it.walletId == wallet.id || it.destinationWalletId == wallet.id
                    }
                    FinoraCard(onClick = { detailWallet = wallet }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                WalletBadgeDot(wallet.colorHex, walletTypeIcon(wallet.type), sizeDp = 44)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(wallet.name, style = MaterialTheme.typography.titleMedium)
                                        if (wallet.isArchived) {
                                            Spacer(Modifier.width(6.dp))
                                            StatusPill("Arsip", MaterialTheme.colorScheme.outline)
                                        }
                                    }
                                    Text(
                                        "${WalletType.label(wallet.type)} · $txCount mutasi",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(
                                    amount = currentBal,
                                    hide = state.settings.hideBalances,
                                    style = MoneyMediumStyle
                                )
                                Text(
                                    "Awal: ${formatRupiah(wallet.initialBalance, hide = state.settings.hideBalances)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { adjustWallet = wallet }) {
                                Icon(Icons.Outlined.Tune, contentDescription = "Sesuaikan saldo", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { editingWallet = wallet; showAddDialog = true }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Ubah dompet", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onArchiveWallet(wallet.id, !wallet.isArchived) }) {
                                Icon(
                                    if (wallet.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                    contentDescription = if (wallet.isArchived) "Aktifkan" else "Arsipkan",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        WalletFormDialog(
            initial = editingWallet,
            onSave = {
                onSaveWallet(it)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    detailWallet?.let { w ->
        val bal = state.walletBalances[w.id] ?: w.initialBalance
        val mutations = state.transactions.filter { it.walletId == w.id || it.destinationWalletId == w.id }
        WalletDetailDialog(
            wallet = w,
            currentBalance = bal,
            mutations = mutations,
            hide = state.settings.hideBalances,
            onAdjust = {
                detailWallet = null
                adjustWallet = w
            },
            onDismiss = { detailWallet = null }
        )
    }

    adjustWallet?.let { w ->
        val currentBal = state.walletBalances[w.id] ?: w.initialBalance
        AdjustBalanceDialog(
            wallet = w,
            currentBalance = currentBal,
            onConfirm = { target, reason ->
                onAdjustBalance(w.id, target, reason)
                adjustWallet = null
            },
            onDismiss = { adjustWallet = null }
        )
    }
}

@Composable
private fun WalletFormDialog(
    initial: WalletEntity?,
    onSave: (WalletEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: WalletType.CASH) }
    var initialBalText by remember { mutableStateOf(initial?.initialBalance?.toString() ?: "0") }
    var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: WalletPresetColors.first()) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Dompet" else "Ubah Dompet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    label = { Text("Nama Dompet") },
                    isError = nameError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wallet_name_input")
                )
                Text("Jenis Dompet", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WalletType.all) { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(WalletType.label(t), maxLines = 1) }
                        )
                    }
                }
                MoneyInputField(
                    value = initialBalText,
                    onValueChange = { initialBalText = it },
                    label = "Saldo Awal"
                )
                Text("Warna Identitas", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WalletPresetColors) { c ->
                        val selected = colorHex == c
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = c }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                        return@Button
                    }
                    onSave(
                        (initial ?: WalletEntity(
                            name = name,
                            type = type,
                            initialBalance = 0L,
                            colorHex = colorHex,
                            iconKey = type.lowercase()
                        )).copy(
                            name = name.trim(),
                            type = type,
                            initialBalance = parseRupiahDigits(initialBalText),
                            colorHex = colorHex,
                            iconKey = type.lowercase(),
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_wallet_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun AdjustBalanceDialog(
    wallet: WalletEntity,
    currentBalance: Long,
    onConfirm: (Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var targetText by remember { mutableStateOf(currentBalance.coerceAtLeast(0L).toString()) }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Penyesuaian Saldo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Dompet: ${wallet.name}\nSaldo saat ini: ${formatRupiah(currentBalance)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                MoneyInputField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = "Saldo Sebenarnya"
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; error = false },
                    label = { Text("Alasan Penyesuaian (wajib)") },
                    placeholder = { Text("Contoh: Selisih kas fisik / biaya admin bank") },
                    isError = error,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (reason.isBlank()) {
                    error = true
                    return@Button
                }
                onConfirm(parseRupiahDigits(targetText), reason.trim())
            }) {
                Text("Simpan Penyesuaian")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun WalletDetailDialog(
    wallet: WalletEntity,
    currentBalance: Long,
    mutations: List<TransactionEntity>,
    hide: Boolean,
    onAdjust: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WalletBadgeDot(wallet.colorHex, walletTypeIcon(wallet.type), sizeDp = 36)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(wallet.name, style = MaterialTheme.typography.titleMedium)
                    Text(WalletType.label(wallet.type), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Saldo Saat Ini", style = MaterialTheme.typography.labelMedium)
                MoneyText(currentBalance, hide = hide, style = MoneyLargeStyle, color = MaterialTheme.colorScheme.primary)
                Text("Saldo Awal: ${formatRupiah(wallet.initialBalance, hide = hide)}", style = MaterialTheme.typography.bodySmall)
                if (wallet.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Catatan: ${wallet.note}", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
                Text("Riwayat Mutasi (${mutations.size})", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                if (mutations.isEmpty()) {
                    Text("Belum ada mutasi pada dompet ini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(mutations, key = { it.id }) { tx ->
                            val isIncomingTransfer = tx.type == TransactionType.TRANSFER && tx.destinationWalletId == wallet.id
                            val isPositive = isIncomingTransfer ||
                                tx.type == TransactionType.INCOME ||
                                tx.type == TransactionType.ADJUSTMENT_IN ||
                                tx.type == TransactionType.DEBT_RECEIVED ||
                                tx.type == TransactionType.RECEIVABLE_PRINCIPAL_RECEIPT ||
                                tx.type == TransactionType.RECEIVABLE_INTEREST_INCOME ||
                                tx.type == TransactionType.SAVINGS_WITHDRAW
                            val color = if (tx.type == TransactionType.TRANSFER) TransferBlue else if (isPositive) IncomeGreen else ExpenseRose
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(formatDateTime(tx.occurredAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "${if (isPositive) "+" else "-"}${formatRupiah(tx.amount, hide = hide)}",
                                    style = MoneyMediumStyle,
                                    color = color
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onAdjust) {
                Text("Sesuaikan Saldo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
