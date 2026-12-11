package com.jnuspro.license.generator

import com.jnuspro.license.DeviceCode
import com.jnuspro.license.LicenseCodec
import com.jnuspro.license.LicenseKeys
import com.jnuspro.license.LicensePayload
import com.jnuspro.license.Plan
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.system.exitProcess

/**
 * Generator Lisensi milik penjual. JANGAN dibagikan ke pembeli.
 *
 * Perintah:
 *   genkeys  <folder>                         membuat pasangan kunci baru (sekali saja, simpan aman!)
 *   serials  <register.csv>                   membuat 100 kunci lisensi bernomor ke register
 *   activate <private-key.txt> <register.csv> <kunci> <kode-perangkat> <paket> <perangkat-pendukung> <nama usaha...>
 *   verify   <public-key.txt> <kode-aktivasi>
 */
fun main(args: Array<String>) {
    if (args.isEmpty()) usage()
    try {
        when (args[0]) {
            "genkeys" -> genKeys(File(args.getOrNull(1) ?: usage()))
            "serials" -> serials(File(args.getOrNull(1) ?: usage()))
            "activate" -> activate(args.drop(1))
            "verify" -> verify(args.drop(1))
            else -> usage()
        }
    } catch (e: IllegalArgumentException) {
        System.err.println("Gagal: ${e.message}")
        exitProcess(2)
    }
}

private fun usage(): Nothing {
    println(
        """
        Generator Lisensi Kasir Nusantara
          genkeys  <folder>
          serials  <register.csv>
          activate <private-key.txt> <register.csv> <kunci> <kode-perangkat> <WARUNG|RESTO|LENGKAP> <perangkat-pendukung> <nama usaha>
          verify   <public-key.txt> <kode-aktivasi>
        """.trimIndent()
    )
    exitProcess(1)
}

private fun genKeys(dir: File) {
    dir.mkdirs()
    val priv = File(dir, "private-key.txt")
    require(!priv.exists()) { "${priv.path} sudah ada. Jangan menimpa kunci lama, semua lisensi lama akan tidak berlaku." }
    val (privateKey, publicKey) = LicenseCodec.generateKeyPair()
    priv.writeText(LicenseCodec.encodeKey(privateKey))
    File(dir, "public-key.txt").writeText(LicenseCodec.encodeKey(publicKey))
    println("Kunci dibuat di ${dir.absolutePath}")
    println("Kunci publik (pasang di build rilis sebagai LICENSE_PUBLIC_KEY):")
    println(LicenseCodec.encodeKey(publicKey))
    println("SIMPAN private-key.txt di tempat aman dan buat cadangan offline. Jangan pernah dikirim ke siapa pun.")
}

private fun serials(register: File) {
    require(!register.exists()) { "${register.path} sudah ada" }
    register.writeText("nomor,kunci,status,pembeli,platform,tanggal_aktivasi,kode_perangkat,paket\n")
    for (n in 1..LicenseKeys.MAX_LICENSES) {
        register.appendText("$n,${LicenseKeys.generate(n)},TERSEDIA,,,,,\n")
    }
    println("${LicenseKeys.MAX_LICENSES} kunci lisensi ditulis ke ${register.path}")
}

private fun activate(a: List<String>) {
    if (a.size < 7) usage()
    val privateKey = LicenseCodec.decodeKey(File(a[0]).readText())
    val register = File(a[1])
    val key = a[2].trim().uppercase()
    val device = a[3].trim().uppercase()
    val plan = Plan.valueOf(a[4].uppercase())
    val aux = a[5].toInt()
    val business = a.drop(6).joinToString(" ").trim()

    require(LicenseKeys.isWellFormed(key)) { "Kunci $key bukan salah satu dari 100 nomor resmi" }
    require(DeviceCode.isWellFormed(device)) { "Kode Perangkat $device tidak valid" }

    val lines = register.readLines().toMutableList()
    val idx = lines.indexOfFirst { it.split(',').getOrNull(1) == key }
    require(idx > 0) { "Kunci $key tidak ada di register" }
    val cols = lines[idx].split(',').toMutableList()
    val usedDevice = cols.getOrNull(6).orEmpty()
    require(cols[2] != "DICABUT") { "Kunci $key sudah dicabut" }
    require(usedDevice.isEmpty() || usedDevice == device) {
        "Kunci $key sudah dipakai di perangkat $usedDevice. Gunakan prosedur pindah HP."
    }

    val payload = LicensePayload(key, business, device, plan, aux, LocalDate.now().toEpochDay())
    val code = LicenseCodec.sign(payload, privateKey)
    cols[2] = "AKTIF"; cols[3] = business.replace(',', ' '); cols[5] = LocalDateTime.now().toString()
    cols[6] = device; cols[7] = plan.name
    lines[idx] = cols.joinToString(",")
    register.writeText(lines.joinToString("\n") + "\n")

    println("Kode Aktivasi untuk $business ($key):\n")
    println(code)
}

private fun verify(a: List<String>) {
    if (a.size < 2) usage()
    val pub = LicenseCodec.decodeKey(File(a[0]).readText())
    println(LicenseCodec.verify(a[1], pub))
}
