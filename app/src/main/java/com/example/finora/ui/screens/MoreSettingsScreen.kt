package com.example.finora.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.finora.data.backup.BackupSummary
import com.example.finora.data.local.CategoryEntity
import com.example.finora.data.local.CategoryKind
import com.example.finora.data.local.FinanceScope
import com.example.finora.ui.components.FinoraCard
import com.example.finora.ui.components.StatusPill
import com.example.finora.ui.components.formatDateTime
import com.example.finora.ui.viewmodel.FinoraUiState
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WarningAmber
import java.time.LocalDate

@Composable
fun MoreSettingsScreen(
    state: FinoraUiState,
    biometricAvailable: Boolean,
    pendingRestore: Pair<ByteArray, BackupSummary>?,
    onOpenAssetsSavings: () -> Unit,
    onOpenReports: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: (String, (Boolean) -> Unit) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSetAutoLock: (Int) -> Unit,
    onAddCategory: (CategoryEntity) -> Unit,
    onCreateBackupBytes: (String?, (ByteArray) -> Unit) -> Unit,
    onInspectBackupBytes: (ByteArray, String?, () -> Unit) -> Unit,
    onConfirmRestore: (String?) -> Unit,
    onCancelRestore: () -> Unit,
    onCreateXlsxBytes: ((ByteArray) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var showBackupDialog by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var pendingRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var activeRestorePassword by remember { mutableStateOf<String?>(null) }

    var showPinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }

    val backupSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri != null) {
            onCreateBackupBytes(pendingBackupPassword) { bytes ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.onSuccess {
                    onShowMessage(
                        if (!pendingBackupPassword.isNullOrBlank()) "Backup ZIP terenkripsi AES-GCM tersimpan"
                        else "Backup ZIP (tanpa enkripsi) tersimpan"
                    )
                }.onFailure {
                    onShowMessage("Gagal menyimpan backup: ${it.message}")
                }
            }
        }
    }

    val restoreOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null) {
                    pendingRestoreBytes = bytes
                    activeRestorePassword = null
                    onInspectBackupBytes(bytes, null) {
                        showRestorePasswordDialog = true
                    }
                }
            }.onFailure {
                onShowMessage("Gagal membaca file backup: ${it.message}")
            }
        }
    }

    val xlsxSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            onCreateXlsxBytes { bytes ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.onSuccess {
                    onShowMessage("File Excel XLSX (10 sheet) tersimpan")
                }.onFailure {
                    onShowMessage("Gagal menyimpan XLSX: ${it.message}")
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Menu & Pengaturan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // Quick Module Links
        item {
            FinoraCard(onClick = onOpenAssetsSavings) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.HomeWork, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Aset & Target Tabungan", style = MaterialTheme.typography.titleMedium)
                        Text("Kelola properti, aset usaha, dan target dana", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            FinoraCard(onClick = onOpenReports) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Assessment, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Laporan Keuangan & Ekspor PDF", style = MaterialTheme.typography.titleMedium)
                        Text("Grafik tren, kategori, kekayaan bersih, & cetak PDF", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            FinoraCard(onClick = { showCategoryDialog = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Category, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kategori Transaksi", style = MaterialTheme.typography.titleMedium)
                        Text("${state.categories.size} kategori aktif pribadi & usaha", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Backup, Restore & Excel XLSX
        item {
            FinoraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Backup, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Backup, Restore & Excel XLSX", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (state.settings.lastBackupAt > 0L) "Backup terakhir: ${formatDateTime(state.settings.lastBackupAt)}"
                    else "Belum pernah membuat backup lokal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showBackupDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Backup, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup ZIP")
                    }
                    OutlinedButton(onClick = { restoreOpenLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { xlsxSaveLauncher.launch("FINORA_Export_${LocalDate.now()}.xlsx") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.TableView, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekspor Excel XLSX (10 Sheet)")
                }
            }
        }

        // Security Settings
        item {
            FinoraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Keamanan Aplikasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kunci PIN (4–6 angka)", style = MaterialTheme.typography.bodyMedium)
                    }
                    StatusPill(if (state.pinConfigured) "Aktif" else "Nonaktif", if (state.pinConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showPinDialog = true }, modifier = Modifier.weight(1f)) {
                        Text(if (state.pinConfigured) "Ganti PIN" else "Aktifkan PIN")
                    }
                    if (state.pinConfigured) {
                        OutlinedButton(onClick = { showDisablePinDialog = true }) { Text("Matikan") }
                    }
                }
                if (state.pinConfigured) {
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (biometricAvailable) "Buka dengan Biometrik" else "Biometrik tidak tersedia",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Switch(
                            checked = state.settings.biometricEnabled && biometricAvailable,
                            enabled = biometricAvailable,
                            onCheckedChange = onToggleBiometric
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Auto-Lock saat aplikasi ke latar belakang", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val options = listOf(0 to "Langsung", 30 to "30 dtk", 60 to "1 mnt", 300 to "5 mnt")
                        items(options) { (sec, label) ->
                            FilterChip(
                                selected = state.settings.autoLockSeconds == sec,
                                onClick = { onSetAutoLock(sec) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Theme Settings
        item {
            FinoraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Palette, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Tema Tampilan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(
                            selected = state.themeMode == m,
                            onClick = { onThemeChange(m) },
                            label = { Text(m.label) }
                        )
                    }
                }
            }
        }

        // Offline Audit Info
        item {
            FinoraCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text("FINORA v1.0 · com.finora.finance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "• 100% Offline: Tanpa izin INTERNET, tanpa server, tanpa Firebase.\n" +
                        "• Presisi Rupiah: Seluruh nominal disimpan sebagai Long (integer).\n" +
                        "• Enkripsi: Keystore AES-256-GCM & backup ZIP PBKDF2 + AES-GCM.\n" +
                        "• Izin Minimal: Kamera opsional & Photo Picker tanpa akses penuh galeri.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showBackupDialog) {
        var useEncryption by remember { mutableStateOf(true) }
        var password by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text("Buat Backup ZIP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Berisi manifest.json, backup.json, dan seluruh foto lampiran.", style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enkripsi AES-GCM", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Switch(checked = useEncryption, onCheckedChange = { useEncryption = it })
                    }
                    if (useEncryption) {
                        OutlinedTextField(
                            value = password, onValueChange = { password = it },
                            label = { Text("Password Backup (min 6 karakter)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirm, onValueChange = { confirm = it },
                            label = { Text("Konfirmasi Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Text("Password tidak disimpan di aplikasi. Pastikan Anda mengingatnya.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Peringatan: Backup tanpa enkripsi dapat dibaca siapa saja yang memiliki file ini.", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (useEncryption) {
                        if (password.length < 6) { onShowMessage("Password minimal 6 karakter"); return@Button }
                        if (password != confirm) { onShowMessage("Konfirmasi password tidak cocok"); return@Button }
                        pendingBackupPassword = password
                    } else {
                        pendingBackupPassword = null
                    }
                    showBackupDialog = false
                    val ext = if (useEncryption) "finora.enc" else "zip"
                    backupSaveLauncher.launch("FINORA_Backup_${LocalDate.now()}.$ext")
                }) { Text("Pilih Lokasi Simpan") }
            },
            dismissButton = { TextButton(onClick = { showBackupDialog = false }) { Text("Batal") } }
        )
    }

    if (showRestorePasswordDialog) {
        var pw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestorePasswordDialog = false },
            title = { Text("Backup Terenkripsi") },
            text = {
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it },
                    label = { Text("Masukkan Password Backup") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val bytes = pendingRestoreBytes ?: return@Button
                    activeRestorePassword = pw
                    showRestorePasswordDialog = false
                    onInspectBackupBytes(bytes, pw) { showRestorePasswordDialog = true }
                }) { Text("Validasi") }
            },
            dismissButton = { TextButton(onClick = { showRestorePasswordDialog = false }) { Text("Batal") } }
        )
    }

    pendingRestore?.let { (_, summary) ->
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = { Text("Konfirmasi Restore Data") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Integritas SHA-256: ${if (summary.integrityValid) "VALID" else "TIDAK VALID"}", fontWeight = FontWeight.Bold)
                    Text("Versi DB: ${summary.dbVersion} · Terenkripsi: ${if (summary.encrypted) "Ya" else "Tidak"}")
                    Text("Dompet: ${summary.walletCount}")
                    Text("Transaksi: ${summary.transactionCount}")
                    Text("Utang/Piutang: ${summary.debtCount}")
                    Text("Anggaran: ${summary.budgetCount}")
                    Text("Aset: ${summary.assetCount} · Tabungan: ${summary.savingsGoalCount}")
                    Text("Lampiran Foto: ${summary.attachmentCount}")
                    Spacer(Modifier.height(6.dp))
                    Text("Data saat ini akan digantikan oleh isi backup secara atomik.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(enabled = summary.integrityValid, onClick = { onConfirmRestore(activeRestorePassword) }) {
                    Text("Pulihkan Data")
                }
            },
            dismissButton = { TextButton(onClick = onCancelRestore) { Text("Batal") } }
        )
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (state.pinConfigured) "Ganti PIN Aplikasi" else "Atur PIN Aplikasi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN Baru (4–6 angka)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Konfirmasi PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newPin.length !in 4..6) { onShowMessage("PIN harus 4–6 angka"); return@Button }
                    if (newPin != confirmPin) { onShowMessage("Konfirmasi PIN tidak cocok"); return@Button }
                    onSetPin(newPin)
                    showPinDialog = false
                }) { Text("Simpan PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Batal") } }
        )
    }

    if (showDisablePinDialog) {
        var currentPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDisablePinDialog = false },
            title = { Text("Nonaktifkan PIN") },
            text = {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { currentPin = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("Masukkan PIN Saat Ini") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDisablePin(currentPin) { ok -> if (ok) showDisablePinDialog = false }
                }) { Text("Nonaktifkan") }
            },
            dismissButton = { TextButton(onClick = { showDisablePinDialog = false }) { Text("Batal") } }
        )
    }

    if (showCategoryDialog) {
        var name by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
        var scope by remember { mutableStateOf(FinanceScope.PERSONAL) }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Tambah Kategori Transaksi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Kategori") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = kind == CategoryKind.EXPENSE, onClick = { kind = CategoryKind.EXPENSE }, label = { Text("Pengeluaran") })
                        FilterChip(selected = kind == CategoryKind.INCOME, onClick = { kind = CategoryKind.INCOME }, label = { Text("Pemasukan") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = scope == FinanceScope.PERSONAL, onClick = { scope = FinanceScope.PERSONAL }, label = { Text("Pribadi") })
                        FilterChip(selected = scope == FinanceScope.BUSINESS, onClick = { scope = FinanceScope.BUSINESS }, label = { Text("Usaha") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank()) { onShowMessage("Nama kategori wajib diisi"); return@Button }
                    onAddCategory(CategoryEntity(name = name.trim(), kind = kind, scope = scope))
                    showCategoryDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Batal") } }
        )
    }
}
