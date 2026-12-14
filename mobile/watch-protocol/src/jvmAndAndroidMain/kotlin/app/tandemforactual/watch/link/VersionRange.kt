package app.tandemforactual.watch.link

/** The link versions one side speaks, from [min] to [max]. */
class VersionRange(
    val min: Int,
    val max: Int,
) {
    init {
        require(min in 1..max) { "A version range runs from 1 or more up to at least its start." }
    }

    internal fun toList(): List<Int> = listOf(min, max)
}

/** The versions this build speaks. */
val currentLinkVersions: VersionRange = VersionRange(LINK_VERSION, LINK_VERSION)

internal fun isVersionList(versions: List<Int>): Boolean = versions.size == 2 && versions[0] in 1..versions[1]

internal fun List<Int>.toVersionRange(): VersionRange = VersionRange(this[0], this[1])

/** The newest version both sides speak, or null when they share none. */
internal fun commonVersion(
    watch: VersionRange,
    phone: VersionRange,
): Int? = minOf(watch.max, phone.max).takeIf { it >= maxOf(watch.min, phone.min) }

/** Which side needs updating when [commonVersion] finds nothing. */
internal fun versionError(
    watch: VersionRange,
    phone: VersionRange,
): ErrorCode = if (watch.min > phone.max) ErrorCode.UPDATE_PHONE else ErrorCode.UPDATE_WATCH
