package com.jnuspro.kasir.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.jnuspro.kasir.ui.theme.Cream
import com.jnuspro.kasir.ui.theme.Line
import com.jnuspro.kasir.util.MenuPhotos
import com.jnuspro.kasir.util.rememberMenuPhoto
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.CategoryEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.ModifierGroupEntity
import com.jnuspro.kasir.data.db.Station
import com.jnuspro.kasir.data.db.now
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.ConfirmDialog
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.FormDialog
import com.jnuspro.kasir.ui.components.Pill
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Espresso
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MenuViewModel(private val c: AppContainer) : ViewModel() {
    val catalog = catalogFlow(c).stateIn(viewModelScope, SharingStarted.Eagerly, Catalog())
    fun saveMenu(m: MenuItemEntity, v: List<MenuVariantEntity>, g: List<Long>) = viewModelScope.launch { c.catalog.saveMenu(m, v, g) }
    fun deleteMenu(m: MenuItemEntity) = viewModelScope.launch { c.catalog.deleteMenu(m) }
    fun setAvailable(m: MenuItemEntity, a: Boolean) = viewModelScope.launch { c.catalog.setAvailable(m, a) }
    fun saveCategory(cat: CategoryEntity) = viewModelScope.launch { c.catalog.saveCategory(cat) }
    fun saveGroup(g: ModifierGroupEntity) = viewModelScope.launch { c.catalog.saveModifierGroup(g, emptyList()) }
    fun saveModifier(m: ModifierEntity) = viewModelScope.launch { c.catalog.saveModifier(m) }
}

@Composable
fun MenuScreen() {
    val vm = appViewModel { MenuViewModel(it) }
    val catalog by vm.catalog.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<MenuItemEntity?>(null) }
    var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var editingGroup by remember { mutableStateOf<ModifierGroupEntity?>(null) }
    var editingMod by remember { mutableStateOf<ModifierEntity?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("Daftar menu", "Kategori", "Varian & Topping").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Spacer(Modifier.height(8.dp)) }
                    catalog.categories.forEach { cat ->
                        val list = catalog.menus.filter { it.categoryId == cat.id }
                        if (list.isNotEmpty()) {
                            item { Text(cat.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                            items(list, key = { it.id }) { m -> MenuRow(m, catalog.variants[m.id].orEmpty(), { editing = m }) { vm.setAvailable(m, it) } }
                        }
                    }
                    val orphan = catalog.menus.filter { m -> catalog.categories.none { it.id == m.categoryId } }
                    if (orphan.isNotEmpty()) {
                        item { Text("Tanpa kategori", style = MaterialTheme.typography.titleMedium) }
                        items(orphan, key = { it.id }) { m -> MenuRow(m, catalog.variants[m.id].orEmpty(), { editing = m }) { vm.setAvailable(m, it) } }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
                1 -> LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catalog.categories, key = { it.id }) { cat ->
                        SectionCard(modifier = Modifier.clickable { editingCat = cat }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(cat.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Pill(if (cat.station == Station.BAR) "Bar minuman" else if (cat.station == Station.DAPUR) "Dapur" else "Tanpa tiket", Espresso)
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catalog.groups, key = { it.id }) { g ->
                        SectionCard(g.name, action = {
                            TextButton(onClick = { editingGroup = g }) { Text("Ubah") }
                            TextButton(onClick = { editingMod = ModifierEntity(groupId = g.id, name = "", price = 0) }) { Text("+ Pilihan") }
                        }) {
                            Text("Pilih maksimal ${g.maxSelect}", color = Muted, style = MaterialTheme.typography.bodySmall)
                            catalog.modifiers[g.id].orEmpty().forEach { m ->
                                Row(Modifier.fillMaxWidth().clickable { editingMod = m }.padding(vertical = 6.dp)) {
                                    Text(m.name, Modifier.weight(1f)); Text("+" + rupiah(m.price), color = Chili)
                                }
                            }
                            Text("Resep topping diatur di menu Resep & HPP.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                when (tab) {
                    0 -> editing = MenuItemEntity(id = 0, categoryId = catalog.categories.firstOrNull()?.id ?: 0, name = "", price = 0)
                    1 -> editingCat = CategoryEntity(name = "", sortOrder = catalog.categories.size)
                    else -> editingGroup = ModifierGroupEntity(name = "")
                }
            },
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(when (tab) { 0 -> "Tambah menu"; 1 -> "Tambah kategori"; else -> "Tambah grup" }) },
            containerColor = Chili, contentColor = androidx.compose.ui.graphics.Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    editing?.let { m -> MenuEditDialog(m, catalog, onDismiss = { editing = null }, onSave = { a, b, c -> vm.saveMenu(a, b, c); editing = null }, onDelete = { vm.deleteMenu(m); editing = null }) }
    editingCat?.let { cat -> CategoryDialog(cat, onDismiss = { editingCat = null }) { vm.saveCategory(it); editingCat = null } }
    editingGroup?.let { g ->
        var name by remember(g) { mutableStateOf(g.name) }
        var max by remember(g) { mutableStateOf(g.maxSelect.toString()) }
        AlertDialog(
            onDismissRequest = { editingGroup = null },
            title = { Text(if (g.id == 0L) "Grup pilihan baru" else "Ubah grup") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(name, { name = it }, "Nama grup (mis. Topping, Level pedas)")
                TextInput(max, { max = it }, "Maksimal dipilih", number = true)
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.saveGroup(g.copy(name = name.trim(), maxSelect = max.toIntOrNull() ?: 1)); editingGroup = null }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { editingGroup = null }) { Text("Batal") } },
        )
    }
    editingMod?.let { m ->
        var name by remember(m) { mutableStateOf(m.name) }
        var price by remember(m) { mutableStateOf(if (m.price == 0L) "" else m.price.toString()) }
        AlertDialog(
            onDismissRequest = { editingMod = null },
            title = { Text(if (m.id == 0L) "Pilihan baru" else "Ubah pilihan") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(name, { name = it }, "Nama (mis. Extra shot)")
                TextInput(price, { price = it }, "Harga tambahan", number = true, prefix = "Rp")
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.saveModifier(m.copy(name = name.trim(), price = parseNumber(price)?.toLong() ?: 0)); editingMod = null }) { Text("Simpan") } },
            dismissButton = {
                Row {
                    if (m.id != 0L) TextButton(onClick = { vm.saveModifier(m.copy(deletedAt = now())); editingMod = null }) { Text("Hapus", color = Chili) }
                    TextButton(onClick = { editingMod = null }) { Text("Batal") }
                }
            },
        )
    }
}

@Composable
private fun MenuRow(m: MenuItemEntity, variants: List<MenuVariantEntity>, onClick: () -> Unit, onAvailable: (Boolean) -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            rememberMenuPhoto(m.photoUri)?.let {
                Image(it, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop); Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, style = MaterialTheme.typography.titleSmall)
                    if (m.isFavorite) { Spacer(Modifier.width(6.dp)); Pill("Favorit", Chili) }
                    if (m.recipeId == null && variants.all { it.recipeId == null }) { Spacer(Modifier.width(6.dp)); Pill("Belum ada resep", Muted) }
                }
                Text(if (variants.isEmpty()) rupiah(m.price) else variants.joinToString(" · ") { "${it.name} ${rupiah(it.price)}" }, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (m.isAvailable) "Tersedia" else "Habis", style = MaterialTheme.typography.labelSmall, color = if (m.isAvailable) Muted else Chili)
            Spacer(Modifier.width(6.dp))
            Switch(checked = m.isAvailable, onCheckedChange = onAvailable)
        }
    }
}

private class VariantRow(val id: Long, name: String, price: String, val recipeId: Long?) {
    var name by mutableStateOf(name)
    var price by mutableStateOf(price)
}

@Composable
private fun MenuEditDialog(
    m: MenuItemEntity, catalog: Catalog, onDismiss: () -> Unit,
    onSave: (MenuItemEntity, List<MenuVariantEntity>, List<Long>) -> Unit, onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(m.name) }
    var desc by remember { mutableStateOf(m.description) }
    var price by remember { mutableStateOf(if (m.price == 0L) "" else m.price.toString()) }
    var categoryId by remember { mutableStateOf(m.categoryId) }
    var fav by remember { mutableStateOf(m.isFavorite) }
    var available by remember { mutableStateOf(m.isAvailable) }
    val variants = remember { mutableStateListOf<VariantRow>().apply { addAll(catalog.variants[m.id].orEmpty().map { VariantRow(it.id, it.name, it.price.toString(), it.recipeId) }) } }
    val groups = remember { mutableStateListOf<Long>().apply { addAll(catalog.refs[m.id].orEmpty()) } }
    var confirmDelete by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf(m.photoUri) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoMsg by remember { mutableStateOf<String?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = MenuPhotos.import(ctx, uri)
            if (path != null) { if (photo != m.photoUri) MenuPhotos.delete(ctx, photo); photo = path; photoMsg = null } else photoMsg = "Foto tidak bisa dibuka. Coba foto lain."
        }
    }
    val valid = name.isNotBlank() && (variants.isNotEmpty() || parseNumber(price) != null) && catalog.categories.any { it.id == categoryId }

    FormDialog(if (m.id == 0L) "Menu baru" else "Ubah menu", onDismiss = onDismiss, onSave = {
        if (valid) {
            val vList = variants.filter { it.name.isNotBlank() }.map { MenuVariantEntity(it.id, m.id, it.name.trim(), parseNumber(it.price)?.toLong() ?: 0, it.recipeId) }
            val basePrice = vList.minOfOrNull { it.price } ?: (parseNumber(price)?.toLong() ?: 0)
            if (m.photoUri != null && m.photoUri != photo) MenuPhotos.delete(ctx, m.photoUri)
            onSave(m.copy(name = name.trim(), description = desc.trim(), price = basePrice, categoryId = categoryId, isFavorite = fav, isAvailable = available, photoUri = photo), vList, groups.toList())
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val img = rememberMenuPhoto(photo)
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(Cream).border(1.dp, Line, RoundedCornerShape(12.dp))
                .clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                if (img != null) Image(img, "Foto menu", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Default.AddAPhoto, "Tambah foto", tint = Muted)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Foto menu", fontWeight = FontWeight.SemiBold)
                Text("Tampil di layar Kasir. Pilih dari galeri HP.", color = Muted, style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (photo == null) "Pilih foto" else "Ganti foto") }
                    if (photo != null) TextButton(onClick = { if (photo != m.photoUri) MenuPhotos.delete(ctx, photo); photo = null }) { Text("Hapus", color = Chili) }
                }
                photoMsg?.let { Text(it, color = Chili, style = MaterialTheme.typography.bodySmall) }
            }
        }
        TextInput(name, { name = it }, "Nama menu")
        DropdownField("Kategori", catalog.categories, catalog.categories.firstOrNull { it.id == categoryId }, { it.name }, { categoryId = it.id })
        if (catalog.categories.isEmpty()) Text("Buat kategori dulu di tab Kategori.", color = Chili)
        TextInput(desc, { desc = it }, "Deskripsi (opsional)", singleLine = false)
        if (variants.isEmpty()) TextInput(price, { price = it }, "Harga jual", number = true, prefix = "Rp")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tampil di Favorit", Modifier.weight(1f)); Switch(fav, { fav = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tersedia (matikan jika habis)", Modifier.weight(1f)); Switch(available, { available = it })
        }
        SectionCard("Varian ukuran", action = { TextButton(onClick = { variants += VariantRow(0, "", "", null) }) { Text("+ Varian") } }) {
            Text("Contoh: Medium & Large dengan harga dan resep berbeda. Kosongkan jika menu tidak punya ukuran.", color = Muted, style = MaterialTheme.typography.bodySmall)
            variants.forEach { v ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextInput(v.name, { v.name = it }, "Nama", Modifier.weight(1f))
                    TextInput(v.price, { v.price = it }, "Harga", Modifier.weight(1f), number = true, prefix = "Rp")
                    IconButton(onClick = { variants.remove(v) }) { Icon(Icons.Default.Delete, "Hapus") }
                }
            }
        }
        if (catalog.groups.isNotEmpty()) SectionCard("Pilihan tambahan (topping, dll)") {
            catalog.groups.forEach { g ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { if (g.id in groups) groups.remove(g.id) else groups += g.id }) {
                    Checkbox(g.id in groups, { if (it) groups += g.id else groups.remove(g.id) })
                    Text(g.name + " (" + catalog.modifiers[g.id].orEmpty().joinToString { it.name } + ")")
                }
            }
        }
        if (m.id != 0L) TextButton(onClick = { confirmDelete = true }) { Text("Hapus menu ini", color = Chili) }
        Text("Resep & HPP menu diatur di menu Resep & HPP Menu.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    if (confirmDelete) ConfirmDialog("Hapus ${m.name}?", "Menu disembunyikan dari kasir. Riwayat penjualan tetap tersimpan.", "Hapus", onDelete) { confirmDelete = false }
}

@Composable
private fun CategoryDialog(cat: CategoryEntity, onDismiss: () -> Unit, onSave: (CategoryEntity) -> Unit) {
    var name by remember { mutableStateOf(cat.name) }
    var station by remember { mutableStateOf(cat.station) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (cat.id == 0L) "Kategori baru" else "Ubah kategori") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(name, { name = it }, "Nama kategori")
                DropdownField("Tiket pesanan ke", Station.entries, station, {
                    when (it) { Station.DAPUR -> "Dapur makanan"; Station.BAR -> "Bar minuman"; Station.TANPA -> "Tidak dicetak" }
                }, { station = it })
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(cat.copy(name = name.trim(), station = station)) }) { Text("Simpan") } },
        dismissButton = {
            Row {
                if (cat.id != 0L) TextButton(onClick = { onSave(cat.copy(deletedAt = now())) }) { Text("Hapus", color = Chili) }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        },
    )
}
