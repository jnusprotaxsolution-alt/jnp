package com.jnuspro.kasir.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

private val rupiahFormat = DecimalFormat("#,##0", DecimalFormatSymbols(ID_LOCALE).apply { groupingSeparator = '.'; decimalSeparator = ',' })
private val qtyFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(ID_LOCALE).apply { groupingSeparator = '.'; decimalSeparator = ',' })

fun rupiah(v: Long): String = (if (v < 0) "-Rp" else "Rp") + rupiahFormat.format(kotlin.math.abs(v))
fun rupiah(v: Double): String = rupiah(Math.round(v))
fun qty(v: Double): String = qtyFormat.format(v)
fun pct(v: Double): String = qtyFormat.format(v) + "%"

/** Parse angka ketikan pengguna: "12.000" -> 12000, "1,5" -> 1.5 */
fun parseNumber(text: String): Double? {
    val t = text.trim().replace(" ", "")
    if (t.isEmpty()) return null
    val normalized = if (t.contains(',')) t.replace(".", "").replace(',', '.') else {
        // "12.000" (ribuan) vs "1.5" (desimal): anggap titik ribuan jika diikuti tepat 3 digit
        if (Regex("^\\d{1,3}(\\.\\d{3})+$").matches(t)) t.replace(".", "") else t
    }
    return normalized.toDoubleOrNull()
}

fun formatDateTime(ms: Long): String = SimpleDateFormat("dd MMM yyyy HH:mm", ID_LOCALE).format(Date(ms))
fun formatDate(ms: Long): String = SimpleDateFormat("dd MMM yyyy", ID_LOCALE).format(Date(ms))
fun formatDay(ms: Long): String = SimpleDateFormat("EEE dd/MM", ID_LOCALE).format(Date(ms))

object DateRange {
    fun startOfDay(ms: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun endOfDay(ms: Long = System.currentTimeMillis()): Long = startOfDay(ms) + 86_400_000L - 1

    fun today(): Pair<Long, Long> = startOfDay() to endOfDay()
    fun lastDays(n: Int): Pair<Long, Long> = startOfDay(System.currentTimeMillis() - (n - 1) * 86_400_000L) to endOfDay()
    fun thisMonth(): Pair<Long, Long> {
        val c = Calendar.getInstance().apply { timeInMillis = startOfDay(); set(Calendar.DAY_OF_MONTH, 1) }
        return c.timeInMillis to endOfDay()
    }
    fun thisYear(): Pair<Long, Long> {
        val c = Calendar.getInstance().apply { timeInMillis = startOfDay(); set(Calendar.DAY_OF_YEAR, 1) }
        return c.timeInMillis to endOfDay()
    }
}

/** Nomor dokumen otomatis: TRX/2612/0001 (tahun-bulan) */
object DocNumber {
    fun prefix(code: String, ms: Long = System.currentTimeMillis()): String =
        "$code/" + SimpleDateFormat("yyMM", ID_LOCALE).format(Date(ms)) + "/"

    fun next(code: String, existingCount: Int, ms: Long = System.currentTimeMillis()): String =
        prefix(code, ms) + (existingCount + 1).toString().padStart(4, '0')
}
