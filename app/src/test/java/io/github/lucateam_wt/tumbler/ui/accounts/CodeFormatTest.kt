package io.github.lucateam_wt.tumbler.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Test

class CodeFormatTest {

    @Test
    fun `six digits are split three and three`() {
        assertEquals("123 456", formatCode("123456"))
    }

    @Test
    fun `eight digits are split four and four`() {
        assertEquals("1234 5678", formatCode("12345678"))
    }

    @Test
    fun `seven digits put the shorter group first`() {
        assertEquals("123 4567", formatCode("1234567"))
    }

    @Test
    fun `leading zeros are kept`() {
        assertEquals("007 081", formatCode("007081"))
    }

    @Test
    fun `very short codes are left alone`() {
        assertEquals("123", formatCode("123"))
    }

    @Test
    fun `every supported length keeps all digits in order`() {
        for (code in listOf("123456", "1234567", "12345678")) {
            assertEquals(code, formatCode(code).replace(" ", ""))
            assertEquals(1, formatCode(code).count { it == ' ' })
        }
    }

    @Test
    fun `spoken digits separate every digit`() {
        assertEquals("1 2 3 4 5 6", spokenDigits("123456"))
        assertEquals("0 0 7 0 8 1 8 0", spokenDigits("00708180"))
    }

    @Test
    fun `spoken digits ignore the grouping space`() {
        assertEquals("1 2 3 4 5 6", spokenDigits(formatCode("123456")))
        assertEquals("1 2 3 4 5 6 7", spokenDigits(formatCode("1234567")))
    }

    @Test
    fun `spoken digits of an empty code are empty`() {
        assertEquals("", spokenDigits(""))
    }
}
