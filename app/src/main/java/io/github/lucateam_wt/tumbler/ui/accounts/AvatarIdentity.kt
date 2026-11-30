package io.github.lucateam_wt.tumbler.ui.accounts

import java.text.Normalizer
import java.util.Locale

/**
 * Pure helpers for the round letter avatar of an account card. Nothing is fetched: the avatar is
 * one letter on a color from the app's fixed palette.
 */

/** The text an avatar is made from: the issuer, or the account name when there is no issuer. */
internal fun avatarKey(issuer: String, accountName: String): String =
    issuer.trim().ifEmpty { accountName.trim() }

/**
 * The avatar letter for [key]: its first letter or digit, upper-cased (locale-independent), after
 * NFC normalization so an accented letter typed as two code points stays one ("É", not "E").
 * `null` when [key] has no letter or digit; the card then shows a neutral symbol.
 */
internal fun avatarLetter(key: String): String? {
    val text = Normalizer.normalize(key, Normalizer.Form.NFC)
    var i = 0
    while (i < text.length) {
        val codePoint = text.codePointAt(i)
        if (Character.isLetterOrDigit(codePoint)) {
            return String(Character.toChars(codePoint)).uppercase(Locale.ROOT)
        }
        i += Character.charCount(codePoint)
    }
    return null
}

private const val FNV_OFFSET_BASIS = 0x811C9DC5.toInt()
private const val FNV_PRIME = 0x01000193

/**
 * Index into a palette of [paletteSize] colors for [key]. Deterministic and stable across
 * devices, app versions and locales: FNV-1a (32 bit) over the UTF-8 bytes of the trimmed,
 * NFC-normalized, lower-cased (`Locale.ROOT`) key, reduced modulo [paletteSize]. So "GitHub" and
 * "github " get the same color. Changing this function or the palette order changes every
 * account's color: keep both fixed (JVM tests pin known values).
 */
internal fun avatarToneIndex(key: String, paletteSize: Int): Int {
    require(paletteSize > 0) { "Palette size must be positive, was $paletteSize" }
    val normalized = Normalizer.normalize(key.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
    var hash = FNV_OFFSET_BASIS
    for (byte in normalized.toByteArray(Charsets.UTF_8)) {
        hash = (hash xor (byte.toInt() and 0xFF)) * FNV_PRIME
    }
    return Integer.remainderUnsigned(hash, paletteSize)
}
