package io.github.lucateam_wt.tumbler.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarIdentityTest {

    @Test
    fun `key is the issuer, or the account name without an issuer`() {
        assertEquals("Example", avatarKey("Example", "alice"))
        assertEquals("alice@example.com", avatarKey("", "alice@example.com"))
        assertEquals("bob", avatarKey("   ", " bob "))
    }

    @Test
    fun `letter is the first letter, upper-cased`() {
        assertEquals("E", avatarLetter("example"))
        assertEquals("G", avatarLetter("GitHub"))
        assertEquals("Đ", avatarLetter("đà nẵng"))
    }

    @Test
    fun `letter skips leading symbols and spaces and accepts digits`() {
        assertEquals("A", avatarLetter("  @alice"))
        assertEquals("3", avatarLetter("365 Mail"))
    }

    @Test
    fun `a decomposed accent stays on its letter`() {
        // "e" followed by a combining acute accent.
        assertEquals("É", avatarLetter("école"))
    }

    @Test
    fun `a letter outside the basic plane is kept whole`() {
        // U+1D400 MATHEMATICAL BOLD CAPITAL A is a letter encoded as a surrogate pair.
        assertEquals("𝐀", avatarLetter("𝐀bc"))
    }

    @Test
    fun `upper-casing does not depend on the locale`() {
        // Locale.ROOT: "i" becomes "I", never the Turkish dotted capital.
        assertEquals("I", avatarLetter("issuer"))
    }

    @Test
    fun `no letter or digit gives null`() {
        assertNull(avatarLetter(""))
        assertNull(avatarLetter("  -- ! "))
    }

    @Test
    fun `tone index is deterministic and in range`() {
        val keys = listOf("Example", "GitHub", "Google", "Đà Nẵng", "", "a", "alice@example.com")
        for (key in keys) {
            val index = avatarToneIndex(key, 8)
            assertTrue("$key -> $index", index in 0 until 8)
            assertEquals(index, avatarToneIndex(key, 8))
        }
    }

    @Test
    fun `tone index ignores case and surrounding spaces`() {
        assertEquals(avatarToneIndex("GitHub", 8), avatarToneIndex(" github ", 8))
        assertEquals(avatarToneIndex("école", 8), avatarToneIndex("école", 8))
    }

    @Test
    fun `tone index is pinned for known keys so colors never move between versions`() {
        // FNV-1a 32-bit over UTF-8 of the normalized key, unsigned modulo 8.
        assertEquals(fnv1aMod("example", 8), avatarToneIndex("Example", 8))
        assertEquals(fnv1aMod("github", 8), avatarToneIndex("GitHub", 8))
        assertEquals(PINNED_EXAMPLE, avatarToneIndex("Example", 8))
        assertEquals(PINNED_GITHUB, avatarToneIndex("GitHub", 8))
        assertEquals(PINNED_EMPTY, avatarToneIndex("", 8))
    }

    @Test
    fun `different issuers use more than one color`() {
        val used = listOf("Example", "GitHub", "Google", "Mail", "Bank", "Shop", "Cloud", "Work", "Forum", "Game")
            .map { avatarToneIndex(it, 8) }
            .toSet()
        assertTrue("only $used", used.size >= 4)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `palette size must be positive`() {
        avatarToneIndex("Example", 0)
    }

    /** Independent reference implementation of FNV-1a 32 bit. */
    private fun fnv1aMod(text: String, size: Int): Int {
        var hash = 0x811C9DC5L
        for (b in text.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (b.toLong() and 0xFF)
            hash = (hash * 0x01000193L) and 0xFFFFFFFFL
        }
        return (hash % size).toInt()
    }

    private companion object {
        // Computed once with the reference fnv1aMod and pinned: they must never change.
        const val PINNED_EXAMPLE = 1
        const val PINNED_GITHUB = 2
        const val PINNED_EMPTY = 5 // 0x811C9DC5 % 8 = 5
    }
}
