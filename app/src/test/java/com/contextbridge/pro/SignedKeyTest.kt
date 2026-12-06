package com.contextbridge.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class SignedKeyTest {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
    private val pub = Base64.getEncoder().encodeToString(pair.public.encoded)

    /** Same format the Apps Script produces: CB1. + unpadded web-safe base64 of an RSA-SHA256 signature. */
    private fun sign(code: String): String {
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(pair.private); update("CB1|$code".toByteArray()); sign() }
        return "CB1." + Base64.getUrlEncoder().withoutPadding().encodeToString(sig)
    }

    @Test fun codeFormat() {
        val c = Pro.codeFor("abc123")
        assertTrue(c, Regex("[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}").matches(c))
        assertEquals(c, Pro.codeFor("abc123"))
        assertFalse(c == Pro.codeFor("abc124"))
    }

    @Test fun validKeyForThisInstall() = assertTrue(Pro.verifySigned(pub, "ABCDE-FGHJK", sign("ABCDE-FGHJK")))

    @Test fun keyForAnotherInstallFails() = assertFalse(Pro.verifySigned(pub, "ABCDE-FGHJK", sign("ZZZZZ-FGHJK")))

    @Test fun tamperedKeyFails() {
        val k = sign("ABCDE-FGHJK")
        val bad = k.dropLast(3) + (if (k.endsWith("AAA")) "BBB" else "AAA")
        assertFalse(Pro.verifySigned(pub, "ABCDE-FGHJK", bad))
    }

    @Test fun otherSignerFails() {
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(other.private); update("CB1|ABCDE-FGHJK".toByteArray()); sign() }
        assertFalse(Pro.verifySigned(pub, "ABCDE-FGHJK", "CB1." + Base64.getUrlEncoder().withoutPadding().encodeToString(sig)))
    }

    @Test fun extractsKeyFromLink() {
        val k = sign("ABCDE-FGHJK")
        assertEquals(k, Pro.extractKey("https://amrit-droid-og.github.io/ContextBridge/activate.html#key=$k"))
        assertEquals(k, Pro.extractKey("  Your key: $k  \n"))
    }

    @Test fun keySignedByOlderTrustedKeyStillWorks() {
        val newer = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val newerPub = Base64.getEncoder().encodeToString(newer.public.encoded)
        // App ships "newer,older": a key sold under the older one keeps working.
        assertTrue(Pro.verifySigned("$newerPub, $pub", "ABCDE-FGHJK", sign("ABCDE-FGHJK")))
        // ...but not once the older key is dropped from the list.
        assertFalse(Pro.verifySigned(newerPub, "ABCDE-FGHJK", sign("ABCDE-FGHJK")))
    }

    @Test fun brokenEntriesInKeyListAreIgnored() =
        assertTrue(Pro.verifySigned("not-base64!!,,$pub", "ABCDE-FGHJK", sign("ABCDE-FGHJK")))

    @Test fun garbageKeyIsRejected() = assertFalse(Pro.verifySigned(pub, "ABCDE-FGHJK", "CB1.%%%"))
}
