package com.jnuspro.kasir.data.repo

import com.jnuspro.kasir.data.db.AppDatabase
import com.jnuspro.kasir.data.db.CashAccountEntity
import com.jnuspro.kasir.data.db.CashAccountType
import com.jnuspro.kasir.data.db.CashTransactionEntity
import com.jnuspro.kasir.data.db.Direction
import com.jnuspro.kasir.data.db.MenuPerfRow
import com.jnuspro.kasir.data.db.PaymentRow
import com.jnuspro.kasir.data.db.Station
import com.jnuspro.kasir.data.db.StockMoveType
import com.jnuspro.kasir.data.db.now
import com.jnuspro.kasir.domain.PphMonth
import com.jnuspro.kasir.domain.PphUmkm
import com.jnuspro.kasir.util.DateRange
import java.util.Calendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class SalesSummary(
    val count: Int,
    val grossTotal: Long,       // dibayar pembeli (termasuk PBJT)
    val netSales: Long,         // omzet untuk PPh (tanpa PBJT)
    val pbjt: Long,
    val serviceCharge: Long,
    val discount: Long,
    val hpp: Double,
) {
    val grossProfit: Double get() = netSales - hpp
    val average: Long get() = if (count == 0) 0 else grossTotal / count
    val foodCostPct: Double get() = if (netSales <= 0) 0.0 else hpp / netSales * 100
}

data class MenuPerf(val row: MenuPerfRow, val station: Station?) {
    val label: String get() = row.name + (row.variantName?.let { " ($it)" } ?: "")
    val profit: Double get() = row.revenue - row.hpp
}

data class IngredientUsage(val ingredientId: Long, val name: String, val unit: String, val usedBySales: Double, val waste: Double, val opnameDiff: Double, val value: Double)

data class DayPoint(val dayStart: Long, val total: Long, val profit: Double)

data class ReportData(
    val from: Long,
    val to: Long,
    val summary: SalesSummary,
    val payments: List<PaymentRow>,
    val menus: List<MenuPerf>,
    val expenses: List<Pair<String, Long>>,
    val purchases: Long,
    val usage: List<IngredientUsage>,
    val days: List<DayPoint>,
    val pphYear: List<PphMonth>,
) {
    val totalExpense: Long get() = expenses.sumOf { it.second }
    val netProfit: Double get() = summary.grossProfit - totalExpense
}

class ReportRepository(private val db: AppDatabase, private val settings: SettingsRepository) {
    private val sales = db.saleDao()
    private val inv = db.inventoryDao()
    private val fin = db.financeDao()
    private val menu = db.menuDao()

    suspend fun build(from: Long, to: Long): ReportData {
        val paid = sales.paidSales(from, to)
        val summary = SalesSummary(
            count = paid.size,
            grossTotal = paid.sumOf { it.total },
            netSales = paid.sumOf { it.revenueForPph },
            pbjt = paid.sumOf { it.pbjtAmount },
            serviceCharge = paid.sumOf { it.serviceCharge },
            discount = paid.sumOf { it.orderDiscount + it.itemDiscount },
            hpp = paid.sumOf { it.hppTotal },
        )
        // Kategori -> stasiun untuk memisah makanan vs minuman
        val categories = menu.observeCategories().first()
        val stationOf = categories.associate { it.id to it.station }
        val menus = sales.menuPerformance(from, to).map { MenuPerf(it, it.categoryId?.let(stationOf::get)) }

        val ingredients = inv.getIngredients().associateBy { it.id }
        val usage = inv.movementSummary(from, to).groupBy { it.ingredientId }.mapNotNull { (id, rows) ->
            val ing = ingredients[id] ?: return@mapNotNull null
            fun sumOf(vararg t: StockMoveType) = rows.filter { it.type in t }.sumOf { it.qty }
            val used = -sumOf(StockMoveType.PENJUALAN, StockMoveType.BATAL_PENJUALAN)
            val waste = -sumOf(StockMoveType.WASTE, StockMoveType.KELUAR_MANUAL)
            val opname = sumOf(StockMoveType.OPNAME)
            val value = -rows.filter { it.type != StockMoveType.PEMBELIAN && it.type != StockMoveType.MASUK_MANUAL }.sumOf { it.value }
            IngredientUsage(id, ing.name, ing.baseUnit, used, waste, opname, value)
        }.filter { it.usedBySales != 0.0 || it.waste != 0.0 || it.opnameDiff != 0.0 }.sortedByDescending { it.value }

        val byDay = paid.groupBy { DateRange.startOfDay(it.paidAt ?: it.createdAt) }
        var d = DateRange.startOfDay(from)
        val days = ArrayList<DayPoint>()
        while (d <= to && days.size < 62) {
            val list = byDay[d].orEmpty()
            days += DayPoint(d, list.sumOf { it.total }, list.sumOf { it.revenueForPph - it.hppTotal })
            d = DateRange.startOfDay(d + 36 * 3_600_000L)
        }

        return ReportData(
            from, to, summary, sales.paymentBreakdown(from, to), menus,
            fin.expenseByCategory(from, to).map { it.category.removePrefix("BIAYA:") to it.amount },
            inv.purchaseTotal(from, to), usage, days, pphForYear(),
        )
    }

    /** Rekap PPh Final UMKM tahun berjalan per bulan (dari omzet tanpa PBJT). */
    suspend fun pphForYear(): List<PphMonth> {
        val cfg = settings.current().pph
        val (yStart, yEnd) = DateRange.thisYear()
        val paid = sales.paidSales(yStart, yEnd)
        val cal = Calendar.getInstance()
        val monthly = LongArray(12)
        paid.forEach { cal.timeInMillis = it.paidAt ?: it.createdAt; monthly[cal.get(Calendar.MONTH)] += it.revenueForPph }
        val currentMonth = Calendar.getInstance().apply { timeInMillis = now() }.get(Calendar.MONTH)
        return PphUmkm.year(monthly.take(currentMonth + 1), cfg)
    }
}

class FinanceRepository(private val db: AppDatabase, private val settings: SettingsRepository) {
    private val fin = db.financeDao()

    /** Kategori pengeluaran: bawaan + yang ditambahkan sendiri oleh pemilik (disimpan di pengaturan). */
    val categories: Flow<List<String>> = settings.rawFlow(KEY_CATEGORIES).map { decode(it) }

    private fun decode(raw: String?) = raw?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: EXPENSE_CATEGORIES

    suspend fun addCategory(name: String) {
        val n = name.trim().replace('\n', ' ')
        if (n.isEmpty()) return
        val cur = decode(settings.getRaw(KEY_CATEGORIES))
        if (cur.any { it.equals(n, ignoreCase = true) }) return
        settings.putRaw(KEY_CATEGORIES, (cur + n).joinToString("\n"))
    }

    suspend fun removeCategory(name: String) {
        val cur = decode(settings.getRaw(KEY_CATEGORIES)) - name
        settings.putRaw(KEY_CATEGORIES, cur.ifEmpty { listOf("Lain-lain") }.joinToString("\n"))
    }

    suspend fun addAccount(name: String, type: CashAccountType, opening: Long) {
        require(name.isNotBlank())
        fin.insertAccount(CashAccountEntity(name = name.trim(), type = type, openingBalance = opening))
    }
    val accounts = fin.observeAccounts()
    val balances = fin.observeBalances()
    fun expenses(from: Long, to: Long) = fin.observeExpenses(from, to)

    suspend fun addExpense(accountId: Long, category: String, amount: Long, note: String) {
        require(amount > 0) { "Jumlah harus lebih dari 0" }
        fin.insertTransaction(CashTransactionEntity(accountId = accountId, direction = Direction.KELUAR, amount = amount, category = "BIAYA:$category", note = note))
    }

    companion object {
        const val KEY_CATEGORIES = "expenseCategories"
        val EXPENSE_CATEGORIES = listOf("Listrik", "Gas", "Air", "Sewa", "Gaji", "Kebersihan", "Transportasi", "Promosi", "Perawatan", "Lain-lain")
    }
}
