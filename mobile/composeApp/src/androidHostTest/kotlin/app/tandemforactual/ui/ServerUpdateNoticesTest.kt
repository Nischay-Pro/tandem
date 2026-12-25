package app.tandemforactual.ui

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.ui.core.session.MINIMUM_ACTUAL_VERSION
import app.tandemforactual.ui.core.session.NewerActual
import app.tandemforactual.ui.core.session.ReleaseVersion
import app.tandemforactual.ui.core.session.SUPPORTED_ACTUAL_RELEASES
import app.tandemforactual.ui.core.session.ServerUpdateNotice
import app.tandemforactual.ui.core.session.TandemBuild
import app.tandemforactual.ui.core.session.actualUnsupported
import app.tandemforactual.ui.core.session.newerActual
import app.tandemforactual.ui.core.session.parseActualVersion
import app.tandemforactual.ui.core.session.parseReleaseVersion
import app.tandemforactual.ui.core.session.parseTandemBuild
import app.tandemforactual.ui.core.session.serverUpdateNotices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val TWO_RELEASES = listOf("26.11.0", "26.12.0")

class ServerUpdateNoticesTest {
    private fun gatewayNotice(
        gateway: String?,
        app: String?,
    ) = serverUpdateNotices(ServerVersions(null, gateway), app).isNotEmpty()

    @Test
    fun releaseVersionsAreExactlyThreeNumbers() {
        assertEquals(ReleaseVersion(2026, 12, 4), parseReleaseVersion(" 2026.12.4 "))
        assertEquals(ReleaseVersion(26, 11, 0), parseReleaseVersion("26.11.0"))
        for (text in listOf(null, "", "dev", "2026.12", "2026.12.3-nightly.5", "2026.12.4.1", "v2026.12.4", "a.b.c")) {
            assertNull(parseReleaseVersion(text), text)
        }
    }

    @Test
    fun tandemBuildsAreReleasesNightliesOrLocalBuilds() {
        assertEquals(TandemBuild(ReleaseVersion(2026, 12, 5)), parseTandemBuild("2026.12.5"))
        assertEquals(TandemBuild(ReleaseVersion(2026, 12, 5), nightlyRun = 412), parseTandemBuild("2026.12.5-nightly.412"))
        assertEquals(TandemBuild(ReleaseVersion(2026, 1, 0), local = true), parseTandemBuild(" 2026.1.0-local "))
        val unknown = listOf(null, "dev", "1.0.0", "2026.13.1", "2026.0.1", "2026.12.03-nightly.412", "2026.12.5-nightly", "2026.12.5-beta")
        for (text in unknown + "1999.1.1") assertNull(parseTandemBuild(text), text)
    }

    @Test
    fun preReleasesComeAfterThePreviousReleaseAndBeforeTheirOwn() {
        val ordered = listOf("2026.12.4", "2026.12.5-nightly.7", "2026.12.5-nightly.8", "2026.12.5", "2026.12.6-local", "2027.1.0")
        val builds = ordered.map { parseTandemBuild(it)!! }
        for ((index, older) in builds.withIndex()) {
            for (newer in builds.drop(index + 1)) {
                assertTrue(older.isOlderThan(newer), "$older < $newer")
                assertTrue(!newer.isOlderThan(older), "$newer > $older")
            }
            assertTrue(!older.isOlderThan(older), "$older")
        }
        assertTrue(parseTandemBuild("2026.12.5-local")!!.isOlderThan(parseTandemBuild("2026.12.5")!!))
        assertTrue(!parseTandemBuild("2026.12.5-local")!!.isOlderThan(parseTandemBuild("2026.12.5-nightly.8")!!))
        assertTrue(!parseTandemBuild("2026.12.5-nightly.8")!!.isOlderThan(parseTandemBuild("2026.12.5-local")!!))
    }

    @Test
    fun actualVersionsIgnoreTheirSuffix() {
        assertEquals(ReleaseVersion(25, 9, 1), parseActualVersion("v25.9.1"))
        assertEquals(ReleaseVersion(26, 12, 0), parseActualVersion("26.12.0-nightly+abc"))
        assertNull(parseActualVersion("edge"))
    }

    @Test
    fun versionsCompareNumerically() {
        assertTrue(ReleaseVersion(2026, 9, 9) < ReleaseVersion(2026, 10, 0))
        assertTrue(ReleaseVersion(2026, 12, 10) > ReleaseVersion(2026, 12, 9))
        assertTrue(ReleaseVersion(2025, 12, 9) < ReleaseVersion(2026, 1, 0))
    }

    @Test
    fun releasesCompareByNumber() {
        assertEquals(
            listOf(ServerUpdateNotice.Gateway("2026.12.3")),
            serverUpdateNotices(ServerVersions(MINIMUM_ACTUAL_VERSION, "2026.12.3"), "2026.12.4", TWO_RELEASES),
        )
        assertTrue(gatewayNotice("2026.11.9", "2026.12.0"))
        for (gateway in listOf("2026.12.4", "2026.12.5", "2027.1.0")) assertTrue(!gatewayNotice(gateway, "2026.12.4"), gateway)
    }

    @Test
    fun nightliesAndLocalBuildsCompareByTheReleaseTheyPrecede() {
        assertTrue(gatewayNotice("2026.12.5-nightly.380", "2026.12.5-nightly.412"))
        assertTrue(!gatewayNotice("2026.12.5-nightly.412", "2026.12.5-nightly.412"))
        assertTrue(!gatewayNotice("2026.12.6-nightly.413", "2026.12.5-nightly.412"))
        assertTrue(gatewayNotice("2026.12.5-nightly.412", "2026.12.5"))
        assertTrue(!gatewayNotice("2026.12.6-nightly.413", "2026.12.5"))
        assertTrue(gatewayNotice("2026.12.4", "2026.12.5-nightly.412"))
        assertTrue(!gatewayNotice("2026.12.5", "2026.12.5-nightly.412"))
        assertTrue(gatewayNotice("2026.12.4", "2026.12.5-local"))
        assertTrue(!gatewayNotice("2026.12.5-local", "2026.12.5-nightly.412"))
        assertTrue(!gatewayNotice("2026.12.5-nightly.412", "2026.12.5-local"))
    }

    @Test
    fun unknownVersionsStayQuiet() {
        assertEquals(emptyList(), serverUpdateNotices(null, "2026.12.4"))
        for (gateway in listOf(null, "dev", "", "1.0.0")) assertTrue(!gatewayNotice(gateway, "2026.12.4"), gateway)
        for (app in listOf(null, "", "1.0.0", "dev", "1.0.0-local")) assertTrue(!gatewayNotice("2026.11.0", app), app)
        for (actual in listOf("dev", "", "edge")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(actual, null), "2026.12.4"), actual)
        }
        assertEquals(emptyList(), serverUpdateNotices(ServerVersions("1.0.0", null), null, supportedActual = listOf("latest")))
    }

    @Test
    fun anActualServerBelowTheTestedReleaseIsReported() {
        assertEquals(
            listOf(ServerUpdateNotice.Actual("25.12.1", MINIMUM_ACTUAL_VERSION)),
            serverUpdateNotices(ServerVersions("25.12.1", null), null),
        )
        assertEquals(
            listOf(ServerUpdateNotice.Gateway("2026.11.0"), ServerUpdateNotice.Actual("26.10.0", "26.10.1")),
            serverUpdateNotices(ServerVersions("26.10.0", "2026.11.0"), "2026.12.0", supportedActual = listOf("26.10.1")),
        )
        for (actual in listOf(MINIMUM_ACTUAL_VERSION, "26.11.1", "26.12.0-nightly", "27.1.0")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(actual, null), null, TWO_RELEASES), actual)
        }
    }

    @Test
    fun aReleaseIsListedAsSupportedOnlyOnceItIsAnnounced() {
        assertEquals(ActualRelease.announcedReleases.map { it.firstVersion }, SUPPORTED_ACTUAL_RELEASES)
        assertEquals(ActualRelease.ACTUAL_27_1.announced, "27.1.0" in SUPPORTED_ACTUAL_RELEASES)
    }

    @Test
    fun theOldestReleaseOfAFullWindowIsToldItsSupportEndsSoon() {
        val window = listOf("26.11.0", "26.12.0", "26.13.0")

        fun notices(
            actual: String,
            supported: List<String> = window,
        ) = serverUpdateNotices(ServerVersions(actual, null), null, supported)
        assertEquals(listOf(ServerUpdateNotice.ActualEndingSoon("26.11.4", "26.12.0")), notices("26.11.4"))
        assertEquals(listOf(ServerUpdateNotice.Actual("26.10.0", "26.11.0")), notices("26.10.0"))
        assertEquals(emptyList(), notices("26.12.0"))
        assertEquals(emptyList(), notices("26.11.4", window.take(2)))
    }

    @Test
    fun onlyAReleaseAfterEveryCheckedOneIsNewer() {
        fun newer(actual: String?) = newerActual(ServerVersions(actual, null), "26.12.0")
        assertEquals(NewerActual("27.1.0", "26.12"), newer("27.1.0"))
        assertEquals(NewerActual("26.13.2", "26.12"), newer(" v26.13.2 "))
        assertEquals(NewerActual("27.1.0", "26.12"), newer("27.1.0-nightly.20261222+abc"))
        for (actual in listOf(null, "", "edge", "27.1", "26.12.0", "26.12.4", "26.12.0-nightly", "26.11.0", "25.13.0")) {
            assertNull(newer(actual), actual)
        }
        assertNull(newerActual(null))
        assertNull(newerActual(ServerVersions(SUPPORTED_ACTUAL_RELEASES.last(), null)))
        assertTrue(!actualUnsupported(ServerVersions("99.1.0", null)))
    }

    @Test
    fun onlyAnUnsupportedActualServerLocksEditing() {
        assertTrue(actualUnsupported(ServerVersions("25.12.1", null)))
        assertTrue(!actualUnsupported(ServerVersions(MINIMUM_ACTUAL_VERSION, null)))
        assertTrue(!actualUnsupported(ServerVersions(null, "2026.12.4")))
        assertTrue(!actualUnsupported(null))
    }
}
