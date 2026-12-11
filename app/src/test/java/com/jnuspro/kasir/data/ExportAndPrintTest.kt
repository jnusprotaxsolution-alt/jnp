package com.jnuspro.kasir.data

import androidx.test.core.app.ApplicationProvider
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.KasirApp
import com.jnuspro.kasir.data.db.OrderType
import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.repo.CartEntry
import com.jnuspro.kasir.data.repo.CheckoutRequest
import com.jnuspro.kasir.data.repo.PaymentInput
import com.jnuspro.kasir.domain.TaxConfig
import com.jnuspro.kasir.export.ExcelExporter
import com.jnuspro.kasir.export.XlsxWriter
import com.jnuspro.kasir.print.EscPos
import com.jnuspro.kasir.util.DateRange
import com.jnuspro.kasir.util.Receipt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.Calendar
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class ExportAndPrintTest {
    private lateinit var c: AppContainer

    @Before fun setUp() = runBlocking {
        c = ApplicationProvider.getApplicationContext<KasirApp>().container
        c.seeder().seed()
        val menus = c.catalog.menuItems.first()
        val nasgor = menus.first { it.name == "Nasi Goreng Spesial" }
        c.sales.checkout(
            CheckoutRequest(listOf(CartEntry(menu = nasgor, qty = 2)), 0, OrderType.TAKEAWAY, "Sari & <Budi>", "", "",
                listOf(PaymentInput(PayMethod.QRIS, 40_000, 40_000)), isDemo = false),
            TaxConfig(), c.catalog.categories.first(),
        )
        c.finance.addCategory("Internet")
        c.finance.addExpense(c.finance.accounts.first().first().id, "Internet", 150_000, "Wifi bulanan")
    }

    @Test fun excelExportContainsAllSheetsAndData() = runBlocking {
        val (from, to) = DateRange.today()
        val r = c.exporter.export(from, to, "Laporan")
        val f = File(ApplicationProvider.getApplicationContext<KasirApp>().cacheDir, "ekspor/" + r.fileName)
        assertTrue(f.exists())
        f.copyTo(File("build/contoh-laporan.xlsx"), overwrite = true)
        ZipFile(f).use { z ->
            val wb = z.getInputStream(z.getEntry("xl/workbook.xml")).reader().readText()
            listOf("Ringkasan", "Penjualan", "Item terjual", "Performa menu", "Pengeluaran", "Stok bahan").forEach { assertTrue(it, wb.contains("name=\"$it\"")) }
            val sales = z.getInputStream(z.getEntry("xl/worksheets/sheet2.xml")).reader().readText()
            assertTrue(sales.contains("Sari &amp; &lt;Budi&gt;"))
            assertTrue(sales.contains("<v>40000</v>"))
            val exp = z.getInputStream(z.getEntry("xl/worksheets/sheet5.xml")).reader().readText()
            assertTrue(exp.contains("Internet") && exp.contains("<v>150000</v>"))
        }
        // kategori kustom tersimpan
        assertTrue(c.finance.categories.first().contains("Internet"))
    }

    @Test fun lastWeekIsMondayToSunday() {
        val (from, to) = ExcelExporter.lastWeek()
        val a = Calendar.getInstance().apply { timeInMillis = from }
        val b = Calendar.getInstance().apply { timeInMillis = to }
        assertEquals(Calendar.MONDAY, a.get(Calendar.DAY_OF_WEEK))
        assertEquals(Calendar.SUNDAY, b.get(Calendar.DAY_OF_WEEK))
        assertEquals((7 * 86_400_000L - 1).toDouble(), (to - from).toDouble(), 3_600_000.0 * 2)
    }

    @Test fun escPosReceiptStartsWithInitAndEndsWithCut() = runBlocking {
        val id = c.db.saleDao().salesBetween(0, Long.MAX_VALUE).last().id
        val d = c.sales.detail(id)!!
        val s = c.settings.current().copy(paperMm = 80)
        val bytes = Receipt.escPos(d, s, null, null)
        assertEquals(0x1B, bytes[0].toInt()); assertEquals(0x40, bytes[1].toInt())
        assertEquals(listOf(0x1D, 0x56, 0x42, 0x00), bytes.takeLast(4).map { it.toInt() })
        val text = String(bytes, Charsets.US_ASCII)
        assertTrue(text.contains("Nasi Goreng Spesial"))
        // 80 mm = 48 kolom
        assertTrue(text.lines().any { it.trim('\u0000') == "-".repeat(48) })
        assertEquals("Kopi Susu - 2x Rp", EscPos.ascii("Kopi Susu · 2× Rp"))
        assertEquals("Cafe", EscPos.ascii("Café"))
    }

    @Test fun xlsxColumnNames() {
        assertEquals("A", XlsxWriter.colName(0)); assertEquals("Z", XlsxWriter.colName(25)); assertEquals("AA", XlsxWriter.colName(26))
    }
}
