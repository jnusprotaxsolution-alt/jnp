package com.jnuspro.kasir.data.repo

import androidx.room.withTransaction
import com.jnuspro.kasir.data.db.AppDatabase
import com.jnuspro.kasir.data.db.AuditLogEntity
import com.jnuspro.kasir.data.db.CashAccountType
import com.jnuspro.kasir.data.db.CashTransactionEntity
import com.jnuspro.kasir.data.db.CategoryEntity
import com.jnuspro.kasir.data.db.Direction
import com.jnuspro.kasir.data.db.MenuItemEntity
import com.jnuspro.kasir.data.db.MenuVariantEntity
import com.jnuspro.kasir.data.db.ModifierEntity
import com.jnuspro.kasir.data.db.OrderType
import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.db.PaymentEntity
import com.jnuspro.kasir.data.db.SaleEntity
import com.jnuspro.kasir.data.db.SaleItemEntity
import com.jnuspro.kasir.data.db.SaleItemModifierEntity
import com.jnuspro.kasir.data.db.SaleItemModifierEntity as ModRow
import com.jnuspro.kasir.data.db.SaleStatus
import com.jnuspro.kasir.data.db.Station
import com.jnuspro.kasir.data.db.StockMoveType
import com.jnuspro.kasir.data.db.StockMovementEntity
import com.jnuspro.kasir.data.db.now
import com.jnuspro.kasir.domain.CartLineAmount
import com.jnuspro.kasir.domain.Pricing
import com.jnuspro.kasir.domain.TaxConfig
import com.jnuspro.kasir.domain.Totals
import com.jnuspro.kasir.util.DocNumber
import java.util.UUID

/** Satu baris keranjang kasir. */
data class CartEntry(
    val key: String = UUID.randomUUID().toString(),
    val menu: MenuItemEntity,
    val variant: MenuVariantEntity? = null,
    val modifiers: List<ModifierEntity> = emptyList(),
    val qty: Int = 1,
    val note: String = "",
    val discount: Long = 0,
) {
    val unitPrice: Long get() = (variant?.price ?: menu.price) + modifiers.sumOf { it.price }
    val amount: CartLineAmount get() = CartLineAmount(unitPrice, qty, discount)
    val title: String get() = menu.name + (variant?.let { " (${it.name})" } ?: "")
    /** Baris yang sama digabung (menu, varian, topping & catatan sama). */
    fun sameAs(o: CartEntry) = menu.id == o.menu.id && variant?.id == o.variant?.id &&
        modifiers.map { it.id }.sorted() == o.modifiers.map { it.id }.sorted() && note == o.note && discount == 0L && o.discount == 0L
}

data class PaymentInput(val method: PayMethod, val amount: Long, val tendered: Long = amount, val reference: String = "")

data class CheckoutRequest(
    val cart: List<CartEntry>,
    val orderDiscount: Long,
    val orderType: OrderType,
    val customerName: String,
    val customerPhone: String,
    val note: String,
    val payments: List<PaymentInput>,
    val isDemo: Boolean,
)

data class SaleDetail(
    val sale: SaleEntity,
    val items: List<SaleItemEntity>,
    val modifiers: Map<Long, List<SaleItemModifierEntity>>,
    val payments: List<PaymentEntity>,
)

class SaleRepository(
    private val db: AppDatabase,
    private val catalog: CatalogRepository,
) {
    private val sales = db.saleDao()
    private val inv = db.inventoryDao()
    private val fin = db.financeDao()

    fun observeSales(from: Long, to: Long) = sales.observeSales(from, to)
    val changes = sales.observeSaleChanges()
    suspend fun demoSalesCount() = sales.countDemoSales()

    fun totals(cart: List<CartEntry>, orderDiscount: Long, tax: TaxConfig): Totals =
        Pricing.totals(cart.map { it.amount }, orderDiscount, tax)

    /**
     * Konfirmasi transaksi. Dalam SATU transaksi database:
     * simpan penjualan + HPP beku per item, potong stok bahan sesuai resep, catat pembayaran ke Kas & Bank, dan log aktivitas.
     */
    suspend fun checkout(req: CheckoutRequest, tax: TaxConfig, categories: List<CategoryEntity>): Long {
        require(req.cart.isNotEmpty()) { "Keranjang kosong" }
        val totals = totals(req.cart, req.orderDiscount, tax)
        val paid = req.payments.sumOf { it.amount }
        require(paid >= totals.total) { "Pembayaran kurang ${totals.total - paid}" }
        val costing = catalog.currentCosting()
        val stationOf = categories.associate { it.id to it.station }
        val accounts = fin.getAccounts()
        fun accountFor(m: PayMethod) = when (m) {
            PayMethod.TUNAI -> accounts.firstOrNull { it.type == CashAccountType.LACI }
            PayMethod.TRANSFER -> accounts.firstOrNull { it.type == CashAccountType.BANK }
            PayMethod.QRIS -> accounts.firstOrNull { it.type == CashAccountType.QRIS }
            PayMethod.EWALLET -> accounts.firstOrNull { it.type == CashAccountType.EWALLET }
            PayMethod.DEPOSIT, PayMethod.PIUTANG -> null
        }

        return db.withTransaction {
            val number = DocNumber.next("TRX", sales.countWithPrefix(DocNumber.prefix("TRX")))
            val at = now()
            var hppTotal = 0.0
            val saleId = sales.insertSale(
                SaleEntity(
                    number = number, orderType = req.orderType, customerName = req.customerName, customerPhone = req.customerPhone,
                    status = SaleStatus.LUNAS, subtotal = totals.subtotal, itemDiscount = totals.itemDiscount,
                    orderDiscount = totals.orderDiscount, serviceCharge = totals.serviceCharge, pbjtAmount = totals.pbjt,
                    total = totals.total, revenueForPph = totals.revenueForPph, note = req.note, isDemo = req.isDemo,
                    createdAt = at, paidAt = at,
                )
            )
            val usage = HashMap<Long, Double>()
            for (e in req.cart) {
                val modCosts = e.modifiers.associate { it.id to costing.modifierCost(it) }
                val unitHpp = costing.menuCost(e.menu.id, e.variant?.id) + modCosts.values.sum()
                hppTotal += unitHpp * e.qty
                val itemId = sales.insertItem(
                    SaleItemEntity(
                        saleId = saleId, menuItemId = e.menu.id, variantId = e.variant?.id, name = e.menu.name,
                        variantName = e.variant?.name, categoryId = e.menu.categoryId, qty = e.qty, unitPrice = e.unitPrice,
                        discount = e.amount.gross - e.amount.net, lineTotal = e.amount.net, unitHpp = unitHpp, note = e.note,
                        station = stationOf[e.menu.categoryId] ?: Station.DAPUR,
                    )
                )
                e.modifiers.forEach { m -> sales.insertModifier(ModRow(0, itemId, m.id, m.name, m.price, modCosts[m.id] ?: 0.0)) }
                costing.rawUsage(e.menu.id, e.variant?.id, e.modifiers, e.qty.toDouble()).forEach { (k, v) -> usage.merge(k, v, Double::plus) }
            }
            // Potong stok bahan baku sesuai resep
            val ingredients = inv.getIngredients().associateBy { it.id }
            usage.forEach { (ingId, q) ->
                inv.addStock(ingId, -q)
                inv.insertMovement(StockMovementEntity(ingredientId = ingId, type = StockMoveType.PENJUALAN, qty = -q,
                    costPerBase = ingredients[ingId]?.lastCost ?: 0.0, refType = "SALE", refId = saleId, createdAt = at))
            }
            // Pembayaran -> Kas & Bank. Kembalian hanya untuk tunai.
            var remaining = totals.total
            req.payments.forEachIndexed { idx, p ->
                val applied = if (idx == req.payments.lastIndex) remaining else minOf(p.amount, remaining)
                remaining -= applied
                val change = if (p.method == PayMethod.TUNAI) (p.tendered - applied).coerceAtLeast(0) else 0
                val acc = accountFor(p.method)
                sales.insertPayment(PaymentEntity(saleId = saleId, method = p.method, amount = applied, tendered = p.tendered, change = change, accountId = acc?.id, reference = p.reference, createdAt = at))
                if (acc != null && applied > 0) {
                    fin.insertTransaction(CashTransactionEntity(accountId = acc.id, direction = Direction.MASUK, amount = applied, category = "PENJUALAN", refType = "SALE", refId = saleId, note = number, createdAt = at))
                }
            }
            sales.setHpp(saleId, hppTotal)
            db.systemDao().insertAudit(AuditLogEntity(action = "TRANSAKSI", entity = "sale", entityId = saleId, detail = "$number total ${totals.total}"))
            saleId
        }
    }

    /** Pembatalan: transaksi tidak pernah dihapus. Stok dan kas dikembalikan, alasan wajib dicatat. */
    suspend fun void(saleId: Long, reason: String, employeeId: Long? = null) = db.withTransaction {
        require(reason.isNotBlank()) { "Alasan pembatalan wajib diisi" }
        val changed = sales.voidSale(saleId, reason, employeeId)
        if (changed == 0) return@withTransaction
        inv.movementsFor("SALE", saleId).forEach { m ->
            inv.addStock(m.ingredientId, -m.qty)
            inv.insertMovement(m.copy(id = 0, type = StockMoveType.BATAL_PENJUALAN, qty = -m.qty, refType = "SALE_VOID", createdAt = now()))
        }
        fin.transactionsFor("SALE", saleId).forEach { t ->
            fin.insertTransaction(t.copy(id = 0, direction = Direction.KELUAR, category = "BATAL_PENJUALAN", refType = "SALE_VOID", createdAt = now()))
        }
        db.systemDao().insertAudit(AuditLogEntity(action = "BATAL_TRANSAKSI", entity = "sale", entityId = saleId, detail = reason, employeeId = employeeId))
    }

    suspend fun detail(saleId: Long): SaleDetail? {
        val s = sales.getSale(saleId) ?: return null
        val items = sales.itemsOf(saleId)
        val mods = if (items.isEmpty()) emptyList() else sales.modifiersOf(items.map { it.id })
        return SaleDetail(s, items, mods.groupBy { it.saleItemId }, sales.paymentsOf(saleId))
    }
}
