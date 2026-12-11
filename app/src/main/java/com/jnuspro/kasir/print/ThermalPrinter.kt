package com.jnuspro.kasir.print

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PairedPrinter(val name: String, val address: String)

/**
 * Cetak struk ke printer thermal Bluetooth (ESC/POS, 58 mm / 80 mm) — jenis printer kasir yang umum dijual
 * (EPPOS, Panda, Xprinter, Zjiang, iWare, dll). Printer harus dipasangkan (pair) dulu di pengaturan Bluetooth HP.
 */
class ThermalPrinter(private val ctx: Context) {
    private val adapter: BluetoothAdapter? get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    val permission: String? get() = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null

    fun hasPermission(): Boolean = permission?.let { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED } ?: true
    fun bluetoothAvailable() = adapter != null
    fun bluetoothOn() = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun paired(): List<PairedPrinter> {
        if (!hasPermission()) return emptyList()
        val a = adapter ?: return emptyList()
        return runCatching { a.bondedDevices.orEmpty().map { PairedPrinter(it.name ?: it.address, it.address) } }.getOrDefault(emptyList())
            .sortedByDescending { looksLikePrinter(it.name) }
    }

    private fun looksLikePrinter(n: String) = Regex("(?i)print|pos|rpp|mtp|xp-|eppos|panda|zj|bluetooth|bt|thermal|58|80").containsMatchIn(n)

    /** Kirim byte ke printer. Mengembalikan null bila berhasil, atau pesan kesalahan yang mudah dipahami. */
    @SuppressLint("MissingPermission")
    suspend fun send(address: String, data: ByteArray): String? = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext "Izin Bluetooth belum diberikan."
        val a = adapter ?: return@withContext "HP ini tidak punya Bluetooth."
        if (!a.isEnabled) return@withContext "Bluetooth HP masih mati. Nyalakan dulu."
        val dev: BluetoothDevice = runCatching { a.getRemoteDevice(address) }.getOrNull() ?: return@withContext "Printer tidak ditemukan."
        runCatching { a.cancelDiscovery() }
        var socket: BluetoothSocket? = null
        val errors = mutableListOf<String>()
        val attempts: List<() -> BluetoothSocket> = listOf(
            { dev.createRfcommSocketToServiceRecord(SPP) },
            { dev.createInsecureRfcommSocketToServiceRecord(SPP) },
            { dev.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(dev, 1) as BluetoothSocket },
        )
        for (make in attempts) {
            try {
                val s = make(); s.connect(); socket = s; break
            } catch (e: Exception) { errors += e.message ?: e.javaClass.simpleName }
        }
        val s = socket ?: return@withContext "Tidak bisa tersambung ke printer. Pastikan printer menyala, sudah di-pair, dan tidak sedang dipakai HP lain."
        try {
            val out = s.outputStream
            data.toList().chunked(512).forEach { out.write(it.toByteArray()); out.flush(); Thread.sleep(15) }
            // beri waktu printer menerima seluruh data sebelum koneksi ditutup
            Thread.sleep((400 + data.size / 20).toLong().coerceAtMost(4000))
            null
        } catch (e: Exception) {
            "Gagal mengirim ke printer: ${e.message}"
        } finally {
            runCatching { s.close() }
        }
    }

    companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

/** Penyusun perintah ESC/POS. */
class EscPos(private val dots: Int) {
    private val out = ByteArrayOutputStream()

    fun init() = apply { out.write(byteArrayOf(0x1B, 0x40)); out.write(byteArrayOf(0x1B, 0x74, 0)) }
    fun align(center: Boolean) = apply { out.write(byteArrayOf(0x1B, 0x61, if (center) 1 else 0)) }
    fun bold(on: Boolean) = apply { out.write(byteArrayOf(0x1B, 0x45, if (on) 1 else 0)) }
    fun doubleHeight(on: Boolean) = apply { out.write(byteArrayOf(0x1D, 0x21, if (on) 0x01 else 0x00)) }
    fun text(t: String) = apply { out.write(ascii(t).toByteArray(Charsets.US_ASCII)) }
    fun feed(lines: Int) = apply { out.write(byteArrayOf(0x1B, 0x64, lines.toByte())) }
    fun cut() = apply { out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00)) }

    /** Gambar raster (GS v 0), hitam-putih dengan dithering sederhana. */
    fun image(src: Bitmap, maxWidthDots: Int = dots * 2 / 3) = apply {
        val w0 = minOf(maxWidthDots, src.width.coerceAtLeast(8))
        val scale = w0.toFloat() / src.width
        val w = (w0 + 7) / 8 * 8
        val h = (src.height * scale).toInt().coerceIn(1, 600)
        val bmp = Bitmap.createScaledBitmap(src, w, h, true)
        val bytesPerRow = w / 8
        val err = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val p = bmp.getPixel(x, y)
            val a = Color.alpha(p) / 255f
            val lum = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)) * a + 255f * (1 - a)
            err[y * w + x] = lum
        }
        val data = ByteArray(bytesPerRow * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val old = err[i]
            val black = old < 128f
            if (black) data[y * bytesPerRow + x / 8] = (data[y * bytesPerRow + x / 8].toInt() or (0x80 shr (x % 8))).toByte()
            val e = old - if (black) 0f else 255f
            if (x + 1 < w) err[i + 1] += e * 7 / 16
            if (y + 1 < h) {
                if (x > 0) err[i + w - 1] += e * 3 / 16
                err[i + w] += e * 5 / 16
                if (x + 1 < w) err[i + w + 1] += e * 1 / 16
            }
        }
        out.write(byteArrayOf(0x1D, 0x76, 0x30, 0, (bytesPerRow and 0xFF).toByte(), (bytesPerRow shr 8).toByte(), (h and 0xFF).toByte(), (h shr 8).toByte()))
        out.write(data)
        out.write('\n'.code)
    }

    fun bytes(): ByteArray = out.toByteArray()

    companion object {
        /** Printer thermal murah umumnya hanya ASCII: ganti huruf khusus agar tidak jadi simbol aneh. */
        fun ascii(t: String): String = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace('–', '-').replace('—', '-').replace('·', '-').replace('…', '.').replace('×', 'x')
            .replace(Regex("[^\\x0A\\x20-\\x7E]"), "?")
    }
}
