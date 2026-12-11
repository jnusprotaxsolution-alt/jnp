package com.jnuspro.kasir

import android.app.Application
import com.jnuspro.kasir.data.db.AppDatabase
import com.jnuspro.kasir.data.repo.CatalogRepository
import com.jnuspro.kasir.data.repo.DemoSeeder
import com.jnuspro.kasir.data.repo.FinanceRepository
import com.jnuspro.kasir.data.repo.ReportRepository
import com.jnuspro.kasir.data.repo.SaleRepository
import com.jnuspro.kasir.data.repo.SettingsRepository
import com.jnuspro.kasir.license.LicenseManager

/** Wadah dependensi sederhana (tanpa framework DI) agar APK kecil dan mudah dirawat. */
class AppContainer(app: Application) {
    val db = AppDatabase.build(app)
    val settings = SettingsRepository(db.systemDao())
    val catalog = CatalogRepository(db, settings)
    val sales = SaleRepository(db, catalog)
    val reports = ReportRepository(db, settings)
    val finance = FinanceRepository(db, settings)
    val license = LicenseManager(app)
    val branding = com.jnuspro.kasir.util.Branding(app)
    val printer = com.jnuspro.kasir.print.ThermalPrinter(app)
    val exporter = com.jnuspro.kasir.export.ExcelExporter(app, this)
    fun seeder() = DemoSeeder(catalog)
}

class KasirApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
