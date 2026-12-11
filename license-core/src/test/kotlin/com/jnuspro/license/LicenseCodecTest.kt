package com.jnuspro.license

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseCodecTest {
    private val keys = LicenseCodec.generateKeyPair()
    private val payload = LicensePayload(
        licenseKey = LicenseKeys.generate(7),
        businessName = "Kedai Nusantara",
        deviceCode = DeviceCode.fromFingerprint("android-id|samsung|SM-A155"),
        plan = Plan.RESTO,
        auxDevices = 2,
        issuedEpochDay = 20_800,
    )

    @Test fun signAndVerifyRoundTrip() {
        val code = LicenseCodec.sign(payload, keys.first)
        val res = LicenseCodec.verify(code, keys.second)
        assertEquals(VerifyResult.Valid(payload), res)
        assertEquals(7, (res as VerifyResult.Valid).payload.licenseNumber)
    }

    @Test fun codeSurvivesWhitespaceFromWhatsApp() {
        val code = LicenseCodec.sign(payload, keys.first)
        val messy = code.chunked(20).joinToString("\n ")
        assertTrue(LicenseCodec.verify(messy, keys.second) is VerifyResult.Valid)
    }

    @Test fun tamperedPayloadRejected() {
        val code = LicenseCodec.sign(payload, keys.first)
        val other = LicenseCodec.sign(payload.copy(businessName = "Warung Lain"), keys.first)
        val forged = code.split('.').let { "${it[0]}.${other.split('.')[1]}.${it[2]}" }
        assertTrue(LicenseCodec.verify(forged, keys.second) is VerifyResult.Invalid)
    }

    @Test fun wrongPublicKeyRejected() {
        val code = LicenseCodec.sign(payload, keys.first)
        val otherKeys = LicenseCodec.generateKeyPair()
        assertTrue(LicenseCodec.verify(code, otherKeys.second) is VerifyResult.Invalid)
    }

    @Test fun licenseKeyRange() {
        assertTrue(LicenseKeys.isWellFormed(LicenseKeys.generate(1)))
        assertTrue(LicenseKeys.isWellFormed(LicenseKeys.generate(100)))
        assertTrue(!LicenseKeys.isWellFormed("JNS-101-AAAA-BBBB"))
        assertTrue(!LicenseKeys.isWellFormed("JNS-000-AAAA-BBBB"))
    }

    @Test fun deviceCodeIsStableAndWellFormed() {
        val a = DeviceCode.fromFingerprint("x")
        assertEquals(a, DeviceCode.fromFingerprint("x"))
        assertTrue(DeviceCode.isWellFormed(a))
    }
}
