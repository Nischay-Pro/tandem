package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LinkVersionsTest {
    private fun outcome(
        watch: Pair<Int, Int>,
        phone: Pair<Int, Int>,
    ): String {
        val w = VersionRange(watch.first, watch.second)
        val p = VersionRange(phone.first, phone.second)
        return commonVersion(w, p)?.toString() ?: versionError(w, p).name
    }

    @Test
    fun theNewestSharedVersionWins() {
        val matrix =
            listOf(
                (1 to 1) to (1 to 1) to "1",
                (1 to 3) to (2 to 5) to "3",
                (2 to 5) to (1 to 3) to "3",
                (1 to 4) to (4 to 4) to "4",
                (3 to 3) to (1 to 5) to "3",
                (2 to 2) to (1 to 1) to "UPDATE_PHONE",
                (4 to 6) to (1 to 3) to "UPDATE_PHONE",
                (1 to 1) to (2 to 2) to "UPDATE_WATCH",
                (1 to 3) to (4 to 6) to "UPDATE_WATCH",
            )
        matrix.forEach { (sides, expected) -> assertEquals(expected, outcome(sides.first, sides.second), "$sides") }
    }

    @Test
    fun rangesMustStartAtOneOrMoreAndNotRunBackwards() {
        assertFailsWith<IllegalArgumentException> { VersionRange(0, 1) }
        assertFailsWith<IllegalArgumentException> { VersionRange(3, 2) }
        assertEquals(listOf(LINK_VERSION, LINK_VERSION), currentLinkVersions.toList())
        assertEquals(false, isVersionList(listOf(1)))
        assertEquals(false, isVersionList(listOf(2, 1)))
        assertEquals(true, isVersionList(listOf(1, 2)))
    }
}
