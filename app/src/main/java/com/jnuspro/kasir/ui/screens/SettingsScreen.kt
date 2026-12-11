package com.jnuspro.kasir.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.jnuspro.kasir.ui.receiptLogo
import com.jnuspro.kasir.ui.theme.Cream
import com.jnuspro.kasir.ui.theme.Line
import com.jnuspro.kasir.util.Branding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.BuildConfig
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.CostMethod
import com.jnuspro.kasir.domain.PbjtStatus
import com.jnuspro.kasir.domain.TaxpayerType
import com.jnuspro.kasir.license.LicenseManager
import com.jnuspro.kasir.license.LicenseState
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.ConfirmDialog
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.ui.theme.Warning
import com.jnuspro.kasir.util.formatDate
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.qty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val license = c.license.state
    val deviceCode get() = c.license.deviceCode
    val loaded = MutableStateFlow<AppSettings?>(null)
    val message = MutableStateFlow<String?>(null)

    init { viewModelScope.launch { loaded.value = c.settings.current() } }

    fun save(s: AppSettings, then: (() -> Unit)? = null) = viewModelScope.launch {
        c.settings.save(s); loaded.value = s
        if (then == null) message.value = "Pengaturan tersimpan." else then()
    }
    val branding = c.branding
    fun importImage(kind: Branding.Kind, uri: android.net.Uri) = viewModelScope.launch {
        message.value = if (c.branding.import(kind, uri)) "Gambar tersimpan." else "Gambar tidak bisa dibuka. Coba pilih gambar lain (JPG/PNG)."
    }
    fun paired() = c.printer.paired()
    fun activate(code: String) = viewModelScope.launch {
        message.value = c.license.activate(code, c.sales.demoSalesCount()) ?: "Lisensi aktif. Terima kasih!"
    }
    fun seed() = viewModelScope.launch { c.seeder().seed(); message.value = "Data contoh Kedai Nusantara ditambahkan." }
}

@Composable
fun SettingsScreen() {
    val vm = appViewModel { SettingsViewModel(it) }
    val loaded by vm.loaded.collectAsState()
    val license by vm.license.collectAsState()
    val msg by vm.message.collectAsState()
    val s0 = loaded ?: return
    var s by remember(s0) { mutableStateOf(s0) }
    var confirmSeed by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LicenseCard(license, vm.deviceCode, s.businessName) { vm.activate(it) }
        msg?.let { Text(it, color = if (it.contains("aktif") || it.contains("tersimpan") || it.contains("ditambahkan")) Success else Chili, fontWeight = FontWeight.Bold) }

        SectionCard("Profil usaha") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(s.businessName, { s = s.copy(businessName = it) }, "Nama usaha")
                TextInput(s.address, { s = s.copy(address = it) }, "Alamat")
                TextInput(s.phone, { s = s.copy(phone = it) }, "No. telepon / WhatsApp")
                TextInput(s.npwp, { s = s.copy(npwp = it) }, "NPWP / NIK")
                TextInput(s.receiptFooter, { s = s.copy(receiptFooter = it) }, "Pesan di bawah nota")
            }
        }

        SectionCard("Service charge & PBJT (pajak daerah)") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(qty(s.tax.serviceChargePct), { v -> parseNumber(v)?.let { s = s.copy(tax = s.tax.copy(serviceChargePct = it)) } ?: run { if (v.isBlank()) s = s.copy(tax = s.tax.copy(serviceChargePct = 0.0)) } },
                    "Service charge", number = true, suffix = "%")
                DropdownField("Status PBJT usaha", PbjtStatus.entries, s.tax.pbjtStatus, { it.label }, { s = s.copy(tax = s.tax.copy(pbjtStatus = it)) })
                if (s.tax.pbjtStatus == PbjtStatus.WAJIB_PUNGUT) {
                    TextInput(qty(s.tax.pbjtRatePct), { v -> parseNumber(v)?.let { s = s.copy(tax = s.tax.copy(pbjtRatePct = it.coerceIn(0.0, 10.0))) } },
                        "Tarif PBJT sesuai Perda (maks 10%)", number = true, suffix = "%")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Harga menu sudah termasuk PBJT", Modifier.weight(1f))
                        Switch(s.tax.pricesIncludeTax, { s = s.copy(tax = s.tax.copy(pricesIncludeTax = it)) })
                    }
                }
                Text("Hanya status \"wajib memungut\" yang menambahkan PBJT ke nota. PBJT dicatat sebagai titipan, tidak dihitung sebagai omzet PPh.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionCard("PPh Final UMKM (pajak pusat)") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hitung PPh Final UMKM", Modifier.weight(1f)); Switch(s.pph.enabled, { s = s.copy(pph = s.pph.copy(enabled = it)) })
                }
                DropdownField("Jenis wajib pajak", TaxpayerType.entries, s.pph.taxpayerType, { it.label }, { s = s.copy(pph = s.pph.copy(taxpayerType = it)) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextInput(qty(s.pph.ratePct), { v -> parseNumber(v)?.let { s = s.copy(pph = s.pph.copy(ratePct = it)) } }, "Tarif", Modifier.weight(1f), number = true, suffix = "%")
                    TextInput(s.pph.freeThreshold.toString(), { v -> parseNumber(v)?.let { s = s.copy(pph = s.pph.copy(freeThreshold = it.toLong())) } }, "Batas omzet bebas", Modifier.weight(1.4f), number = true, prefix = "Rp")
                }
                Text("Default sesuai PP 20/2026: 0,5% dari omzet; orang pribadi bebas sampai Rp500 juta setahun. Angka bisa diubah bila aturan berubah.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionCard("Resep, HPP & diskon") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField("Harga bahan untuk HPP", CostMethod.entries, s.costMethod, { it.label }, { s = s.copy(costMethod = it) })
                TextInput(qty(s.foodCostLimitPct), { v -> parseNumber(v)?.let { s = s.copy(foodCostLimitPct = it) } }, "Batas peringatan food cost", number = true, suffix = "%")
                TextInput(qty(s.discountLimitPct), { v -> parseNumber(v)?.let { s = s.copy(discountLimitPct = it) } }, "Batas diskon tanpa PIN supervisor", number = true, suffix = "%")
            }
        }

        BrandingCard(vm)

        SectionCard("Printer struk (thermal Bluetooth)") {
            val printer = com.jnuspro.kasir.ui.rememberPrintController()
            var picking by remember { mutableStateOf(false) }
            val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) picking = true }
            val ctxP = LocalContext.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Printer", style = MaterialTheme.typography.labelSmall, color = Muted)
                        Text(s.printerName.ifBlank { "Belum dipilih" }, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = {
                        val perm = if (android.os.Build.VERSION.SDK_INT >= 31) android.Manifest.permission.BLUETOOTH_CONNECT else null
                        if (perm != null && androidx.core.content.ContextCompat.checkSelfPermission(ctxP, perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) askPerm.launch(perm) else picking = true
                    }) { Text(if (s.printerAddress.isBlank()) "Pilih printer" else "Ganti") }
                }
                DropdownField("Lebar kertas", listOf(58, 80), s.paperMm, { "$it mm (${if (it >= 80) 48 else 32} karakter)" }, { s = s.copy(paperMm = it) })
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Cetak otomatis setelah bayar", Modifier.weight(1f)); Switch(s.autoPrint, { s = s.copy(autoPrint = it) }) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Cetak logo toko di struk", Modifier.weight(1f)); Switch(s.printLogo, { s = s.copy(printLogo = it) }) }
                OutlinedButton(enabled = s.printerAddress.isNotBlank(), onClick = {
                    vm.save(s) { printer.print { cc, st -> com.jnuspro.kasir.util.Receipt.escPosText(com.jnuspro.kasir.util.Receipt.testPage(st), st.businessName, st, cc.receiptLogo()) } }
                }) { Text("Tes cetak") }
                printer.status.value?.let { Text(it, color = if (it.startsWith("Struk terkirim") || it.startsWith("Mencetak")) Success else Chili, style = MaterialTheme.typography.bodySmall) }
                Text("Untuk printer thermal Bluetooth ESC/POS 58/80 mm (EPPOS, Panda, Xprinter, Zjiang, iWare, dll). Pasangkan (pair) printer di pengaturan Bluetooth HP dulu, PIN biasanya 0000 atau 1234.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (picking) com.jnuspro.kasir.ui.PrinterPickerDialog(vm.paired(), onDismiss = { picking = false }) { p ->
                s = s.copy(printerAddress = p.address, printerName = p.name); picking = false; vm.save(s)
            }
        }

        SectionCard("Kasir & laporan") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bunyi saat pembayaran selesai", Modifier.weight(1f))
                    TextButton(onClick = { com.jnuspro.kasir.util.PaySound.play() }) { Text("Dengar") }
                    Switch(s.soundOnPay, { s = s.copy(soundOnPay = it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ekspor Excel otomatis tiap minggu")
                        Text("Setiap Senin, laporan minggu lalu disimpan ke folder Download/KasirNusantara.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(s.weeklyExcel, { s = s.copy(weeklyExcel = it) })
                }
            }
        }

        PrimaryButton("Simpan pengaturan", onClick = { vm.save(s) }, modifier = Modifier.padding(vertical = 4.dp))

        SectionCard("Data") {
            OutlinedButton(onClick = { confirmSeed = true }) { Text("Isi data contoh (Kedai Nusantara)") }
            val ctxH = LocalContext.current
            if (com.jnuspro.kasir.util.HomeShortcut.supported(ctxH)) OutlinedButton(onClick = { com.jnuspro.kasir.util.HomeShortcut.request(ctxH) }) { Text("Tambahkan ikon ke layar utama HP") }
            Text("Backup & pulihkan database terenkripsi dan PIN karyawan hadir di fase berikutnya.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("Versi ${BuildConfig.VERSION_NAME}", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (confirmSeed) ConfirmDialog("Isi data contoh?", "Menu, bahan baku, dan resep contoh akan ditambahkan ke data Anda.", "Tambahkan", { vm.seed() }) { confirmSeed = false }
}

@Composable
private fun BrandingCard(vm: SettingsViewModel) {
    val ver by vm.branding.version.collectAsState()
    var target by remember { mutableStateOf(Branding.Kind.LOGO) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importImage(target, it) } }
    SectionCard("Logo & latar toko") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Branding.Kind.LOGO to "Logo toko", Branding.Kind.BACKGROUND to "Gambar latar (background)").forEach { (kind, label) ->
                val img = remember(ver, kind) { vm.branding.load(kind, 600)?.asImageBitmap() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (kind == Branding.Kind.LOGO) 64.dp else 96.dp, 64.dp).clip(RoundedCornerShape(10.dp)).background(Cream).border(1.dp, Line, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        if (img != null) Image(img, label, Modifier.fillMaxSize(), contentScale = if (kind == Branding.Kind.LOGO) ContentScale.Fit else ContentScale.Crop)
                        else Icon(Icons.Default.Image, null, tint = Muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                        Text(if (kind == Branding.Kind.LOGO) "Tampil di menu samping, nota, dan struk cetak." else "Tampil di belakang layar aplikasi & dashboard.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { target = kind; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (img == null) "Pilih gambar" else "Ganti") }
                            if (img != null) TextButton(onClick = { vm.branding.remove(kind) }) { Text("Hapus", color = Chili) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseCard(state: LicenseState, deviceCode: String, businessName: String, onActivate: (String) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    var licenseKey by remember { mutableStateOf("") }
    LaunchedEffect(state) { if (state is LicenseState.Active) code = "" }
    SectionCard("Lisensi") {
        when (state) {
            is LicenseState.Active -> {
                Text("AKTIF", color = Success, fontWeight = FontWeight.ExtraBold)
                KeyValue("Terdaftar atas nama", state.payload.businessName)
                KeyValue("Nomor lisensi", state.payload.licenseKey.take(7))
                KeyValue("Paket", state.payload.plan.label)
                KeyValue("Perangkat pendukung", state.payload.auxDevices.toString())
                KeyValue("Diaktifkan", formatDate(state.payload.issuedEpochDay * 86_400_000L))
            }
            is LicenseState.Demo -> Text("MODE DEMO · sisa ${state.daysLeft} hari atau ${state.transactionsLeft} transaksi", color = Warning, fontWeight = FontWeight.ExtraBold)
            LicenseState.DemoExpired -> Text("Masa demo habis (${LicenseManager.DEMO_DAYS} hari / ${LicenseManager.DEMO_TRANSACTIONS} transaksi). Aktifkan lisensi untuk lanjut berjualan.", color = Chili, fontWeight = FontWeight.Bold)
            LicenseState.ClockTampered -> Text("Jam HP terdeteksi dimundurkan. Perbaiki tanggal & jam HP untuk melanjutkan.", color = Chili, fontWeight = FontWeight.Bold)
        }
        if (state !is LicenseState.Active) {
            Text("Kode Perangkat", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            SelectionContainer { Text(deviceCode, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(deviceCode)) }) { Text("Salin") }
                OutlinedButton(onClick = {
                    val text = "Halo, saya ingin aktivasi Kasir Nusantara.\nNama usaha: $businessName\nKunci lisensi: ${licenseKey.ifBlank { "-" }}\nKode Perangkat: $deviceCode"
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Kirim permintaan aktivasi"))
                }) { Text("Kirim via WhatsApp") }
            }
            TextInput(licenseKey, { licenseKey = it.uppercase() }, "Kunci lisensi dari penjual (JNS-...)")
            TextInput(code, { code = it }, "Tempel Kode Aktivasi di sini", singleLine = false)
            PrimaryButton("Aktifkan", onClick = { onActivate(code) }, enabled = code.isNotBlank())
            Text("1) Kirim kunci lisensi + Kode Perangkat ke penjual.  2) Tempel Kode Aktivasi yang Anda terima.  Setelah aktif, aplikasi tidak butuh internet.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (BuildConfig.IS_DEV_LICENSE_KEY) Text("Build uji coba: memakai kunci lisensi DEV.", color = Warning, style = MaterialTheme.typography.bodySmall)
    }
}
