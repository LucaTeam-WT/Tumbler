package io.github.lucateam_wt.tumbler.ui.accounts

/**
 * Groups [code] for easier reading: `123456` becomes `123 456`, `12345678` becomes
 * `1234 5678` and a 7-digit code becomes `123 4567`.
 */
fun formatCode(code: String): String {
    val firstGroup = code.length / 2
    return if (code.length < 4) code else "${code.take(firstGroup)} ${code.drop(firstGroup)}"
}

/**
 * [code] with a space between every character, so a screen reader reads it digit by digit
 * ("1 2 3 4 5 6") instead of as one large number. Spaces already in [code] are dropped first.
 */
internal fun spokenDigits(code: String): String =
    code.filterNot { it.isWhitespace() }.toList().joinToString(" ")
