package com.jnuspro.kasir.data.repo

import com.jnuspro.kasir.data.db.SettingEntity
import com.jnuspro.kasir.data.db.SystemDao
import com.jnuspro.kasir.domain.PbjtStatus
import com.jnuspro.kasir.domain.PphConfig
import com.jnuspro.kasir.domain.TaxConfig
import com.jnuspro.kasir.domain.TaxpayerType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class CostMethod(val label: String) { TERAKHIR("Harga beli terakhir"), RATA_RATA("Harga rata-rata tertimbang") }

data class AppSettings(
    val businessName: String = "Kedai Nusantara",
    val address: String = "",
    val phone: String = "",
    val npwp: String = "",
    val receiptFooter: String = "Terima kasih atas kunjungan Anda",
    val tax: TaxConfig = TaxConfig(),
    val pph: PphConfig = PphConfig(),
    val costMethod: CostMethod = CostMethod.TERAKHIR,
    val foodCostLimitPct: Double = 45.0,
    val discountLimitPct: Double = 20.0,
    /** Bunyi "ting" saat pembayaran berhasil */
    val soundOnPay: Boolean = true,
    /** Printer thermal Bluetooth */
    val printerAddress: String = "",
    val printerName: String = "",
    val paperMm: Int = 58,
    val autoPrint: Boolean = false,
    val printLogo: Boolean = true,
    /** Ekspor Excel mingguan otomatis ke folder Download */
    val weeklyExcel: Boolean = true,
) {
    val receiptWidth: Int get() = if (paperMm >= 80) 48 else 32
    val printerDots: Int get() = if (paperMm >= 80) 576 else 384
}

class SettingsRepository(private val dao: SystemDao) {
    val settings: Flow<AppSettings> = dao.observeSettings().map { list -> parse(list.associate { it.key to it.value }) }

    suspend fun current(): AppSettings = parse(dao.getSettings().associate { it.key to it.value })

    suspend fun save(s: AppSettings) {
        val m = mapOf(
            "businessName" to s.businessName, "address" to s.address, "phone" to s.phone, "npwp" to s.npwp,
            "receiptFooter" to s.receiptFooter,
            "serviceChargePct" to s.tax.serviceChargePct.toString(),
            "pbjtStatus" to s.tax.pbjtStatus.name,
            "pbjtRatePct" to s.tax.pbjtRatePct.toString(),
            "pricesIncludeTax" to s.tax.pricesIncludeTax.toString(),
            "pphEnabled" to s.pph.enabled.toString(),
            "taxpayerType" to s.pph.taxpayerType.name,
            "pphRatePct" to s.pph.ratePct.toString(),
            "pphFreeThreshold" to s.pph.freeThreshold.toString(),
            "pphCeiling" to s.pph.ceiling.toString(),
            "costMethod" to s.costMethod.name,
            "foodCostLimitPct" to s.foodCostLimitPct.toString(),
            "discountLimitPct" to s.discountLimitPct.toString(),
            "soundOnPay" to s.soundOnPay.toString(),
            "printerAddress" to s.printerAddress, "printerName" to s.printerName,
            "paperMm" to s.paperMm.toString(), "autoPrint" to s.autoPrint.toString(), "printLogo" to s.printLogo.toString(),
            "weeklyExcel" to s.weeklyExcel.toString(),
        )
        m.forEach { (k, v) -> dao.putSetting(SettingEntity(k, v)) }
    }

    fun rawFlow(key: String): Flow<String?> = dao.observeSettings().map { l -> l.firstOrNull { it.key == key }?.value }
    suspend fun getRaw(key: String): String? = dao.getSettings().firstOrNull { it.key == key }?.value
    suspend fun putRaw(key: String, value: String) = dao.putSetting(SettingEntity(key, value))

    private fun parse(m: Map<String, String>): AppSettings {
        val d = AppSettings()
        fun s(k: String, def: String) = m[k] ?: def
        fun dbl(k: String, def: Double) = m[k]?.toDoubleOrNull() ?: def
        fun lng(k: String, def: Long) = m[k]?.toLongOrNull() ?: def
        fun bool(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
        return AppSettings(
            businessName = s("businessName", d.businessName),
            address = s("address", d.address),
            phone = s("phone", d.phone),
            npwp = s("npwp", d.npwp),
            receiptFooter = s("receiptFooter", d.receiptFooter),
            tax = TaxConfig(
                serviceChargePct = dbl("serviceChargePct", d.tax.serviceChargePct),
                pbjtStatus = runCatching { PbjtStatus.valueOf(s("pbjtStatus", d.tax.pbjtStatus.name)) }.getOrDefault(d.tax.pbjtStatus),
                pbjtRatePct = dbl("pbjtRatePct", d.tax.pbjtRatePct),
                pricesIncludeTax = bool("pricesIncludeTax", d.tax.pricesIncludeTax),
            ),
            pph = PphConfig(
                enabled = bool("pphEnabled", d.pph.enabled),
                taxpayerType = runCatching { TaxpayerType.valueOf(s("taxpayerType", d.pph.taxpayerType.name)) }.getOrDefault(d.pph.taxpayerType),
                ratePct = dbl("pphRatePct", d.pph.ratePct),
                freeThreshold = lng("pphFreeThreshold", d.pph.freeThreshold),
                ceiling = lng("pphCeiling", d.pph.ceiling),
            ),
            costMethod = runCatching { CostMethod.valueOf(s("costMethod", d.costMethod.name)) }.getOrDefault(d.costMethod),
            foodCostLimitPct = dbl("foodCostLimitPct", d.foodCostLimitPct),
            discountLimitPct = dbl("discountLimitPct", d.discountLimitPct),
            soundOnPay = bool("soundOnPay", d.soundOnPay),
            printerAddress = s("printerAddress", d.printerAddress),
            printerName = s("printerName", d.printerName),
            paperMm = m["paperMm"]?.toIntOrNull() ?: d.paperMm,
            autoPrint = bool("autoPrint", d.autoPrint),
            printLogo = bool("printLogo", d.printLogo),
            weeklyExcel = bool("weeklyExcel", d.weeklyExcel),
        )
    }
}
