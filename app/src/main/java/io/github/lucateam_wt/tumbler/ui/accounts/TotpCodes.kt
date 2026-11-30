package io.github.lucateam_wt.tumbler.ui.accounts

import io.github.lucateam_wt.tumbler.domain.otp.Totp

/**
 * The code of the time step after the one that contains [nowSeconds], from the same generator:
 * the code that will be current exactly [Totp.period] seconds later. Pure; the result is
 * display-only and never stored.
 */
internal fun nextTotpCode(totp: Totp, nowSeconds: Long): String =
    totp.generate(nowSeconds + totp.period)

/** What a TOTP card shows at one moment: all values come from the same [nowSeconds]. */
internal data class TotpSnapshot(val code: String, val secondsRemaining: Int, val nextCode: String?)

/**
 * The current code, its seconds left and, in the last [nextCodeWindowSeconds] seconds of the step,
 * the next code ([nextTotpCode]), all derived from one [nowSeconds] so they always agree.
 */
internal fun totpSnapshot(totp: Totp, nowSeconds: Long): TotpSnapshot {
    val secondsRemaining = totp.secondsRemaining(nowSeconds)
    return TotpSnapshot(
        code = totp.generate(nowSeconds),
        secondsRemaining = secondsRemaining,
        nextCode = if (secondsRemaining <= nextCodeWindowSeconds(totp.period)) nextTotpCode(totp, nowSeconds) else null,
    )
}
