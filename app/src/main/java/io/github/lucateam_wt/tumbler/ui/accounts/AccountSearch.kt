package io.github.lucateam_wt.tumbler.ui.accounts

/**
 * The accounts whose issuer or account name contains [query], ignoring case, in their original
 * order. Surrounding spaces of [query] are ignored; a blank query keeps every account (the same
 * list instance). Runs in memory on the list already shown; the query is never stored or logged.
 */
internal fun filterAccounts(accounts: List<AccountItem>, query: String): List<AccountItem> {
    val needle = query.trim()
    if (needle.isEmpty()) return accounts
    return accounts.filter {
        it.issuer.contains(needle, ignoreCase = true) || it.accountName.contains(needle, ignoreCase = true)
    }
}
