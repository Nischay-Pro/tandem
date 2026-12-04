package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.api.client.readServerVersions
import app.tandemforactual.data.actual.ActualRelease

/** The first version of each Actual release Tandem supports, oldest first. */
internal val SUPPORTED_ACTUAL_RELEASES = ActualRelease.entries.map { it.firstVersion }

/** The oldest Actual server Tandem supports; an older one gets a notice to update and can't be changed from Tandem. */
internal val MINIMUM_ACTUAL_VERSION = SUPPORTED_ACTUAL_RELEASES.first()

private const val FIRST_CALENDAR_YEAR = 2024
private const val LAST_DAY = 31
private val THREE_PART_VERSION = Regex("""(\d{1,9})\.(\d{1,9})\.(\d{1,9})""")
private val NIGHTLY_VERSION = Regex("""(\d{4})\.(\d{1,2})\.(\d{1,2})-nightly(\.\d+)?""")
private val ISO_DATE = Regex("""(\d{4})-(\d{2})-(\d{2})""")

/** A three-part version, such as Tandem's 2026.12.4 or Actual's 26.11.0. */
internal data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
}

/** A Tandem app or gateway build: a release such as 2026.12.5, or a nightly such as 2026.12.03-nightly.412. */
internal sealed interface TandemBuild {
    /** The earliest and latest day, as yyyymmdd, the build can be from. */
    val earliestDay: Int
    val latestDay: Int

    data class Release(
        val version: ReleaseVersion,
    ) : TandemBuild {
        override val earliestDay = dayNumber(version.major, version.minor, 1)
        override val latestDay = dayNumber(version.major, version.minor, LAST_DAY)
    }

    data class Nightly(
        val day: Int,
    ) : TandemBuild {
        override val earliestDay = day
        override val latestDay = day
    }
}

private fun dayNumber(
    year: Int,
    month: Int,
    day: Int,
) = year * 10_000 + month * 100 + day

private fun validDay(
    year: Int,
    month: Int,
    day: Int,
): Int? = dayNumber(year, month, day).takeIf { year >= FIRST_CALENDAR_YEAR && month in 1..12 && day in 1..LAST_DAY }

/** Exactly three numbers. */
internal fun parseReleaseVersion(text: String?): ReleaseVersion? {
    val (major, minor, patch) = text?.trim()?.let(THREE_PART_VERSION::matchEntire)?.destructured ?: return null
    return ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
}

/** A release or nightly Tandem version; "dev" and anything else is unknown. */
internal fun parseTandemBuild(text: String?): TandemBuild? {
    val trimmed = text?.trim() ?: return null
    NIGHTLY_VERSION.matchEntire(trimmed)?.destructured?.let { (year, month, date) ->
        return validDay(year.toInt(), month.toInt(), date.toInt())?.let { TandemBuild.Nightly(it) }
    }
    val release = parseReleaseVersion(trimmed) ?: return null
    return TandemBuild.Release(release).takeIf { validDay(release.major, release.minor, 1) != null }
}

/** The day of an ISO date such as 2026-12-06 or 2026-12-06T08:23:00Z, as yyyymmdd. */
internal fun parseBuildDate(text: String?): Int? {
    val (year, month, date) =
        text
            ?.trim()
            ?.take(10)
            ?.let(ISO_DATE::matchEntire)
            ?.destructured ?: return null
    return validDay(year.toInt(), month.toInt(), date.toInt())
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

/**
 * Whether the gateway is certainly older than the app: release against release by number, otherwise by build day, where
 * a release without a build date could be from any day of its month.
 */
internal fun gatewayIsOlder(
    gateway: TandemBuild,
    gatewayBuildDay: Int?,
    app: TandemBuild,
): Boolean =
    when {
        gateway is TandemBuild.Release && app is TandemBuild.Release -> gateway.version < app.version
        else -> (gatewayBuildDay ?: gateway.latestDay) < app.earliestDay
    }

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
 * and one on the oldest release of a full window of [window] releases. Anything unknown or unparseable, including
 * development builds, stays quiet.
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
    val gatewayOutdated = app != null && gateway != null && gatewayIsOlder(gateway, parseBuildDate(versions.gatewayBuildDate), app)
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

/** Whether Tandem no longer supports the server's Actual release, which makes the budget read-only. */
internal fun actualUnsupported(versions: ServerVersions?): Boolean =
    serverUpdateNotices(versions, null).any { it is ServerUpdateNotice.Actual }

/** Reads the server's versions, keeping the last known ones while the server can't say. */
internal suspend fun TandemMobileSession.refreshServerVersions() {
    val latest = apiClient.readServerVersions() ?: return
    val known = serverVersions
    serverVersions =
        ServerVersions(
            latest.actual ?: known?.actual,
            latest.gateway ?: known?.gateway,
            latest.gatewayBuildDate ?: known?.gatewayBuildDate.takeIf { latest.gateway == null },
        )
}
