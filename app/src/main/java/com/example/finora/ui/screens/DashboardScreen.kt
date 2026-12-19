package com.example.finora.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.finora.data.local.DebtKind
import com.example.finora.data.local.DebtStatus
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.TransactionType
import com.example.finora.data.local.WalletType
import com.example.finora.data.repository.BudgetAlertLevel
import com.example.finora.ui.components.EmptyStateView
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.FinoraProgressBar
import com.example.finora.ui.components.MetricMiniTile
import com.example.finora.ui.components.MoneyText
import com.example.finora.ui.components.ScopeFilterBar
import com.example.finora.ui.components.SectionHeader
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.WalletBadgeDot
import com.example.finora.ui.components.formatDate
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.components.walletTypeIcon
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.HeroDarkEnd
import com.example.ui.theme.HeroDarkStart
import com.example.ui.theme.HeroLightEnd
import com.example.ui.theme.HeroLightStart
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.WarningAmber
import java.time.YearMonth

@Composable
fun DashboardScreen(
    state: FinoraUiState,
    selectedScope: String,
    onScopeChange: (String) -> Unit,
    onToggleHideBalances: () -> Unit,
    onQuickAddTx: (String) -> Unit,
    onOpenWallets: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenAssetsSavings: () -> Unit
) {
    val hide = state.settings.hideBalances
    val isDark = when (state.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val heroBrush = Brush.linearGradient(
        colors = if (isDark) listOf(HeroDarkStart, HeroDarkEnd) else listOf(HeroLightStart, HeroLightEnd)
    )
    val walletNames = state.wallets.associate { it.id to it.name }
    val currentYm = YearMonth.now().toString()
    val warnings = state.budgetProgressList.filter {
        it.budget.yearMonth == currentYm && it.alertLevel != BudgetAlertLevel.NORMAL
    }
    val upcomingDebts = state.debtProgressList
        .filter { it.status != DebtStatus.PAID }
        .sortedBy { it.debt.dueDate }
        .take(3)
    val recentTx = state.transactions
        .filter { selectedScope == FinanceScope.COMBINED || it.scope == selectedScope }
        .take(5)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "FINORA",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Keuangan Pribadi & Usaha · 100% Offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "Offline Aman",
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Scope Selector
        item {
            ScopeFilterBar(
                selectedScope = selectedScope,
                onSelect = onScopeChange
            )
        }

        // Hero Net Worth Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(heroBrush)
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Kekayaan Bersih",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        IconButton(onClick = onToggleHideBalances) {
                            Icon(
                                imageVector = if (hide) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (hide) "Tampilkan saldo" else "Sembunyikan saldo",
                                tint = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                    MoneyText(
                        amount = state.netWorth.netWorth,
                        hide = hide,
                        style = MoneyHeroStyle,
                        color = Color.White
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroSubMetric("Kas Dompet", state.netWorth.totalWalletCash, hide)
                        HeroSubMetric("Tabungan", state.netWorth.totalSavings, hide)
                        HeroSubMetric("Aset", state.netWorth.totalAssets, hide)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroSubMetric("Piutang", state.netWorth.totalReceivables, hide)
                        HeroSubMetric("Utang", state.netWorth.totalDebts, hide)
                        HeroSubMetric("Arus Kas Bln Ini", state.currentMonthSummary.netCashFlow, hide)
                    }
                }
            }
        }

        // Quick Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionButton(
                    icon = Icons.AutoMirrored.Outlined.TrendingUp,
                    label = "Pemasukan",
                    tint = IncomeGreen,
                    modifier = Modifier.weight(1f).testTag("quick_add_income")
                ) { onQuickAddTx(TransactionType.INCOME) }
                QuickActionButton(
                    icon = Icons.AutoMirrored.Outlined.TrendingDown,
                    label = "Pengeluaran",
                    tint = ExpenseRose,
                    modifier = Modifier.weight(1f).testTag("quick_add_expense")
                ) { onQuickAddTx(TransactionType.EXPENSE) }
                QuickActionButton(
                    icon = Icons.Outlined.SwapHoriz,
                    label = "Transfer",
                    tint = TransferBlue,
                    modifier = Modifier.weight(1f).testTag("quick_add_transfer")
                ) { onQuickAddTx(TransactionType.TRANSFER) }
                QuickActionButton(
                    icon = Icons.Outlined.Assessment,
                    label = "Laporan",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f).testTag("quick_open_reports")
                ) { onOpenReports() }
            }
        }

        // Monthly Summary Tiles
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricMiniTile(
                    label = "Masuk Bulan Ini",
                    amount = state.currentMonthSummary.totalIncome,
                    accentColor = IncomeGreen,
                    icon = Icons.AutoMirrored.Outlined.TrendingUp,
                    hide = hide,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniTile(
                    label = "Keluar Bulan Ini",
                    amount = state.currentMonthSummary.totalExpense,
                    accentColor = ExpenseRose,
                    icon = Icons.AutoMirrored.Outlined.TrendingDown,
                    hide = hide,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Wallets Horizontal Strip
        item {
            SectionHeader("Dompet Aktif", "Kelola", onOpenWallets)
            Spacer(Modifier.height(8.dp))
            if (state.activeWallets.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    title = "Belum Ada Dompet",
                    subtitle = "Tambahkan dompet tunai, rekening bank, atau kas usaha Anda untuk mulai mencatat.",
                    actionLabel = "Tambah Dompet",
                    onAction = onOpenWallets
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.activeWallets, key = { it.id }) { wallet ->
                        val bal = state.walletBalances[wallet.id] ?: wallet.initialBalance
                        Surface(
                            modifier = Modifier
                                .width(176.dp)
                                .clickable { onOpenWallets() },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    WalletBadgeDot(wallet.colorHex, walletTypeIcon(wallet.type), sizeDp = 34)
                                    Text(
                                        WalletType.label(wallet.type),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    wallet.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                MoneyText(bal, hide = hide, style = MoneyMediumStyle)
                            }
                        }
                    }
                }
            }
        }

        // Budget Warning Alerts
        if (warnings.isNotEmpty()) {
            item {
                SectionHeader("Peringatan Anggaran", "Lihat", onOpenPlan)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    warnings.take(3).forEach { bp ->
                        val color = when (bp.alertLevel) {
                            BudgetAlertLevel.EXCEEDED_100 -> MaterialTheme.colorScheme.error
                            BudgetAlertLevel.CRITICAL_90 -> ExpenseRose
                            else -> WarningAmber
                        }
                        val catName = bp.budget.categoryId?.let { id ->
                            state.categories.find { it.id == id }?.name
                        } ?: "Semua Kategori"
                        FinoraCard(onClick = onOpenPlan) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.WarningAmber, null, tint = color, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(catName, style = MaterialTheme.typography.titleSmall)
                                }
                                StatusPill("${bp.usagePercent}%", color)
                            }
                            Spacer(Modifier.height(8.dp))
                            FinoraProgressBar(bp.usagePercent, color)
                        }
                    }
                }
            }
        }

        // Upcoming Debts & Receivables
        if (upcomingDebts.isNotEmpty()) {
            item {
                SectionHeader("Jatuh Tempo Terdekat", "Semua", onOpenPlan)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    upcomingDebts.forEach { dp ->
                        val isDebt = dp.debt.kind == DebtKind.DEBT
                        FinoraCard(onClick = onOpenPlan) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dp.debt.counterpartyName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${if (isDebt) "Utang" else "Piutang"} · Jatuh tempo ${formatDate(dp.debt.dueDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(
                                    dp.remainingPrincipal,
                                    hide = hide,
                                    style = MoneyMediumStyle,
                                    color = if (isDebt) ExpenseRose else IncomeGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        // Assets & Savings Quick Link
        item {
            FinoraCard(onClick = onOpenAssetsSavings) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WalletBadgeDot(0xFF0F766E, Icons.Outlined.Savings, sizeDp = 40)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Aset & Target Tabungan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${state.assets.count { !it.isArchived }} aset · ${state.savingsGoals.count { !it.isArchived }} target tabungan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    MoneyText(
                        state.netWorth.totalAssets + state.netWorth.totalSavings,
                        hide = hide,
                        style = MoneySmallStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Recent Transactions
        item {
            SectionHeader("Transaksi Terbaru", "Lihat Semua", onOpenTransactions)
            Spacer(Modifier.height(6.dp))
            if (recentTx.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "Belum Ada Transaksi",
                    subtitle = "Catat pemasukan, pengeluaran, atau transfer pertama Anda secara offline.",
                    actionLabel = "Catat Transaksi",
                    onAction = { onQuickAddTx(TransactionType.EXPENSE) }
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recentTx.forEach { tx ->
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
                        val signPrefix = if (isTransfer) "" else if (isIn) "+" else "-"
                        FinoraCard(onClick = onOpenTransactions) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tx.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${TransactionType.label(tx.type)} · ${walletNames[tx.walletId] ?: "-"} · ${formatDate(tx.occurredAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$signPrefix${formatRupiah(tx.amount, hide = hide)}",
                                    style = MoneyMediumStyle,
                                    color = amtColor
                                )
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
private fun HeroSubMetric(label: String, amount: Long, hide: Boolean) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        MoneyText(
            amount = amount,
            hide = hide,
            style = MoneySmallStyle,
            color = Color.White
        )
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(tint.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
