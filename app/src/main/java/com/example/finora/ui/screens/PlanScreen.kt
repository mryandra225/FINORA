package com.example.finora.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.finora.data.local.BudgetEntity
import com.example.finora.data.local.CategoryKind
import com.example.finora.data.local.DebtEntity
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.RecurrenceFrequency
import com.example.finora.data.local.RecurringTransactionEntity
import com.example.finora.data.local.TransactionType
import com.example.finora.data.repository.BudgetAlertLevel
import com.example.finora.data.repository.DebtProgress
import com.example.finora.data.repository.FinanceCalculator
import com.example.finora.ui.components.ConfirmActionDialog
import com.example.finora.ui.components.EmptyStateView
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.FinoraProgressBar
import com.example.finora.ui.components.MoneyInputField
import com.example.finora.ui.components.MoneyText
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.formatDate
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.components.formatYearMonth
import com.example.finora.ui.components.parseRupiahDigits
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.WarningAmber
import java.time.YearMonth
import java.util.concurrent.TimeUnit

@Composable
fun PlanScreen(
    state: FinoraUiState,
    onAddDebt: (DebtEntity, Boolean) -> Unit,
    onRecordDebtPayment: (Long, Long, Long, Long, Long, String) -> Unit,
    onDeleteDebt: (Long) -> Unit,
    onSaveBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    onCopyPrevBudgets: (String) -> Unit,
    onSaveRecurring: (RecurringTransactionEntity) -> Unit,
    onToggleRecurring: (Long, Boolean) -> Unit,
    onDeleteRecurring: (Long) -> Unit,
    onRunRecurringNow: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDebt by remember { mutableStateOf(false) }
    var payingDebt by remember { mutableStateOf<DebtProgress?>(null) }
    var deletingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var showAddBudget by remember { mutableStateOf(false) }
    var showAddRecurring by remember { mutableStateOf(false) }
    var selectedMonth by remember { mutableStateOf(FinanceCalculator.currentYearMonth()) }

    val tabs = listOf("Utang/Piutang", "Anggaran", "Berulang")

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = {
                when (selectedTab) {
                    0 -> showAddDebt = true
                    1 -> showAddBudget = true
                    2 -> {
                        if (state.activeWallets.isEmpty()) onShowMessage("Buat dompet terlebih dahulu")
                        else showAddRecurring = true
                    }
                }
            }) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah item rencana")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                0 -> DebtTabContent(
                    state = state,
                    onPay = { payingDebt = it },
                    onDelete = { deletingDebt = it },
                    onAdd = { showAddDebt = true }
                )
                1 -> BudgetTabContent(
                    state = state,
                    selectedMonth = selectedMonth,
                    onChangeMonth = { selectedMonth = it },
                    onCopyPrev = { onCopyPrevBudgets(selectedMonth) },
                    onDelete = onDeleteBudget,
                    onAdd = { showAddBudget = true }
                )
                2 -> RecurringTabContent(
                    state = state,
                    onToggle = onToggleRecurring,
                    onDelete = onDeleteRecurring,
                    onRunNow = onRunRecurringNow,
                    onAdd = {
                        if (state.activeWallets.isEmpty()) onShowMessage("Buat dompet terlebih dahulu")
                        else showAddRecurring = true
                    }
                )
            }
        }
    }

    if (showAddDebt) {
        AddDebtDialog(
            state = state,
            onSave = { debt, recordCash ->
                onAddDebt(debt, recordCash)
                showAddDebt = false
            },
            onDismiss = { showAddDebt = false },
            onShowMessage = onShowMessage
        )
    }

    payingDebt?.let { dp ->
        DebtPaymentDialog(
            progress = dp,
            state = state,
            onSave = { walletId, principal, interest, note ->
                onRecordDebtPayment(dp.debt.id, walletId, principal, interest, System.currentTimeMillis(), note)
                payingDebt = null
            },
            onDismiss = { payingDebt = null },
            onShowMessage = onShowMessage
        )
    }

    deletingDebt?.let { d ->
        ConfirmActionDialog(
            title = "Hapus Catatan?",
            message = "Hapus catatan ${if (d.kind == DebtKind.DEBT) "utang" else "piutang"} dengan ${d.counterpartyName}?",
            onConfirm = { onDeleteDebt(d.id); deletingDebt = null },
            onDismiss = { deletingDebt = null }
        )
    }

    if (showAddBudget) {
        AddBudgetDialog(
            yearMonth = selectedMonth,
            state = state,
            onSave = { onSaveBudget(it); showAddBudget = false },
            onDismiss = { showAddBudget = false },
            onShowMessage = onShowMessage
        )
    }

    if (showAddRecurring) {
        AddRecurringDialog(
            state = state,
            onSave = { onSaveRecurring(it); showAddRecurring = false },
            onDismiss = { showAddRecurring = false },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun DebtTabContent(
    state: FinoraUiState,
    onPay: (DebtProgress) -> Unit,
    onDelete: (DebtEntity) -> Unit,
    onAdd: () -> Unit
) {
    var filterKind by remember { mutableStateOf<String?>(null) }
    val items = state.debtProgressList.filter { filterKind == null || it.debt.kind == filterKind }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FinoraCard(modifier = Modifier.weight(1f)) {
                    Text("Total Sisa Utang", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(state.netWorth.totalDebts, hide = state.settings.hideBalances, color = ExpenseRose)
                }
                FinoraCard(modifier = Modifier.weight(1f)) {
                    Text("Total Sisa Piutang", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(state.netWorth.totalReceivables, hide = state.settings.hideBalances, color = IncomeGreen)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filterKind == null, onClick = { filterKind = null }, label = { Text("Semua") })
                FilterChip(selected = filterKind == DebtKind.DEBT, onClick = { filterKind = DebtKind.DEBT }, label = { Text("Utang") })
                FilterChip(selected = filterKind == DebtKind.RECEIVABLE, onClick = { filterKind = DebtKind.RECEIVABLE }, label = { Text("Piutang") })
            }
        }
        if (items.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.Payments,
                    title = "Belum Ada Utang / Piutang",
                    subtitle = "Pokok utang dan piutang dipisahkan dari pendapatan & pengeluaran operasional.",
                    actionLabel = "Tambah Catatan",
                    onAction = onAdd
                )
            }
        } else {
            items(items, key = { it.debt.id }) { dp ->
                val isDebt = dp.debt.kind == DebtKind.DEBT
                val accent = if (dp.status == DebtStatus.PAID) IncomeGreen else if (isDebt) ExpenseRose else IncomeGreen
                val payments = state.debtPayments.filter { it.debtId == dp.debt.id }

                FinoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dp.debt.counterpartyName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${if (isDebt) "Utang" else "Piutang"} · ${FinanceScope.label(dp.debt.scope)} · JT ${formatDate(dp.debt.dueDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(DebtStatus.label(dp.status), accent)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Sisa Pokok", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(dp.remainingPrincipal, hide = state.settings.hideBalances, style = MoneyMediumStyle, color = accent)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Awal ${formatRupiah(dp.debt.principalAmount, hide = state.settings.hideBalances)}", style = MaterialTheme.typography.labelSmall)
                            if (dp.interestPaid > 0L) {
                                Text("Bunga/biaya: ${formatRupiah(dp.interestPaid, hide = state.settings.hideBalances)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FinoraProgressBar(dp.percentPaid, accent)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${payments.size} riwayat pembayaran", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            IconButton(onClick = { onDelete(dp.debt) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Hapus", modifier = Modifier.size(18.dp))
                            }
                            if (dp.status != DebtStatus.PAID && state.activeWallets.isNotEmpty()) {
                                OutlinedButton(onClick = { onPay(dp) }) {
                                    Text(if (isDebt) "Bayar" else "Terima")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun BudgetTabContent(
    state: FinoraUiState,
    selectedMonth: String,
    onChangeMonth: (String) -> Unit,
    onCopyPrev: () -> Unit,
    onDelete: (Long) -> Unit,
    onAdd: () -> Unit
) {
    val items = state.budgetProgressList.filter { it.budget.yearMonth == selectedMonth }
    val catNames = state.categories.associate { it.id to it.name }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = {
                    onChangeMonth(YearMonth.parse(selectedMonth).minusMonths(1).toString())
                }) { Text("◀") }
                Text(formatYearMonth(selectedMonth), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = {
                    onChangeMonth(YearMonth.parse(selectedMonth).plusMonths(1).toString())
                }) { Text("▶") }
            }
        }
        item {
            OutlinedButton(onClick = onCopyPrev, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Salin Anggaran Bulan Sebelumnya")
            }
        }
        if (items.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.PieChart,
                    title = "Belum Ada Anggaran",
                    subtitle = "Atur batas pengeluaran bulanan pribadi, usaha, atau gabungan dengan peringatan 80%, 90%, dan 100%.",
                    actionLabel = "Tambah Anggaran",
                    onAction = onAdd
                )
            }
        } else {
            items(items, key = { it.budget.id }) { bp ->
                val color = when (bp.alertLevel) {
                    BudgetAlertLevel.EXCEEDED_100 -> MaterialTheme.colorScheme.error
                    BudgetAlertLevel.CRITICAL_90 -> ExpenseRose
                    BudgetAlertLevel.WARNING_80 -> WarningAmber
                    BudgetAlertLevel.NORMAL -> IncomeGreen
                }
                val title = bp.budget.categoryId?.let { catNames[it] } ?: "Semua Kategori"
                FinoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Text(FinanceScope.label(bp.budget.scope), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill("${bp.usagePercent}%", color)
                            IconButton(onClick = { onDelete(bp.budget.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Hapus anggaran", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    FinoraProgressBar(bp.usagePercent, color)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Terpakai: ${formatRupiah(bp.spentAmount, hide = state.settings.hideBalances)}", style = MaterialTheme.typography.labelSmall)
                        Text("Sisa: ${formatRupiah(bp.remainingAmount, hide = state.settings.hideBalances)}", style = MaterialTheme.typography.labelSmall, color = color)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun RecurringTabContent(
    state: FinoraUiState,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onRunNow: () -> Unit,
    onAdd: () -> Unit
) {
    val walletNames = state.wallets.associate { it.id to it.name }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OutlinedButton(onClick = onRunNow, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Proses Jadwal Jatuh Tempo Sekarang")
            }
        }
        if (state.recurringSchedules.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.Repeat,
                    title = "Belum Ada Transaksi Berulang",
                    subtitle = "Jadwalkan gaji, sewa, listrik, internet, atau cicilan secara idempoten (anti duplikat).",
                    actionLabel = "Tambah Jadwal",
                    onAction = onAdd
                )
            }
        } else {
            items(state.recurringSchedules, key = { it.id }) { r ->
                FinoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${RecurrenceFrequency.label(r.frequency, r.intervalDays)} · ${walletNames[r.walletId] ?: "-"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Berikutnya: ${formatDate(r.nextDueDate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(checked = r.isActive, onCheckedChange = { onToggle(r.id, it) })
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MoneyText(r.amount, hide = state.settings.hideBalances, style = MoneyMediumStyle)
                        IconButton(onClick = { onDelete(r.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Hapus jadwal", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (state.recurringLogs.isNotEmpty()) {
            item {
                Text("Riwayat Eksekusi (${state.recurringLogs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(state.recurringLogs.take(10), key = { it.id }) { log ->
                Text(
                    "Kunci: ${log.idempotencyKey} · ${formatDate(log.executedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun AddDebtDialog(
    state: FinoraUiState,
    onSave: (DebtEntity, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var kind by remember { mutableStateOf(DebtKind.DEBT) }
    var scope by remember { mutableStateOf(FinanceScope.PERSONAL) }
    var counterparty by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var interestPctText by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }
    var daysUntilDue by remember { mutableStateOf("30") }
    var recordCash by remember { mutableStateOf(state.activeWallets.isNotEmpty()) }
    var walletId by remember { mutableStateOf(state.activeWallets.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Utang / Piutang") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == DebtKind.DEBT, onClick = { kind = DebtKind.DEBT }, label = { Text("Utang") })
                    FilterChip(selected = kind == DebtKind.RECEIVABLE, onClick = { kind = DebtKind.RECEIVABLE }, label = { Text("Piutang") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = scope == FinanceScope.PERSONAL, onClick = { scope = FinanceScope.PERSONAL }, label = { Text("Pribadi") })
                    FilterChip(selected = scope == FinanceScope.BUSINESS, onClick = { scope = FinanceScope.BUSINESS }, label = { Text("Usaha") })
                }
                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    label = { Text(if (kind == DebtKind.DEBT) "Pemberi Pinjaman" else "Nama Peminjam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                MoneyInputField(value = amountText, onValueChange = { amountText = it }, label = "Nominal Pokok")
                OutlinedTextField(
                    value = interestPctText,
                    onValueChange = { interestPctText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Bunga Opsional (% / tahun)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = daysUntilDue,
                    onValueChange = { daysUntilDue = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Jatuh Tempo (hari dari sekarang)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.activeWallets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Catat arus kas di dompet", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = recordCash, onCheckedChange = { recordCash = it })
                    }
                    if (recordCash) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.activeWallets, key = { it.id }) { w ->
                                FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = parseRupiahDigits(amountText)
                if (counterparty.isBlank() || amt <= 0L) {
                    onShowMessage("Nama pihak dan nominal pokok wajib diisi")
                    return@Button
                }
                val now = System.currentTimeMillis()
                val days = daysUntilDue.toLongOrNull()?.coerceAtLeast(1L) ?: 30L
                val bps = (interestPctText.toIntOrNull() ?: 0) * 100
                onSave(
                    DebtEntity(
                        kind = kind,
                        scope = scope,
                        counterpartyName = counterparty.trim(),
                        principalAmount = amt,
                        interestRateBps = bps,
                        startDate = now,
                        dueDate = now + TimeUnit.DAYS.toMillis(days),
                        walletId = if (recordCash) walletId else null,
                        note = note.trim()
                    ),
                    recordCash && walletId != null
                )
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun DebtPaymentDialog(
    progress: DebtProgress,
    state: FinoraUiState,
    onSave: (Long, Long, Long, String) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var walletId by remember { mutableLongStateOf(state.activeWallets.firstOrNull()?.id ?: 0L) }
    var principalText by remember { mutableStateOf(progress.remainingPrincipal.toString()) }
    var interestText by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (progress.debt.kind == DebtKind.DEBT) "Bayar Utang" else "Terima Piutang") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sisa pokok: ${formatRupiah(progress.remainingPrincipal)}", style = MaterialTheme.typography.bodyMedium)
                MoneyInputField(value = principalText, onValueChange = { principalText = it }, label = "Nominal Pokok")
                MoneyInputField(value = interestText, onValueChange = { interestText = it }, label = "Bunga / Biaya (dicatat terpisah)")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.activeWallets, key = { it.id }) { w ->
                        FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = parseRupiahDigits(principalText)
                val i = parseRupiahDigits(interestText)
                if (p <= 0L && i <= 0L) {
                    onShowMessage("Masukkan nominal pembayaran")
                    return@Button
                }
                onSave(walletId, p, i, note.trim())
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun AddBudgetDialog(
    yearMonth: String,
    state: FinoraUiState,
    onSave: (BudgetEntity) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var scope by remember { mutableStateOf(FinanceScope.COMBINED) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var limitText by remember { mutableStateOf("") }
    val expCats = state.categories.filter { it.kind == CategoryKind.EXPENSE }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Anggaran ($yearMonth)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(FinanceScope.COMBINED to "Gabungan", FinanceScope.PERSONAL to "Pribadi", FinanceScope.BUSINESS to "Usaha")) { (k, label) ->
                        FilterChip(selected = scope == k, onClick = { scope = k }, label = { Text(label) })
                    }
                }
                Text("Kategori (opsional = semua)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = categoryId == null, onClick = { categoryId = null }, label = { Text("Semua") })
                    }
                    items(expCats, key = { it.id }) { c ->
                        FilterChip(selected = categoryId == c.id, onClick = { categoryId = c.id }, label = { Text(c.name) })
                    }
                }
                MoneyInputField(value = limitText, onValueChange = { limitText = it }, label = "Batas Anggaran Bulanan")
            }
        },
        confirmButton = {
            Button(onClick = {
                val limit = parseRupiahDigits(limitText)
                if (limit <= 0L) { onShowMessage("Batas harus lebih dari Rp0"); return@Button }
                onSave(BudgetEntity(yearMonth = yearMonth, scope = scope, categoryId = categoryId, limitAmount = limit))
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun AddRecurringDialog(
    state: FinoraUiState,
    onSave: (RecurringTransactionEntity) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var scope by remember { mutableStateOf(FinanceScope.PERSONAL) }
    var amountText by remember { mutableStateOf("") }
    var walletId by remember { mutableLongStateOf(state.activeWallets.firstOrNull()?.id ?: 0L) }
    var freq by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
    var intervalDaysText by remember { mutableStateOf("14") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jadwal Transaksi Berulang") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Jadwal (cth: Gaji, Listrik)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = type == TransactionType.EXPENSE, onClick = { type = TransactionType.EXPENSE }, label = { Text("Pengeluaran") })
                    FilterChip(selected = type == TransactionType.INCOME, onClick = { type = TransactionType.INCOME }, label = { Text("Pemasukan") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = scope == FinanceScope.PERSONAL, onClick = { scope = FinanceScope.PERSONAL }, label = { Text("Pribadi") })
                    FilterChip(selected = scope == FinanceScope.BUSINESS, onClick = { scope = FinanceScope.BUSINESS }, label = { Text("Usaha") })
                }
                MoneyInputField(value = amountText, onValueChange = { amountText = it }, label = "Nominal")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.activeWallets, key = { it.id }) { w ->
                        FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RecurrenceFrequency.all) { f ->
                        FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(RecurrenceFrequency.label(f)) })
                    }
                }
                if (freq == RecurrenceFrequency.CUSTOM_DAYS) {
                    OutlinedTextField(
                        value = intervalDaysText,
                        onValueChange = { intervalDaysText = it.filter { c -> c.isDigit() } },
                        label = { Text("Interval Hari") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = parseRupiahDigits(amountText)
                if (title.isBlank() || amt <= 0L || walletId == 0L) {
                    onShowMessage("Lengkapi nama jadwal, nominal, dan dompet")
                    return@Button
                }
                val now = System.currentTimeMillis()
                val interval = intervalDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                onSave(
                    RecurringTransactionEntity(
                        title = title.trim(),
                        type = type,
                        scope = scope,
                        amount = amt,
                        walletId = walletId,
                        frequency = freq,
                        intervalDays = interval,
                        startDate = now,
                        nextDueDate = now,
                        isActive = true,
                        reminderEnabled = true
                    )
                )
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
