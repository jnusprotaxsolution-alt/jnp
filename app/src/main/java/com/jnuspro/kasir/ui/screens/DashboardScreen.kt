package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.ReportData
import com.jnuspro.kasir.domain.HppCalculator
import com.jnuspro.kasir.ui.Dest
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.EmptyState
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.StatCard
import com.jnuspro.kasir.ui.container
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Espresso
import com.jnuspro.kasir.ui.theme.Line
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.ui.theme.Warning
import com.jnuspro.kasir.util.DateRange
import com.jnuspro.kasir.util.formatDay
import com.jnuspro.kasir.util.pct
import com.jnuspro.kasir.util.qty
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(private val c: AppContainer) : ViewModel() {
    val today = MutableStateFlow<ReportData?>(null)
    val week = MutableStateFlow<ReportData?>(null)
    val menuCount = c.catalog.menuItems.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lowStock = c.catalog.ingredients.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            c.sales.changes.collect {
                today.value = c.reports.build(DateRange.today().first, DateRange.today().second)
                week.value = c.reports.build(DateRange.lastDays(7).first, DateRange.lastDays(7).second)
            }
        }
    }

    fun seedDemo() = viewModelScope.launch { c.seeder().seed() }
}

@Composable
fun DashboardScreen(onNavigate: (Dest) -> Unit) {
    val vm = appViewModel { DashboardViewModel(it) }
    val today by vm.today.collectAsState()
    val week by vm.week.collectAsState()
    val menus by vm.menuCount.collectAsState()
    val ingredients by vm.lowStock.collectAsState()
    val wide = LocalConfiguration.current.screenWidthDp >= 700

    if (menus != null && menus!!.isEmpty()) {
        EmptyState(
            Icons.Default.RestaurantMenu, "Selamat datang!",
            "Belum ada menu. Isi data contoh untuk mencoba, atau mulai tambah menu Anda sendiri.",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton("Isi data contoh (Kedai Nusantara)", onClick = { vm.seedDemo() })
                TextButton(onClick = { onNavigate(Dest.MENU) }) { Text("Tambah menu sendiri") }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val s = today?.summary
        val cards = listOf<@Composable (Modifier) -> Unit>(
            { StatCard("Omzet hari ini", rupiah(s?.grossTotal ?: 0), it, icon = Icons.Default.Payments, accent = Chili) },
            { StatCard("Transaksi", (s?.count ?: 0).toString(), it, sub = "Rata-rata ${rupiah(s?.average ?: 0)}", icon = Icons.Default.ReceiptLong) },
            { StatCard("Laba kotor", rupiah(s?.grossProfit ?: 0.0), it, sub = "Omzet − HPP", icon = Icons.Default.TrendingUp, accent = Success) },
            { StatCard("Food cost", pct(s?.foodCostPct ?: 0.0), it, sub = "HPP ${rupiah(s?.hpp ?: 0.0)}", icon = Icons.Default.Inventory2, accent = Warning) },
        )
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { cards.forEach { it(Modifier.weight(1f)) } }
        else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { cards[0](Modifier.weight(1f)); cards[1](Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { cards[2](Modifier.weight(1f)); cards[3](Modifier.weight(1f)) }
        }

        SectionCard("Penjualan 7 hari") { week?.let { SalesBarChart(it) } }

        val top = today?.menus.orEmpty().sortedByDescending { it.row.qty }.take(5)
        val low = ingredients.filter { it.stockQty <= it.minStock }
        val left: @Composable (Modifier) -> Unit = { m ->
            SectionCard("5 menu terlaris hari ini", m) {
                if (top.isEmpty()) Text("Belum ada penjualan hari ini.", color = Muted)
                top.forEachIndexed { i, p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${i + 1}. ${p.label}", Modifier.weight(1f))
                        Text("${p.row.qty} porsi", color = Muted)
                    }
                }
            }
        }
        val right: @Composable (Modifier) -> Unit = { m ->
            SectionCard("Stok bahan di bawah minimum", m) {
                if (low.isEmpty()) Text("Semua stok aman.", color = Success)
                low.take(8).forEach { LowStockRow(it) { onNavigate(Dest.INGREDIENTS) } }
            }
        }
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { left(Modifier.weight(1f)); right(Modifier.weight(1f)) }
        else { left(Modifier); right(Modifier) }
    }
}

@Composable
private fun LowStockRow(i: IngredientEntity, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Warning, null, tint = Chili, modifier = Modifier.padding(end = 6.dp))
        Text(i.name, Modifier.weight(1f))
        Text("${qty(i.stockQty)} / min ${qty(i.minStock)} ${i.baseUnit}", color = Chili, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun SalesBarChart(data: ReportData) {
    val max = (data.days.maxOfOrNull { it.total } ?: 0L).coerceAtLeast(1L)
    Column {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = data.days.size.coerceAtLeast(1)
            val slot = size.width / n
            val barW = slot * 0.55f
            data.days.forEachIndexed { i, d ->
                val h = size.height * (d.total.toFloat() / max)
                drawRoundRect(
                    color = if (i == n - 1) Chili else Espresso.copy(alpha = 0.75f),
                    topLeft = Offset(i * slot + (slot - barW) / 2, size.height - h),
                    size = Size(barW, h), cornerRadius = CornerRadius(6f, 6f),
                )
            }
            drawLine(Line, Offset(0f, size.height), Offset(size.width, size.height), 2f)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            data.days.forEach { d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatDay(d.dayStart), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
                    Text(if (d.total >= 1000) "${d.total / 1000}rb" else d.total.toString(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

// ---------- Lonceng notifikasi ----------
data class AlertItem(val title: String, val message: String, val dest: Dest, val critical: Boolean)

@Composable
fun rememberAlerts(): List<AlertItem> {
    val c = container()
    val flow = remember {
        combine(c.catalog.ingredients, c.catalog.costing, c.catalog.menuItems, c.catalog.variants, c.settings.settings) { ings, costing, menus, variants, s: AppSettings ->
            val out = ArrayList<AlertItem>()
            ings.filter { it.stockQty <= it.minStock }.forEach {
                out += AlertItem("Stok ${it.name} menipis", "Sisa ${qty(it.stockQty)} ${it.baseUnit}, minimum ${qty(it.minStock)}", Dest.INGREDIENTS, true)
            }
            val vByMenu = variants.groupBy { it.menuItemId }
            menus.forEach { m ->
                val rows = vByMenu[m.id].orEmpty().map { v -> "${m.name} (${v.name})" to (costing.menuCost(m.id, v.id) to v.price) }
                    .ifEmpty { listOf(m.name to (costing.menuCost(m.id, null) to m.price)) }
                rows.forEach { (name, pair) ->
                    val fc = HppCalculator.foodCostPct(pair.first, pair.second)
                    if (pair.first > 0 && fc > s.foodCostLimitPct) out += AlertItem("Food cost $name ${pct(fc)}", "Di atas batas ${pct(s.foodCostLimitPct)}. Pertimbangkan naik harga atau ubah resep.", Dest.HPP, false)
                }
            }
            out
        }
    }
    val alerts by flow.collectAsState(initial = emptyList())
    return alerts
}

@Composable
fun NotificationsDialog(alerts: List<AlertItem>, onDismiss: () -> Unit, onOpen: (Dest) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notifikasi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (alerts.isEmpty()) Text("Tidak ada pemberitahuan. Semua aman.", color = Muted)
                alerts.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { onOpen(a.dest) }.padding(vertical = 8.dp)) {
                        Icon(Icons.Default.Warning, null, tint = if (a.critical) Chili else Warning)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(a.title, style = MaterialTheme.typography.titleSmall)
                            Text(a.message, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
