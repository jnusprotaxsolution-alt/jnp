package com.jnuspro.kasir.domain

import kotlin.math.roundToLong

/** Status usaha terhadap PBJT makanan & minuman (pajak daerah). */
enum class PbjtStatus(val label: String) {
    BUKAN_OBJEK("Bukan objek PBJT"),
    DIKECUALIKAN("Objek PBJT, dikecualikan (di bawah batas Perda)"),
    WAJIB_PUNGUT("Wajib memungut PBJT"),
}

data class TaxConfig(
    val serviceChargePct: Double = 0.0,
    val pbjtStatus: PbjtStatus = PbjtStatus.BUKAN_OBJEK,
    val pbjtRatePct: Double = 10.0,
    /** true = harga menu sudah termasuk PBJT. */
    val pricesIncludeTax: Boolean = false,
)

data class CartLineAmount(val unitPrice: Long, val qty: Int, val discount: Long = 0) {
    val gross: Long get() = unitPrice * qty
    val net: Long get() = (gross - discount).coerceAtLeast(0)
}

data class Totals(
    val subtotal: Long,        // jumlah harga item setelah diskon item
    val itemDiscount: Long,
    val orderDiscount: Long,
    val serviceCharge: Long,
    val pbjt: Long,            // titipan pajak daerah, BUKAN pendapatan
    val total: Long,           // yang dibayar pembeli
) {
    /** Omzet untuk PPh Final UMKM: total dikurangi PBJT terpungut. */
    val revenueForPph: Long get() = total - pbjt
}

fun roundRupiah(v: Double): Long = v.roundToLong()

object Pricing {
    fun totals(lines: List<CartLineAmount>, orderDiscount: Long, cfg: TaxConfig): Totals {
        val itemDiscount = lines.sumOf { minOf(it.discount, it.gross) }
        val subtotal = lines.sumOf { it.net }
        val od = orderDiscount.coerceIn(0, subtotal)
        val base = subtotal - od
        val service = roundRupiah(base * cfg.serviceChargePct / 100.0)
        val collects = cfg.pbjtStatus == PbjtStatus.WAJIB_PUNGUT && cfg.pbjtRatePct > 0
        return if (!collects) {
            Totals(subtotal, itemDiscount, od, service, 0, base + service)
        } else if (cfg.pricesIncludeTax) {
            val gross = base + service
            val pbjt = roundRupiah(gross * cfg.pbjtRatePct / (100.0 + cfg.pbjtRatePct))
            Totals(subtotal, itemDiscount, od, service, pbjt, gross)
        } else {
            val pbjt = roundRupiah((base + service) * cfg.pbjtRatePct / 100.0)
            Totals(subtotal, itemDiscount, od, service, pbjt, base + service + pbjt)
        }
    }

    fun percentDiscount(amount: Long, pct: Double): Long = roundRupiah(amount * pct.coerceIn(0.0, 100.0) / 100.0)
}
