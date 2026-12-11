package com.jnuspro.license

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Isi Kode Aktivasi. Ditandatangani penjual (kunci privat Ed25519 di Generator Lisensi),
 * diverifikasi aplikasi hanya dengan kunci publik, jadi tidak bisa dipalsukan dari isi APK.
 */
data class LicensePayload(
    val licenseKey: String,      // contoh: JNS-001-7KQ2-M9XA
    val businessName: String,    // dicetak di layar & nota
    val deviceCode: String,      // Kode Perangkat utama (lihat DeviceCode)
    val plan: Plan,
    val auxDevices: Int,         // jumlah perangkat pendukung (dapur, pelayan, bar)
    val issuedEpochDay: Long,
) {
    val licenseNumber: Int get() = LicenseKeys.numberOf(licenseKey) ?: -1
}

enum class Plan(val label: String) {
    WARUNG("Paket Warung"),
    RESTO("Paket Restoran"),
    LENGKAP("Paket Lengkap"),
}

sealed interface VerifyResult {
    data class Valid(val payload: LicensePayload) : VerifyResult
    data class Invalid(val reason: String) : VerifyResult
}

object LicenseCodec {
    private const val PREFIX = "KN1"
    private val b64e = Base64.getUrlEncoder().withoutPadding()
    private val b64d = Base64.getUrlDecoder()

    /** Bytes kanonik yang ditandatangani. Urutan field tidak boleh diubah (versi KN1). */
    fun canonicalBytes(p: LicensePayload): ByteArray = listOf(
        PREFIX,
        p.licenseKey,
        p.businessName,
        p.deviceCode,
        p.plan.name,
        p.auxDevices.toString(),
        p.issuedEpochDay.toString(),
    ).joinToString("\n").toByteArray(Charsets.UTF_8)

    fun sign(payload: LicensePayload, privateKey: ByteArray): String {
        require(LicenseKeys.isWellFormed(payload.licenseKey)) { "Format kunci lisensi salah" }
        require(DeviceCode.isWellFormed(payload.deviceCode)) { "Format Kode Perangkat salah" }
        require(payload.businessName.isNotBlank() && '\n' !in payload.businessName) { "Nama usaha tidak valid" }
        require(payload.auxDevices in 0..20) { "Jumlah perangkat pendukung 0-20" }
        val body = canonicalBytes(payload)
        val signer = Ed25519Signer().apply { init(true, Ed25519PrivateKeyParameters(privateKey, 0)) }
        signer.update(body, 0, body.size)
        val sig = signer.generateSignature()
        return "$PREFIX.${b64e.encodeToString(body)}.${b64e.encodeToString(sig)}"
    }

    fun verify(code: String, publicKey: ByteArray): VerifyResult {
        val clean = code.filterNot { it.isWhitespace() }
        val parts = clean.split('.')
        if (parts.size != 3 || parts[0] != PREFIX) return VerifyResult.Invalid("Format kode aktivasi tidak dikenali")
        val body: ByteArray
        val sig: ByteArray
        try {
            body = b64d.decode(parts[1])
            sig = b64d.decode(parts[2])
        } catch (e: IllegalArgumentException) {
            return VerifyResult.Invalid("Kode aktivasi rusak")
        }
        val ok = try {
            val verifier = Ed25519Signer().apply { init(false, Ed25519PublicKeyParameters(publicKey, 0)) }
            verifier.update(body, 0, body.size)
            verifier.verifySignature(sig)
        } catch (e: Exception) {
            false
        }
        if (!ok) return VerifyResult.Invalid("Tanda tangan kode aktivasi tidak sah")
        val f = String(body, Charsets.UTF_8).split('\n')
        if (f.size != 7 || f[0] != PREFIX) return VerifyResult.Invalid("Isi kode aktivasi tidak dikenali")
        val plan = Plan.entries.firstOrNull { it.name == f[4] } ?: return VerifyResult.Invalid("Paket tidak dikenali")
        val payload = LicensePayload(
            licenseKey = f[1],
            businessName = f[2],
            deviceCode = f[3],
            plan = plan,
            auxDevices = f[5].toIntOrNull() ?: return VerifyResult.Invalid("Data perangkat rusak"),
            issuedEpochDay = f[6].toLongOrNull() ?: return VerifyResult.Invalid("Tanggal rusak"),
        )
        return VerifyResult.Valid(payload)
    }

    /** Membuat pasangan kunci baru: (privat, publik). Hanya dipakai di Generator Lisensi. */
    fun generateKeyPair(random: SecureRandom = SecureRandom()): Pair<ByteArray, ByteArray> {
        val priv = Ed25519PrivateKeyParameters(random)
        return priv.encoded to priv.generatePublicKey().encoded
    }

    fun encodeKey(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun decodeKey(text: String): ByteArray = Base64.getDecoder().decode(text.trim())
}

/** Kunci lisensi bernomor: JNS-001-XXXX-XXXX sampai JNS-100-XXXX-XXXX. */
object LicenseKeys {
    const val MAX_LICENSES = 100
    private val regex = Regex("^JNS-(\\d{3})-([0-9A-HJKMNP-TV-Z]{4})-([0-9A-HJKMNP-TV-Z]{4})$")

    fun isWellFormed(key: String): Boolean {
        val n = numberOf(key) ?: return false
        return n in 1..MAX_LICENSES
    }

    fun numberOf(key: String): Int? = regex.matchEntire(key.trim().uppercase())?.groupValues?.get(1)?.toIntOrNull()

    fun generate(number: Int, random: SecureRandom = SecureRandom()): String {
        require(number in 1..MAX_LICENSES)
        fun block() = (1..4).map { Crockford.ALPHABET[random.nextInt(32)] }.joinToString("")
        return "JNS-%03d-%s-%s".format(number, block(), block())
    }
}

/** Kode Perangkat 16 karakter (4x4) dari sidik perangkat. */
object DeviceCode {
    private val regex = Regex("^[0-9A-HJKMNP-TV-Z]{4}(-[0-9A-HJKMNP-TV-Z]{4}){3}$")

    fun fromFingerprint(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val chars = Crockford.encode(digest.copyOf(10)) // 80 bit -> 16 karakter
        return chars.chunked(4).joinToString("-")
    }

    fun isWellFormed(code: String) = regex.matches(code)
}

internal object Crockford {
    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun encode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }
}
