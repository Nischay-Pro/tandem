package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.api.client.readServerVersions
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.ui.core.MONTHS_PER_YEAR

/** The first version of each Actual release Tandem supports, oldest first. */
internal val SUPPORTED_ACTUAL_RELEASES = ActualRelease.announcedReleases.map { it.firstVersion }

/** The oldest Actual server Tandem supports; an older one gets a notice to update and can't be changed from Tandem. */
internal val MINIMUM_ACTUAL_VERSION = SUPPORTED_ACTUAL_RELEASES.first()

private const val FIRST_CALENDAR_YEAR = 2024
private val THREE_PART_VERSION = Regex("""(\d{1,9})\.(\d{1,9})\.(\d{1,9})""")
private val TANDEM_VERSION = Regex("""(\d{4})\.([1-9]\d?)\.(0|[1-9]\d{0,8})(?:-nightly\.(\d{1,9})|(-local))?""")

/** A three-part version, such as Tandem's 2026.12.4 or Actual's 26.11.0. */
internal data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
}

/**
 * A Tandem app or gateway build: a release such as 2026.12.5, or a build made before it, such as the nightly
 * 2026.12.5-nightly.412 or the local build 2026.12.5-local, which come after 2026.12.4.
 */
internal data class TandemBuild(
    val release: ReleaseVersion,
    val nightlyRun: Int? = null,
    val local: Boolean = false,
) {
    val preRelease: Boolean
        get() = nightlyRun != null || local

    /** Whether this build certainly came before [other]; a local build and a nightly of the same release can't be ordered. */
    fun isOlderThan(other: TandemBuild): Boolean =
        when {
            release != other.release -> release < other.release
            !other.preRelease -> preRelease
            nightlyRun != null && other.nightlyRun != null -> nightlyRun < other.nightlyRun
            else -> false
        }
}

/** Exactly three numbers. */
internal fun parseReleaseVersion(text: String?): ReleaseVersion? {
    val (major, minor, patch) = text?.trim()?.let(THREE_PART_VERSION::matchEntire)?.destructured ?: return null
    return ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
}

/** A release, nightly or local Tandem version; anything else is unknown. */
internal fun parseTandemBuild(text: String?): TandemBuild? {
    val (year, month, patch, run, local) = text?.trim()?.let(TANDEM_VERSION::matchEntire)?.destructured ?: return null
    if (year.toInt() < FIRST_CALENDAR_YEAR || month.toInt() > MONTHS_PER_YEAR) return null
    return TandemBuild(ReleaseVersion(year.toInt(), month.toInt(), patch.toInt()), run.toIntOrNull(), local.isNotEmpty())
}

/** Actual's version, ignoring a pre-release or build suffix. */
internal fun parseActualVersion(text: String?): ReleaseVersion? =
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

    /** Tandem no longer supports this Actual server, so the budget is read-only until it is updated. */
    data class Actual(
        override val version: String,
        val minimum: String,
    ) : ServerUpdateNotice

    /** The next Actual release Tandem adds drops this server's release; updating to [next] keeps it supported. */
    data class ActualEndingSoon(
        override val version: String,
        val next: String,
    ) : ServerUpdateNotice
}

/**
 * Notices for a Tandem gateway older than this app, an Actual server older than every release in [supportedActual],
 * and one on the oldest release of a full window of [window] releases. Anything unknown or unparseable stays quiet.
 */
internal fun serverUpdateNotices(
    versions: ServerVersions?,
    appVersion: String?,
    supportedActual: List<String> = SUPPORTED_ACTUAL_RELEASES,
    window: Int = ActualRelease.SUPPORTED_RELEASES,
): List<ServerUpdateNotice> {
    if (versions == null) return emptyList()
    val app = parseTandemBuild(appVersion)
    val gateway = parseTandemBuild(versions.gateway)
    val actual = parseActualVersion(versions.actual)
    val supported = supportedActual.map { parseReleaseVersion(it) }
    val minimum = supported.firstOrNull()
    val next = supported.getOrNull(1)?.takeIf { supported.size >= window }
    val gatewayOutdated = app != null && gateway != null && gateway.isOlderThan(app)
    val version = versions.actual?.trim()
    return listOfNotNull(
        versions.gateway?.takeIf { gatewayOutdated }?.let { ServerUpdateNotice.Gateway(it.trim()) },
        version
            ?.takeIf { minimum != null && actual != null && actual < minimum }
            ?.let { ServerUpdateNotice.Actual(it, supportedActual.first()) },
        version
            ?.takeIf { minimum != null && next != null && actual != null && actual >= minimum && actual < next }
            ?.let { ServerUpdateNotice.ActualEndingSoon(it, supportedActual[1]) },
    )
}

/** A server on Actual [version], from a release after [checked], the newest one Tandem was checked with. */
internal data class NewerActual(
    val version: String,
    val checked: String,
)

/**
 * The server's Actual version when its release is newer than every one Tandem follows, pre-releases of it included.
 * Later patches of a known release aren't, and an unreadable version isn't known to be.
 */
internal fun newerActual(
    versions: ServerVersions?,
    newestChecked: String = SUPPORTED_ACTUAL_RELEASES.last(),
): NewerActual? {
    val actual = parseActualVersion(versions?.actual) ?: return null
    val checked = parseReleaseVersion(newestChecked) ?: return null
    if (compareValuesBy(actual, checked, { it.major }, { it.minor }) <= 0) return null
    return NewerActual("${actual.major}.${actual.minor}.${actual.patch}", "${checked.major}.${checked.minor}")
}

/** Whether Tandem no longer supports the server's Actual release, which makes the budget read-only. */
internal fun actualUnsupported(versions: ServerVersions?): Boolean =
    serverUpdateNotices(versions, null).any { it is ServerUpdateNotice.Actual }

/** What this session's server does in a month too short for a date, from the Actual version it reported. */
internal fun TandemMobileSession.shortMonths(): ShortMonths = ActualRelease.of(serverVersions?.actual).shortMonths

/** Reads the server's versions, keeping the last known ones from the same server while it can't say. */
internal suspend fun TandemMobileSession.refreshServerVersions() {
    val server = apiClient.currentServerUrl
    val latest = apiClient.readServerVersions() ?: return
    serverVersions = mergeServerVersions(serverVersions.takeIf { serverVersionsServer == server }, latest)
    serverVersionsServer = server
}

/**
 * The latest versions, keeping the last known ones from [known] while the server can't say. The Tandem gateway is
 * forgotten only when the server definitely answered that it runs none, so a timeout or a busy proxy doesn't hide it.
 */
internal fun mergeServerVersions(
    known: ServerVersions?,
    latest: ServerVersions,
): ServerVersions {
    val kept = known.takeUnless { latest.gatewayAbsent || latest.gateway != null }
    return ServerVersions(
        latest.actual ?: known?.actual,
        latest.gateway ?: kept?.gateway,
        latest.gatewayBuildDate ?: kept?.gatewayBuildDate,
        latest.gatewayAbsent,
    )
}
