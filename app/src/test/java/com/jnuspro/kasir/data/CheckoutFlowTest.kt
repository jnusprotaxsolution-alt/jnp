package com.jnuspro.kasir.data

import androidx.test.core.app.ApplicationProvider
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.KasirApp
import com.jnuspro.kasir.data.db.OrderType
import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.db.SaleStatus
import com.jnuspro.kasir.data.repo.CartEntry
import com.jnuspro.kasir.data.repo.CheckoutRequest
import com.jnuspro.kasir.data.repo.PaymentInput
import com.jnuspro.kasir.domain.PbjtStatus
import com.jnuspro.kasir.domain.TaxConfig
import com.jnuspro.kasir.util.DateRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Uji alur penuh: data contoh -> transaksi -> HPP beku, stok terpotong, kas bertambah -> batal mengembalikan semuanya. */
@RunWith(RobolectricTestRunner::class)
class CheckoutFlowTest {
    private lateinit var c: AppContainer

    @Before fun setUp() = runBlocking {
        c = ApplicationProvider.getApplicationContext<KasirApp>().container
        c.seeder().seed()
    }

    @Test fun checkoutDeductsStockFreezesHppAndVoidRestores() = runBlocking {
        val menus = c.catalog.menuItems.first()
        val nasgor = menus.first { it.name == "Nasi Goreng Spesial" }
        val kopi = menus.first { it.name == "Es Kopi Susu Gula Aren" }
        val large = c.catalog.variants.first().first { it.menuItemId == kopi.id && it.name == "Large" }
        val shot = c.catalog.modifiers.first().first { it.name == "Extra shot" }
        val berasBefore = c.catalog.ingredients.first().first { it.name == "Beras" }.stockQty
        val kopiBefore = c.catalog.ingredients.first().first { it.name == "Biji kopi" }.stockQty

        val cart = listOf(CartEntry(menu = nasgor, qty = 2), CartEntry(menu = kopi, variant = large, modifiers = listOf(shot)))
        val tax = TaxConfig(serviceChargePct = 0.0, pbjtStatus = PbjtStatus.WAJIB_PUNGUT, pbjtRatePct = 10.0)
        val id = c.sales.checkout(
            CheckoutRequest(cart, 0, OrderType.TAKEAWAY, "Budi", "", "", listOf(PaymentInput(PayMethod.TUNAI, 80_000, 80_000)), isDemo = true),
            tax, c.catalog.categories.first(),
        )
        val d = c.sales.detail(id)!!
        // 2 x 20.000 + (26.000 + 5.000) = 71.000; PBJT 10% = 7.100; total 78.100
        assertEquals(71_000, d.sale.subtotal)
        assertEquals(7_100, d.sale.pbjtAmount)
        assertEquals(78_100, d.sale.total)
        assertEquals(71_000, d.sale.revenueForPph)
        assertEquals(1_900, d.payments.single().change)
        // HPP: 2 x 8.000 + (10.300 + 3.600 extra shot) = 29.900
        assertEquals(29_900.0, d.sale.hppTotal, 1.0)

        val ingAfter = c.catalog.ingredients.first()
        assertEquals(berasBefore - 300.0, ingAfter.first { it.name == "Beras" }.stockQty, 0.01)
        assertEquals(kopiBefore - 36.0, ingAfter.first { it.name == "Biji kopi" }.stockQty, 0.01)

        val report = c.reports.build(DateRange.today().first, DateRange.today().second)
        assertEquals(1, report.summary.count)
        assertEquals(71_000.0 - 29_900.0, report.summary.grossProfit, 1.0)

        c.sales.void(id, "Salah input")
        assertEquals(SaleStatus.BATAL, c.sales.detail(id)!!.sale.status)
        assertEquals(berasBefore, c.catalog.ingredients.first().first { it.name == "Beras" }.stockQty, 0.01)
        assertEquals(0, c.reports.build(DateRange.today().first, DateRange.today().second).summary.count)
    }

    @Test fun purchaseUpdatesCostAndHppAutomatically() = runBlocking {
        val beras = c.catalog.ingredients.first().first { it.name == "Beras" }
        val nasgor = c.catalog.menuItems.first().first { it.name == "Nasi Goreng Spesial" }
        assertEquals(8_000.0, c.catalog.currentCosting().menuCost(nasgor.id, null), 1.0)
        // Harga beras naik: 10 kg Rp160.000 -> Rp16/gram -> beras 150 g = Rp2.400 (naik Rp400)
        c.catalog.purchase(beras.id, 10.0, 160_000, null, null)
        assertEquals(8_400.0, c.catalog.currentCosting().menuCost(nasgor.id, null), 1.0)
    }
}
