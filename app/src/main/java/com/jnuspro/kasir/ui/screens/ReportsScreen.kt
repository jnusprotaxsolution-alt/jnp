package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.Station
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.MenuPerf
import com.jnuspro.kasir.data.repo.ReportData
import com.jnuspro.kasir.domain.PbjtStatus
import com.jnuspro.kasir.domain.PphUmkm
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.Divider
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.ui.theme.Warning
import com.jnuspro.kasir.util.formatDate
import com.jnuspro.kasir.util.pct
import com.jnuspro.kasir.util.qty
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Success
import java.text.DateFormatSymbols
import com.jnuspro.kasir.util.ID_LOCALE

class ReportsViewModel(private val c: AppContainer) : ViewModel() {
    val period = MutableStateFlow<Period?>(Period.HARI_INI)
    val custom = MutableStateFlow(com.jnuspro.kasir.util.DateRange.today())
    val report = MutableStateFlow<ReportData?>(null)
    val exported = MutableStateFlow<com.jnuspro.kasir.export.ExportResult?>(null)
    val exportMsg = MutableStateFlow<String?>(null)
    val exporter = c.exporter

    fun export(from: Long, to: Long, label: String) = viewModelScope.launch {
        exportMsg.value = "Membuat file Excel…"
        runCatching { c.exporter.export(from, to, label) }
            .onSuccess { exported.value = it; exportMsg.value = "Tersimpan di ${it.location}" }
            .onFailure { exportMsg.value = "Gagal membuat Excel: ${it.message}" }
    }
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    init {
        viewModelScope.launch {
            combine(period, custom, c.sales.changes) { p, r, _ -> p?.range() ?: r }.collect { range ->
                val (from, to) = range
                report.value = c.reports.build(from, to)
            }
        }
    }
}

@Composable
fun ReportsScreen() {
    val vm = appViewModel { ReportsViewModel(it) }
    val period by vm.period.collectAsState()
    val r by vm.report.collectAsState()
    val settings by vm.settings.collectAsState()
    val wide = LocalConfiguration.current.screenWidthDp >= 900
    val custom by vm.custom.collectAsState()
    val exported by vm.exported.collectAsState()
    val exportMsg by vm.exportMsg.collectAsState()
    var picking by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(period == null, { picking = true }, label = { Text(if (period == null) rangeLabel(custom) else "Pilih tanggal") },
                leadingIcon = { Icon(Icons.Default.DateRange, null) })
            Period.entries.forEach { p -> FilterChip(p == period, { vm.period.value = p }, label = { Text(p.label) }) }
        }
        val data = r ?: return@Column
        Text("Periode ${formatDate(data.from)} – ${formatDate(data.to)}", color = Muted, style = MaterialTheme.typography.bodySmall)

        SectionCard("Unduh Excel") {
            Text("Berisi ringkasan laba rugi, daftar transaksi, item terjual, performa menu, pengeluaran, dan stok bahan.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Excel periode ini", icon = Icons.Default.Download, onClick = { vm.export(data.from, data.to, "Laporan") }, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { com.jnuspro.kasir.export.ExcelExporter.lastWeek().let { vm.export(it.first, it.second, "Laporan_Mingguan") } }, modifier = Modifier.weight(1f)) { Text("Minggu lalu") }
            }
            exportMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Gagal")) Chili else Success, modifier = Modifier.padding(top = 6.dp)) }
            exported?.let { e -> TextButton(onClick = { ctx.startActivity(vm.exporter.shareIntent(e)) }) { Icon(Icons.Default.Share, null); Text("  Bagikan / buka file (WA, Drive, Excel)") } }
        }

        val sections = listOf<@Composable (Modifier) -> Unit>(
            { m -> SalesSummaryCard(data, m) },
            { m -> ProfitLossCard(data, m) },
            { m -> MenuListCard("Menu terlaris", data.menus.sortedByDescending { it.row.qty }, m) { "${it.row.qty} porsi · ${rupiah(it.row.revenue)}" } },
            { m -> MenuListCard("Menu paling menguntungkan", data.menus.sortedByDescending { it.profit }, m) { "laba ${rupiah(it.profit)}" } },
            { m -> MenuListCard("Penjualan makanan", data.menus.filter { it.station != Station.BAR }.sortedByDescending { it.row.revenue }, m) { "${it.row.qty} · ${rupiah(it.row.revenue)}" } },
            { m -> MenuListCard("Penjualan minuman (per ukuran)", data.menus.filter { it.station == Station.BAR }.sortedByDescending { it.row.revenue }, m) { "${it.row.qty} · ${rupiah(it.row.revenue)}" } },
            { m -> UsageCard(data, m) },
            { m -> TaxCard(data, settings, m) },
        )
        if (wide) sections.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { pair.forEach { it(Modifier.weight(1f)) } } }
        else sections.forEach { it(Modifier) }
        Text("Ekspor PDF dan 14 laporan lengkap menyusul di fase berikutnya.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    if (picking) DateRangeDialog(custom, onDismiss = { picking = false }) { vm.custom.value = it; vm.period.value = null; picking = false }
}

@Composable
private fun SalesSummaryCard(d: ReportData, m: Modifier) {
    val s = d.summary
    SectionCard("Ringkasan penjualan", m) {
        KeyValue("Total dibayar pelanggan", rupiah(s.grossTotal), bold = true)
        KeyValue("Jumlah transaksi", s.count.toString())
        KeyValue("Rata-rata per transaksi", rupiah(s.average))
        KeyValue("Total diskon", rupiah(s.discount))
        if (s.serviceCharge > 0) KeyValue("Service charge", rupiah(s.serviceCharge))
        if (s.pbjt > 0) KeyValue("PBJT terpungut (titipan)", rupiah(s.pbjt))
        Divider()
        Text("Per metode bayar", style = MaterialTheme.typography.labelLarge)
        if (d.payments.isEmpty()) Text("-", color = Muted)
        d.payments.forEach { KeyValue("${it.method.label} (${it.count})", rupiah(it.amount)) }
    }
}

@Composable
private fun ProfitLossCard(d: ReportData, m: Modifier) {
    val s = d.summary
    SectionCard("Laba rugi", m) {
        KeyValue("Penjualan bersih (tanpa PBJT)", rupiah(s.netSales))
        KeyValue("HPP (biaya bahan sesuai resep)", "-" + rupiah(s.hpp))
        KeyValue("Laba kotor", rupiah(s.grossProfit), bold = true)
        KeyValue("Food cost", pct(s.foodCostPct))
        Divider()
        d.expenses.forEach { (cat, amt) -> KeyValue("Biaya $cat", "-" + rupiah(amt)) }
        if (d.expenses.isEmpty()) Text("Belum ada pengeluaran operasional di periode ini.", color = Muted, style = MaterialTheme.typography.bodySmall)
        KeyValue("Laba bersih", rupiah(d.netProfit), bold = true, color = if (d.netProfit >= 0) Success else Chili)
        if (d.purchases > 0) Text("Pembelian bahan ${rupiah(d.purchases)} masuk persediaan, bukan biaya. Biaya bahan dihitung lewat HPP saat terjual.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MenuListCard(title: String, list: List<MenuPerf>, m: Modifier, value: (MenuPerf) -> String) {
    SectionCard(title, m) {
        if (list.isEmpty()) Text("Belum ada data.", color = Muted)
        list.take(10).forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text("${i + 1}. ${p.label}", Modifier.weight(1f))
                Text(value(p), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun UsageCard(d: ReportData, m: Modifier) {
    SectionCard("Pemakaian bahan baku", m) {
        if (d.usage.isEmpty()) Text("Belum ada pemakaian.", color = Muted)
        d.usage.take(15).forEach { u ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(u.name)
                    val extra = buildList {
                        if (u.waste != 0.0) add("waste ${qty(u.waste)}")
                        if (u.opnameDiff != 0.0) add("selisih opname ${qty(u.opnameDiff)}")
                    }
                    if (extra.isNotEmpty()) Text(extra.joinToString(" · "), color = Warning, style = MaterialTheme.typography.bodySmall)
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text("${qty(u.usedBySales)} ${u.unit}", fontWeight = FontWeight.SemiBold)
                    Text(rupiah(u.value), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun TaxCard(d: ReportData, s: AppSettings, m: Modifier) {
    SectionCard("Rekap pajak (dihitung terpisah)", m) {
        Text("PBJT makanan & minuman (pajak daerah)", style = MaterialTheme.typography.labelLarge)
        Text(s.tax.pbjtStatus.label + if (s.tax.pbjtStatus == PbjtStatus.WAJIB_PUNGUT) " · tarif ${pct(s.tax.pbjtRatePct)}" else "", color = Muted, style = MaterialTheme.typography.bodySmall)
        KeyValue("PBJT terpungut periode ini", rupiah(d.summary.pbjt), bold = true)
        Text("Titipan pembeli, disetor ke Bapenda. Tidak dihitung sebagai omzet.", color = Muted, style = MaterialTheme.typography.bodySmall)
        Divider()
        Text("PPh Final UMKM ${pct(s.pph.ratePct)} (PP 20/2026) · tahun berjalan", style = MaterialTheme.typography.labelLarge)
        Text("${s.pph.taxpayerType.label}" + if (!s.pph.taxpayerType.eligibleFinal) " · tidak memakai tarif final, konsultasikan tarif umum" else "", color = Muted, style = MaterialTheme.typography.bodySmall)
        val cum = d.pphYear.lastOrNull()?.cumulativeAfter ?: 0L
        val progress = (cum.toFloat() / s.pph.freeThreshold).coerceIn(0f, 1f)
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp),
            color = when (PphUmkm.alert(cum, s.pph)) { PphUmkm.Alert.NONE -> Success; PphUmkm.Alert.NEAR_THRESHOLD -> Warning; else -> Chili })
        Text("Omzet kumulatif ${rupiah(cum)} dari batas bebas ${rupiah(s.pph.freeThreshold)}", style = MaterialTheme.typography.bodySmall)
        when (PphUmkm.alert(cum, s.pph)) {
            PphUmkm.Alert.NEAR_THRESHOLD -> Text("Omzet sudah di atas 80% batas Rp500 juta.", color = Warning, style = MaterialTheme.typography.bodySmall)
            PphUmkm.Alert.OVER_THRESHOLD -> Text("Omzet melewati batas bebas. PPh Final dihitung untuk kelebihannya.", color = Chili, style = MaterialTheme.typography.bodySmall)
            PphUmkm.Alert.OVER_CEILING -> Text("Omzet melewati Rp4,8 miliar: fasilitas tarif 0,5% tidak berlaku lagi.", color = Chili, style = MaterialTheme.typography.bodySmall)
            else -> {}
        }
        Spacer(Modifier.height(6.dp))
        val months = DateFormatSymbols(ID_LOCALE).shortMonths
        d.pphYear.forEachIndexed { i, pm ->
            if (pm.revenue > 0 || pm.tax > 0) Row(Modifier.fillMaxWidth()) {
                Text(months[i], Modifier.width(48.dp))
                Text(rupiah(pm.revenue), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text("PPh ${rupiah(pm.tax)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
            }
        }
        KeyValue("Total PPh Final tahun ini", rupiah(d.pphYear.sumOf { it.tax }), bold = true)
        Text("Angka tarif dan batas bisa diubah di Pengaturan. Konfirmasi dengan konsultan pajak sebelum lapor.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
