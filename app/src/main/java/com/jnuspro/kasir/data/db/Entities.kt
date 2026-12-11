package com.jnuspro.kasir.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/*
 * Skema database lokal (SQLite via Room).
 * Setiap tabel inti punya uuid + updatedAt + deletedAt agar kelak bisa disinkron (fase 4) dan
 * data tidak pernah dihapus permanen (hanya ditandai/dibatalkan).
 * Uang disimpan dalam Long rupiah; harga bahan per satuan dasar dalam Double (bisa pecahan rupiah per gram).
 */

fun newUuid(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

enum class Station { DAPUR, BAR, TANPA }
enum class RecipeKind { MENU, SETENGAH_JADI, TOPPING }
enum class StockMoveType { PEMBELIAN, PENJUALAN, BATAL_PENJUALAN, MASUK_MANUAL, KELUAR_MANUAL, WASTE, OPNAME }
enum class OrderType(val label: String) { DINE_IN("Makan di tempat"), TAKEAWAY("Bawa pulang"), DELIVERY("Delivery") }
enum class SaleStatus { TERBUKA, LUNAS, BATAL }
enum class KitchenStatus(val label: String) {
    BARU("Baru"), DIPROSES("Diproses"), DIMASAK("Sedang dimasak"), SIAP("Siap disajikan"),
    DISAJIKAN("Sudah disajikan"), DIBATALKAN("Dibatalkan")
}
enum class PayMethod(val label: String) {
    TUNAI("Tunai"), TRANSFER("Transfer bank"), QRIS("QRIS"), EWALLET("E-wallet"), DEPOSIT("Deposit member"), PIUTANG("Piutang")
}
enum class CashAccountType { LACI, BANK, QRIS, EWALLET }
enum class Direction { MASUK, KELUAR }
enum class Role(val label: String) { PEMILIK("Pemilik"), SUPERVISOR("Supervisor"), KASIR("Kasir"), DAPUR("Koki / barista"), PELAYAN("Pelayan") }
enum class TableStatus { KOSONG, TERISI, RESERVASI, DIBERSIHKAN }

// ---------- Master menu ----------
@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val station: Station = Station.DAPUR,
    val sortOrder: Int = 0,
    val uuid: String = newUuid(),
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "menu_item", indices = [Index("categoryId"), Index("recipeId")])
data class MenuItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val name: String,
    val description: String = "",
    val price: Long,
    val photoUri: String? = null,
    val isAvailable: Boolean = true,
    val isFavorite: Boolean = false,
    val isPackage: Boolean = false,
    /** Resep dasar. Jika menu punya varian dengan resep sendiri, resep varian yang dipakai. */
    val recipeId: Long? = null,
    val uuid: String = newUuid(),
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

/** Varian ukuran (Small/Medium/Large) dengan harga dan resep sendiri. */
@Entity(tableName = "menu_variant", indices = [Index("menuItemId")])
data class MenuVariantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val menuItemId: Long,
    val name: String,
    val price: Long,
    val recipeId: Long? = null,
    val sortOrder: Int = 0,
    val deletedAt: Long? = null,
)

/** Grup pilihan yang bisa dipakai ulang (Topping, Level pedas, dsb). */
@Entity(tableName = "modifier_group")
data class ModifierGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val minSelect: Int = 0,
    val maxSelect: Int = 5,
    val deletedAt: Long? = null,
)

@Entity(tableName = "modifier", indices = [Index("groupId")])
data class ModifierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val name: String,
    val price: Long,
    val recipeId: Long? = null,
    val deletedAt: Long? = null,
)

@Entity(tableName = "menu_modifier_group", primaryKeys = ["menuItemId", "groupId"], indices = [Index("groupId")])
data class MenuModifierGroupCrossRef(val menuItemId: Long, val groupId: Long)

/** Isi paket menu; stok dipotong dari resep tiap isi paket. */
@Entity(tableName = "package_component", indices = [Index("packageMenuId")])
data class PackageComponentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageMenuId: Long,
    val componentMenuId: Long,
    val componentVariantId: Long? = null,
    val qty: Double = 1.0,
)

/** Harga per kanal (dine-in, takeaway, ojek online) & happy hour. Dipakai fase 2. */
@Entity(tableName = "menu_price_rule", indices = [Index("menuItemId")])
data class MenuPriceRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val menuItemId: Long,
    val channel: String,
    val price: Long,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
)

// ---------- Bahan baku, resep, stok ----------
@Entity(tableName = "ingredient")
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Satuan dasar: gram, ml, pcs, porsi */
    val baseUnit: String,
    /** Satuan beli: kg, liter, karung, dus, ikat */
    val purchaseUnit: String,
    /** 1 satuan beli = berapa satuan dasar (kg -> 1000 gram) */
    val purchaseToBase: Double,
    /** Harga beli terakhir per satuan dasar */
    val lastCost: Double = 0.0,
    /** Harga rata-rata tertimbang per satuan dasar */
    val avgCost: Double = 0.0,
    val stockQty: Double = 0.0,
    val minStock: Double = 0.0,
    val uuid: String = newUuid(),
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "recipe")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: RecipeKind = RecipeKind.MENU,
    /** Hasil sekali resep. Menu: 1 porsi. Setengah jadi: mis. 800 (ml). */
    val yieldQty: Double = 1.0,
    val yieldUnit: String = "porsi",
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "recipe_line", indices = [Index("recipeId"), Index("ingredientId"), Index("subRecipeId")])
data class RecipeLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val ingredientId: Long? = null,
    val subRecipeId: Long? = null,
    val qty: Double,
    val wastePct: Double = 0.0,
)

@Entity(tableName = "stock_movement", indices = [Index("ingredientId"), Index("createdAt"), Index(value = ["refType", "refId"])])
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ingredientId: Long,
    val type: StockMoveType,
    /** Positif = masuk, negatif = keluar (satuan dasar) */
    val qty: Double,
    val costPerBase: Double,
    val refType: String? = null,
    val refId: Long? = null,
    val note: String = "",
    val employeeId: Long? = null,
    val createdAt: Long = now(),
)

@Entity(tableName = "supplier")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val uuid: String = newUuid(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "purchase", indices = [Index("supplierId"), Index("date")])
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val supplierId: Long? = null,
    val date: Long = now(),
    val total: Long,
    val paidFromAccountId: Long? = null,
    /** LUNAS / UTANG */
    val paymentStatus: String = "LUNAS",
    val note: String = "",
    val uuid: String = newUuid(),
)

@Entity(tableName = "purchase_line", indices = [Index("purchaseId"), Index("ingredientId")])
data class PurchaseLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val ingredientId: Long,
    val qtyPurchaseUnit: Double,
    val pricePerPurchaseUnit: Long,
    val qtyBase: Double,
    val costPerBase: Double,
)

@Entity(tableName = "stock_opname")
data class StockOpnameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long = now(),
    val note: String = "",
    val employeeId: Long? = null,
)

@Entity(tableName = "stock_opname_line", indices = [Index("opnameId")])
data class StockOpnameLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val opnameId: Long,
    val ingredientId: Long,
    val systemQty: Double,
    val physicalQty: Double,
    val costPerBase: Double,
)

// ---------- Penjualan ----------
@Entity(tableName = "sale", indices = [Index(value = ["number"], unique = true), Index("createdAt"), Index("status")])
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val orderType: OrderType = OrderType.TAKEAWAY,
    val tableId: Long? = null,
    val queueNo: Int? = null,
    val customerId: Long? = null,
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val deliveryFee: Long = 0,
    val status: SaleStatus = SaleStatus.TERBUKA,
    val subtotal: Long = 0,
    val itemDiscount: Long = 0,
    val orderDiscount: Long = 0,
    val serviceCharge: Long = 0,
    /** PBJT terpungut: titipan pajak daerah, bukan pendapatan */
    val pbjtAmount: Long = 0,
    val total: Long = 0,
    /** Omzet untuk PPh Final (total - PBJT) */
    val revenueForPph: Long = 0,
    val hppTotal: Double = 0.0,
    val note: String = "",
    val employeeId: Long? = null,
    val shiftId: Long? = null,
    val isDemo: Boolean = false,
    val createdAt: Long = now(),
    val paidAt: Long? = null,
    val voidReason: String? = null,
    val voidedAt: Long? = null,
    val voidedBy: Long? = null,
    val uuid: String = newUuid(),
)

@Entity(tableName = "sale_item", indices = [Index("saleId"), Index("menuItemId")])
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val menuItemId: Long,
    val variantId: Long? = null,
    /** Salinan nama & harga saat transaksi agar laporan lama tidak berubah saat menu diedit */
    val name: String,
    val variantName: String? = null,
    val categoryId: Long? = null,
    val qty: Int,
    /** Harga satuan termasuk topping */
    val unitPrice: Long,
    val discount: Long = 0,
    val lineTotal: Long,
    /** HPP satuan termasuk topping, dibekukan saat transaksi */
    val unitHpp: Double,
    val note: String = "",
    val station: Station = Station.DAPUR,
    val kitchenStatus: KitchenStatus = KitchenStatus.BARU,
    val kitchenUpdatedAt: Long? = null,
)

@Entity(tableName = "sale_item_modifier", indices = [Index("saleItemId")])
data class SaleItemModifierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleItemId: Long,
    val modifierId: Long,
    val name: String,
    val price: Long,
    val unitHpp: Double,
)

@Entity(tableName = "payment", indices = [Index("saleId")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val method: PayMethod,
    val amount: Long,
    val tendered: Long = amount,
    val change: Long = 0,
    val accountId: Long? = null,
    val reference: String = "",
    val createdAt: Long = now(),
)

// ---------- Keuangan ----------
@Entity(tableName = "cash_account")
data class CashAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CashAccountType,
    val openingBalance: Long = 0,
    val deletedAt: Long? = null,
)

@Entity(tableName = "cash_transaction", indices = [Index("accountId"), Index("createdAt"), Index("category")])
data class CashTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val direction: Direction,
    val amount: Long,
    /** PENJUALAN, PEMBELIAN, BIAYA:Listrik, BIAYA:Gas, TRANSFER, MODAL, ... */
    val category: String,
    val refType: String? = null,
    val refId: Long? = null,
    val note: String = "",
    val employeeId: Long? = null,
    val createdAt: Long = now(),
)

@Entity(tableName = "cash_shift", indices = [Index("employeeId")])
data class CashShiftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeId: Long?,
    val openedAt: Long = now(),
    val closedAt: Long? = null,
    val openingCash: Long = 0,
    val countedCash: Long? = null,
    val expectedCash: Long? = null,
)

// ---------- Meja, pelanggan, karyawan (dipakai fase 2-3, skema disiapkan sekarang) ----------
@Entity(tableName = "dining_table")
data class DiningTableEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val capacity: Int = 4,
    val area: String = "",
    val status: TableStatus = TableStatus.KOSONG,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val deletedAt: Long? = null,
)

@Entity(tableName = "reservation", indices = [Index("tableId")])
data class ReservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tableId: Long?,
    val name: String,
    val phone: String,
    val guests: Int,
    val reservedAt: Long,
    val status: String = "AKTIF",
)

@Entity(tableName = "customer", indices = [Index("phone")])
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val birthDate: String? = null,
    val memberTier: String? = null,
    val points: Long = 0,
    val depositBalance: Long = 0,
    val uuid: String = newUuid(),
    val createdAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "employee")
data class EmployeeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: Role,
    val pinHash: String = "",
    val pinSalt: String = "",
    val phone: String = "",
    val baseSalary: Long = 0,
    val commissionPct: Double = 0.0,
    val isActive: Boolean = true,
    val uuid: String = newUuid(),
)

@Entity(tableName = "attendance", indices = [Index("employeeId")])
data class AttendanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employeeId: Long,
    val clockIn: Long,
    val clockOut: Long? = null,
    val method: String = "PIN",
)

// ---------- Sistem ----------
@Entity(tableName = "app_notification", indices = [Index("createdAt")])
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val message: String,
    val targetRole: Role? = null,
    val refId: Long? = null,
    val createdAt: Long = now(),
    val readAt: Long? = null,
)

/** Log aktivitas: hanya ditambah, tidak pernah diubah/dihapus dari aplikasi. */
@Entity(tableName = "audit_log", indices = [Index("createdAt")])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val action: String,
    val entity: String,
    val entityId: Long? = null,
    val detail: String = "",
    val employeeId: Long? = null,
    val createdAt: Long = now(),
)

@Entity(tableName = "setting")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)
