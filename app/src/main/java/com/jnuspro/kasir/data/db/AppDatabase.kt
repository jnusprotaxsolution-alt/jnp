package com.jnuspro.kasir.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class, MenuItemEntity::class, MenuVariantEntity::class, ModifierGroupEntity::class,
        ModifierEntity::class, MenuModifierGroupCrossRef::class, PackageComponentEntity::class, MenuPriceRuleEntity::class,
        IngredientEntity::class, RecipeEntity::class, RecipeLineEntity::class, StockMovementEntity::class,
        SupplierEntity::class, PurchaseEntity::class, PurchaseLineEntity::class, StockOpnameEntity::class,
        StockOpnameLineEntity::class, SaleEntity::class, SaleItemEntity::class, SaleItemModifierEntity::class,
        PaymentEntity::class, CashAccountEntity::class, CashTransactionEntity::class, CashShiftEntity::class,
        DiningTableEntity::class, ReservationEntity::class, CustomerEntity::class, EmployeeEntity::class,
        AttendanceEntity::class, NotificationEntity::class, AuditLogEntity::class, SettingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun menuDao(): MenuDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun saleDao(): SaleDao
    abstract fun financeDao(): FinanceDao
    abstract fun systemDao(): SystemDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "kasir.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Akun kas bawaan
                        db.execSQL("INSERT INTO cash_account(name, type, openingBalance) VALUES ('Laci kasir', 'LACI', 0)")
                        db.execSQL("INSERT INTO cash_account(name, type, openingBalance) VALUES ('Rekening bank', 'BANK', 0)")
                        db.execSQL("INSERT INTO cash_account(name, type, openingBalance) VALUES ('QRIS', 'QRIS', 0)")
                        db.execSQL("INSERT INTO cash_account(name, type, openingBalance) VALUES ('E-wallet', 'EWALLET', 0)")
                    }
                })
                .build()
    }
}
