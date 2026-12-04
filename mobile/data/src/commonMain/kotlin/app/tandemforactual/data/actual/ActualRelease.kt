package app.tandemforactual.data.actual

/**
 * The Actual releases whose budgeting rules Tandem follows, oldest first. Tandem supports the three latest releases. The
 * code follows the newest; an older release that budgets differently carries its [legacy] rules, and leaving the
 * window removes the entry along with them.
 */
enum class ActualRelease(
    internal val major: Int,
    internal val minor: Int,
    internal val legacy: ActualLegacyRules?,
) {
    ACTUAL_26_11(26, 11, Legacy2611),
    ACTUAL_26_12(26, 12, null),
    ;

    companion object {
        /** The rules for a server reporting [version], such as `26.12.0`: the newest when it isn't known, the oldest below it. */
        fun of(version: String?): ActualRelease {
            val parts = version?.split('.')?.take(2)?.map { it.toIntOrNull() }
            val major = parts?.getOrNull(0)
            val minor = parts?.getOrNull(1)
            if (major == null || minor == null) return entries.last()
            return entries.lastOrNull { it.major < major || (it.major == major && it.minor <= minor) } ?: entries.first()
        }
    }
}
