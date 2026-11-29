package io.github.lucateam_wt.tumbler.settings

/**
 * How long the app may stay in the background before the app lock asks again ("Lock after" in
 * Settings), measured from the moment the app went to the background.
 *
 * @property storedValue how the choice is written to the settings file; stable across renames.
 * @property millis the time in the background after which the app is locked; 0 locks on every return.
 */
enum class LockTimeout(val storedValue: String, val millis: Long) {
    IMMEDIATELY("immediately", 0L),
    SECONDS_30("30s", 30_000L),
    MINUTE_1("1m", 60_000L),
    MINUTES_5("5m", 300_000L),
    ;

    companion object {
        /** The choice of a fresh install. */
        val DEFAULT = MINUTE_1

        /**
         * The choice for a stored value: a missing value means [DEFAULT]; a value this version does
         * not know (a damaged file, or one written by a newer version) means [IMMEDIATELY], the
         * most protective choice.
         */
        fun fromStoredValue(value: String?): LockTimeout = when (value) {
            null -> DEFAULT
            else -> entries.firstOrNull { it.storedValue == value } ?: IMMEDIATELY
        }
    }
}
