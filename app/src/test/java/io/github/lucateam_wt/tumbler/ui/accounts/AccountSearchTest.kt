package io.github.lucateam_wt.tumbler.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSearchTest {

    private val github = AccountItem.TotpItem("1", "GitHub", "alice@example.com", "123456", 12, 30)
    private val mail = AccountItem.HotpItem("2", "Example Mail", "bob", code = null)
    private val noIssuer = AccountItem.TotpItem("3", "", "carol@work.example", "654321", 3, 30)
    private val broken = AccountItem.UnavailableItem("4", "Bank", "Dana")
    private val vietnamese = AccountItem.TotpItem("5", "Ngân hàng Đông Á", "Phúc", "111111", 20, 30)
    private val all = listOf(github, mail, noIssuer, broken, vietnamese)

    private fun ids(query: String) = filterAccounts(all, query).map { it.id }

    @Test
    fun `empty or blank query keeps every account as the same list`() {
        assertSame(all, filterAccounts(all, ""))
        assertSame(all, filterAccounts(all, "   "))
    }

    @Test
    fun `matches the issuer`() {
        assertEquals(listOf("1"), ids("git"))
        assertEquals(listOf("4"), ids("Bank"))
    }

    @Test
    fun `matches the account name`() {
        assertEquals(listOf("2"), ids("bob"))
        assertEquals(listOf("3"), ids("carol"))
    }

    @Test
    fun `matches either field and keeps the list order`() {
        // "example" is in the GitHub account name, the Mail issuer and carol's account name.
        assertEquals(listOf("1", "2", "3"), ids("example"))
    }

    @Test
    fun `ignores case in query and fields`() {
        assertEquals(listOf("1"), ids("GITHUB"))
        assertEquals(listOf("1"), ids("gItHuB"))
        assertEquals(listOf("4"), ids("dana"))
    }

    @Test
    fun `ignores case of non-ASCII letters`() {
        assertEquals(listOf("5"), ids("đông"))
        assertEquals(listOf("5"), ids("PHÚC"))
    }

    @Test
    fun `surrounding spaces of the query are ignored, inner spaces count`() {
        assertEquals(listOf("1"), ids("  github "))
        assertEquals(listOf("2"), ids("example mail"))
        assertTrue(ids("exam ple").isEmpty())
    }

    @Test
    fun `no match gives an empty list`() {
        assertTrue(ids("zzz").isEmpty())
    }

    @Test
    fun `codes are not searched`() {
        assertTrue(ids("123456").isEmpty())
    }

    @Test
    fun `an empty list stays empty`() {
        assertTrue(filterAccounts(emptyList(), "git").isEmpty())
    }
}
