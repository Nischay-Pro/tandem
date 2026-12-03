package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.ServerVersions

/** The Actual server release Tandem is tested against; older servers get a notice to update. */
internal const val MINIMUM_ACTUAL_VERSION = "26.11.0"

private const val FIRST_CALENDAR_YEAR = 2024
private val THREE_PART_VERSION = Regex("""(\d{1,9})\.(\d{1,9})\.(\d{1,9})""")

/** A three-part version, such as Tandem's 2026.12.4 or Actual's 26.11.0. */
internal data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
}

/** Exactly three numbers, so nightly and development builds of the app never count as releases. */
internal fun parseReleaseVersion(text: String?): ReleaseVersion? {
    val (major, minor, patch) = text?.trim()?.let(THREE_PART_VERSION::matchEntire)?.destructured ?: return null
    return ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
}

/** The release a server build is based on, ignoring a pre-release or build suffix such as -nightly.20261203+abc. */
internal fun parseServerVersion(text: String?): ReleaseVersion? =
    parseReleaseVersion(
        text
            ?.trim()
            ?.removePrefix("v")
            ?.substringBefore('+')
            ?.substringBefore('-'),
    )

internal sealed interface ServerUpdateNotice {
    val version: String

    data class Gateway(
        override val version: String,
    ) : ServerUpdateNotice

    data class Actual(
        override val version: String,
        val minimum: String,
    ) : ServerUpdateNotice
}

/**
 * Notices for a Tandem gateway older than this app's release and an Actual server older than [minimumActual]. Anything
 * unknown or unparseable, including a development or nightly app, stays quiet.
 */
internal fun serverUpdateNotices(
    versions: ServerVersions?,
    appReleaseVersion: String?,
    minimumActual: String = MINIMUM_ACTUAL_VERSION,
): List<ServerUpdateNotice> {
    if (versions == null) return emptyList()
    val app = parseReleaseVersion(appReleaseVersion)?.takeIf { it.major >= FIRST_CALENDAR_YEAR }
    val gateway = parseServerVersion(versions.gateway)?.takeIf { it.major >= FIRST_CALENDAR_YEAR }
    val actual = parseServerVersion(versions.actual)
    val minimum = parseReleaseVersion(minimumActual)
    return listOfNotNull(
        versions.gateway
            ?.takeIf { app != null && gateway != null && gateway < app }
            ?.let { ServerUpdateNotice.Gateway(it.trim().substringBefore('+')) },
        versions.actual
            ?.takeIf { minimum != null && actual != null && actual < minimum }
            ?.let { ServerUpdateNotice.Actual(it.trim(), minimumActual) },
    )
}

/** Reads the server's versions, keeping the last known ones while the server can't say. */
internal suspend fun TandemMobileSession.refreshServerVersions() {
    val latest = apiClient.readServerVersions() ?: return
    val known = serverVersions
    serverVersions = ServerVersions(latest.actual ?: known?.actual, latest.gateway ?: known?.gateway)
}
