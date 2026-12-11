package com.jnuspro.kasir.data.repo

import com.jnuspro.kasir.data.db.CategoryEntity
import com.jnuspro.kasir.data.db.IngredientEntity
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.ModifierGroupEntity
import com.jnuspro.kasir.data.db.RecipeEntity
import com.jnuspro.kasir.data.db.RecipeKind
import com.jnuspro.kasir.data.db.RecipeLineEntity
import com.jnuspro.kasir.data.db.Station

/** "Isi data contoh" untuk mencoba aplikasi & presentasi ke calon pembeli (Kedai Nusantara). */
class DemoSeeder(private val catalog: CatalogRepository) {
    private val ing = HashMap<String, Long>()

    private suspend fun bahan(name: String, base: String, buy: String, conv: Double, cost: Double, stock: Double, min: Double) {
        ing[name] = catalog.saveIngredient(IngredientEntity(name = name, baseUnit = base, purchaseUnit = buy, purchaseToBase = conv, lastCost = cost, avgCost = cost, stockQty = stock, minStock = min))
    }

    private fun l(name: String, qty: Double, waste: Double = 0.0) = RecipeLineEntity(recipeId = 0, ingredientId = ing.getValue(name), qty = qty, wastePct = waste)

    private suspend fun resep(name: String, vararg lines: RecipeLineEntity, kind: RecipeKind = RecipeKind.MENU, yieldQty: Double = 1.0, unit: String = "porsi") =
        catalog.saveRecipe(RecipeEntity(name = name, kind = kind, yieldQty = yieldQty, yieldUnit = unit), lines.toList())

    suspend fun seed() {
        val makanan = catalog.saveCategory(CategoryEntity(name = "Makanan", station = Station.DAPUR, sortOrder = 0))
        val minuman = catalog.saveCategory(CategoryEntity(name = "Minuman", station = Station.BAR, sortOrder = 1))
        val snack = catalog.saveCategory(CategoryEntity(name = "Snack", station = Station.DAPUR, sortOrder = 2))

        bahan("Beras", "gram", "kg", 1000.0, 13.3333, 20_000.0, 5_000.0)
        bahan("Telur", "butir", "tray", 30.0, 2000.0, 60.0, 15.0)
        bahan("Ayam", "gram", "kg", 1000.0, 40.0, 5_000.0, 1_000.0)
        bahan("Bumbu dasar", "porsi", "pack", 20.0, 1000.0, 40.0, 10.0)
        bahan("Minyak goreng", "ml", "liter", 1000.0, 25.0, 5_000.0, 1_000.0)
        bahan("Kemasan box", "pcs", "pak", 50.0, 500.0, 100.0, 20.0)
        bahan("Mie basah", "gram", "kg", 1000.0, 20.0, 3_000.0, 1_000.0)
        bahan("Sawi", "gram", "kg", 1000.0, 10.0, 2_000.0, 500.0)
        bahan("Bakso urat", "butir", "pak", 50.0, 1200.0, 100.0, 30.0)
        bahan("Tepung bumbu", "gram", "kg", 1000.0, 15.0, 2_000.0, 500.0)
        bahan("Cabai rawit", "gram", "kg", 1000.0, 60.0, 1_000.0, 300.0)
        bahan("Kentang beku", "gram", "kg", 1000.0, 35.0, 2_500.0, 1_000.0)
        bahan("Teh", "gram", "pak", 100.0, 100.0, 500.0, 100.0)
        bahan("Gula pasir", "gram", "kg", 1000.0, 16.0, 5_000.0, 1_000.0)
        bahan("Es batu", "gram", "kg", 1000.0, 2.0, 20_000.0, 5_000.0)
        bahan("Biji kopi", "gram", "kg", 1000.0, 200.0, 2_000.0, 500.0)
        bahan("Susu segar", "ml", "liter", 1000.0, 20.0, 10_000.0, 2_000.0)
        bahan("Gula aren", "gram", "kg", 1000.0, 50.0, 3_000.0, 500.0)
        bahan("Gelas M + tutup + sedotan", "pcs", "pak", 50.0, 1200.0, 200.0, 50.0)
        bahan("Gelas L + tutup + sedotan", "pcs", "pak", 50.0, 1500.0, 150.0, 50.0)
        bahan("Gelas kertas panas", "pcs", "pak", 50.0, 1000.0, 100.0, 30.0)
        bahan("Boba", "gram", "kg", 1000.0, 30.0, 2_000.0, 500.0)
        bahan("Krim keju", "ml", "liter", 1000.0, 60.0, 1_000.0, 300.0)

        // Bahan setengah jadi: sirup gula aren buatan sendiri (500 g gula aren -> 625 ml sirup, Rp40/ml)
        val sirup = resep("Sirup gula aren", l("Gula aren", 500.0), kind = RecipeKind.SETENGAH_JADI, yieldQty = 625.0, unit = "ml")
        val espresso = resep("Espresso 1 shot", l("Biji kopi", 18.0), kind = RecipeKind.SETENGAH_JADI, unit = "shot")

        suspend fun menu(cat: Long, name: String, price: Long, recipe: Long?, fav: Boolean = false, variants: List<MenuVariantEntity> = emptyList(), groups: List<Long> = emptyList()) =
            catalog.saveMenu(MenuItemEntity(categoryId = cat, name = name, price = price, recipeId = recipe, isFavorite = fav), variants, groups)

        menu(makanan, "Nasi Goreng Spesial", 20_000, resep("Nasi Goreng Spesial",
            l("Beras", 150.0), l("Telur", 1.0), l("Ayam", 50.0), l("Bumbu dasar", 1.0), l("Minyak goreng", 20.0), l("Kemasan box", 1.0)), fav = true)
        menu(makanan, "Mie Ayam", 15_000, resep("Mie Ayam", l("Mie basah", 120.0), l("Ayam", 40.0, 10.0), l("Sawi", 30.0, 15.0), l("Bumbu dasar", 1.0)), fav = true)
        menu(makanan, "Bakso Urat", 18_000, resep("Bakso Urat", l("Bakso urat", 6.0), l("Mie basah", 50.0), l("Sawi", 20.0, 15.0), l("Bumbu dasar", 1.0)))
        menu(makanan, "Ayam Geprek", 18_000, resep("Ayam Geprek",
            l("Ayam", 150.0, 10.0), l("Tepung bumbu", 30.0), l("Cabai rawit", 20.0), l("Minyak goreng", 30.0), l("Beras", 100.0)))
        menu(snack, "Kentang Goreng", 15_000, resep("Kentang Goreng", l("Kentang beku", 150.0), l("Minyak goreng", 30.0), l("Kemasan box", 1.0)))

        val toppingKopi = catalog.saveModifierGroup(ModifierGroupEntity(name = "Topping", minSelect = 0, maxSelect = 3), emptyList())
        catalog.saveModifier(ModifierEntity(groupId = toppingKopi, name = "Extra shot", price = 5_000,
            recipeId = catalog.saveRecipe(RecipeEntity(name = "Topping extra shot", kind = RecipeKind.TOPPING), listOf(RecipeLineEntity(recipeId = 0, subRecipeId = espresso, qty = 1.0)))))
        catalog.saveModifier(ModifierEntity(groupId = toppingKopi, name = "Boba", price = 4_000, recipeId = resep("Topping boba", l("Boba", 50.0), kind = RecipeKind.TOPPING)))
        catalog.saveModifier(ModifierEntity(groupId = toppingKopi, name = "Cheese foam", price = 6_000, recipeId = resep("Topping cheese foam", l("Krim keju", 30.0), kind = RecipeKind.TOPPING)))

        fun sub(id: Long, qty: Double) = RecipeLineEntity(recipeId = 0, subRecipeId = id, qty = qty)
        val kopiM = catalog.saveRecipe(RecipeEntity(name = "Es Kopi Susu Gula Aren (Medium)"),
            listOf(sub(espresso, 1.0), l("Susu segar", 120.0), sub(sirup, 20.0), l("Es batu", 150.0), l("Gelas M + tutup + sedotan", 1.0)))
        val kopiL = catalog.saveRecipe(RecipeEntity(name = "Es Kopi Susu Gula Aren (Large)"),
            listOf(sub(espresso, 1.0), l("Susu segar", 180.0), sub(sirup, 30.0), l("Es batu", 200.0), l("Gelas L + tutup + sedotan", 1.0)))
        menu(minuman, "Es Kopi Susu Gula Aren", 22_000, kopiM, fav = true,
            variants = listOf(MenuVariantEntity(menuItemId = 0, name = "Medium", price = 22_000, recipeId = kopiM), MenuVariantEntity(menuItemId = 0, name = "Large", price = 26_000, recipeId = kopiL)),
            groups = listOf(toppingKopi))
        menu(minuman, "Es Teh Manis", 5_000, resep("Es Teh Manis", l("Teh", 5.0), l("Gula pasir", 20.0), l("Es batu", 150.0), l("Gelas M + tutup + sedotan", 1.0)), fav = true)
        menu(minuman, "Kopi Hitam", 10_000, resep("Kopi Hitam", l("Biji kopi", 15.0), l("Gula pasir", 10.0), l("Gelas kertas panas", 1.0)))
        menu(minuman, "Susu Boba Gula Aren", 18_000, resep("Susu Boba Gula Aren", l("Susu segar", 180.0), l("Boba", 50.0), sub(sirup, 25.0), l("Es batu", 150.0), l("Gelas M + tutup + sedotan", 1.0)),
            groups = listOf(toppingKopi))
    }
}
