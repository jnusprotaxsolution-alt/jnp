# Kasir Nusantara

Aplikasi kasir + manajemen untuk warung makan, restoran, coffee shop, kedai bakso, mie ayam, dan usaha kuliner lain.
Berbentuk **APK Android yang berjalan offline penuh**, dijual **sekali beli** dengan sistem **100 lisensi** yang terikat ke perangkat.

Keunggulan utama: **Resep & HPP otomatis**. Pemilik tahu bukan hanya omzet, tetapi biaya pokok per porsi, laba per menu, dan pemakaian bahan baku.

| Dashboard | Kasir | Resep & HPP |
|---|---|---|
| ![](docs/screenshots/01-dashboard-tablet.png) | ![](docs/screenshots/02-kasir-tablet.png) | ![](docs/screenshots/04-hpp-menu.png) |

| Laporan | Bahan baku | HP |
|---|---|---|
| ![](docs/screenshots/05-laporan.png) | ![](docs/screenshots/06-bahan-baku.png) | ![](docs/screenshots/07-dashboard-hp.png) |

Screenshot dibuat otomatis oleh `ScreenshotTest` setiap build CI (artefak `screenshots`).

## Status: versi 1.0.0

Sudah jalan:

- **Kasir / POS**: grid menu, kategori, favorit, pencarian, varian ukuran, topping, catatan per item, diskon (% atau Rp), dine-in / takeaway / delivery, bayar tunai (kembalian otomatis) / transfer / QRIS / e-wallet, nota teks yang bisa dikirim lewat WhatsApp, tanda DEMO di nota.
- **Master Menu**: kategori (diarahkan ke dapur atau bar), menu, varian dengan harga & resep sendiri, grup topping yang bisa dipakai ulang, tandai habis.
- **Resep & HPP otomatis**: resep per menu / per ukuran / per topping, bahan setengah jadi bertingkat (sirup, espresso, bumbu dasar), persentase susut, harga beli terakhir atau rata-rata tertimbang, food cost %, peringatan food cost di atas batas, HPP Menu diurutkan dari laba terendah.
- **Bahan baku & stok**: satuan dasar & satuan beli dengan konversi, stok masuk (pembelian) memperbarui harga & HPP semua menu otomatis, stok keluar / waste dengan alasan, stok opname sederhana, peringatan stok minimum.
- **Transaksi tersinkron otomatis** dalam satu transaksi database: penjualan + HPP dibekukan per item, stok bahan terpotong sesuai resep, kas bertambah, log aktivitas. Transaksi **tidak bisa dihapus**, hanya dibatalkan dengan alasan (stok & kas dikembalikan).
- **Kas & pengeluaran**: saldo laci / bank / QRIS / e-wallet, catat biaya operasional.
- **Laporan dasar**: ringkasan penjualan, per metode bayar, menu terlaris, menu paling menguntungkan, penjualan makanan & minuman, pemakaian bahan, laba rugi, rekap pajak.
- **Pajak dihitung terpisah**: PBJT (pajak daerah, titipan pembeli, maks 10% sesuai Perda) dan PPh Final UMKM 0,5% (PP 20/2026, bebas s.d. Rp500 juta untuk orang pribadi) **tidak pernah dicampur**. Semua tarif & batas bisa diubah di Pengaturan.
- **Lonceng notifikasi**: stok menipis, food cost terlalu tinggi.
- **Kerangka lisensi offline**: Kode Perangkat, Kode Aktivasi bertanda tangan Ed25519, mode demo 7 hari / 50 transaksi, deteksi jam HP dimundurkan, Generator Lisensi untuk penjual.
- **Skema database lengkap** (32 tabel) termasuk tabel fase berikutnya (meja, reservasi, pelanggan, karyawan, absensi, shift kas, supplier, pembelian, opname, notifikasi, log aktivitas) agar update nanti tidak merusak data.
- Data contoh "Kedai Nusantara" (tombol di Dashboard / Pengaturan).
- **Baru di 1.0.0**:
  - **Unduh Excel** (.xlsx, 6 sheet: ringkasan laba rugi, transaksi, item terjual, performa menu, pengeluaran, stok bahan) untuk periode apa pun, plus **ekspor otomatis mingguan** ke `Download/KasirNusantara` setiap Senin (minggu lalu, Senin–Minggu).
  - **Printer thermal Bluetooth** ESC/POS 58/80 mm: pilih printer yang sudah di-pair, tes cetak, cetak otomatis setelah bayar, logo toko di struk.
  - **Logo & gambar latar toko** di Pengaturan (logo tampil di menu samping, nota, struk).
  - **Bunyi "ting"** saat pembayaran berhasil (bisa dimatikan).
  - **Kategori pengeluaran sendiri** dan **tambah akun kas/bank/e-wallet**.
  - **Filter tanggal** (pilih rentang sendiri) di Riwayat Transaksi dan Laporan.

## Rencana fase

| Fase | Isi |
|---|---|
| 1. MVP (sekarang) | Fondasi di atas. |
| 2. Siap jual | Printer thermal Bluetooth 58/80 mm (ESC/POS), PIN karyawan & hak akses per peran, enkripsi database (SQLCipher + Android Keystore), backup/restore terenkripsi, pengecekan lisensi di kode native (NDK) + cek tanda tangan APK + deteksi root/hook/emulator, aktivasi online opsional, pindah HP. |
| 3. Restoran | Manajemen meja, Kitchen Display System dengan alur status (Baru → Diproses → Sedang dimasak → Siap → Disajikan / Dibatalkan), perangkat pendukung lewat WiFi lokal, printer dapur & bar, split bill, pembayaran gabungan, modul pajak lengkap. |
| 4. Bisnis lengkap | Pelanggan & member (poin, deposit, voucher), karyawan (absensi, shift, gaji, komisi), supplier & PO, utang piutang, 14 laporan dengan ekspor Excel & PDF. |
| 5. Opsional | Sinkron cloud multi-cabang. |

## Arsitektur

- **Kotlin + Jetpack Compose** (Material 3), Android 8.0+ (minSdk 26), HP & tablet (layout menyesuaikan lebar layar).
- **Room / SQLite** lokal, tanpa internet. Uang disimpan dalam `Long` rupiah.
- Tanpa framework DI (`AppContainer` sederhana) agar APK kecil. APK rilis ter-obfuscate R8 ±2,8 MB.
- Warna espresso `#2A1A12` + merah cabai `#E2412F`, font Plus Jakarta Sans (dibundel, lisensi OFL di `licenses/`).

```
app/src/main/java/com/jnuspro/kasir/
  domain/      HppCalculator, Pricing (service + PBJT), PphUmkm  ← logika murni, dites unit
  data/db/     Entities (32 tabel), DAO, AppDatabase
  data/repo/   Catalog (menu, bahan, resep, stok), Sale (checkout/batal), Report, Finance, Settings, DemoSeeder
  license/     LicenseManager (Kode Perangkat, demo, aktivasi)
  ui/          KasirRoot (navigasi), screens/, components/, theme/
license-core/  Format & verifikasi Kode Aktivasi (dipakai aplikasi DAN generator)
tools/license-generator/  Alat penjual: buat kunci, 100 nomor lisensi, Kode Aktivasi
```

## Build

Butuh JDK 17+ dan Android SDK (atau buka di Android Studio).

```bash
./gradlew :license-core:test testDebugUnitTest   # semua tes
./gradlew assembleDebug                          # app/build/outputs/apk/debug/app-debug.apk
```

Setiap push/PR, GitHub Actions menjalankan tes dan mengunggah **APK debug** sebagai artefak `KasirNusantara-debug-apk` (tab Actions → run terbaru → Artifacts). Pasang di HP: unduh, ekstrak zip, buka file `.apk`, izinkan "instal dari sumber tidak dikenal".

### Build rilis (untuk dijual)

Build rilis **menolak** memakai kunci lisensi DEV. Siapkan kunci sendiri sekali saja, di luar repo:

```bash
./gradlew :tools:license-generator:run --args="genkeys /path/aman/license-keys"
./gradlew assembleRelease -PLICENSE_PUBLIC_KEY=$(cat /path/aman/license-keys/public-key.txt)
```

Tanda tangan APK rilis diambil dari properti (simpan di `~/.gradle/gradle.properties`, **jangan** di repo):

```
RELEASE_STORE_FILE=/path/aman/kasir-nusantara-rilis.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=kasirnusantara
RELEASE_KEY_PASSWORD=...
```

Keystore yang sama **wajib** dipakai untuk semua update; kalau hilang, pembeli harus uninstal (data hilang) untuk memasang versi baru. Simpan cadangannya di dua tempat.

Build type `staging` = rilis (R8) bertanda tangan kunci uji, dipakai CI untuk memastikan build ter-obfuscate tetap terbuka normal di emulator.

## Alur lisensi (100 lisensi)

1. Penjual (sekali): `genkeys` lalu `serials register.csv` → 100 kunci `JNS-001-XXXX-XXXX` … `JNS-100-XXXX-XXXX`.
2. Pembeli memasang APK → mode demo. Di **Pengaturan & Lisensi** ada **Kode Perangkat**; tombol "Kirim via WhatsApp" mengirim kunci + Kode Perangkat ke penjual.
3. Penjual membuat Kode Aktivasi:
   ```bash
   ./gradlew :tools:license-generator:run --args="activate /path/aman/license-keys/private-key.txt register.csv JNS-001-XXXX-XXXX ABCD-EFGH-JKMN-PQRS RESTO 2 Kedai Nusantara"
   ```
   Generator menolak kunci di luar 100 nomor, kunci dicabut, atau kunci yang sudah dipakai di perangkat lain, dan mencatatnya di register.
4. Pembeli menempel Kode Aktivasi → aktif selamanya tanpa internet. Nama usaha tercetak di nota.

Untuk uji coba APK debug, gunakan kunci DEV di `tools/license-generator/dev-keys/` (bukan rahasia, hanya untuk pengembangan).

Catatan jujur: tidak ada aplikasi offline yang 100% mustahil dibobol. Targetnya membuat pembobolan mahal, mudah dilacak (nama pembeli di setiap nota), dan tidak berguna untuk dibagikan (kode terikat perangkat). Lapisan pengaman tambahan ada di Fase 2.
