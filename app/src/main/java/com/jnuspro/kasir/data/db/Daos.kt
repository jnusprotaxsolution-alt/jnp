package com.jnuspro.kasir.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MenuDao {
    @Query("SELECT * FROM category WHERE deletedAt IS NULL ORDER BY sortOrder, name")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM menu_item WHERE deletedAt IS NULL ORDER BY name")
    fun observeMenuItems(): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_item WHERE deletedAt IS NULL")
    suspend fun getMenuItems(): List<MenuItemEntity>

    @Query("SELECT * FROM menu_variant WHERE deletedAt IS NULL ORDER BY sortOrder, price")
    fun observeVariants(): Flow<List<MenuVariantEntity>>

    @Query("SELECT * FROM menu_variant WHERE deletedAt IS NULL")
    suspend fun getVariants(): List<MenuVariantEntity>

    @Query("SELECT * FROM modifier_group WHERE deletedAt IS NULL ORDER BY name")
    fun observeModifierGroups(): Flow<List<ModifierGroupEntity>>

    @Query("SELECT * FROM modifier WHERE deletedAt IS NULL ORDER BY name")
    fun observeModifiers(): Flow<List<ModifierEntity>>

    @Query("SELECT * FROM modifier WHERE deletedAt IS NULL")
    suspend fun getModifiers(): List<ModifierEntity>

    @Query("SELECT * FROM menu_modifier_group")
    fun observeMenuModifierRefs(): Flow<List<MenuModifierGroupCrossRef>>

    @Query("SELECT * FROM package_component")
    fun observePackageComponents(): Flow<List<PackageComponentEntity>>

    @Query("SELECT * FROM package_component")
    suspend fun getPackageComponents(): List<PackageComponentEntity>

    @Upsert suspend fun upsertCategory(c: CategoryEntity): Long
    @Upsert suspend fun upsertMenuItem(m: MenuItemEntity): Long
    @Upsert suspend fun upsertVariant(v: MenuVariantEntity): Long
    @Upsert suspend fun upsertModifierGroup(g: ModifierGroupEntity): Long
    @Upsert suspend fun upsertModifier(m: ModifierEntity): Long
    @Upsert suspend fun upsertMenuModifierRef(r: MenuModifierGroupCrossRef)

    @Query("DELETE FROM menu_modifier_group WHERE menuItemId = :menuId")
    suspend fun clearMenuModifierRefs(menuId: Long)

    @Query("UPDATE menu_variant SET deletedAt = :at WHERE menuItemId = :menuId AND id NOT IN (:keep)")
    suspend fun softDeleteVariantsExcept(menuId: Long, keep: List<Long>, at: Long = now())

    @Query("SELECT COUNT(*) FROM menu_item WHERE deletedAt IS NULL")
    suspend fun countMenuItems(): Int
}

@Dao
interface InventoryDao {
    @Query("SELECT * FROM ingredient WHERE deletedAt IS NULL ORDER BY name")
    fun observeIngredients(): Flow<List<IngredientEntity>>

    @Query("SELECT * FROM ingredient WHERE deletedAt IS NULL")
    suspend fun getIngredients(): List<IngredientEntity>

    @Query("SELECT * FROM ingredient WHERE id = :id")
    suspend fun getIngredient(id: Long): IngredientEntity?

    @Upsert suspend fun upsertIngredient(i: IngredientEntity): Long

    @Query("UPDATE ingredient SET stockQty = stockQty + :delta, updatedAt = :at WHERE id = :id")
    suspend fun addStock(id: Long, delta: Double, at: Long = now())

    @Query("UPDATE ingredient SET lastCost = :lastCost, avgCost = :avgCost, updatedAt = :at WHERE id = :id")
    suspend fun updateCosts(id: Long, lastCost: Double, avgCost: Double, at: Long = now())

    @Query("SELECT * FROM recipe WHERE deletedAt IS NULL ORDER BY name")
    fun observeRecipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipe WHERE deletedAt IS NULL")
    suspend fun getRecipes(): List<RecipeEntity>

    @Query("SELECT * FROM recipe_line")
    fun observeRecipeLines(): Flow<List<RecipeLineEntity>>

    @Query("SELECT * FROM recipe_line")
    suspend fun getRecipeLines(): List<RecipeLineEntity>

    @Upsert suspend fun upsertRecipe(r: RecipeEntity): Long
    @Insert suspend fun insertRecipeLines(lines: List<RecipeLineEntity>)

    @Query("DELETE FROM recipe_line WHERE recipeId = :recipeId")
    suspend fun clearRecipeLines(recipeId: Long)

    @Insert suspend fun insertMovement(m: StockMovementEntity): Long

    @Query("SELECT * FROM stock_movement WHERE refType = :refType AND refId = :refId")
    suspend fun movementsFor(refType: String, refId: Long): List<StockMovementEntity>

    @Query("""SELECT ingredientId, type, SUM(qty) AS qty, SUM(qty * costPerBase) AS value
              FROM stock_movement WHERE createdAt BETWEEN :from AND :to GROUP BY ingredientId, type""")
    suspend fun movementSummary(from: Long, to: Long): List<MovementSummaryRow>

    @Query("SELECT * FROM supplier WHERE deletedAt IS NULL ORDER BY name")
    fun observeSuppliers(): Flow<List<SupplierEntity>>
    @Upsert suspend fun upsertSupplier(s: SupplierEntity): Long

    @Insert suspend fun insertPurchase(p: PurchaseEntity): Long
    @Insert suspend fun insertPurchaseLine(l: PurchaseLineEntity): Long

    @Query("SELECT COUNT(*) FROM purchase WHERE number LIKE :prefix || '%'")
    suspend fun countPurchasesWithPrefix(prefix: String): Int

    @Query("SELECT COALESCE(SUM(total), 0) FROM purchase WHERE date BETWEEN :from AND :to")
    suspend fun purchaseTotal(from: Long, to: Long): Long

    @Insert suspend fun insertOpname(o: StockOpnameEntity): Long
    @Insert suspend fun insertOpnameLine(l: StockOpnameLineEntity): Long
}

data class MovementSummaryRow(val ingredientId: Long, val type: StockMoveType, val qty: Double, val value: Double)

@Dao
interface SaleDao {
    @Insert suspend fun insertSale(s: SaleEntity): Long
    @Insert suspend fun insertItem(i: SaleItemEntity): Long
    @Insert suspend fun insertModifier(m: SaleItemModifierEntity): Long
    @Insert suspend fun insertPayment(p: PaymentEntity): Long

    @Query("UPDATE sale SET status = 'BATAL', voidReason = :reason, voidedAt = :at, voidedBy = :by WHERE id = :id AND status != 'BATAL'")
    suspend fun voidSale(id: Long, reason: String, by: Long?, at: Long = now()): Int

    @Query("UPDATE sale SET hppTotal = :hpp WHERE id = :id")
    suspend fun setHpp(id: Long, hpp: Double)

    @Query("SELECT COUNT(*) FROM sale WHERE number LIKE :prefix || '%'")
    suspend fun countWithPrefix(prefix: String): Int

    @Query("SELECT COUNT(*) FROM sale WHERE isDemo = 1")
    suspend fun countDemoSales(): Int

    @Query("SELECT * FROM sale WHERE createdAt BETWEEN :from AND :to ORDER BY createdAt DESC")
    fun observeSales(from: Long, to: Long): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sale WHERE createdAt BETWEEN :from AND :to ORDER BY createdAt")
    suspend fun salesBetween(from: Long, to: Long): List<SaleEntity>

    @Query("SELECT * FROM sale_item WHERE saleId IN (SELECT id FROM sale WHERE createdAt BETWEEN :from AND :to) ORDER BY saleId, id")
    suspend fun itemsBetween(from: Long, to: Long): List<SaleItemEntity>

    @Query("SELECT * FROM payment WHERE saleId IN (SELECT id FROM sale WHERE createdAt BETWEEN :from AND :to)")
    suspend fun paymentsBetween(from: Long, to: Long): List<PaymentEntity>

    @Query("SELECT * FROM sale WHERE status = 'LUNAS' AND paidAt BETWEEN :from AND :to")
    suspend fun paidSales(from: Long, to: Long): List<SaleEntity>

    @Query("SELECT * FROM sale WHERE id = :id")
    suspend fun getSale(id: Long): SaleEntity?

    @Query("SELECT * FROM sale_item WHERE saleId = :saleId")
    suspend fun itemsOf(saleId: Long): List<SaleItemEntity>

    @Query("SELECT * FROM sale_item_modifier WHERE saleItemId IN (:itemIds)")
    suspend fun modifiersOf(itemIds: List<Long>): List<SaleItemModifierEntity>

    @Query("SELECT * FROM payment WHERE saleId = :saleId")
    suspend fun paymentsOf(saleId: Long): List<PaymentEntity>

    @Query("""SELECT p.method AS method, COUNT(*) AS count, SUM(p.amount) AS amount FROM payment p
              JOIN sale s ON s.id = p.saleId WHERE s.status = 'LUNAS' AND s.paidAt BETWEEN :from AND :to GROUP BY p.method""")
    suspend fun paymentBreakdown(from: Long, to: Long): List<PaymentRow>

    @Query("""SELECT si.menuItemId AS menuItemId, si.name AS name, si.variantName AS variantName, si.categoryId AS categoryId,
                     SUM(si.qty) AS qty, SUM(si.lineTotal) AS revenue, SUM(si.unitHpp * si.qty) AS hpp
              FROM sale_item si JOIN sale s ON s.id = si.saleId
              WHERE s.status = 'LUNAS' AND s.paidAt BETWEEN :from AND :to
              GROUP BY si.menuItemId, si.name, si.variantName""")
    suspend fun menuPerformance(from: Long, to: Long): List<MenuPerfRow>

    /** Observasi perubahan apa pun pada penjualan (untuk refresh dashboard). */
    @Query("SELECT COUNT(*) + COALESCE(SUM(CASE WHEN status = 'BATAL' THEN 1 ELSE 0 END), 0) * 100000 FROM sale")
    fun observeSaleChanges(): Flow<Long>
}

data class PaymentRow(val method: PayMethod, val count: Int, val amount: Long)
data class MenuPerfRow(
    val menuItemId: Long, val name: String, val variantName: String?, val categoryId: Long?,
    val qty: Int, val revenue: Long, val hpp: Double,
)

@Dao
interface FinanceDao {
    @Query("SELECT * FROM cash_account WHERE deletedAt IS NULL ORDER BY id")
    fun observeAccounts(): Flow<List<CashAccountEntity>>

    @Query("SELECT * FROM cash_account WHERE deletedAt IS NULL ORDER BY id")
    suspend fun getAccounts(): List<CashAccountEntity>

    @Insert suspend fun insertAccount(a: CashAccountEntity): Long
    @Insert suspend fun insertTransaction(t: CashTransactionEntity): Long

    @Query("SELECT * FROM cash_transaction WHERE refType = :refType AND refId = :refId")
    suspend fun transactionsFor(refType: String, refId: Long): List<CashTransactionEntity>

    @Query("SELECT * FROM cash_transaction WHERE category LIKE 'BIAYA:%' AND createdAt BETWEEN :from AND :to ORDER BY createdAt DESC")
    fun observeExpenses(from: Long, to: Long): Flow<List<CashTransactionEntity>>

    @Query("SELECT * FROM cash_transaction WHERE category LIKE 'BIAYA:%' AND createdAt BETWEEN :from AND :to ORDER BY createdAt")
    suspend fun expensesBetween(from: Long, to: Long): List<CashTransactionEntity>

    @Query("""SELECT category, SUM(CASE WHEN direction = 'KELUAR' THEN amount ELSE -amount END) AS amount
              FROM cash_transaction WHERE category LIKE 'BIAYA:%' AND createdAt BETWEEN :from AND :to GROUP BY category""")
    suspend fun expenseByCategory(from: Long, to: Long): List<CategoryAmountRow>

    @Query("""SELECT accountId, SUM(CASE WHEN direction = 'MASUK' THEN amount ELSE -amount END) AS amount
              FROM cash_transaction GROUP BY accountId""")
    fun observeBalances(): Flow<List<AccountBalanceRow>>

    @Query("""SELECT accountId, direction, SUM(amount) AS amount FROM cash_transaction
              WHERE createdAt BETWEEN :from AND :to GROUP BY accountId, direction""")
    suspend fun cashFlow(from: Long, to: Long): List<CashFlowRow>
}

data class CategoryAmountRow(val category: String, val amount: Long)
data class AccountBalanceRow(val accountId: Long, val amount: Long)
data class CashFlowRow(val accountId: Long, val direction: Direction, val amount: Long)

@Dao
interface SystemDao {
    @Query("SELECT * FROM setting")
    fun observeSettings(): Flow<List<SettingEntity>>

    @Query("SELECT * FROM setting")
    suspend fun getSettings(): List<SettingEntity>

    @Upsert suspend fun putSetting(s: SettingEntity)

    @Insert suspend fun insertAudit(a: AuditLogEntity): Long

    @Query("SELECT * FROM audit_log ORDER BY createdAt DESC LIMIT :limit")
    fun observeAudit(limit: Int = 200): Flow<List<AuditLogEntity>>

    @Insert suspend fun insertNotification(n: NotificationEntity): Long

    @Query("SELECT * FROM app_notification ORDER BY createdAt DESC LIMIT 100")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("UPDATE app_notification SET readAt = :at WHERE readAt IS NULL")
    suspend fun markAllRead(at: Long = now())

    @Query("SELECT COUNT(*) FROM app_notification WHERE type = :type AND refId = :refId AND readAt IS NULL")
    suspend fun countUnread(type: String, refId: Long): Int
}
