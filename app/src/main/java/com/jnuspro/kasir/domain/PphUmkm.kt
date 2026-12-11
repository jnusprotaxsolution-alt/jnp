package com.jnuspro.kasir.domain

import kotlin.math.max
import kotlin.math.min

/** Jenis wajib pajak untuk fasilitas PPh Final UMKM (PP 20/2026). */
enum class TaxpayerType(val label: String, val hasFreeThreshold: Boolean, val eligibleFinal: Boolean) {
    ORANG_PRIBADI("Orang pribadi", true, true),
    PT_PERORANGAN("Perseroan Perorangan (1 orang)", false, true),
    KOPERASI("Koperasi", false, true),
    CV("CV", false, false),
    FIRMA("Firma", false, false),
    PT("PT", false, false),
}

data class PphConfig(
    val enabled: Boolean = true,
    val taxpayerType: TaxpayerType = TaxpayerType.ORANG_PRIBADI,
    val ratePct: Double = 0.5,
    val freeThreshold: Long = 500_000_000,
    val ceiling: Long = 4_800_000_000,
)

data class PphMonth(val revenue: Long, val taxableRevenue: Long, val tax: Long, val cumulativeAfter: Long)

/**
 * PPh Final UMKM, terpisah total dari PBJT. Dasar = omzet bruto (tanpa PBJT terpungut).
 * Untuk orang pribadi, bagian omzet kumulatif setahun s.d. Rp500 juta tidak dikenai pajak.
 * Angka tarif & batas dapat diubah di Pengaturan karena aturan pajak bisa berubah.
 */
object PphUmkm {
    fun month(cumulativeBefore: Long, monthRevenue: Long, cfg: PphConfig): PphMonth {
        val after = cumulativeBefore + monthRevenue
        if (!cfg.enabled || !cfg.taxpayerType.eligibleFinal) return PphMonth(monthRevenue, 0, 0, after)
        val taxable = if (cfg.taxpayerType.hasFreeThreshold) {
            val start = max(cumulativeBefore, cfg.freeThreshold)
            max(0L, after - start).let { min(it, monthRevenue) }
        } else monthRevenue
        return PphMonth(monthRevenue, taxable, roundRupiah(taxable * cfg.ratePct / 100.0), after)
    }

    /** Hitung setahun dari 12 omzet bulanan. */
    fun year(monthly: List<Long>, cfg: PphConfig): List<PphMonth> {
        var cum = 0L
        return monthly.map { m -> month(cum, m, cfg).also { cum = it.cumulativeAfter } }
    }

    enum class Alert { NONE, NEAR_THRESHOLD, OVER_THRESHOLD, OVER_CEILING }

    fun alert(cumulative: Long, cfg: PphConfig): Alert = when {
        cumulative > cfg.ceiling -> Alert.OVER_CEILING
        cumulative >= cfg.freeThreshold -> Alert.OVER_THRESHOLD
        cumulative >= cfg.freeThreshold * 8 / 10 -> Alert.NEAR_THRESHOLD
        else -> Alert.NONE
    }
}
