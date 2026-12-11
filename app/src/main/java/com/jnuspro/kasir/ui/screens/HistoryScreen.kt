package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.SaleEntity
import com.jnuspro.kasir.data.db.SaleStatus
import com.jnuspro.kasir.data.repo.SaleDetail
import com.jnuspro.kasir.license.LicenseState
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.EmptyState
import com.jnuspro.kasir.ui.components.Pill
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.ui.theme.Warning
import com.jnuspro.kasir.util.DateRange
import com.jnuspro.kasir.util.Receipt
import com.jnuspro.kasir.util.formatDateTime
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Period(val label: String) { HARI_INI("Hari ini"), TUJUH_HARI("7 hari"), BULAN_INI("Bulan ini"), TAHUN_INI("Tahun ini");
    fun range(): Pair<Long, Long> = when (this) {
        HARI_INI -> DateRange.today(); TUJUH_HARI -> DateRange.lastDays(7); BULAN_INI -> DateRange.thisMonth(); TAHUN_INI -> DateRange.thisYear()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(private val c: AppContainer) : ViewModel() {
    val period = MutableStateFlow(Period.HARI_INI)
    val sales = period.flatMapLatest { p -> p.range().let { c.sales.observeSales(it.first, it.second) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val selected = MutableStateFlow<Pair<SaleDetail, String>?>(null)

    fun open(id: Long) = viewModelScope.launch {
        val d = c.sales.detail(id) ?: return@launch
        val lic = (c.license.state.value as? LicenseState.Active)?.payload?.businessName
        selected.value = d to Receipt.build(d, c.settings.current(), lic)
    }

    fun void(id: Long, reason: String) = viewModelScope.launch { c.sales.void(id, reason); open(id) }
}

@Composable
fun HistoryScreen() {
    val vm = appViewModel { HistoryViewModel(it) }
    val period by vm.period.collectAsState()
    val sales by vm.sales.collectAsState()
    val selected by vm.selected.collectAsState()
    var voiding by remember { mutableStateOf<SaleEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { p -> FilterChip(selected = p == period, onClick = { vm.period.value = p }, label = { Text(p.label) }) }
        }
        val paid = sales.filter { it.status == SaleStatus.LUNAS }
        Text("${paid.size} transaksi lunas · ${rupiah(paid.sumOf { it.total })}", color = Muted, modifier = Modifier.padding(vertical = 8.dp))
        if (sales.isEmpty()) EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "Belum ada transaksi", "Transaksi dari kasir akan muncul di sini.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sales, key = { it.id }) { s ->
                SectionCard(modifier = Modifier.clickable { vm.open(s.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.number, style = MaterialTheme.typography.titleSmall)
                            Text("${formatDateTime(s.createdAt)} · ${s.orderType.label}" + if (s.customerName.isNotBlank()) " · ${s.customerName}" else "",
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(rupiah(s.total), style = MaterialTheme.typography.titleSmall)
                            when {
                                s.status == SaleStatus.BATAL -> Pill("DIBATALKAN", Chili)
                                s.isDemo -> Pill("DEMO", Warning)
                                else -> Pill("LUNAS", Success)
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { (d, text) ->
        ReceiptDialog(d, text, onDismiss = { vm.selected.value = null }, onVoid = { voiding = d.sale })
    }
    voiding?.let { s ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voiding = null },
            title = { Text("Batalkan ${s.number}?") },
            text = {
                Column {
                    Text("Transaksi tidak dihapus, hanya ditandai batal. Stok bahan dan kas dikembalikan, dan tercatat di log aktivitas.", color = Muted)
                    TextInput(reason, { reason = it }, "Alasan pembatalan (wajib)")
                }
            },
            confirmButton = { TextButton(enabled = reason.isNotBlank(), onClick = { vm.void(s.id, reason.trim()); voiding = null }) { Text("Batalkan transaksi", color = Chili) } },
            dismissButton = { TextButton(onClick = { voiding = null }) { Text("Kembali") } },
        )
    }
}
