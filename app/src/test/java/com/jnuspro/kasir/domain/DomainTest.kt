package com.jnuspro.kasir.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HppCalculatorTest {
    // Contoh dari spesifikasi: Nasi Goreng Spesial, HPP Rp8.000
    private val beras = 1L; private val telur = 2L; private val ayam = 3L
    private val bumbu = 4L; private val minyak = 5L; private val kemasan = 6L
    private val cost = mapOf(
        beras to 13.3333333, telur to 2000.0, ayam to 40.0,
        bumbu to 1000.0, minyak to 25.0, kemasan to 500.0,
    )
    private val nasgor = RecipeData(
        10, 1.0, listOf(
            RecipeLineData(beras, null, 150.0), RecipeLineData(telur, null, 1.0),
            RecipeLineData(ayam, null, 50.0), RecipeLineData(bumbu, null, 1.0),
            RecipeLineData(minyak, null, 20.0), RecipeLineData(kemasan, null, 1.0),
        )
    )

    @Test fun nasiGorengSpesialHpp8000() {
        val calc = HppCalculator(mapOf(10L to nasgor), cost)
        assertEquals(8000.0, calc.unitCost(10), 0.5)
        assertEquals(40.0, HppCalculator.foodCostPct(calc.unitCost(10), 20_000), 0.01)
    }

    @Test fun esKopiSusuMediumDanLarge() {
        val kopi = 1L; val susu = 2L; val aren = 3L; val es = 4L; val cup = 5L; val cupL = 6L
        val c = mapOf(kopi to 200.0, susu to 20.0, aren to 40.0, es to 2.0, cup to 1200.0, cupL to 1500.0)
        val m = RecipeData(1, 1.0, listOf(
            RecipeLineData(kopi, null, 18.0), RecipeLineData(susu, null, 120.0),
            RecipeLineData(aren, null, 20.0), RecipeLineData(es, null, 150.0), RecipeLineData(cup, null, 1.0)))
        val l = RecipeData(2, 1.0, listOf(
            RecipeLineData(kopi, null, 18.0), RecipeLineData(susu, null, 180.0),
            RecipeLineData(aren, null, 30.0), RecipeLineData(es, null, 200.0), RecipeLineData(cupL, null, 1.0)))
        val calc = HppCalculator(mapOf(1L to m, 2L to l), c)
        assertEquals(8300.0, calc.unitCost(1), 0.01)
        assertEquals(10300.0, calc.unitCost(2), 0.01)
    }

    @Test fun bahanSetengahJadiDanSusut() {
        // Sirup gula aren buatan sendiri: 500 g gula aren + 500 ml air -> 800 ml sirup
        val gula = 1L; val air = 2L; val susu = 3L
        val sirup = RecipeData(100, 800.0, listOf(RecipeLineData(gula, null, 500.0), RecipeLineData(air, null, 500.0)))
        val minuman = RecipeData(200, 1.0, listOf(
            RecipeLineData(null, 100, 20.0),           // 20 ml sirup
            RecipeLineData(susu, null, 100.0, 10.0),   // susu 100 ml, susut 10%
        ))
        val calc = HppCalculator(mapOf(100L to sirup, 200L to minuman), mapOf(gula to 30.0, air to 0.0, susu to 18.0))
        // sirup: 15000/800 = 18,75 per ml -> 20 ml = 375; susu 111,11 ml x 18 = 2000
        assertEquals(2375.0, calc.unitCost(200), 0.01)
        val usage = calc.rawUsage(200, 2.0)
        assertEquals(25.0, usage[gula]!!, 0.001)       // 2 x 20 ml / 800 x 500 g
        assertEquals(222.222, usage[susu]!!, 0.01)
    }

    @Test(expected = RecipeCycleException::class)
    fun resepBerputarDitolak() {
        val a = RecipeData(1, 1.0, listOf(RecipeLineData(null, 2, 1.0)))
        val b = RecipeData(2, 1.0, listOf(RecipeLineData(null, 1, 1.0)))
        HppCalculator(mapOf(1L to a, 2L to b), emptyMap()).unitCost(1)
    }

    @Test fun rataRataTertimbang() {
        // stok 10 kg @13.000/kg, beli 10 kg @14.000/kg -> 13.500
        assertEquals(13.5, weightedAverageCost(10_000.0, 13.0, 10_000.0, 14.0), 1e-9)
    }
}

class PricingTest {
    private val lines = listOf(CartLineAmount(20_000, 2), CartLineAmount(22_000, 1, discount = 2_000))

    @Test fun tanpaPajak() {
        val t = Pricing.totals(lines, 0, TaxConfig())
        assertEquals(60_000, t.subtotal); assertEquals(0, t.pbjt); assertEquals(60_000, t.total)
        assertEquals(60_000, t.revenueForPph)
    }

    @Test fun pbjtBelumTermasukDenganService() {
        val t = Pricing.totals(lines, 10_000, TaxConfig(5.0, PbjtStatus.WAJIB_PUNGUT, 10.0, false))
        assertEquals(2_500, t.serviceCharge)        // 5% x 50.000
        assertEquals(5_250, t.pbjt)                 // 10% x 52.500
        assertEquals(57_750, t.total)
        assertEquals(52_500, t.revenueForPph)       // PBJT tidak masuk omzet PPh
    }

    @Test fun pbjtSudahTermasuk() {
        val t = Pricing.totals(listOf(CartLineAmount(110_000, 1)), 0, TaxConfig(0.0, PbjtStatus.WAJIB_PUNGUT, 10.0, true))
        assertEquals(110_000, t.total); assertEquals(10_000, t.pbjt); assertEquals(100_000, t.revenueForPph)
    }

    @Test fun dikecualikanTidakMemungut() {
        val t = Pricing.totals(lines, 0, TaxConfig(0.0, PbjtStatus.DIKECUALIKAN, 10.0, false))
        assertEquals(0, t.pbjt)
    }
}

class PphUmkmTest {
    @Test fun contohSpesifikasiOmzet650Juta() {
        // 10 bulan x Rp50 juta = Rp500 juta (bebas), lalu 2 bulan x Rp75 juta
        val monthly = List(10) { 50_000_000L } + listOf(75_000_000L, 75_000_000L)
        val res = PphUmkm.year(monthly, PphConfig())
        assertEquals(750_000, res.sumOf { it.tax })
    }

    @Test fun bulanYangMelewatiBatas() {
        val m = PphUmkm.month(480_000_000, 50_000_000, PphConfig())
        assertEquals(30_000_000, m.taxableRevenue)
        assertEquals(150_000, m.tax)
    }

    @Test fun ptPeroranganTanpaBatasBebas() {
        assertEquals(50_000, PphUmkm.month(0, 10_000_000, PphConfig(taxpayerType = TaxpayerType.PT_PERORANGAN)).tax)
    }

    @Test fun cvTidakPakaiTarifFinal() {
        assertEquals(0, PphUmkm.month(0, 10_000_000, PphConfig(taxpayerType = TaxpayerType.CV)).tax)
    }
}
