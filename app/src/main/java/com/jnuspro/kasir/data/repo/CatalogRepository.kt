package com.jnuspro.kasir.data.repo

import androidx.room.withTransaction
import com.jnuspro.kasir.data.db.AppDatabase
import com.jnuspro.kasir.data.db.AuditLogEntity
import com.jnuspro.kasir.data.db.CashTransactionEntity
import com.jnuspro.kasir.data.db.CategoryEntity
import com.jnuspro.kasir.data.db.Direction
import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuModifierGroupCrossRef
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.ModifierGroupEntity
import com.jnuspro.kasir.data.db.PurchaseEntity
import com.jnuspro.kasir.data.db.PurchaseLineEntity
import com.jnuspro.kasir.data.db.RecipeEntity
import com.jnuspro.kasir.data.db.RecipeKind
import com.jnuspro.kasir.data.db.RecipeLineEntity
import com.jnuspro.kasir.data.db.StockMoveType
import com.jnuspro.kasir.data.db.StockMovementEntity
import com.jnuspro.kasir.data.db.StockOpnameEntity
import com.jnuspro.kasir.data.db.StockOpnameLineEntity
import com.jnuspro.kasir.data.db.now
import com.jnuspro.kasir.domain.weightedAverageCost
import com.jnuspro.kasir.util.DocNumber
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Master menu, bahan baku, resep, dan stok. */
class CatalogRepository(private val db: AppDatabase, private val settings: SettingsRepository) {
    private val menu = db.menuDao()
    private val inv = db.inventoryDao()

    val categories = menu.observeCategories()
    val menuItems = menu.observeMenuItems()
    val variants = menu.observeVariants()
    val modifierGroups = menu.observeModifierGroups()
    val modifiers = menu.observeModifiers()
    val menuModifierRefs = menu.observeMenuModifierRefs()
    val packageComponents = menu.observePackageComponents()
    val ingredients = inv.observeIngredients()
    val recipes = inv.observeRecipes()
    val recipeLines = inv.observeRecipeLines()
    val suppliers = inv.observeSuppliers()

    /** HPP selalu terbaru: dihitung ulang setiap resep, harga bahan, atau metode biaya berubah. */
    val costing: Flow<MenuCosting> = combine(
        combine(recipes, recipeLines, ingredients) { r, l, i -> Triple(r, l, i) },
        settings.settings,
        combine(menuItems, variants, packageComponents) { m, v, p -> Triple(m, v, p) },
    ) { (r, l, i), s, (m, v, p) ->
        MenuCosting(r, l, i, s.costMethod, m.associateBy { it.id }, v.associateBy { it.id }, p.groupBy { it.packageMenuId })
    }

    suspend fun currentCosting(): MenuCosting {
        val s = settings.current()
        return MenuCosting(
            inv.getRecipes(), inv.getRecipeLines(), inv.getIngredients(), s.costMethod,
            menu.getMenuItems().associateBy { it.id }, menu.getVariants().associateBy { it.id },
            menu.getPackageComponents().groupBy { it.packageMenuId },
        )
    }

    // ---------- Menu ----------
    suspend fun saveCategory(c: CategoryEntity): Long = menu.upsertCategory(c.copy(updatedAt = now()))

    suspend fun saveMenu(item: MenuItemEntity, variantList: List<MenuVariantEntity>, groupIds: List<Long>): Long =
        db.withTransaction {
            val id = menu.upsertMenuItem(item.copy(updatedAt = now())).let { if (item.id != 0L) item.id else it }
            val keep = variantList.mapIndexed { i, v -> menu.upsertVariant(v.copy(menuItemId = id, sortOrder = i)).let { if (v.id != 0L) v.id else it } }
            menu.softDeleteVariantsExcept(id, keep.ifEmpty { listOf(-1L) })
            menu.clearMenuModifierRefs(id)
            groupIds.forEach { menu.upsertMenuModifierRef(MenuModifierGroupCrossRef(id, it)) }
            audit("SIMPAN_MENU", "menu_item", id, item.name)
            id
        }

    suspend fun deleteMenu(item: MenuItemEntity) {
        menu.upsertMenuItem(item.copy(deletedAt = now()))
        audit("HAPUS_MENU", "menu_item", item.id, item.name)
    }

    suspend fun setAvailable(item: MenuItemEntity, available: Boolean) = menu.upsertMenuItem(item.copy(isAvailable = available, updatedAt = now()))

    suspend fun saveModifierGroup(g: ModifierGroupEntity, items: List<ModifierEntity>): Long = db.withTransaction {
        val gid = menu.upsertModifierGroup(g).let { if (g.id != 0L) g.id else it }
        items.forEach { menu.upsertModifier(it.copy(groupId = gid)) }
        gid
    }

    suspend fun saveModifier(m: ModifierEntity): Long = menu.upsertModifier(m).let { if (m.id != 0L) m.id else it }

    // ---------- Bahan baku ----------
    suspend fun saveIngredient(i: IngredientEntity): Long {
        val id = inv.upsertIngredient(i.copy(updatedAt = now())).let { if (i.id != 0L) i.id else it }
        audit("SIMPAN_BAHAN", "ingredient", id, i.name)
        return id
    }

    /**
     * Stok masuk dari pembelian. Harga beli per satuan beli -> harga per satuan dasar,
     * memperbarui harga terakhir & rata-rata tertimbang, sehingga HPP semua menu terkait ikut berubah.
     */
    suspend fun purchase(ingredientId: Long, qtyPurchaseUnit: Double, totalPrice: Long, supplierId: Long?, accountId: Long?, note: String = "") =
        db.withTransaction {
            val ing = inv.getIngredient(ingredientId) ?: error("Bahan tidak ditemukan")
            val qtyBase = qtyPurchaseUnit * ing.purchaseToBase
            require(qtyBase > 0) { "Jumlah harus lebih dari 0" }
            val costPerBase = totalPrice / qtyBase
            val avg = weightedAverageCost(ing.stockQty, if (ing.avgCost > 0) ing.avgCost else ing.lastCost, qtyBase, costPerBase)
            val number = DocNumber.next("PB", inv.countPurchasesWithPrefix(DocNumber.prefix("PB")))
            val pid = inv.insertPurchase(PurchaseEntity(number = number, supplierId = supplierId, total = totalPrice, paidFromAccountId = accountId, note = note))
            inv.insertPurchaseLine(PurchaseLineEntity(0, pid, ingredientId, qtyPurchaseUnit, (totalPrice / qtyPurchaseUnit).toLong(), qtyBase, costPerBase))
            inv.updateCosts(ingredientId, costPerBase, avg)
            inv.addStock(ingredientId, qtyBase)
            inv.insertMovement(StockMovementEntity(ingredientId = ingredientId, type = StockMoveType.PEMBELIAN, qty = qtyBase, costPerBase = costPerBase, refType = "PURCHASE", refId = pid, note = note))
            if (accountId != null && totalPrice > 0) {
                db.financeDao().insertTransaction(CashTransactionEntity(accountId = accountId, direction = Direction.KELUAR, amount = totalPrice, category = "PEMBELIAN", refType = "PURCHASE", refId = pid, note = "${ing.name} $number"))
            }
            audit("PEMBELIAN", "ingredient", ingredientId, "$number ${ing.name} $qtyPurchaseUnit ${ing.purchaseUnit} Rp$totalPrice")
        }

    /** Stok keluar manual / waste (qtyBase positif = jumlah yang keluar). */
    suspend fun stockOut(ingredientId: Long, qtyBase: Double, type: StockMoveType, note: String) = db.withTransaction {
        val ing = inv.getIngredient(ingredientId) ?: error("Bahan tidak ditemukan")
        inv.addStock(ingredientId, -qtyBase)
        inv.insertMovement(StockMovementEntity(ingredientId = ingredientId, type = type, qty = -qtyBase, costPerBase = ing.lastCost, note = note))
        audit(type.name, "ingredient", ingredientId, "${ing.name} -$qtyBase ${ing.baseUnit}: $note")
    }

    /** Stok opname sederhana: input hitung fisik, selisih otomatis dicatat sebagai penyesuaian. */
    suspend fun opname(counts: Map<Long, Double>, note: String) = db.withTransaction {
        val oid = inv.insertOpname(StockOpnameEntity(note = note))
        counts.forEach { (id, physical) ->
            val ing = inv.getIngredient(id) ?: return@forEach
            inv.insertOpnameLine(StockOpnameLineEntity(0, oid, id, ing.stockQty, physical, ing.lastCost))
            val diff = physical - ing.stockQty
            if (diff != 0.0) {
                inv.addStock(id, diff)
                inv.insertMovement(StockMovementEntity(ingredientId = id, type = StockMoveType.OPNAME, qty = diff, costPerBase = ing.lastCost, refType = "OPNAME", refId = oid, note = note))
            }
        }
        audit("STOK_OPNAME", "stock_opname", oid, "${counts.size} bahan")
    }

    // ---------- Resep ----------
    suspend fun saveRecipe(recipe: RecipeEntity, lines: List<RecipeLineEntity>): Long = db.withTransaction {
        val rid = inv.upsertRecipe(recipe.copy(updatedAt = now())).let { if (recipe.id != 0L) recipe.id else it }
        inv.clearRecipeLines(rid)
        inv.insertRecipeLines(lines.map { it.copy(id = 0, recipeId = rid) })
        audit("SIMPAN_RESEP", "recipe", rid, recipe.name)
        rid
    }

    /** Simpan resep milik menu (atau varian tertentu) dan tautkan otomatis. */
    suspend fun saveMenuRecipe(item: MenuItemEntity, variant: MenuVariantEntity?, recipe: RecipeEntity, lines: List<RecipeLineEntity>): Long =
        db.withTransaction {
            val rid = saveRecipe(recipe.copy(kind = RecipeKind.MENU), lines)
            if (variant != null) {
                if (variant.recipeId != rid) menu.upsertVariant(variant.copy(recipeId = rid))
            } else if (item.recipeId != rid) {
                menu.upsertMenuItem(item.copy(recipeId = rid, updatedAt = now()))
            }
            rid
        }

    private suspend fun audit(action: String, entity: String, id: Long?, detail: String) =
        db.systemDao().insertAudit(AuditLogEntity(action = action, entity = entity, entityId = id, detail = detail))
}
