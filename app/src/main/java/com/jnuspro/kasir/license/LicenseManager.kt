package com.jnuspro.kasir.license

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.jnuspro.kasir.BuildConfig
import com.jnuspro.license.DeviceCode
import com.jnuspro.license.LicenseCodec
import com.jnuspro.license.LicensePayload
import com.jnuspro.license.VerifyResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface LicenseState {
    data class Active(val payload: LicensePayload) : LicenseState
    data class Demo(val daysLeft: Int, val transactionsLeft: Int) : LicenseState
    data object DemoExpired : LicenseState
    /** Jam HP dimundurkan untuk memperpanjang demo. */
    data object ClockTampered : LicenseState

    val canTransact: Boolean get() = this is Active || this is Demo
    val isDemo: Boolean get() = this !is Active
}

/**
 * Kerangka lisensi offline (fase 1).
 * - Kode Perangkat dari ANDROID_ID + data perangkat keras (stabil walau aplikasi dipasang ulang di HP yang sama,
 *   berbeda di HP lain sehingga data/aktivasi tidak bisa disalin).
 * - Kode Aktivasi ditandatangani Ed25519 oleh Generator Lisensi; APK hanya membawa kunci publik.
 * - Mode demo: 7 hari atau 50 transaksi, nota diberi tanda DEMO.
 * Fase 2: pengecekan tambahan di kode native (NDK), cek tanda tangan APK, deteksi root/hook, aktivasi online.
 */
class LicenseManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("lic", Context.MODE_PRIVATE)
    private val publicKey = LicenseCodec.decodeKey(BuildConfig.LICENSE_PUBLIC_KEY)
    private val _state = MutableStateFlow<LicenseState>(LicenseState.Demo(DEMO_DAYS, DEMO_TRANSACTIONS))
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    val deviceCode: String by lazy { DeviceCode.fromFingerprint(fingerprint()) }

    @SuppressLint("HardwareIds")
    private fun fingerprint(): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "none"
        return listOf(androidId, Build.MANUFACTURER, Build.MODEL, Build.BOARD, Build.HARDWARE).joinToString("|")
    }

    /** Dipanggil saat aplikasi dibuka dan sebelum setiap transaksi. */
    fun refresh(demoTransactions: Int): LicenseState {
        val now = System.currentTimeMillis()
        if (!prefs.contains(K_FIRST)) prefs.edit().putLong(K_FIRST, now).apply()
        val lastSeen = prefs.getLong(K_LAST_SEEN, now)
        val tampered = now + CLOCK_TOLERANCE_MS < lastSeen
        if (!tampered) prefs.edit().putLong(K_LAST_SEEN, maxOf(now, lastSeen)).apply()

        val code = prefs.getString(K_CODE, null)
        val active = code?.let { verifyForThisDevice(it) }
        val st = when {
            active != null -> LicenseState.Active(active)
            tampered -> LicenseState.ClockTampered
            else -> {
                val days = ((now - prefs.getLong(K_FIRST, now)) / 86_400_000L).toInt()
                val dLeft = (DEMO_DAYS - days).coerceAtLeast(0)
                val tLeft = (DEMO_TRANSACTIONS - demoTransactions).coerceAtLeast(0)
                if (dLeft == 0 || tLeft == 0) LicenseState.DemoExpired else LicenseState.Demo(dLeft, tLeft)
            }
        }
        _state.value = st
        return st
    }

    private fun verifyForThisDevice(code: String): LicensePayload? {
        val res = LicenseCodec.verify(code, publicKey)
        return (res as? VerifyResult.Valid)?.payload?.takeIf { it.deviceCode == deviceCode }
    }

    /** Hasil: null = berhasil, selain itu pesan kesalahan untuk pengguna. */
    fun activate(code: String, demoTransactions: Int): String? {
        return when (val res = LicenseCodec.verify(code, publicKey)) {
            is VerifyResult.Invalid -> res.reason
            is VerifyResult.Valid -> if (res.payload.deviceCode != deviceCode) {
                "Kode aktivasi ini untuk perangkat lain (${res.payload.deviceCode})."
            } else {
                prefs.edit().putString(K_CODE, code.filterNot { it.isWhitespace() }).apply()
                refresh(demoTransactions)
                null
            }
        }
    }

    companion object {
        const val DEMO_DAYS = 7
        const val DEMO_TRANSACTIONS = 50
        private const val CLOCK_TOLERANCE_MS = 10 * 60_000L
        private const val K_FIRST = "f"
        private const val K_LAST_SEEN = "s"
        private const val K_CODE = "c"
    }
}
