package com.jnuspro.kasir.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.asImageBitmap
import com.jnuspro.kasir.ui.licensedName
import com.jnuspro.kasir.ui.receiptLogo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.CategoryEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuModifierGroupCrossRef
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.ModifierGroupEntity
import com.jnuspro.kasir.data.db.OrderType
import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.CartEntry
import com.jnuspro.kasir.data.repo.CheckoutRequest
import com.jnuspro.kasir.data.repo.PaymentInput
import com.jnuspro.kasir.data.repo.SaleDetail
import com.jnuspro.kasir.domain.Pricing
import com.jnuspro.kasir.license.LicenseState
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.Divider
import com.jnuspro.kasir.ui.components.EmptyState
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.ChiliSoft
import com.jnuspro.kasir.ui.theme.Espresso
import com.jnuspro.kasir.ui.theme.Line
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.util.Receipt
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Catalog(
    val categories: List<CategoryEntity> = emptyList(),
    val menus: List<MenuItemEntity> = emptyList(),
    val variants: Map<Long, List<MenuVariantEntity>> = emptyMap(),
    val groups: List<ModifierGroupEntity> = emptyList(),
    val modifiers: Map<Long, List<ModifierEntity>> = emptyMap(),
    val refs: Map<Long, List<Long>> = emptyMap(),
) {
    fun groupsFor(menuId: Long) = refs[menuId].orEmpty().mapNotNull { gid -> groups.firstOrNull { it.id == gid } }
    fun needsOptions(m: MenuItemEntity) = variants[m.id].orEmpty().isNotEmpty() || refs[m.id].orEmpty().isNotEmpty()
}

fun catalogFlow(c: AppContainer): Flow<Catalog> = combine(
    combine(c.catalog.categories, c.catalog.menuItems, c.catalog.variants) { a, b, v -> Triple(a, b, v) },
    combine(c.catalog.modifierGroups, c.catalog.modifiers, c.catalog.menuModifierRefs) { g, m, r -> Triple(g, m, r) },
) { (cats, menus, vars), (groups, mods, refs: List<MenuModifierGroupCrossRef>) ->
    Catalog(cats, menus, vars.groupBy { it.menuItemId }, groups, mods.groupBy { it.groupId }, refs.groupBy({ it.menuItemId }, { it.groupId }))
}

class PosViewModel(val c: AppContainer) : ViewModel() {
    val catalog = catalogFlow(c).stateIn(viewModelScope, SharingStarted.Eagerly, Catalog())
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val license = c.license.state

    val cart = MutableStateFlow<List<CartEntry>>(emptyList())
    val orderType = MutableStateFlow(OrderType.TAKEAWAY)
    val customerName = MutableStateFlow("")
    val customerPhone = MutableStateFlow("")
    val orderDiscount = MutableStateFlow(0L)
    val lastReceipt = MutableStateFlow<Pair<SaleDetail, String>?>(null)
    val error = MutableStateFlow<String?>(null)

    fun add(e: CartEntry) {
        val list = cart.value.toMutableList()
        val idx = list.indexOfFirst { it.sameAs(e) }
        if (idx >= 0) list[idx] = list[idx].copy(qty = list[idx].qty + e.qty) else list += e
        cart.value = list
    }

    fun changeQty(key: String, delta: Int) {
        cart.value = cart.value.mapNotNull { if (it.key == key) it.copy(qty = it.qty + delta).takeIf { e -> e.qty > 0 } else it }
    }

    fun remove(key: String) { cart.value = cart.value.filterNot { it.key == key } }
    fun clear() { cart.value = emptyList(); orderDiscount.value = 0; customerName.value = ""; customerPhone.value = "" }

    fun checkout(method: PayMethod, tendered: Long, reference: String) = viewModelScope.launch {
        try {
            val st = c.license.refresh(c.sales.demoSalesCount())
            if (!st.canTransact) { error.value = "Masa demo habis. Aktifkan lisensi di menu Pengaturan & Lisensi."; return@launch }
            val s = settings.value
            val total = c.sales.totals(cart.value, orderDiscount.value, s.tax).total
            if (orderType.value == OrderType.DELIVERY && (customerName.value.isBlank() || customerPhone.value.isBlank())) {
                error.value = "Delivery wajib isi nama dan nomor WhatsApp pelanggan."; return@launch
            }
            val pay = PaymentInput(method, total, if (method == PayMethod.TUNAI) tendered else total, reference)
            val id = c.sales.checkout(
                CheckoutRequest(cart.value, orderDiscount.value, orderType.value, customerName.value, customerPhone.value, "", listOf(pay), st.isDemo),
                s.tax, catalog.value.categories,
            )
            val detail = c.sales.detail(id)!!
            val licensedTo = (st as? LicenseState.Active)?.payload?.businessName
            lastReceipt.value = detail to Receipt.build(detail, s, licensedTo, s.receiptWidth)
            clear()
            if (s.soundOnPay) com.jnuspro.kasir.util.PaySound.play()
            if (s.autoPrint && s.printerAddress.isNotBlank() && c.printer.hasPermission() && c.printer.bluetoothOn()) {
                launch {
                    c.printer.send(s.printerAddress, Receipt.escPos(detail, s, licensedTo, c.branding.load(com.jnuspro.kasir.util.Branding.Kind.LOGO, 400)))
                        ?.let { error.value = "Struk belum tercetak: $it" }
                }
            }
            c.license.refresh(c.sales.demoSalesCount())
        } catch (e: Exception) {
            error.value = e.message ?: "Transaksi gagal"
        }
    }
}

@Composable
fun PosScreen() {
    val vm = appViewModel { PosViewModel(it) }
    val catalog by vm.catalog.collectAsState()
    val cart by vm.cart.collectAsState()
    val settings by vm.settings.collectAsState()
    val error by vm.error.collectAsState()
    val receipt by vm.lastReceipt.collectAsState()
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    var picking by remember { mutableStateOf<MenuItemEntity?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf(false) }

    val onPick: (MenuItemEntity) -> Unit = { m ->
        if (catalog.needsOptions(m)) picking = m else vm.add(CartEntry(menu = m))
    }
    val totals = Pricing.totals(cart.map { it.amount }, vm.orderDiscount.collectAsState().value, settings.tax)

    if (catalog.menus.isEmpty()) {
        EmptyState(Icons.Default.ShoppingCart, "Belum ada menu", "Tambahkan menu di Master Menu atau isi data contoh dari Dashboard.")
        return
    }

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            MenuGrid(catalog, onPick, Modifier.weight(1f))
            Surface(Modifier.width(400.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, Line)) {
                CartPanel(vm, onPay = { paying = true })
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            MenuGrid(catalog, onPick, Modifier.weight(1f))
            if (cart.isNotEmpty()) {
                Surface(color = Espresso, modifier = Modifier.fillMaxWidth().clickable { showCart = true }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ShoppingCart, null, tint = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Text("${cart.sumOf { it.qty }} item", color = Color.White, modifier = Modifier.weight(1f))
                        Text(rupiah(totals.total), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(10.dp))
                        Text("Lihat pesanan ›", color = Chili, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (showCart) {
            com.jnuspro.kasir.ui.components.FormDialog("Pesanan", onDismiss = { showCart = false }, onSave = null) {
                Box(Modifier.height(640.dp)) { CartPanel(vm, onPay = { paying = true }) }
            }
        }
    }

    picking?.let { m -> AddItemDialog(m, catalog, onDismiss = { picking = null }) { vm.add(it); picking = null } }
    if (paying) PayDialog(totals.total, onDismiss = { paying = false }) { method, tendered, ref -> vm.checkout(method, tendered, ref); paying = false; showCart = false }
    error?.let { AlertDialog(onDismissRequest = { vm.error.value = null }, title = { Text("Perhatian") }, text = { Text(it) }, confirmButton = { TextButton({ vm.error.value = null }) { Text("OK") } }) }
    receipt?.let { (d, text) -> ReceiptDialog(d, text, onDismiss = { vm.lastReceipt.value = null }) }
}

@Composable
private fun MenuGrid(catalog: Catalog, onPick: (MenuItemEntity) -> Unit, modifier: Modifier) {
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<Long?>(null) } // null = semua, -1 = favorit
    val list = catalog.menus.filter { m ->
        (cat == null || (cat == -1L && m.isFavorite) || m.categoryId == cat) && (query.isBlank() || m.name.contains(query, true))
    }
    Column(modifier.fillMaxHeight().padding(horizontal = 12.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, placeholder = { Text("Cari menu…") }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) }, shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { CatChip("Semua", cat == null) { cat = null } }
            item { CatChip("★ Favorit", cat == -1L) { cat = -1L } }
            items(catalog.categories) { c -> CatChip(c.name, cat == c.id) { cat = c.id } }
        }
        LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { m -> MenuCard(m, catalog.variants[m.id].orEmpty()) { if (m.isAvailable) onPick(m) } }
        }
    }
}

@Composable
private fun CatChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Color.White),
    )
}

private val cardTints = listOf(Color(0xFFF6D8C8), Color(0xFFF3E3C3), Color(0xFFDDE8D2), Color(0xFFD8E2EE), Color(0xFFEBD9EA), Color(0xFFF8D3CF))

@Composable
private fun MenuCard(m: MenuItemEntity, variants: List<MenuVariantEntity>, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, Line),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).background(cardTints[(m.name.hashCode() and 0x7fffffff) % cardTints.size]), contentAlignment = Alignment.Center) {
                val photo = com.jnuspro.kasir.util.rememberMenuPhoto(m.photoUri)
                if (photo != null) Image(photo, m.name, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else Text(m.name.split(" ").take(2).joinToString("") { it.take(1) }.uppercase(), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Espresso.copy(alpha = 0.55f))
                if (m.isFavorite) Icon(Icons.Default.Star, null, tint = Chili, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
                if (!m.isAvailable) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                    Text("HABIS", color = Chili, fontWeight = FontWeight.ExtraBold)
                }
            }
            Column(Modifier.padding(10.dp)) {
                Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(40.dp))
                val price = if (variants.isEmpty()) rupiah(m.price) else "mulai " + rupiah(variants.minOf { it.price })
                Text(price, style = MaterialTheme.typography.labelLarge, color = Chili)
            }
        }
    }
}

@Composable
private fun CartPanel(vm: PosViewModel, onPay: () -> Unit) {
    val cart by vm.cart.collectAsState()
    val settings by vm.settings.collectAsState()
    val type by vm.orderType.collectAsState()
    val name by vm.customerName.collectAsState()
    val phone by vm.customerPhone.collectAsState()
    val discount by vm.orderDiscount.collectAsState()
    var discountDialog by remember { mutableStateOf(false) }
    val t = Pricing.totals(cart.map { it.amount }, discount, settings.tax)

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            OrderType.entries.forEachIndexed { i, o ->
                SegmentedButton(selected = type == o, onClick = { vm.orderType.value = o }, shape = SegmentedButtonDefaults.itemShape(i, OrderType.entries.size)) {
                    Text(when (o) { OrderType.DINE_IN -> "Dine-in"; OrderType.TAKEAWAY -> "Takeaway"; OrderType.DELIVERY -> "Delivery" }, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(name, { vm.customerName.value = it }, if (type == OrderType.DINE_IN) "Nama / no. meja" else "Nama pelanggan", Modifier.weight(1f))
            if (type == OrderType.DELIVERY) TextInput(phone, { vm.customerPhone.value = it }, "No. WhatsApp", Modifier.weight(1f), number = true)
        }
        Spacer(Modifier.height(8.dp))
        if (cart.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Ketuk menu untuk menambah pesanan", color = Muted) }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(cart, key = { it.key }) { e -> CartRow(e, onMinus = { vm.changeQty(e.key, -1) }, onPlus = { vm.changeQty(e.key, 1) }, onDelete = { vm.remove(e.key) }) }
            }
        }
        Divider()
        KeyValue("Subtotal", rupiah(t.subtotal))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Diskon", color = Muted, modifier = Modifier.weight(1f))
            TextButton(onClick = { discountDialog = true }) { Text(if (t.orderDiscount > 0) "-" + rupiah(t.orderDiscount) else "+ Tambah diskon") }
        }
        if (t.serviceCharge > 0) KeyValue("Service charge", rupiah(t.serviceCharge))
        if (t.pbjt > 0) KeyValue("PBJT ${com.jnuspro.kasir.util.pct(settings.tax.pbjtRatePct)}" + if (settings.tax.pricesIncludeTax) " (termasuk)" else "", rupiah(t.pbjt))
        KeyValue("TOTAL", rupiah(t.total), bold = true)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { vm.clear() }, enabled = cart.isNotEmpty()) { Text("Kosongkan") }
            PrimaryButton("Bayar ${rupiah(t.total)}", onClick = onPay, enabled = cart.isNotEmpty(), modifier = Modifier.weight(1f))
        }
    }
    if (discountDialog) DiscountDialog(t.subtotal, settings.discountLimitPct, onDismiss = { discountDialog = false }) { vm.orderDiscount.value = it; discountDialog = false }
}

@Composable
private fun CartRow(e: CartEntry, onMinus: () -> Unit, onPlus: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleSmall)
            if (e.modifiers.isNotEmpty()) Text("+ " + e.modifiers.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = Muted)
            if (e.note.isNotBlank()) Text("Catatan: ${e.note}", style = MaterialTheme.typography.bodySmall, color = Chili)
            Text(rupiah(e.amount.net), style = MaterialTheme.typography.labelMedium)
        }
        IconButton(onClick = if (e.qty > 1) onMinus else onDelete) { Icon(if (e.qty > 1) Icons.Default.Remove else Icons.Default.Delete, "Kurangi") }
        Text(e.qty.toString(), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onPlus) { Icon(Icons.Default.Add, "Tambah") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddItemDialog(m: MenuItemEntity, catalog: Catalog, onDismiss: () -> Unit, onAdd: (CartEntry) -> Unit) {
    val variants = catalog.variants[m.id].orEmpty()
    var variant by remember { mutableStateOf(variants.firstOrNull()) }
    val chosen = remember { mutableStateListOf<ModifierEntity>() }
    var qty by remember { mutableStateOf(1) }
    var note by remember { mutableStateOf("") }
    val entry = CartEntry(menu = m, variant = variant, modifiers = chosen.toList(), qty = qty, note = note.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(m.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (variants.isNotEmpty()) {
                    Text("Ukuran", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        variants.forEach { v -> CatChip("${v.name} · ${rupiah(v.price)}", variant?.id == v.id) { variant = v } }
                    }
                }
                catalog.groupsFor(m.id).forEach { g ->
                    Text(g.name + if (g.maxSelect > 0) " (maks ${g.maxSelect})" else "", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        catalog.modifiers[g.id].orEmpty().forEach { mod ->
                            val sel = chosen.any { it.id == mod.id }
                            CatChip("${mod.name} +${rupiah(mod.price)}", sel) {
                                if (sel) chosen.removeAll { it.id == mod.id }
                                else if (chosen.count { it.groupId == g.id } < g.maxSelect || g.maxSelect == 0) chosen += mod
                            }
                        }
                    }
                }
                TextInput(note, { note = it }, "Catatan (mis. tidak pedas, es sedikit)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Jumlah", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (qty > 1) qty-- }) { Icon(Icons.Default.Remove, null) }
                    Text(qty.toString(), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { qty++ }) { Icon(Icons.Default.Add, null) }
                }
            }
        },
        confirmButton = { PrimaryButton("Tambah ${rupiah(entry.amount.net)}", onClick = { onAdd(entry) }) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun DiscountDialog(subtotal: Long, limitPct: Double, onDismiss: () -> Unit, onApply: (Long) -> Unit) {
    var percentMode by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val v = parseNumber(text) ?: 0.0
    val amount = if (percentMode) Pricing.percentDiscount(subtotal, v) else v.toLong().coerceIn(0, subtotal)
    val over = subtotal > 0 && amount * 100.0 / subtotal > limitPct
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Diskon transaksi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatChip("Persen (%)", percentMode) { percentMode = true }
                    CatChip("Rupiah", !percentMode) { percentMode = false }
                }
                TextInput(text, { text = it }, if (percentMode) "Diskon %" else "Diskon Rp", number = true)
                Text("Potongan: ${rupiah(amount)}", fontWeight = FontWeight.Bold)
                if (over) Text("Di atas batas ${com.jnuspro.kasir.util.pct(limitPct)}. Nanti perlu PIN supervisor (fase 2).", color = Chili, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(amount) }) { Text("Terapkan") } },
        dismissButton = { TextButton(onClick = { onApply(0) }) { Text("Hapus diskon") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayDialog(total: Long, onDismiss: () -> Unit, onPay: (PayMethod, Long, String) -> Unit) {
    var method by remember { mutableStateOf(PayMethod.TUNAI) }
    var cashText by remember { mutableStateOf("") }
    var ref by remember { mutableStateOf("") }
    val cash = parseNumber(cashText)?.toLong() ?: 0L
    val enough = method != PayMethod.TUNAI || cash >= total
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pembayaran · ${rupiah(total)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PayMethod.TUNAI, PayMethod.TRANSFER, PayMethod.QRIS, PayMethod.EWALLET).forEach { m -> CatChip(m.label, method == m) { method = m } }
                }
                if (method == PayMethod.TUNAI) {
                    OutlinedTextField(
                        value = cashText, onValueChange = { cashText = it }, label = { Text("Uang diterima") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), prefix = { Text("Rp") }, modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        quickCash(total).forEach { v -> CatChip(if (v == total) "Uang pas" else rupiah(v), cash == v) { cashText = v.toString() } }
                    }
                    val change = cash - total
                    Surface(shape = RoundedCornerShape(12.dp), color = if (change >= 0) Success.copy(alpha = 0.1f) else ChiliSoft, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp)) {
                            Text(if (change >= 0) "Kembalian" else "Kurang", modifier = Modifier.weight(1f))
                            Text(rupiah(kotlin.math.abs(change)), fontWeight = FontWeight.ExtraBold, color = if (change >= 0) Success else Chili)
                        }
                    }
                } else {
                    TextInput(ref, { ref = it }, "No. referensi (opsional)")
                }
            }
        },
        confirmButton = { PrimaryButton("Konfirmasi", onClick = { onPay(method, cash, ref) }, enabled = enough) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

private fun quickCash(total: Long): List<Long> {
    val out = linkedSetOf(total)
    listOf(5_000L, 10_000L, 20_000L, 50_000L, 100_000L).forEach { step -> out += ((total + step - 1) / step) * step }
    return out.filter { it >= total }.sorted().take(5)
}

@Composable
fun ReceiptDialog(d: SaleDetail, text: String, onDismiss: () -> Unit, onVoid: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val c = com.jnuspro.kasir.ui.container()
    val printer = com.jnuspro.kasir.ui.rememberPrintController()
    val brandVer by c.branding.version.collectAsState()
    val logo = remember(brandVer) { c.branding.load(com.jnuspro.kasir.util.Branding.Kind.LOGO, 256)?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (d.sale.status.name == "BATAL") "Nota (dibatalkan)" else "Transaksi berhasil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Surface(color = Color(0xFFFFFEFA), border = BorderStroke(1.dp, Line), shape = RoundedCornerShape(8.dp)) {
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        logo?.let { Image(it, "Logo", Modifier.height(56.dp).padding(bottom = 6.dp)) }
                        Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        printer.print { cc, s -> com.jnuspro.kasir.util.Receipt.escPos(d, s, cc.licensedName(), cc.receiptLogo()) }
                    }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Print, null); Spacer(Modifier.width(6.dp)); Text("Cetak") }
                    OutlinedButton(onClick = {
                        val phone = d.sale.customerPhone.filter { it.isDigit() }.let { if (it.startsWith("0")) "62" + it.drop(1) else it }
                        val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "```\n$text```") }
                        if (phone.isNotBlank()) intent.putExtra("jid", "$phone@s.whatsapp.net")
                        ctx.startActivity(Intent.createChooser(intent, "Kirim nota"))
                    }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Kirim WA") }
                }
                printer.status.value?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Struk terkirim") || it.startsWith("Mencetak")) Success else Chili, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Selesai") } },
        dismissButton = { if (onVoid != null && d.sale.status.name != "BATAL") TextButton(onClick = onVoid) { Text("Batalkan transaksi", color = Chili) } },
    )
}
