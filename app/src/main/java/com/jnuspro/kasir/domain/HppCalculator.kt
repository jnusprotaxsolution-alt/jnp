package com.jnuspro.kasir.domain

/** Satu baris resep: bahan baku ATAU bahan setengah jadi (resep lain), dengan takaran & persentase susut. */
data class RecipeLineData(
    val ingredientId: Long?,
    val subRecipeId: Long?,
    val qty: Double,
    val wastePct: Double = 0.0,
) {
    /** Takaran efektif setelah susut. Contoh: ayam 50 g, susut 10% -> 55,56 g dibeli. */
    val effectiveQty: Double get() = if (wastePct <= 0.0) qty else qty / (1.0 - wastePct.coerceAtMost(95.0) / 100.0)
}

/** Resep. Untuk menu, yieldQty = 1 porsi. Untuk bahan setengah jadi, yieldQty = hasil satu kali masak (mis. 1000 ml sirup). */
data class RecipeData(
    val id: Long,
    val yieldQty: Double,
    val lines: List<RecipeLineData>,
)

data class CostBreakdownLine(val line: RecipeLineData, val cost: Double)

class RecipeCycleException(val recipeId: Long) : IllegalStateException("Resep #$recipeId memakai dirinya sendiri (berputar)")

/**
 * Mesin HPP otomatis.
 * - costPerBaseUnit: harga bahan per satuan dasar (gram/ml/pcs), dari harga beli terakhir atau rata-rata tertimbang.
 * - Resep bisa bersarang (bahan setengah jadi), dihitung rekursif dengan deteksi putaran.
 */
class HppCalculator(
    private val recipes: Map<Long, RecipeData>,
    private val costPerBaseUnit: Map<Long, Double>,
) {
    private val memo = HashMap<Long, Double>()

    /** Biaya per 1 satuan hasil resep (per porsi untuk menu). */
    fun unitCost(recipeId: Long): Double = unitCost(recipeId, HashSet())

    private fun unitCost(recipeId: Long, visiting: MutableSet<Long>): Double {
        memo[recipeId]?.let { return it }
        val recipe = recipes[recipeId] ?: return 0.0
        if (!visiting.add(recipeId)) throw RecipeCycleException(recipeId)
        val total = recipe.lines.sumOf { lineCost(it, visiting) }
        visiting.remove(recipeId)
        val perUnit = if (recipe.yieldQty > 0) total / recipe.yieldQty else total
        memo[recipeId] = perUnit
        return perUnit
    }

    private fun lineCost(line: RecipeLineData, visiting: MutableSet<Long>): Double = when {
        line.ingredientId != null -> line.effectiveQty * (costPerBaseUnit[line.ingredientId] ?: 0.0)
        line.subRecipeId != null -> line.effectiveQty * unitCost(line.subRecipeId, visiting)
        else -> 0.0
    }

    fun breakdown(recipeId: Long): List<CostBreakdownLine> =
        recipes[recipeId]?.lines.orEmpty().map { CostBreakdownLine(it, lineCost(it, HashSet(setOf(recipeId)))) }

    /**
     * Pemakaian bahan baku mentah untuk [portions] porsi, sudah termasuk susut,
     * dengan bahan setengah jadi diurai sampai ke bahan mentahnya. Dipakai untuk memotong stok.
     */
    fun rawUsage(recipeId: Long, portions: Double): Map<Long, Double> {
        val out = HashMap<Long, Double>()
        accumulate(recipeId, portions, out, HashSet())
        return out
    }

    private fun accumulate(recipeId: Long, units: Double, out: MutableMap<Long, Double>, visiting: MutableSet<Long>) {
        val recipe = recipes[recipeId] ?: return
        if (!visiting.add(recipeId)) throw RecipeCycleException(recipeId)
        val factor = if (recipe.yieldQty > 0) units / recipe.yieldQty else units
        for (line in recipe.lines) {
            val q = line.effectiveQty * factor
            when {
                line.ingredientId != null -> out.merge(line.ingredientId, q, Double::plus)
                line.subRecipeId != null -> accumulate(line.subRecipeId, q, out, visiting)
            }
        }
        visiting.remove(recipeId)
    }

    companion object {
        fun foodCostPct(hpp: Double, price: Long): Double = if (price <= 0) 0.0 else hpp / price * 100.0
    }
}

/** Harga rata-rata tertimbang setelah pembelian baru. */
fun weightedAverageCost(oldQty: Double, oldCost: Double, newQty: Double, newCost: Double): Double {
    val q0 = oldQty.coerceAtLeast(0.0)
    val total = q0 + newQty
    return if (total <= 0) newCost else (q0 * oldCost + newQty * newCost) / total
}
