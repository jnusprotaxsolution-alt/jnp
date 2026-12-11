package com.jnuspro.kasir.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.SaleStatus
import com.jnuspro.kasir.util.DateRange
import com.jnuspro.kasir.util.ID_LOCALE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

data class ExportResult(val fileName: String, val location: String, val shareUri: Uri)

/** Ekspor laporan ke Excel (.xlsx): disimpan ke folder Download/KasirNusantara dan bisa dibagikan (WA, email, Drive). */
class ExcelExporter(private val ctx: Context, private val c: AppContainer) {

    suspend fun export(from: Long, to: Long, label: String = "Laporan"): ExportResult = withContext(Dispatchers.IO) {
        val wb = buildWorkbook(from, to)
        val day = SimpleDateFormat("yyyy-MM-dd", ID_LOCALE)
        val name = "$label ${day.format(Date(from))} sd ${day.format(Date(to))}.xlsx".replace(' ', '_')

        // Salinan untuk dibagikan
        val dir = File(ctx.cacheDir, "ekspor").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val tmp = File(dir, name)
        tmp.outputStream().use { wb.write(it) }
        val share = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", tmp)

        // Simpan ke folder Download agar terlihat di aplikasi File / Excel
        val location = if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, MIME)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/KasirNusantara")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            uri?.let { u -> ctx.contentResolver.openOutputStream(u)?.use { out -> tmp.inputStream().use { it.copyTo(out) } } }
            "Download/KasirNusantara/$name"
        } else {
            val out = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name)
            tmp.copyTo(out, overwrite = true)
            out.path
        }
        ExportResult(name, location, share)
    }

    fun shareIntent(r: ExportResult): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
            type = MIME
            putExtra(Intent.EXTRA_STREAM, r.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, r.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Bagikan laporan Excel",
    )

    /**
     * Ekspor mingguan otomatis: dipanggil saat aplikasi dibuka. Bila minggu lalu (Senin–Minggu) belum diekspor,
     * file dibuat ke Download/KasirNusantara. Tanpa internet, tanpa layanan latar belakang.
     */
    suspend fun weeklyIfDue(): ExportResult? {
        val s = c.settings
        if (s.getRaw(KEY_WEEKLY)?.toBooleanStrictOrNull() == false) return null
        val (from, to) = lastWeek()
        if ((s.getRaw(KEY_LAST_WEEK)?.toLongOrNull() ?: 0L) >= from) return null
        if (c.db.saleDao().salesBetween(from, to).isEmpty()) { s.putRaw(KEY_LAST_WEEK, from.toString()); return null }
        val r = export(from, to, "Laporan_Mingguan")
        s.putRaw(KEY_LAST_WEEK, from.toString())
        s.putRaw(KEY_LAST_FILE, r.location)
        return r
    }

    private suspend fun buildWorkbook(from: Long, to: Long): XlsxWriter {
        val saleDao = c.db.saleDao()
        val report = c.reports.build(from, to)
        val sales = saleDao.salesBetween(from, to)
        val items = saleDao.itemsBetween(from, to)
        val pays = saleDao.paymentsBetween(from, to).groupBy { it.saleId }
        val accounts = c.db.financeDao().getAccounts().associateBy { it.id }
        val expenses = c.db.financeDao().expensesBetween(from, to)
        val ingredients = c.db.inventoryDao().getIngredients().sortedBy { it.name }
        val settings = c.settings.current()
        val numbers = sales.associate { it.id to it.number }
        val dateOf = sales.associate { it.id to it.createdAt }
        val fmt = SimpleDateFormat("dd MMM yyyy", ID_LOCALE)
        val sm = report.summary

        val wb = XlsxWriter()
        wb.sheet("Ringkasan", listOf(38, 20), buildList {
            add(listOf(Bold(settings.businessName), null))
            add(listOf("Periode", fmt.format(Date(from)) + " s/d " + fmt.format(Date(to))))
            add(listOf("Dibuat", DateCell(System.currentTimeMillis())))
            add(emptyList())
            add(listOf(Bold("PENJUALAN"), null))
            add(listOf("Jumlah transaksi lunas", sm.count))
            add(listOf("Penjualan kotor (dibayar pembeli)", sm.grossTotal))
            add(listOf("Diskon", sm.discount))
            add(listOf("Service charge", sm.serviceCharge))
            add(listOf("PBJT terpungut (titipan pajak daerah)", sm.pbjt))
            add(listOf(Bold("Omzet bersih (dasar PPh Final)"), Bold(sm.netSales)))
            add(listOf("HPP (resep)", Math.round(sm.hpp)))
            add(listOf(Bold("Laba kotor"), Bold(Math.round(sm.grossProfit))))
            add(listOf("Food cost %", Math.round(sm.foodCostPct * 10) / 10.0))
            add(listOf("Pembelian bahan", report.purchases))
            add(emptyList())
            add(listOf(Bold("PENGELUARAN OPERASIONAL"), null))
            report.expenses.sortedByDescending { it.second }.forEach { add(listOf(it.first, it.second)) }
            add(listOf(Bold("Total pengeluaran"), Bold(report.totalExpense)))
            add(emptyList())
            add(listOf(Bold("LABA BERSIH"), Bold(Math.round(report.netProfit))))
            add(emptyList())
            add(listOf(Bold("METODE PEMBAYARAN"), null))
            report.payments.forEach { add(listOf("${it.method.label} (${it.count} trx)", it.amount)) }
        }, freezeRow = 0)

        wb.sheet("Penjualan", listOf(18, 17, 16, 18, 11, 12, 10, 10, 10, 12, 12, 12, 20, 24), buildList {
            add(listOf("No. nota", "Tanggal", "Jenis", "Pelanggan", "Status", "Subtotal", "Diskon", "Service", "PBJT", "Total", "HPP", "Laba kotor", "Pembayaran", "Alasan batal"))
            sales.forEach { s ->
                val voided = s.status == SaleStatus.BATAL
                add(listOf(
                    s.number, DateCell(s.createdAt), s.orderType.label, s.customerName,
                    if (voided) "BATAL" else if (s.isDemo) "DEMO" else s.status.name,
                    s.subtotal, s.itemDiscount + s.orderDiscount, s.serviceCharge, s.pbjtAmount, s.total,
                    Math.round(s.hppTotal), if (voided) 0 else Math.round(s.revenueForPph - s.hppTotal),
                    pays[s.id].orEmpty().joinToString(", ") { it.method.label }, s.voidReason ?: "",
                ))
            }
            val ok = sales.filter { it.status == SaleStatus.LUNAS }
            add(listOf(Bold("TOTAL LUNAS"), null, null, null, null, Bold(ok.sumOf { it.subtotal }), Bold(ok.sumOf { it.itemDiscount + it.orderDiscount }),
                Bold(ok.sumOf { it.serviceCharge }), Bold(ok.sumOf { it.pbjtAmount }), Bold(ok.sumOf { it.total }), Bold(Math.round(ok.sumOf { it.hppTotal })),
                Bold(Math.round(ok.sumOf { it.revenueForPph - it.hppTotal }))))
        })

        val okIds = sales.filter { it.status == SaleStatus.LUNAS }.map { it.id }.toSet()
        wb.sheet("Item terjual", listOf(18, 17, 26, 12, 6, 12, 10, 12, 12, 12), buildList {
            add(listOf("No. nota", "Tanggal", "Menu", "Varian", "Qty", "Harga", "Diskon", "Total", "HPP/porsi", "HPP total"))
            items.filter { it.saleId in okIds }.forEach { i ->
                add(listOf(numbers[i.saleId], dateOf[i.saleId]?.let { DateCell(it) }, i.name, i.variantName ?: "", i.qty, i.unitPrice, i.discount,
                    i.lineTotal, Math.round(i.unitHpp), Math.round(i.unitHpp * i.qty)))
            }
        })

        wb.sheet("Performa menu", listOf(30, 8, 14, 14, 14, 12), buildList {
            add(listOf("Menu", "Terjual", "Penjualan", "HPP", "Laba kotor", "Food cost %"))
            report.menus.sortedByDescending { it.row.revenue }.forEach { m ->
                add(listOf(m.label, m.row.qty, m.row.revenue, Math.round(m.row.hpp), Math.round(m.profit),
                    if (m.row.revenue > 0) Math.round(m.row.hpp / m.row.revenue * 1000) / 10.0 else 0))
            }
        })

        wb.sheet("Pengeluaran", listOf(17, 18, 30, 14, 18), buildList {
            add(listOf("Tanggal", "Kategori", "Keterangan", "Jumlah", "Dibayar dari"))
            expenses.forEach { e ->
                val sign = if (e.direction.name == "KELUAR") 1 else -1
                add(listOf(DateCell(e.createdAt), e.category.removePrefix("BIAYA:"), e.note, e.amount * sign, accounts[e.accountId]?.name ?: ""))
            }
            add(listOf(Bold("TOTAL"), null, null, Bold(report.totalExpense), null))
        })

        wb.sheet("Stok bahan", listOf(26, 12, 10, 12, 14, 14), buildList {
            add(listOf("Bahan", "Stok", "Satuan", "Stok minimum", "Harga/satuan", "Nilai stok"))
            ingredients.forEach { g ->
                val cost = if (g.avgCost > 0) g.avgCost else g.lastCost
                add(listOf(g.name, g.stockQty, g.baseUnit, g.minStock, cost, Math.round(g.stockQty * cost)))
            }
            add(listOf(Bold("TOTAL NILAI STOK"), null, null, null, null, Bold(Math.round(ingredients.sumOf { it.stockQty * (if (it.avgCost > 0) it.avgCost else it.lastCost) }))))
        })
        return wb
    }

    companion object {
        const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        const val KEY_WEEKLY = "weeklyExcel"
        const val KEY_LAST_WEEK = "weeklyExcelLastFrom"
        const val KEY_LAST_FILE = "weeklyExcelLastFile"

        /** Senin 00:00 s/d Minggu 23:59 minggu lalu. */
        fun lastWeek(now: Long = System.currentTimeMillis()): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply {
                timeInMillis = DateRange.startOfDay(now)
                firstDayOfWeek = Calendar.MONDAY
                while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) add(Calendar.DAY_OF_MONTH, -1)
            }
            val thisMonday = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, -7)
            return cal.timeInMillis to thisMonday - 1
        }
    }
}
