package com.example.finora.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.finora.data.local.AssetEntity
import com.example.finora.data.local.FinanceScope
import com.example.finora.data.local.SavingsDirection
import com.example.finora.data.local.SavingsGoalEntity
import com.example.finora.data.repository.SavingsProgress
import com.example.finora.data.storage.MediaStorageHelper
import com.example.finora.ui.components.EmptyStateView
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.FinoraProgressBar
import com.example.finora.ui.components.MoneyInputField
import com.example.finora.ui.components.MoneyText
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.formatDate
import com.example.finora.ui.components.formatRupiah
import com.example.finora.ui.components.parseRupiahDigits
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneyMediumStyle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsSavingsScreen(
    state: FinoraUiState,
    mediaStorage: MediaStorageHelper,
    onBack: () -> Unit,
    onSaveAsset: (AssetEntity, Boolean, String?) -> Unit,
    onRevalueAsset: (Long, Long, String) -> Unit,
    onArchiveAsset: (Long, Boolean) -> Unit,
    onSaveGoal: (SavingsGoalEntity) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onSavingsContribute: (Long, Long?, String, Long, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddAsset by remember { mutableStateOf(false) }
    var revalueAsset by remember { mutableStateOf<AssetEntity?>(null) }
    var showAddGoal by remember { mutableStateOf(false) }
    var mutateGoal by remember { mutableStateOf<Pair<SavingsProgress, String>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Aset & Target Tabungan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                if (selectedTab == 0) showAddAsset = true else showAddGoal = true
            }) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            FinoraCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Total Nilai Aset", style = MaterialTheme.typography.labelSmall)
                        MoneyText(state.netWorth.totalAssets, hide = state.settings.hideBalances, style = MoneyMediumStyle)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Total Tabungan", style = MaterialTheme.typography.labelSmall)
                        MoneyText(state.netWorth.totalSavings, hide = state.settings.hideBalances, style = MoneyMediumStyle)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Kekayaan Bersih: ${formatRupiah(state.netWorth.netWorth, hide = state.settings.hideBalances)} (tanpa hitung ganda)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Aset") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Tabungan") })
            }

            if (selectedTab == 0) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.assets.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.HomeWork,
                                title = "Belum Ada Aset",
                                subtitle = "Catat kendaraan, properti, emas, atau peralatan usaha Anda.",
                                actionLabel = "Tambah Aset",
                                onAction = { showAddAsset = true }
                            )
                        }
                    } else {
                        items(state.assets, key = { it.id }) { a ->
                            val diff = a.currentValue - a.purchasePrice
                            val historyCount = state.assetHistory.count { it.assetId == a.id }
                            FinoraCard {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(a.name, style = MaterialTheme.typography.titleMedium)
                                            if (a.isArchived) {
                                                Spacer(Modifier.width(6.dp))
                                                StatusPill("Arsip", MaterialTheme.colorScheme.outline)
                                            }
                                        }
                                        Text(
                                            "${a.category} · ${FinanceScope.label(a.scope)} · ${a.location.ifBlank { "Tanpa lokasi" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(a.currentValue, hide = state.settings.hideBalances, style = MoneyMediumStyle)
                                        Text(
                                            "${if (diff >= 0) "+" else ""}${formatRupiah(diff, hide = state.settings.hideBalances)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (diff >= 0) IncomeGreen else ExpenseRose
                                        )
                                    }
                                }
                                if (!a.photoPath.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    AsyncImage(
                                        model = File(a.photoPath),
                                        contentDescription = "Foto aset ${a.name}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Beli: ${formatRupiah(a.purchasePrice, hide = state.settings.hideBalances)} · $historyCount riwayat", style = MaterialTheme.typography.labelSmall)
                                    Row {
                                        IconButton(onClick = { onArchiveAsset(a.id, !a.isArchived) }) {
                                            Icon(Icons.Outlined.Archive, contentDescription = "Arsipkan aset", modifier = Modifier.size(18.dp))
                                        }
                                        OutlinedButton(onClick = { revalueAsset = a }) {
                                            Icon(Icons.Outlined.TrendingUp, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Nilai Ulang")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.savingsProgressList.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.Savings,
                                title = "Belum Ada Target Tabungan",
                                subtitle = "Buat target dana darurat, modal usaha, atau tujuan pribadi Anda.",
                                actionLabel = "Buat Target",
                                onAction = { showAddGoal = true }
                            )
                        }
                    } else {
                        items(state.savingsProgressList, key = { it.goal.id }) { sp ->
                            val accent = if (sp.isReached) IncomeGreen else MaterialTheme.colorScheme.primary
                            FinoraCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sp.goal.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${FinanceScope.label(sp.goal.scope)}${sp.goal.targetDate?.let { " · Target ${formatDate(it)}" } ?: ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(if (sp.isReached) "Tercapai!" else "${sp.progressPercent}%", accent)
                                }
                                Spacer(Modifier.height(8.dp))
                                MoneyText(sp.currentAmount, hide = state.settings.hideBalances, style = MoneyLargeStyle, color = accent)
                                Text("dari target ${formatRupiah(sp.goal.targetAmount, hide = state.settings.hideBalances)}", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(8.dp))
                                FinoraProgressBar(sp.progressPercent, accent)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { onDeleteGoal(sp.goal.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Hapus target", modifier = Modifier.size(18.dp))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { mutateGoal = sp to SavingsDirection.WITHDRAW }) { Text("Tarik") }
                                        Button(onClick = { mutateGoal = sp to SavingsDirection.DEPOSIT }) { Text("Tambah Dana") }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showAddAsset) {
        AddAssetDialog(
            state = state,
            mediaStorage = mediaStorage,
            onSave = { a, rec -> onSaveAsset(a, rec, null); showAddAsset = false },
            onDismiss = { showAddAsset = false },
            onShowMessage = onShowMessage
        )
    }

    revalueAsset?.let { a ->
        var valText by remember { mutableStateOf(a.currentValue.toString()) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { revalueAsset = null },
            title = { Text("Perbarui Nilai Aset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(a.name, style = MaterialTheme.typography.titleSmall)
                    MoneyInputField(value = valText, onValueChange = { valText = it }, label = "Nilai Sekarang")
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan penilaian") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRevalueAsset(a.id, parseRupiahDigits(valText), note)
                    revalueAsset = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { revalueAsset = null }) { Text("Batal") } }
        )
    }

    if (showAddGoal) {
        var name by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf("") }
        var scope by remember { mutableStateOf(FinanceScope.PERSONAL) }
        AlertDialog(
            onDismissRequest = { showAddGoal = false },
            title = { Text("Buat Target Tabungan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Target") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = scope == FinanceScope.PERSONAL, onClick = { scope = FinanceScope.PERSONAL }, label = { Text("Pribadi") })
                        FilterChip(selected = scope == FinanceScope.BUSINESS, onClick = { scope = FinanceScope.BUSINESS }, label = { Text("Usaha") })
                    }
                    MoneyInputField(value = targetText, onValueChange = { targetText = it }, label = "Nominal Target")
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = parseRupiahDigits(targetText)
                    if (name.isBlank() || t <= 0L) { onShowMessage("Lengkapi nama dan nominal target"); return@Button }
                    onSaveGoal(SavingsGoalEntity(name = name.trim(), targetAmount = t, scope = scope))
                    showAddGoal = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddGoal = false }) { Text("Batal") } }
        )
    }

    mutateGoal?.let { (sp, dir) ->
        var amtText by remember { mutableStateOf("") }
        var walletId by remember { mutableStateOf<Long?>(state.activeWallets.firstOrNull()?.id) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { mutateGoal = null },
            title = { Text(if (dir == SavingsDirection.DEPOSIT) "Tambah Dana Tabungan" else "Tarik Dana Tabungan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sp.goal.name, style = MaterialTheme.typography.titleSmall)
                    MoneyInputField(value = amtText, onValueChange = { amtText = it }, label = "Nominal")
                    if (state.activeWallets.isNotEmpty()) {
                        Text("Tautkan Dompet (agar kekayaan bersih akurat)", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(selected = walletId == null, onClick = { walletId = null }, label = { Text("Tanpa Dompet") })
                            }
                            items(state.activeWallets, key = { it.id }) { w ->
                                FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = parseRupiahDigits(amtText)
                    if (amt <= 0L) { onShowMessage("Nominal harus lebih dari Rp0"); return@Button }
                    onSavingsContribute(sp.goal.id, walletId, dir, amt, note)
                    mutateGoal = null
                }) { Text("Konfirmasi") }
            },
            dismissButton = { TextButton(onClick = { mutateGoal = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun AddAssetDialog(
    state: FinoraUiState,
    mediaStorage: MediaStorageHelper,
    onSave: (AssetEntity, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Peralatan") }
    var scope by remember { mutableStateOf(FinanceScope.PERSONAL) }
    var buyText by remember { mutableStateOf("") }
    var currentText by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf<String?>(null) }
    var recordPurchase by remember { mutableStateOf(false) }
    var walletId by remember { mutableStateOf(state.activeWallets.firstOrNull()?.id) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            photoPath = mediaStorage.saveImageFromUri(uri, "assets")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Aset") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Aset") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori (Properti, Kendaraan, Emas...)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = scope == FinanceScope.PERSONAL, onClick = { scope = FinanceScope.PERSONAL }, label = { Text("Pribadi") })
                    FilterChip(selected = scope == FinanceScope.BUSINESS, onClick = { scope = FinanceScope.BUSINESS }, label = { Text("Usaha") })
                }
                MoneyInputField(value = buyText, onValueChange = { buyText = it; if (currentText.isEmpty()) currentText = it }, label = "Harga Beli")
                MoneyInputField(value = currentText, onValueChange = { currentText = it }, label = "Nilai Sekarang")
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lokasi") }, modifier = Modifier.fillMaxWidth())
                if (state.activeWallets.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Potong saldo dompet saat beli", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = recordPurchase, onCheckedChange = { recordPurchase = it })
                    }
                    if (recordPurchase) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.activeWallets, key = { it.id }) { w ->
                                FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Outlined.Image, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoPath == null) "Pilih Foto Aset" else "Ganti Foto Aset")
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) { onShowMessage("Nama aset wajib diisi"); return@Button }
                val buy = parseRupiahDigits(buyText)
                val cur = parseRupiahDigits(currentText).takeIf { it > 0L } ?: buy
                onSave(
                    AssetEntity(
                        name = name.trim(),
                        category = category.trim().ifBlank { "Lainnya" },
                        scope = scope,
                        purchasePrice = buy,
                        purchaseDate = System.currentTimeMillis(),
                        currentValue = cur,
                        location = location.trim(),
                        note = note.trim(),
                        photoPath = photoPath,
                        purchaseWalletId = if (recordPurchase) walletId else null
                    ),
                    recordPurchase && walletId != null
                )
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
