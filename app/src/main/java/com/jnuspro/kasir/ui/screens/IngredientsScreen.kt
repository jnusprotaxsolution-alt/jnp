package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.CashAccountEntity
import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.db.StockMoveType
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.EmptyState
import com.jnuspro.kasir.ui.components.FormDialog
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.Pill
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.qty
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class IngredientsViewModel(private val c: AppContainer) : ViewModel() {
    val ingredients = c.catalog.ingredients.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val accounts = c.finance.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val message = MutableStateFlow<String?>(null)

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() } catch (e: Exception) { message.value = e.message ?: "Gagal menyimpan" }
    }
    fun save(i: IngredientEntity) = run { c.catalog.saveIngredient(i) }
    fun purchase(i: IngredientEntity, q: Double, total: Long, accountId: Long?) = run { c.catalog.purchase(i.id, q, total, null, accountId) }
    fun stockOut(i: IngredientEntity, q: Double, type: StockMoveType, note: String) = run { c.catalog.stockOut(i.id, q, type, note) }
    fun opname(counts: Map<Long, Double>) = run { c.catalog.opname(counts, "Stok opname") }
}

val BASE_UNITS = listOf("gram", "ml", "pcs", "butir", "porsi", "lembar", "ikat", "buah")

@Composable
fun IngredientsScreen() {
    val vm = appViewModel { IngredientsViewModel(it) }
    val list by vm.ingredients.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val msg by vm.message.collectAsState()
    var editing by remember { mutableStateOf<IngredientEntity?>(null) }
    var buying by remember { mutableStateOf<IngredientEntity?>(null) }
    var out by remember { mutableStateOf<IngredientEntity?>(null) }
    var opname by remember { mutableStateOf(false) }
    var onlyLow by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Tambah bahan", onClick = { editing = IngredientEntity(name = "", baseUnit = "gram", purchaseUnit = "kg", purchaseToBase = 1000.0) })
            OutlinedButton(onClick = { opname = true }) { Text("Stok opname") }
            FilterChip(onlyLow, { onlyLow = !onlyLow }, label = { Text("Stok menipis") })
        }
        val value = list.sumOf { it.stockQty.coerceAtLeast(0.0) * it.lastCost }
        Text("${list.size} bahan · nilai persediaan ${rupiah(value)}", color = Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        if (list.isEmpty()) EmptyState(Icons.Default.Inventory2, "Belum ada bahan baku", "Tambahkan bahan seperti beras, ayam, susu, biji kopi beserta harga belinya.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list.filter { !onlyLow || it.stockQty <= it.minStock }, key = { it.id }) { i ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i.name, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.width(6.dp))
                                if (i.stockQty <= i.minStock) Pill("Menipis", Chili)
                            }
                            Text("${rupiah(i.lastCost * i.purchaseToBase)} / ${i.purchaseUnit}  ·  ${rupiah(i.lastCost)}${if (i.lastCost < 100) " (" + qty(i.lastCost) + ")" else ""} / ${i.baseUnit}",
                                color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${qty(i.stockQty)} ${i.baseUnit}", fontWeight = FontWeight.Bold, color = if (i.stockQty <= i.minStock) Chili else Success)
                            Text("min ${qty(i.minStock)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { buying = i }) { Text("Stok masuk") }
                        TextButton(onClick = { out = i }) { Text("Keluar / waste") }
                        TextButton(onClick = { editing = i }) { Text("Ubah") }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    editing?.let { i -> IngredientDialog(i, onDismiss = { editing = null }) { vm.save(it); editing = null } }
    buying?.let { i -> PurchaseDialog(i, accounts, onDismiss = { buying = null }) { q, t, a -> vm.purchase(i, q, t, a); buying = null } }
    out?.let { i -> StockOutDialog(i, onDismiss = { out = null }) { q, type, note -> vm.stockOut(i, q, type, note); out = null } }
    if (opname) OpnameDialog(list, onDismiss = { opname = false }) { vm.opname(it); opname = false }
    msg?.let { AlertDialog(onDismissRequest = { vm.message.value = null }, title = { Text("Perhatian") }, text = { Text(it) }, confirmButton = { TextButton({ vm.message.value = null }) { Text("OK") } }) }
}

@Composable
private fun IngredientDialog(i: IngredientEntity, onDismiss: () -> Unit, onSave: (IngredientEntity) -> Unit) {
    val isNew = i.id == 0L
    var name by remember { mutableStateOf(i.name) }
    var base by remember { mutableStateOf(i.baseUnit) }
    var buy by remember { mutableStateOf(i.purchaseUnit) }
    var conv by remember { mutableStateOf(qty(i.purchaseToBase)) }
    var min by remember { mutableStateOf(if (i.minStock > 0) qty(i.minStock) else "") }
    var price by remember { mutableStateOf(if (i.lastCost > 0) Math.round(i.lastCost * i.purchaseToBase).toString() else "") }
    var stock by remember { mutableStateOf("") }
    val c = parseNumber(conv)?.takeIf { it > 0 }
    val p = parseNumber(price)
    FormDialog(if (isNew) "Bahan baru" else "Ubah ${i.name}", onDismiss = onDismiss, onSave = {
        if (name.isNotBlank() && c != null) {
            val costBase = p?.let { it / c } ?: i.lastCost
            onSave(i.copy(
                name = name.trim(), baseUnit = base, purchaseUnit = buy.trim().ifBlank { base }, purchaseToBase = c,
                minStock = parseNumber(min) ?: 0.0, lastCost = costBase, avgCost = if (i.avgCost > 0 && !isNew) i.avgCost else costBase,
                stockQty = if (isNew) (parseNumber(stock) ?: 0.0) * c else i.stockQty,
            ))
        }
    }) {
        TextInput(name, { name = it }, "Nama bahan (mis. Beras, Susu segar)")
        DropdownField("Satuan dasar (dipakai di resep)", BASE_UNITS, base, { it }, { base = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(buy, { buy = it }, "Satuan beli (kg, liter, dus)", Modifier.weight(1f))
            TextInput(conv, { conv = it }, "1 $buy = ... $base", Modifier.weight(1f), number = true, suffix = base)
        }
        TextInput(price, { price = it }, "Harga beli per $buy", number = true, prefix = "Rp",
            supporting = if (p != null && c != null) "= ${rupiah(p / c)} (${qty(p / c)}) per $base" else null)
        if (isNew) TextInput(stock, { stock = it }, "Stok awal", number = true, suffix = buy)
        TextInput(min, { min = it }, "Stok minimum (peringatan)", number = true, suffix = base)
        if (!isNew) Text("Untuk menambah stok gunakan tombol Stok masuk agar harga rata-rata dan kas tercatat.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PurchaseDialog(i: IngredientEntity, accounts: List<CashAccountEntity>, onDismiss: () -> Unit, onSave: (Double, Long, Long?) -> Unit) {
    var q by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var account by remember { mutableStateOf<CashAccountEntity?>(accounts.firstOrNull()) }
    val qv = parseNumber(q)
    val tv = parseNumber(total)?.toLong()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stok masuk: ${i.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(q, { q = it }, "Jumlah dibeli", number = true, suffix = i.purchaseUnit)
                TextInput(total, { total = it }, "Total harga", number = true, prefix = "Rp")
                DropdownField("Dibayar dari", listOf<CashAccountEntity?>(null) + accounts, account, { it?.name ?: "Tidak dicatat di kas" }, { account = it })
                if (qv != null && tv != null && qv > 0) {
                    val perBase = tv / (qv * i.purchaseToBase)
                    KeyValue("Harga per ${i.purchaseUnit}", rupiah(tv / qv))
                    KeyValue("Harga per ${i.baseUnit}", "${rupiah(perBase)} (${qty(perBase)})")
                    val diff = perBase - i.lastCost
                    if (i.lastCost > 0 && kotlin.math.abs(diff) > 0.0001)
                        Text("Harga ${if (diff > 0) "naik" else "turun"} ${qty(kotlin.math.abs(diff) / i.lastCost * 100)}% dari pembelian terakhir. HPP menu terkait ikut diperbarui.",
                            color = if (diff > 0) Chili else Success, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(enabled = qv != null && qv > 0 && tv != null, onClick = { onSave(qv!!, tv!!, account?.id) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun StockOutDialog(i: IngredientEntity, onDismiss: () -> Unit, onSave: (Double, StockMoveType, String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(StockMoveType.WASTE) }
    var note by remember { mutableStateOf("") }
    val qv = parseNumber(q)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stok keluar: ${i.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField("Jenis", listOf(StockMoveType.WASTE, StockMoveType.KELUAR_MANUAL), type,
                    { if (it == StockMoveType.WASTE) "Terbuang / rusak (waste)" else "Keluar lain (dipakai karyawan, dll)" }, { type = it })
                TextInput(q, { q = it }, "Jumlah", number = true, suffix = i.baseUnit)
                TextInput(note, { note = it }, "Alasan (wajib)")
            }
        },
        confirmButton = { TextButton(enabled = qv != null && qv > 0 && note.isNotBlank(), onClick = { onSave(qv!!, type, note.trim()) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun OpnameDialog(list: List<IngredientEntity>, onDismiss: () -> Unit, onSave: (Map<Long, Double>) -> Unit) {
    val counts = remember { mutableStateMapOf<Long, String>() }
    FormDialog("Stok opname", onDismiss = onDismiss, onSave = {
        onSave(counts.mapNotNull { (id, t) -> parseNumber(t)?.let { id to it } }.toMap())
    }) {
        Text("Isi hasil hitung fisik. Kosongkan bahan yang tidak dihitung. Selisih dicatat otomatis sebagai penyesuaian.", color = Muted)
        list.forEach { i ->
            val physical = counts[i.id]?.let(::parseNumber)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(i.name, style = MaterialTheme.typography.titleSmall)
                    Text("Sistem: ${qty(i.stockQty)} ${i.baseUnit}" + (physical?.let { "  ·  selisih ${qty(it - i.stockQty)}" } ?: ""),
                        color = if (physical != null && physical != i.stockQty) Chili else Muted, style = MaterialTheme.typography.bodySmall)
                }
                TextInput(counts[i.id] ?: "", { counts[i.id] = it }, "Fisik", Modifier.width(140.dp), number = true, suffix = i.baseUnit)
            }
        }
    }
}
