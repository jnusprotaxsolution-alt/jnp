package com.jnuspro.kasir.ui.screens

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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.RecipeEntity
import com.jnuspro.kasir.data.db.RecipeKind
import com.jnuspro.kasir.data.db.RecipeLineEntity
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.MenuCosting
import com.jnuspro.kasir.domain.HppCalculator
import com.jnuspro.kasir.domain.RecipeLineData
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.Divider
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.EmptyState
import com.jnuspro.kasir.ui.components.FormDialog
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.Pill
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Chili
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.ui.theme.Success
import com.jnuspro.kasir.ui.theme.Warning
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.pct
import com.jnuspro.kasir.util.qty
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Satu baris di halaman HPP Menu: satu menu, atau satu varian ukuran. */
data class HppRow(val menu: MenuItemEntity, val variant: MenuVariantEntity?, val recipeId: Long?, val hpp: Double) {
    val name get() = menu.name + (variant?.let { " (${it.name})" } ?: "")
    val price get() = variant?.price ?: menu.price
    val profit get() = price - hpp
    val foodCost get() = HppCalculator.foodCostPct(hpp, price)
}

/** Target editor resep. */
sealed interface RecipeTarget {
    val recipeId: Long?
    val title: String
    data class Menu(val row: HppRow) : RecipeTarget { override val recipeId get() = row.recipeId; override val title get() = row.name }
    data class Topping(val mod: ModifierEntity) : RecipeTarget { override val recipeId get() = mod.recipeId; override val title get() = "Topping ${mod.name}" }
    data class Semi(val recipe: RecipeEntity?) : RecipeTarget { override val recipeId get() = recipe?.id; override val title get() = recipe?.name ?: "Bahan setengah jadi baru" }
}

class HppViewModel(private val c: AppContainer) : ViewModel() {
    val catalog = catalogFlow(c).stateIn(viewModelScope, SharingStarted.Eagerly, Catalog())
    val costing = c.catalog.costing.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val ingredients = c.catalog.ingredients.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recipes = c.catalog.recipes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lines = c.catalog.recipeLines.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun save(target: RecipeTarget, recipe: RecipeEntity, lines: List<RecipeLineEntity>) = viewModelScope.launch {
        when (target) {
            is RecipeTarget.Menu -> c.catalog.saveMenuRecipe(target.row.menu, target.row.variant, recipe, lines)
            is RecipeTarget.Topping -> {
                val rid = c.catalog.saveRecipe(recipe.copy(kind = RecipeKind.TOPPING), lines)
                if (target.mod.recipeId != rid) c.catalog.saveModifier(target.mod.copy(recipeId = rid))
            }
            is RecipeTarget.Semi -> c.catalog.saveRecipe(recipe.copy(kind = RecipeKind.SETENGAH_JADI), lines)
        }
    }
}

fun hppRows(catalog: Catalog, costing: MenuCosting?): List<HppRow> = catalog.menus.filter { !it.isPackage }.flatMap { m ->
    val vs = catalog.variants[m.id].orEmpty()
    if (vs.isEmpty()) listOf(HppRow(m, null, m.recipeId, costing?.menuCost(m.id, null) ?: 0.0))
    else vs.map { v -> HppRow(m, v, v.recipeId ?: m.recipeId, costing?.menuCost(m.id, v.id) ?: 0.0) }
}

@Composable
fun HppScreen() {
    val vm = appViewModel { HppViewModel(it) }
    val catalog by vm.catalog.collectAsState()
    val costing by vm.costing.collectAsState()
    val recipes by vm.recipes.collectAsState()
    val settings by vm.settings.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var target by remember { mutableStateOf<RecipeTarget?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("HPP Menu", "Topping", "Bahan setengah jadi").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> {
                    val rows = hppRows(catalog, costing).sortedBy { if (it.recipeId == null) -Double.MAX_VALUE else it.profit }
                    if (rows.isEmpty()) EmptyState(Icons.Default.Add, "Belum ada menu", "Tambahkan menu dulu di Master Menu.")
                    LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text("Diurutkan dari laba per porsi terendah. Ketuk menu untuk mengatur resep. HPP memakai ${settings.costMethod.label.lowercase()}.",
                                color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
                        }
                        items(rows, key = { "${it.menu.id}-${it.variant?.id}" }) { r -> HppRowCard(r, settings.foodCostLimitPct) { target = RecipeTarget.Menu(r) } }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
                1 -> LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mods = catalog.modifiers.values.flatten()
                    if (mods.isEmpty()) item { Text("Belum ada topping. Tambahkan di Master Menu > Varian & Topping.", color = Muted) }
                    items(mods, key = { it.id }) { m ->
                        val hpp = m.recipeId?.let { costing?.recipeUnitCost(it) } ?: 0.0
                        SectionCard(modifier = Modifier.clickable { target = RecipeTarget.Topping(m) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, style = MaterialTheme.typography.titleSmall)
                                    Text("Harga +${rupiah(m.price)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                if (m.recipeId == null) Pill("Belum ada resep", Muted) else Text("HPP ${rupiah(hpp)}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                else -> LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text("Bahan yang Anda olah sendiri (bumbu dasar, sirup, espresso) dan dipakai di banyak resep.", color = Muted, style = MaterialTheme.typography.bodySmall) }
                    items(recipes.filter { it.kind == RecipeKind.SETENGAH_JADI }, key = { it.id }) { r ->
                        SectionCard(modifier = Modifier.clickable { target = RecipeTarget.Semi(r) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, style = MaterialTheme.typography.titleSmall)
                                    Text("Hasil ${qty(r.yieldQty)} ${r.yieldUnit} per masak", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${rupiah(costing?.recipeUnitCost(r.id) ?: 0.0)} / ${r.yieldUnit}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
        if (tab == 2) ExtendedFloatingActionButton(
            onClick = { target = RecipeTarget.Semi(null) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Bahan setengah jadi") },
            containerColor = Chili, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    target?.let { t -> RecipeEditor(t, vm, onDismiss = { target = null }) }
}

@Composable
private fun HppRowCard(r: HppRow, limit: Double, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.name, style = MaterialTheme.typography.titleSmall)
                Text("Harga ${rupiah(r.price)} · HPP ${rupiah(r.hpp)}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (r.recipeId == null) Pill("Atur resep", Chili)
            else Column(horizontalAlignment = Alignment.End) {
                Text("Laba ${rupiah(r.profit)}", fontWeight = FontWeight.Bold, color = if (r.profit > 0) Success else Chili)
                Pill("Food cost ${pct(r.foodCost)}", if (r.foodCost > limit) Chili else if (r.foodCost > limit * 0.85) Warning else Success)
            }
        }
    }
}

private data class Src(val ingredient: IngredientEntity?, val sub: RecipeEntity?) {
    val label get() = ingredient?.let { "${it.name} (${it.baseUnit})" } ?: sub?.let { "⚙ ${it.name} (${it.yieldUnit})" } ?: ""
    val unit get() = ingredient?.baseUnit ?: sub?.yieldUnit ?: ""
}

private class LineState(src: Src?, qty: String, waste: String) {
    var src by mutableStateOf(src)
    var qty by mutableStateOf(qty)
    var waste by mutableStateOf(waste)
}

@Composable
private fun RecipeEditor(target: RecipeTarget, vm: HppViewModel, onDismiss: () -> Unit) {
    val ingredients by vm.ingredients.collectAsState()
    val recipes by vm.recipes.collectAsState()
    val allLines by vm.lines.collectAsState()
    val costing by vm.costing.collectAsState()
    val settings by vm.settings.collectAsState()
    val existing = recipes.firstOrNull { it.id == target.recipeId }
    val isSemi = target is RecipeTarget.Semi

    var name by remember { mutableStateOf(existing?.name ?: if (isSemi) "" else target.title) }
    var yieldQty by remember { mutableStateOf(existing?.yieldQty?.let { qty(it) } ?: "1") }
    var yieldUnit by remember { mutableStateOf(existing?.yieldUnit ?: if (isSemi) "ml" else "porsi") }
    val sources = ingredients.map { Src(it, null) } + recipes.filter { it.kind == RecipeKind.SETENGAH_JADI && it.id != existing?.id }.map { Src(null, it) }
    val lines = remember(existing?.id) {
        mutableStateListOf<LineState>().apply {
            allLines.filter { it.recipeId == existing?.id && existing != null }.forEach { l ->
                add(LineState(sources.firstOrNull { (l.ingredientId != null && it.ingredient?.id == l.ingredientId) || (l.subRecipeId != null && it.sub?.id == l.subRecipeId) },
                    qty(l.qty), if (l.wastePct > 0) qty(l.wastePct) else ""))
            }
        }
    }

    fun lineCost(l: LineState): Double {
        val q = parseNumber(l.qty) ?: return 0.0
        val eff = RecipeLineData(null, null, q, parseNumber(l.waste) ?: 0.0).effectiveQty
        val unitCost = l.src?.ingredient?.let { costing?.costPerBase?.get(it.id) } ?: l.src?.sub?.let { costing?.recipeUnitCost(it.id) } ?: 0.0
        return eff * unitCost
    }
    val total = lines.sumOf { lineCost(it) }
    val yq = parseNumber(yieldQty)?.takeIf { it > 0 } ?: 1.0
    val price = when (target) { is RecipeTarget.Menu -> target.row.price; is RecipeTarget.Topping -> target.mod.price; else -> 0L }

    FormDialog("Resep: ${target.title}", onDismiss = onDismiss, onSave = {
        val entity = (existing ?: RecipeEntity(name = "")).copy(
            name = name.ifBlank { target.title }, yieldQty = if (isSemi) yq else 1.0, yieldUnit = if (isSemi) yieldUnit.ifBlank { "porsi" } else "porsi",
        )
        val out = lines.filter { it.src != null && (parseNumber(it.qty) ?: 0.0) > 0 }.map {
            RecipeLineEntity(recipeId = 0, ingredientId = it.src!!.ingredient?.id, subRecipeId = it.src!!.sub?.id, qty = parseNumber(it.qty)!!, wastePct = parseNumber(it.waste) ?: 0.0)
        }
        vm.save(target, entity, out)
        onDismiss()
    }) {
        if (isSemi) {
            TextInput(name, { name = it }, "Nama bahan setengah jadi (mis. Sirup gula aren)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(yieldQty, { yieldQty = it }, "Hasil sekali masak", Modifier.weight(1f), number = true)
                TextInput(yieldUnit, { yieldUnit = it }, "Satuan (ml, gram, porsi)", Modifier.weight(1f))
            }
        }
        SectionCard("Bahan & takaran", action = { TextButton(onClick = { lines += LineState(null, "", "") }) { Text("+ Bahan") } }) {
            if (lines.isEmpty()) Text("Belum ada bahan. Ketuk + Bahan.", color = Muted)
            lines.forEach { l ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DropdownField("Bahan", sources, l.src, { it.label }, { l.src = it }, Modifier.weight(1f))
                        IconButton(onClick = { lines.remove(l) }) { Icon(Icons.Default.Delete, "Hapus") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextInput(l.qty, { l.qty = it }, "Takaran", Modifier.weight(1f), number = true, suffix = l.src?.unit)
                        TextInput(l.waste, { l.waste = it }, "Susut", Modifier.weight(0.8f), number = true, suffix = "%")
                        Text(rupiah(lineCost(l)), Modifier.width(90.dp), fontWeight = FontWeight.Bold)
                    }
                }
                Divider()
            }
            if (ingredients.isEmpty()) Text("Tambahkan bahan baku dulu di menu Bahan Baku & Stok.", color = Chili)
        }
        SectionCard("Hasil perhitungan") {
            if (isSemi) {
                KeyValue("Biaya sekali masak", rupiah(total))
                KeyValue("Biaya per ${yieldUnit.ifBlank { "satuan" }}", rupiah(total / yq) + if (total / yq < 100) " (${qty(total / yq)})" else "", bold = true)
            } else {
                KeyValue("HPP per porsi", rupiah(total), bold = true)
                if (price > 0) {
                    val fc = HppCalculator.foodCostPct(total, price)
                    KeyValue("Harga jual", rupiah(price))
                    KeyValue("Laba kotor per porsi", rupiah(price - total), color = if (price - total > 0) Success else Chili)
                    KeyValue("Food cost", pct(fc), color = if (fc > settings.foodCostLimitPct) Chili else Success)
                    if (fc > settings.foodCostLimitPct) Text("Food cost di atas batas ${pct(settings.foodCostLimitPct)}. Pertimbangkan naik harga atau kurangi takaran.", color = Chili, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Harga bahan diambil dari ${settings.costMethod.label.lowercase()}. Jika harga beli berubah, HPP semua menu yang memakai bahan ini ikut berubah otomatis.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
