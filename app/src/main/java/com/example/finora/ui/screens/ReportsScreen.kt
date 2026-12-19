package com.example.finora.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.TransactionEntity
import com.example.finora.data.repository.FinanceCalculator
import com.example.finora.data.storage.MediaStorageHelper
import com.example.finora.ui.components.CategoryDonutChart
import com.example.finora.ui.components.CategorySlice
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.FinoraProgressBar
import com.example.finora.ui.components.MoneyText
import com.example.finora.ui.components.MonthlyBarPoint
import com.example.finora.ui.components.MonthlyTrendChart
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.WalletPresetColors
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val reportModes = listOf(
    "DAILY" to "Harian",
    "WEEKLY" to "Mingguan",
    "MONTHLY" to "Bulanan",
    "YEARLY" to "Tahunan",
    "PERSONAL" to "Pribadi",
    "BUSINESS" to "Usaha",
    "COMBINED" to "Gabungan",
    "WALLET" to "Per Dompet",
    "CATEGORY" to "Kategori",
    "DEBT" to "Utang/Piutang",
    "ASSET" to "Aset"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: FinoraUiState,
    mediaStorage: MediaStorageHelper,
    onBack: () -> Unit,
    onExportPdf: (String, String, com.example.finora.data.repository.PeriodSummary, List<TransactionEntity>, (File) -> Unit) -> Unit,
    onCreateXlsxBytes: ((ByteArray) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var mode by remember { mutableStateOf("MONTHLY") }
    var selectedWalletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val (startMillis, endMillis, scopeFilter, periodLabel) = when (mode) {
        "DAILY" -> ReportQuery(
            FinanceCalculator.startOfDayMillis(today, zone),
            FinanceCalculator.endOfDayMillis(today, zone),
            FinanceScope.COMBINED,
            today.toString()
        )
        "WEEKLY" -> ReportQuery(
            FinanceCalculator.startOfDayMillis(today.minusDays(6), zone),
            FinanceCalculator.endOfDayMillis(today, zone),
            FinanceScope.COMBINED,
            "${today.minusDays(6)} s/d $today"
        )
        "YEARLY" -> ReportQuery(
            FinanceCalculator.startOfDayMillis(today.withDayOfYear(1), zone),
            FinanceCalculator.endOfDayMillis(today, zone),
            FinanceScope.COMBINED,
            "Tahun ${today.year}"
        )
        "PERSONAL" -> ReportQuery(null, null, FinanceScope.PERSONAL, "Semua Waktu · Pribadi")
        "BUSINESS" -> ReportQuery(null, null, FinanceScope.BUSINESS, "Semua Waktu · Usaha")
        "COMBINED" -> ReportQuery(null, null, FinanceScope.COMBINED, "Semua Waktu · Gabungan")
        else -> {
            val ym = YearMonth.now(zone)
            ReportQuery(
                ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
                ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L,
                FinanceScope.COMBINED,
                ym.toString()
            )
        }
    }

    val filteredTx = state.transactions.filter { tx ->
        val dateOk = (startMillis == null || tx.occurredAt >= startMillis) && (endMillis == null || tx.occurredAt <= endMillis)
        val scopeOk = scopeFilter == FinanceScope.COMBINED || tx.scope == scopeFilter
        val walletOk = mode != "WALLET" || selectedWalletId == null || tx.walletId == selectedWalletId || tx.destinationWalletId == selectedWalletId
        dateOk && scopeOk && walletOk
    }
    val summary = FinanceCalculator.calculatePeriodSummary(filteredTx, scopeFilter, startMillis, endMillis)

    // Monthly 6-month trend points
    val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale("id", "ID"))
    val trendPoints = (5 downTo 0).map { offset ->
        val ym = YearMonth.now(zone).minusMonths(offset.toLong())
        val s = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val e = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        val ps = FinanceCalculator.calculatePeriodSummary(state.transactions, scopeFilter, s, e)
        MonthlyBarPoint(ym.atDay(1).format(shortMonthFmt), ps.totalIncome, ps.totalExpense)
    }

    // Category expense slices
    val catNames = state.categories.associate { it.id to it.name }
    val catTotals = filteredTx
        .filter { FinanceCalculator.isOperationalExpense(it) }
        .groupBy { it.categoryId?.let { id -> catNames[id] } ?: "Lainnya" }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
    val slices = catTotals.mapIndexed { idx, entry ->
        CategorySlice(entry.key, entry.value, Color(WalletPresetColors[idx % WalletPresetColors.size]))
    }

    val xlsxSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            onCreateXlsxBytes { bytes ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.onSuccess {
                    onShowMessage("File Excel XLSX (10 sheet) tersimpan!")
                }.onFailure {
                    onShowMessage("Gagal menyimpan XLSX: ${it.message}")
                }
            }
        }
    }

    val reportTitle = "Laporan ${reportModes.find { it.first == mode }?.second ?: mode}"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Laporan Keuangan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(reportModes) { (k, label) ->
                        FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(label) })
                    }
                }
            }

            if (mode == "WALLET" && state.wallets.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.wallets, key = { it.id }) { w ->
                            FilterChip(selected = selectedWalletId == w.id, onClick = { selectedWalletId = w.id }, label = { Text(w.name) })
                        }
                    }
                }
            }

            // Export Row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onExportPdf(reportTitle, periodLabel, summary, filteredTx) { file ->
                                val uri = mediaStorage.getFileProviderUri(file)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Bagikan Laporan PDF FINORA"))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF & Bagikan")
                    }
                    OutlinedButton(
                        onClick = { xlsxSaveLauncher.launch("FINORA_Laporan_${today}.xlsx") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.TableView, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Excel XLSX")
                    }
                }
            }

            // Summary Card
            item {
                FinoraCard {
                    Text(reportTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Periode: $periodLabel · ${filteredTx.size} transaksi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    ReportRow("Total Pemasukan", summary.totalIncome, IncomeGreen, state.settings.hideBalances)
                    ReportRow("Total Pengeluaran", summary.totalExpense, ExpenseRose, state.settings.hideBalances)
                    ReportRow("Selisih / Arus Kas", summary.netCashFlow, if (summary.netCashFlow >= 0) IncomeGreen else ExpenseRose, state.settings.hideBalances)
                    ReportRow("Transfer (Non-P&L)", summary.totalTransfer, MaterialTheme.colorScheme.onSurfaceVariant, state.settings.hideBalances)
                    ReportRow("Kekayaan Bersih", state.netWorth.netWorth, MaterialTheme.colorScheme.primary, state.settings.hideBalances)
                }
            }

            // Monthly Trend Chart
            item {
                FinoraCard {
                    Text("Tren 6 Bulan Terakhir", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    MonthlyTrendChart(trendPoints)
                }
            }

            // Category Breakdown
            item {
                FinoraCard {
                    Text("Pengeluaran per Kategori", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    CategoryDonutChart(slices)
                }
            }

            // Wallet Balances
            item {
                FinoraCard {
                    Text("Saldo per Dompet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    if (state.wallets.isEmpty()) {
                        Text("Belum ada dompet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.wallets.forEach { w ->
                            ReportRow(w.name, state.walletBalances[w.id] ?: w.initialBalance, MaterialTheme.colorScheme.onSurface, state.settings.hideBalances)
                        }
                    }
                }
            }

            // Budget Comparison
            val currentMonthBudgets = state.budgetProgressList.filter { it.budget.yearMonth == YearMonth.now().toString() }
            if (currentMonthBudgets.isNotEmpty()) {
                item {
                    FinoraCard {
                        Text("Perbandingan Anggaran Bulan Ini", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        currentMonthBudgets.forEach { bp ->
                            val label = bp.budget.categoryId?.let { catNames[it] } ?: "Semua Kategori"
                            Text("$label (${bp.usagePercent}%)", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            FinoraProgressBar(bp.usagePercent, if (bp.usagePercent >= 90) ExpenseRose else IncomeGreen)
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }

            // Debt & Asset Summary when selected
            if (mode == "DEBT") {
                item {
                    FinoraCard {
                        Text("Ringkasan Utang & Piutang", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        state.debtProgressList.forEach { dp ->
                            val prefix = if (dp.debt.kind == DebtKind.DEBT) "Utang" else "Piutang"
                            ReportRow("$prefix · ${dp.debt.counterpartyName}", dp.remainingPrincipal, if (dp.debt.kind == DebtKind.DEBT) ExpenseRose else IncomeGreen, state.settings.hideBalances)
                        }
                    }
                }
            }
            if (mode == "ASSET") {
                item {
                    FinoraCard {
                        Text("Ringkasan Nilai Aset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        state.assets.forEach { a ->
                            ReportRow("${a.name} (${a.category})", a.currentValue, MaterialTheme.colorScheme.primary, state.settings.hideBalances)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

private data class ReportQuery(
    val start: Long?,
    val end: Long?,
    val scope: String,
    val label: String
)

@Composable
private fun ReportRow(label: String, amount: Long, color: Color, hide: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        MoneyText(amount, hide = hide, style = MoneyMediumStyle, color = color)
    }
}
