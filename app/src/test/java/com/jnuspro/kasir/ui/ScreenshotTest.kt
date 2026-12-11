package com.jnuspro.kasir.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.jnuspro.kasir.KasirApp
import com.jnuspro.kasir.data.db.OrderType
import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.repo.CartEntry
import com.jnuspro.kasir.data.repo.CheckoutRequest
import com.jnuspro.kasir.data.repo.PaymentInput
import com.jnuspro.kasir.domain.TaxConfig
import com.jnuspro.kasir.ui.theme.KasirTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Membuat screenshot layar utama ke app/build/screenshots untuk dokumentasi & review visual. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun shot(name: String) {
        settle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Room memuat data di thread latar; beri waktu nyata lalu jalankan antrean main looper Robolectric. */
    private fun waitText(t: String) {
        repeat(100) {
            if (rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(100)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            rule.waitForIdle()
        }
        println(rule.onRoot(useUnmergedTree = true).printToString(Int.MAX_VALUE))
        error("Teks tidak muncul: $t")
    }
    private fun click(t: String) { waitText(t); rule.onAllNodesWithText(t)[0].performClick(); rule.waitForIdle() }
    private fun settle() = repeat(10) { Thread.sleep(100); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle() }

    private fun seedWithSales() = runBlocking {
        val c = ApplicationProvider.getApplicationContext<KasirApp>().container
        c.seeder().seed()
        val menus = c.catalog.menuItems.first()
        val cats = c.catalog.categories.first()
        val v = c.catalog.variants.first()
        fun m(n: String) = menus.first { it.name == n }
        listOf(
            listOf(CartEntry(menu = m("Nasi Goreng Spesial"), qty = 2), CartEntry(menu = m("Es Teh Manis"), qty = 2)),
            listOf(CartEntry(menu = m("Es Kopi Susu Gula Aren"), variant = v.first { it.name == "Large" }), CartEntry(menu = m("Kentang Goreng"))),
            listOf(CartEntry(menu = m("Mie Ayam"), qty = 3), CartEntry(menu = m("Kopi Hitam"), qty = 1)),
        ).forEach { cart ->
            val total = c.sales.totals(cart, 0, TaxConfig()).total
            c.sales.checkout(CheckoutRequest(cart, 0, OrderType.DINE_IN, "", "", "", listOf(PaymentInput(PayMethod.QRIS, total)), true), TaxConfig(), cats)
        }
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletScreens() {
        seedWithSales()
        rule.setContent { KasirTheme { KasirRoot() } }
        waitText("Omzet hari ini"); waitText("1. Mie Ayam")
        shot("01-dashboard-tablet")
        click("Kasir")
        waitText("Cari menu…")
        click("Nasi Goreng Spesial"); click("Es Teh Manis"); click("Es Teh Manis")
        shot("02-kasir-tablet")
        click("Es Kopi Susu Gula Aren")
        waitText("Ukuran") // dialog varian & topping terbuka
        rule.onAllNodesWithText("Batal")[0].performClick()
        click("Resep & HPP Menu")
        shot("04-hpp-menu")
        click("Laporan")
        waitText("Laba rugi")
        shot("05-laporan")
        click("Bahan Baku & Stok")
        shot("06-bahan-baku")
    }

    @Test @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun phoneScreens() {
        seedWithSales()
        rule.setContent { KasirTheme { KasirRoot() } }
        waitText("1. Mie Ayam")
        shot("07-dashboard-hp")
    }
}
