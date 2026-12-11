package com.jnuspro.kasir

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Demo alur utama di perangkat/emulator Android sungguhan, sambil direkam (scripts/record-demo.sh):
 * buka aplikasi -> isi data contoh -> transaksi kasir lengkap -> HPP -> laporan -> stok.
 * Jeda sengaja diberi agar video mudah diikuti.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DemoFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private var n = 0

    private fun pause(ms: Long = 1500) { rule.waitForIdle(); Thread.sleep(ms) }

    private fun shot(name: String) {
        pause(700)
        n++
        // screencap dijalankan sebagai user shell sehingga bisa menulis ke /sdcard/Download dan diambil lewat adb pull
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/demo/%02d-%s.png".format(n, name)).close()
        Thread.sleep(800)
    }

    private fun dumpOnFail(t: String, block: () -> Unit) {
        try { block() } catch (e: Throwable) {
            android.util.Log.e("DemoFlow", "Menunggu '$t' gagal. Pohon UI:\n" + rule.onRoot().printToString(Int.MAX_VALUE))
            shot("GAGAL-" + t.take(20).replace(Regex("[^A-Za-z0-9]"), "_"))
            throw e
        }
    }

    private fun waitText(t: String) = dumpOnFail(t) {
        rule.waitUntil(20_000) { rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Ketuk teks persis; teks berakhiran "…" dicocokkan sebagian (mis. "Bayar Rp…"). */
    private fun tap(label: String, delay: Long = 900) {
        val partial = label.endsWith("…")
        val t = label.removeSuffix("…")
        dumpOnFail(t) { rule.waitUntil(20_000) { rule.onAllNodesWithText(t, substring = partial).fetchSemanticsNodes().isNotEmpty() } }
        val node = rule.onAllNodesWithText(t, substring = partial)[0]
        // item di luar layar (mis. menu samping yang panjang) digulir dulu agar ketukan mengenai
        runCatching { node.performScrollTo() }
        node.performClick()
        pause(delay)
    }

    @Test fun alurUtama() {
        pause(2000)
        // tawaran ikon layar utama muncul sekali di awal
        if (rule.onAllNodesWithText("Nanti saja").fetchSemanticsNodes().isNotEmpty()) tap("Nanti saja", 1200)
        waitText("Selamat datang")
        shot("pertama-dibuka")
        tap("Isi data contoh (Kedai Nusantara)", 2500)
        waitText("Omzet hari ini")
        shot("dashboard-kosong")

        // Kasir: pesanan lengkap
        tap("Kasir")
        waitText("Cari menu")
        shot("kasir")
        tap("Nasi Goreng Spesial")
        tap("Es Teh Manis"); tap("Es Teh Manis")
        tap("Es Kopi Susu Gula Aren")
        waitText("Ukuran")
        tap("Large ·…")
        tap("Extra shot…")
        shot("pilih-ukuran-topping")
        tap("Tambah Rp…", 1200)
        shot("keranjang")
        tap("Bayar Rp…", 1200)
        tap("Uang pas")
        shot("pembayaran")
        tap("Konfirmasi", 2000)
        waitText("Transaksi berhasil")
        shot("nota")
        tap("Selesai", 1200)

        // Transaksi kedua supaya laporan lebih berisi
        tap("Mie Ayam"); tap("Mie Ayam"); tap("Kopi Hitam")
        tap("Bayar Rp…", 1000); tap("QRIS"); tap("Konfirmasi", 2000)
        waitText("Transaksi berhasil"); tap("Selesai", 1000)

        tap("Dashboard", 2500)
        waitText("1. ")
        shot("dashboard-setelah-transaksi")

        tap("Resep & HPP Menu", 2000)
        shot("hpp-menu")
        tap("Es Teh Manis", 2000)
        waitText("HPP per porsi")
        shot("resep-es-teh")
        tap("Tutup", 1200)

        tap("Bahan Baku & Stok", 2000)
        shot("stok-terpotong")

        tap("Laporan", 2500)
        waitText("Laba rugi")
        shot("laporan")
        rule.onRoot().performTouchInput { swipeUp() }
        pause(1500)
        shot("laporan-bawah")
        rule.onRoot().performTouchInput { swipeUp() }
        pause(2000)
        shot("rekap-pajak")

        // Unduh Excel
        rule.onNodeWithText("Excel periode ini").performScrollTo()
        tap("Excel periode ini", 2500)
        waitText("Tersimpan di")
        shot("unduh-excel")

        // Riwayat dengan filter tanggal
        tap("Riwayat Transaksi", 2000)
        tap("Pilih tanggal", 1500)
        shot("pilih-tanggal")
        tap("Batal", 1000)

        // Kategori pengeluaran sendiri
        tap("Kas & Pengeluaran", 2000)
        tap("Atur kategori", 1500)
        shot("atur-kategori")
        tap("Tutup", 1000)

        // Pengaturan: logo, latar, printer, bunyi, ekspor mingguan
        pause(1500)
        // ketuk ulang bila jendela dialog sebelumnya belum benar-benar tertutup
        repeat(3) {
            if (rule.onAllNodesWithText("Logo & latar toko").fetchSemanticsNodes().isEmpty()) tap("Pengaturan & Lisensi", 2500)
        }
        waitText("Logo & latar toko")
        rule.onNodeWithText("Logo & latar toko").performScrollTo()
        pause(1000)
        shot("pengaturan-logo-printer")
        rule.onNodeWithText("Kasir & laporan").performScrollTo()
        pause(1000)
        shot("pengaturan-bunyi-excel")
    }
}
