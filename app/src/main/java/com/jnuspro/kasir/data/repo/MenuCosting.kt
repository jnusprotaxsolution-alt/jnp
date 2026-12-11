package com.jnuspro.kasir.data.repo

import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.PackageComponentEntity
import com.jnuspro.kasir.data.db.RecipeEntity
import com.jnuspro.kasir.data.db.RecipeLineEntity
import com.jnuspro.kasir.domain.HppCalculator
import com.jnuspro.kasir.domain.RecipeCycleException
import com.jnuspro.kasir.domain.RecipeData
import com.jnuspro.kasir.domain.RecipeLineData

/**
 * Menghubungkan menu/varian/topping/paket ke mesin HPP.
 * Dibuat ulang setiap kali harga bahan atau resep berubah, sehingga HPP semua menu ikut berubah otomatis.
 */
class MenuCosting(
    recipes: List<RecipeEntity>,
    lines: List<RecipeLineEntity>,
    ingredients: List<IngredientEntity>,
    costMethod: CostMethod,
    private val menus: Map<Long, MenuItemEntity>,
    private val variants: Map<Long, MenuVariantEntity>,
    private val packageComponents: Map<Long, List<PackageComponentEntity>>,
) {
    private val byRecipe = lines.groupBy { it.recipeId }
    /** Harga per satuan dasar setiap bahan sesuai metode biaya yang dipilih pemilik. */
    val costPerBase: Map<Long, Double> = ingredients.associate {
        it.id to if (costMethod == CostMethod.RATA_RATA && it.avgCost > 0) it.avgCost else it.lastCost
    }
    val calculator = HppCalculator(
        recipes = recipes.associate { r ->
            r.id to RecipeData(r.id, r.yieldQty, byRecipe[r.id].orEmpty().map { RecipeLineData(it.ingredientId, it.subRecipeId, it.qty, it.wastePct) })
        },
        costPerBaseUnit = costPerBase,
    )

    /** Biaya per satuan hasil sebuah resep (aman terhadap resep berputar). */
    fun recipeUnitCost(recipeId: Long): Double = recipeCost(recipeId)

    private fun recipeCost(recipeId: Long?): Double =
        if (recipeId == null) 0.0 else try { calculator.unitCost(recipeId) } catch (e: RecipeCycleException) { 0.0 }

    fun recipeIdFor(menu: MenuItemEntity, variant: MenuVariantEntity?): Long? = variant?.recipeId ?: menu.recipeId

    /** HPP satu porsi menu (+varian), tanpa topping. */
    fun menuCost(menuId: Long, variantId: Long?, depth: Int = 0): Double {
        val menu = menus[menuId] ?: return 0.0
        if (menu.isPackage && depth < 3) {
            return packageComponents[menuId].orEmpty().sumOf { it.qty * menuCost(it.componentMenuId, it.componentVariantId, depth + 1) }
        }
        return recipeCost(recipeIdFor(menu, variantId?.let { variants[it] }))
    }

    fun modifierCost(m: ModifierEntity): Double = recipeCost(m.recipeId)

    /** Pemakaian bahan mentah untuk qty porsi menu (+varian +topping). */
    fun rawUsage(menuId: Long, variantId: Long?, modifiers: List<ModifierEntity>, qty: Double, depth: Int = 0): Map<Long, Double> {
        val out = HashMap<Long, Double>()
        val menu = menus[menuId] ?: return out
        if (menu.isPackage && depth < 3) {
            packageComponents[menuId].orEmpty().forEach { c ->
                rawUsage(c.componentMenuId, c.componentVariantId, emptyList(), qty * c.qty, depth + 1).forEach { (k, v) -> out.merge(k, v, Double::plus) }
            }
        } else {
            recipeIdFor(menu, variantId?.let { variants[it] })?.let { rid -> safeUsage(rid, qty).forEach { (k, v) -> out.merge(k, v, Double::plus) } }
        }
        modifiers.forEach { m -> m.recipeId?.let { rid -> safeUsage(rid, qty).forEach { (k, v) -> out.merge(k, v, Double::plus) } } }
        return out
    }

    private fun safeUsage(recipeId: Long, qty: Double) = try { calculator.rawUsage(recipeId, qty) } catch (e: RecipeCycleException) { emptyMap() }
}
