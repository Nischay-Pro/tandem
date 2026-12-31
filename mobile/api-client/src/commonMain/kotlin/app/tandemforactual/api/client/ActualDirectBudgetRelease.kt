package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease

private const val RELEASE_PREF = "actualRelease"

/**
 * Points schedule dates and percentage splits at the Actual release this budget's server runs: the one the server reported,
 * or the one remembered from the last time when it hasn't been reached since the app started. With neither, dates count as
 * unknown and splits follow [releaseForEdits].
 */
internal fun ActualDirectBudget.followRelease() {
    db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
    val remembered = rememberedVersion()
    val reported = server.knownReleaseOrNull
    if (reported != null && reported.firstVersion != remembered) {
        db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES (?, ?)", RELEASE_PREF, reported.firstVersion)
    }
    val release = reported ?: remembered?.let(ActualRelease::of)
    db.shortMonths = release?.shortMonths
    db.percentSplitsAddUp = releaseForEdits.percentSplitsAddUp
    ruleChanged(db.shortMonths)
}

private fun ActualDirectBudget.rememberedVersion() =
    db.first("SELECT value FROM tandem_prefs WHERE id = ?", RELEASE_PREF)?.get("value") as String?

/** The release edits follow: the server's, else the one this budget remembers, else the newest. */
internal val ActualDirectBudget.releaseForEdits: ActualRelease
    get() = server.knownReleaseOrNull ?: rememberedVersion()?.let(ActualRelease::of) ?: ActualRelease.newest

/** Reads the server's release once if it isn't known yet, then follows it. */
internal suspend fun ActualDirectBudget.learnRelease() {
    server.readRelease()
    locked { followRelease() }
}
