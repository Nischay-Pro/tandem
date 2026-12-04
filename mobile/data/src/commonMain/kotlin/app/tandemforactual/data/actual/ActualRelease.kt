package app.tandemforactual.data.actual

/**
 * The Actual releases whose budgeting rules Tandem follows, oldest first. Tandem supports the three latest releases: a
 * behaviour that changed between them follows the release the server runs, and a release that leaves the window goes
 * with its rules.
 */
enum class ActualRelease(
    private val major: Int,
    private val minor: Int,
) {
    ACTUAL_26_11(26, 11),
    ACTUAL_26_12(26, 12),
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
