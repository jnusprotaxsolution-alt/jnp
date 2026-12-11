package com.jnuspro.kasir.util

import com.jnuspro.kasir.data.db.PayMethod
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.data.repo.SaleDetail

/** Nota teks untuk printer thermal 58 mm (32 kolom) atau dibagikan lewat WhatsApp. */
object Receipt {
    /** Perintah ESC/POS siap kirim ke printer thermal: logo (opsional), nama usaha tebal, isi nota, potong kertas. */
    fun escPos(d: SaleDetail, s: AppSettings, licensedTo: String?, logo: android.graphics.Bitmap?): ByteArray =
        escPosText(build(d, s, licensedTo, s.receiptWidth), licensedTo ?: s.businessName, s, logo)

    fun escPosText(text: String, title: String, s: AppSettings, logo: android.graphics.Bitmap?): ByteArray {
        val p = com.jnuspro.kasir.print.EscPos(s.printerDots).init()
        if (logo != null && s.printLogo) p.align(true).image(logo, s.printerDots / 2).align(false)
        text.trimEnd('\n').lines().forEach { l ->
            val t = l.trim()
            when {
                t == title.take(s.receiptWidth).trim() -> p.bold(true).doubleHeight(true).text(l + "\n").doubleHeight(false).bold(false)
                l.startsWith("TOTAL") -> p.bold(true).text(l + "\n").bold(false)
                else -> p.text(l + "\n")
            }
        }
        return p.feed(4).cut().bytes()
    }

    /** Struk uji untuk mengecek printer dari Pengaturan. */
    fun testPage(s: AppSettings): String {
        val w = s.receiptWidth
        fun c(t: String) = t.padStart((w + t.length) / 2)
        return listOf(c(s.businessName), c("TES PRINTER"), "-".repeat(w), "Kertas ${s.paperMm} mm, $w kolom",
            "1234567890".repeat(w / 10 + 1).take(w), "Kiri" + "Kanan".padStart(w - 4), "-".repeat(w),
            c("Printer siap dipakai"), "").joinToString("\n")
    }

    fun build(d: SaleDetail, s: AppSettings, licensedTo: String?, width: Int = 32): String {
        val sb = StringBuilder()
        fun center(t: String) = sb.append(t.take(width).padStart((width + t.take(width).length) / 2)).append('\n')
        fun line() = sb.append("-".repeat(width)).append('\n')
        fun lr(l: String, r: String) {
            val space = width - r.length
            sb.append(l.take(space - 1).padEnd(space)).append(r).append('\n')
        }
        if (d.sale.isDemo) center("*** DEMO - BELUM AKTIF ***")
        center(licensedTo ?: s.businessName)
        if (s.address.isNotBlank()) center(s.address)
        if (s.phone.isNotBlank()) center(s.phone)
        line()
        sb.append(d.sale.number).append('\n')
        sb.append(formatDateTime(d.sale.createdAt)).append('\n')
        sb.append(d.sale.orderType.label)
        if (d.sale.customerName.isNotBlank()) sb.append(" - ").append(d.sale.customerName)
        sb.append('\n')
        line()
        d.items.forEach { i ->
            sb.append(i.name + (i.variantName?.let { " ($it)" } ?: "")).append('\n')
            d.modifiers[i.id].orEmpty().forEach { m -> sb.append("  + ${m.name}").append('\n') }
            if (i.note.isNotBlank()) sb.append("  * ${i.note}").append('\n')
            lr("  ${i.qty} x ${rupiah(i.unitPrice).removePrefix("Rp")}", rupiah(i.lineTotal + i.discount).removePrefix("Rp"))
            if (i.discount > 0) lr("  Diskon", "-" + rupiah(i.discount).removePrefix("Rp"))
        }
        line()
        lr("Subtotal", rupiah(d.sale.subtotal))
        if (d.sale.orderDiscount > 0) lr("Diskon", "-" + rupiah(d.sale.orderDiscount))
        if (d.sale.serviceCharge > 0) lr("Service", rupiah(d.sale.serviceCharge))
        if (d.sale.pbjtAmount > 0) lr("PBJT", rupiah(d.sale.pbjtAmount))
        lr("TOTAL", rupiah(d.sale.total))
        d.payments.forEach { p ->
            lr(p.method.label, rupiah(if (p.method == PayMethod.TUNAI) p.tendered else p.amount))
            if (p.change > 0) lr("Kembali", rupiah(p.change))
        }
        line()
        if (d.sale.status.name == "BATAL") {
            center("*** DIBATALKAN ***")
            d.sale.voidReason?.let { sb.append("Alasan: ").append(it).append('\n') }
        }
        if (s.receiptFooter.isNotBlank()) center(s.receiptFooter)
        if (d.sale.isDemo) center("Versi demo Kasir Nusantara")
        return sb.toString()
    }
}
