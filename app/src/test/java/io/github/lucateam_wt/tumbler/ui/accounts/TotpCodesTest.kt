package io.github.lucateam_wt.tumbler.ui.accounts

import io.github.lucateam_wt.tumbler.domain.otp.Hotp
import io.github.lucateam_wt.tumbler.domain.otp.OtpAlgorithm
import io.github.lucateam_wt.tumbler.domain.otp.Totp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** [nextTotpCode] and [totpSnapshot] against RFC 6238 Appendix B and at step boundaries. */
class TotpCodesTest {

    private fun seed(length: Int): ByteArray {
        val pattern = "1234567890"
        return String(CharArray(length) { pattern[it % pattern.length] }).toByteArray(Charsets.US_ASCII)
    }

    private val seeds = mapOf(
        OtpAlgorithm.SHA1 to seed(20),
        OtpAlgorithm.SHA256 to seed(32),
        OtpAlgorithm.SHA512 to seed(64),
    )

    /** RFC 6238 Appendix B: time, then the 8-digit SHA1, SHA256, SHA512 codes (period 30, T0 = 0). */
    private val vectors = listOf(
        Triple(59L, "94287082", listOf("46119246", "90693936")),
        Triple(1111111109L, "07081804", listOf("68084774", "25091201")),
        Triple(1111111111L, "14050471", listOf("67062674", "99943326")),
        Triple(1234567890L, "89005924", listOf("91819424", "93441116")),
        Triple(2000000000L, "69279037", listOf("90698825", "38618901")),
        Triple(20000000000L, "65353130", listOf("77737706", "47863826")),
    )

    private fun expected(algorithm: OtpAlgorithm, v: Triple<Long, String, List<String>>) = when (algorithm) {
        OtpAlgorithm.SHA1 -> v.second
        OtpAlgorithm.SHA256 -> v.third[0]
        OtpAlgorithm.SHA512 -> v.third[1]
    }

    @Test
    fun `next code one period before each RFC 6238 time is that time's code, for every algorithm`() {
        for (algorithm in OtpAlgorithm.entries) {
            val totp = Totp(seeds.getValue(algorithm), algorithm, digits = 8)
            for (v in vectors) {
                assertEquals("$algorithm @ ${v.first - 30}", expected(algorithm, v), nextTotpCode(totp, v.first - 30))
            }
        }
    }

    @Test
    fun `next code is the current code exactly one period later, for every digit count and algorithm`() {
        for (algorithm in OtpAlgorithm.entries) {
            for (digits in Hotp.MIN_DIGITS..Hotp.MAX_DIGITS) {
                for (period in listOf(15, 30, 60)) {
                    val totp = Totp(seeds.getValue(algorithm), algorithm, digits, period)
                    for (now in listOf(0L, 1L, 59L, 1111111109L, 1234567890L)) {
                        val next = nextTotpCode(totp, now)
                        assertEquals("$algorithm/$digits/$period @ $now", totp.generate(now + period), next)
                        assertEquals(digits, next.length)
                    }
                }
            }
        }
    }

    @Test
    fun `next code is the next step's HOTP value at both edges of a step`() {
        val secret = seeds.getValue(OtpAlgorithm.SHA1)
        val hotp = Hotp(secret)
        val totp = Totp(secret)
        // First and last second of step 0, then the first second of step 1.
        assertEquals(hotp.generate(1), nextTotpCode(totp, 0))
        assertEquals(hotp.generate(1), nextTotpCode(totp, 29))
        assertEquals(hotp.generate(2), nextTotpCode(totp, 30))
    }

    @Test
    fun `at the step boundary the next code becomes the current code`() {
        val totp = Totp(seeds.getValue(OtpAlgorithm.SHA256), OtpAlgorithm.SHA256, digits = 7, period = 30)
        for (stepStart in listOf(30L, 60L, 1111111110L)) {
            assertEquals(nextTotpCode(totp, stepStart - 1), totp.generate(stepStart))
        }
    }

    @Test
    fun `snapshot shows the next code only inside the window`() {
        val totp = Totp(seeds.getValue(OtpAlgorithm.SHA1), OtpAlgorithm.SHA1, digits = 8, period = 30)
        // 1111111080 starts a step: 30 seconds left.
        val stepStart = 1111111080L
        for (elapsed in 0..19) {
            val snapshot = totpSnapshot(totp, stepStart + elapsed)
            assertEquals(30 - elapsed, snapshot.secondsRemaining)
            assertNull("elapsed=$elapsed", snapshot.nextCode)
        }
        for (elapsed in 20..29) {
            val snapshot = totpSnapshot(totp, stepStart + elapsed)
            assertEquals(30 - elapsed, snapshot.secondsRemaining)
            assertNotNull("elapsed=$elapsed", snapshot.nextCode)
            assertEquals(totp.generate(stepStart + 30), snapshot.nextCode)
        }
    }

    @Test
    fun `snapshot code and next code match RFC 6238 at 1111111109`() {
        val totp = Totp(seeds.getValue(OtpAlgorithm.SHA1), OtpAlgorithm.SHA1, digits = 8)
        val snapshot = totpSnapshot(totp, 1111111109L)
        assertEquals("07081804", snapshot.code)
        assertEquals(1, snapshot.secondsRemaining)
        // The step after 1111111109 contains 1111111111.
        assertEquals("14050471", snapshot.nextCode)
    }

    @Test
    fun `short periods use half the period as the window`() {
        val totp = Totp(seeds.getValue(OtpAlgorithm.SHA1), period = 10)
        assertNull(totpSnapshot(totp, 4).nextCode) // 6 seconds left
        assertEquals(totp.generate(10), totpSnapshot(totp, 5).nextCode) // 5 seconds left
    }
}
