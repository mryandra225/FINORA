# FINORA – Personal & Business Finance

Aplikasi Android keuangan pribadi dan usaha **100% offline** (tanpa server, tanpa Firebase, tanpa izin `INTERNET`), dibangun menggunakan **Kotlin**, **Jetpack Compose (Material 3)**, **Room SQLite**, dan **WorkManager**.

- **Application ID:** `com.finora.finance`
- **Minimum Android:** API 26 (Android 8.0 Oreo)
- **Bahasa:** Indonesia
- **Mata Uang Utama:** Rupiah (IDR) — seluruh nominal menggunakan tipe `Long` (integer), tanpa `Float`/`Double`.

---

## Fitur Utama

1. **Dashboard Keuangan & Mode Pribadi/Usaha/Gabungan** — Ringkasan kekayaan bersih, arus kas bulanan, peringatan anggaran, jatuh tempo terdekat, strip dompet aktif, dan transaksi terbaru.
2. **Multi-Dompet** — Tunai, Bank, E-Wallet, Tabungan, Kas Usaha, Lainnya; tambah/edit/arsipkan tanpa menghapus riwayat, riwayat mutasi, dan penyesuaian saldo dengan alasan wajib.
3. **Transaksi & Lampiran Foto Struk** — Pemasukan, pengeluaran, transfer antar-dompet atomik (bukan P&L), kategori, tag, catatan, tanggal & jam, pencarian & filter, edit/hapus dengan konfirmasi, foto kamera/galeri ke penyimpanan privat aplikasi.
4. **Utang & Piutang** — Cicilan/pembayaran sebagian/pelunasan penuh, bunga/biaya tercatat terpisah dari pokok, pengingat jatuh tempo otomatis via WorkManager.
5. **Anggaran Bulanan & Transaksi Berulang** — Anggaran pribadi/usaha/gabungan per kategori dengan peringatan 80%, 90%, 100%, salin anggaran bulan sebelumnya; jadwal berulang idempoten (anti-duplikat) dengan riwayat eksekusi.
6. **Manajemen Aset & Target Tabungan** — Harga beli, nilai sekarang, riwayat valuasi, foto aset, arsip; target tabungan dengan setor/tarik tertaut dompet tanpa hitung ganda kekayaan bersih.
7. **Laporan Keuangan & Ekspor PDF** — Grafik tren 6 bulan, diagram donat kategori, perbandingan anggaran, ekspor PDF multi-halaman lokal (`PdfDocument`) + Share Sheet Android.
8. **Backup/Restore ZIP & Excel XLSX** — Arsip ZIP (`manifest.json`, `backup.json`, `attachments/`) dengan checksum SHA-256 dan opsi enkripsi **AES-256-GCM** (PBKDF2WithHmacSHA256); ekspor `.xlsx` dengan 10 sheet (`Ringkasan`, `Dompet`, `Pemasukan`, `Pengeluaran`, `Transfer`, `Utang`, `Piutang`, `Anggaran`, `Aset`, `Tabungan`).
9. **Keamanan & Tema** — PIN aplikasi (4–6 angka, PBKDF2 + salt), ganti/nonaktifkan PIN, biometrik opsional (`BiometricPrompt`), auto-lock, Android Keystore AES-GCM, tema Modern Dark/Light/Sistem.

---

## Cara Build Lokal

```bash
# Jalankan unit test & Robolectric
./gradlew :app:testDebugUnitTest

# Build APK Debug
./gradlew :app:assembleDebug
```

Hasil APK Debug berada di: `app/build/outputs/apk/debug/app-debug.apk`.

### Build Release Bertanda Tangan (GitHub Actions)

Tambahkan GitHub Secrets berikut pada repositori (jangan pernah menyimpan password atau keystore di source code):

- `KEYSTORE_BASE64`: isi file `.jks` yang di-encode Base64
- `KEYSTORE_PASSWORD`: password keystore
- `KEY_ALIAS`: alias key upload
- `KEY_PASSWORD`: password key upload

Workflow `.github/workflows/android-build.yml` berjalan otomatis saat `push`, `pull_request`, atau manual melalui `workflow_dispatch`.

---

## Petunjuk Instalasi APK

1. Unduh APK dari GitHub Actions Artifacts (`finora-debug-apk` atau `finora-release-apk`).
2. Salin ke perangkat Android (minimal Android 8.0 / API 26).
3. Izinkan opsi **Instal dari sumber tidak dikenal** jika diminta oleh sistem.
4. Buka **FINORA**, tambahkan dompet pertama Anda, dan mulai mencatat keuangan secara offline.

---

## Cakupan Pengujian Otomatis (`FinoraFinanceTest`)

- Penyimpanan Room DAO & perhitungan saldo multi-dompet + arsip tanpa kehilangan riwayat.
- Transaksi pemasukan, pengeluaran, transfer atomik (bukan P&L), edit transaksi, hapus transaksi, dan pembersihan foto lampiran.
- Pembayaran utang & penerimaan piutang sebagian/penuh dengan pemisahan bunga/biaya dari pokok.
- Perhitungan anggaran 80%/90%/100%, salin anggaran bulan sebelumnya, dan idempotensi transaksi berulang (pencegahan duplikat).
- Valuasi aset, progres tabungan, dan kekayaan bersih tanpa hitung ganda.
- Backup ZIP, enkripsi/dekripsi AES-GCM, penolakan password salah, validasi SHA-256, restore integritas & relasi tabel, ekspor XLSX 10 sheet, serta verifikasi hash PIN.
