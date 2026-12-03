package app.tandemforactual.ui

import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.ui.core.session.MINIMUM_ACTUAL_VERSION
import app.tandemforactual.ui.core.session.ReleaseVersion
import app.tandemforactual.ui.core.session.ServerUpdateNotice
import app.tandemforactual.ui.core.session.parseReleaseVersion
import app.tandemforactual.ui.core.session.parseServerVersion
import app.tandemforactual.ui.core.session.serverUpdateNotices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerUpdateNoticesTest {
    @Test
    fun releaseVersionsAreExactlyThreeNumbers() {
        assertEquals(ReleaseVersion(2026, 12, 4), parseReleaseVersion(" 2026.12.4 "))
        assertEquals(ReleaseVersion(26, 11, 0), parseReleaseVersion("26.11.0"))
        for (text in listOf(null, "", "dev", "2026.12", "2026.12.03-nightly.5", "2026.12.4.1", "v2026.12.4", "a.b.c")) {
            assertNull(parseReleaseVersion(text), text)
        }
    }

    @Test
    fun serverVersionsIgnoreTheirBuildSuffix() {
        assertEquals(ReleaseVersion(2026, 12, 4), parseServerVersion("2026.12.4-nightly.20261203+0123456789ab"))
        assertEquals(ReleaseVersion(2026, 12, 4), parseServerVersion("2026.12.4+0123456789ab"))
        assertEquals(ReleaseVersion(25, 9, 1), parseServerVersion("v25.9.1"))
        assertNull(parseServerVersion("nightly.20261203+0123456789ab"))
        assertNull(parseServerVersion("dev"))
        assertNull(parseServerVersion(null))
    }

    @Test
    fun versionsCompareNumerically() {
        assertTrue(ReleaseVersion(2026, 9, 9) < ReleaseVersion(2026, 10, 0))
        assertTrue(ReleaseVersion(2026, 12, 10) > ReleaseVersion(2026, 12, 9))
        assertTrue(ReleaseVersion(2025, 12, 9) < ReleaseVersion(2026, 1, 0))
        assertEquals(0, ReleaseVersion(26, 11, 0).compareTo(ReleaseVersion(26, 11, 0)))
    }

    @Test
    fun anOlderGatewayIsReported() {
        assertEquals(
            listOf(ServerUpdateNotice.Gateway("2026.11.2-nightly.20261120")),
            serverUpdateNotices(ServerVersions(MINIMUM_ACTUAL_VERSION, "2026.11.2-nightly.20261120+0123456789ab"), "2026.12.4"),
        )
        assertEquals(
            listOf(ServerUpdateNotice.Gateway("2026.12.3")),
            serverUpdateNotices(ServerVersions(null, "2026.12.3"), "2026.12.4"),
        )
    }

    @Test
    fun aCurrentOrNewerGatewayStaysQuiet() {
        for (gateway in listOf("2026.12.4", "2026.12.4-nightly.20261203+abc", "2026.12.5", "2027.1.0")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(null, gateway), "2026.12.4"), gateway)
        }
    }

    @Test
    fun unknownVersionsStayQuiet() {
        assertEquals(emptyList(), serverUpdateNotices(null, "2026.12.4"))
        for (gateway in listOf(null, "dev", "nightly.20261120+abc", "1.0.0", "")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(null, gateway), "2026.12.4"), gateway)
        }
        for (app in listOf(null, "0.1.0", "2026.12.03-nightly.5", "dev")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(null, "2026.11.0"), app), app)
        }
        for (actual in listOf("dev", "", "edge")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(actual, null), "2026.12.4"), actual)
        }
        assertEquals(emptyList(), serverUpdateNotices(ServerVersions("1.0.0", null), null, minimumActual = "latest"))
    }

    @Test
    fun anActualServerBelowTheTestedReleaseIsReported() {
        assertEquals(
            listOf(ServerUpdateNotice.Actual("25.12.1", MINIMUM_ACTUAL_VERSION)),
            serverUpdateNotices(ServerVersions("25.12.1", null), null),
        )
        assertEquals(
            listOf(ServerUpdateNotice.Gateway("2026.11.0"), ServerUpdateNotice.Actual("26.10.0", "26.10.1")),
            serverUpdateNotices(ServerVersions("26.10.0", "2026.11.0"), "2026.12.0", minimumActual = "26.10.1"),
        )
        for (actual in listOf(MINIMUM_ACTUAL_VERSION, "26.11.1", "26.12.0-nightly", "27.1.0")) {
            assertEquals(emptyList(), serverUpdateNotices(ServerVersions(actual, null), null), actual)
        }
    }
}
