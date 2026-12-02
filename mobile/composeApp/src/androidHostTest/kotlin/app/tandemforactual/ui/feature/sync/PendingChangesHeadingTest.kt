package app.tandemforactual.ui.feature.sync

import kotlin.test.Test
import kotlin.test.assertEquals

class PendingChangesHeadingTest {
    @Test
    fun changesNeedingReviewAreNeverReportedAsInActual() {
        assertEquals("Nothing waiting to sync.", pendingChangesTitle(pendingCount = 0, reviewCount = 1))
        assertEquals("One change needs review before it can reach Actual.", pendingChangesDetail(pendingCount = 0, reviewCount = 1))
        assertEquals("3 changes need review before they can reach Actual.", pendingChangesDetail(pendingCount = 0, reviewCount = 3))
    }

    @Test
    fun waitingChangesAndAnEmptyQueueKeepTheirMessages() {
        assertEquals("Pending changes.", pendingChangesTitle(pendingCount = 2, reviewCount = 1))
        assertEquals(
            "One change is saved on this device. It syncs within a minute, or now.",
            pendingChangesDetail(pendingCount = 1, reviewCount = 0),
        )
        assertEquals(
            "2 changes are saved on this device. They sync within a minute, or now.",
            pendingChangesDetail(pendingCount = 2, reviewCount = 4),
        )
        assertEquals("All caught up.", pendingChangesTitle(pendingCount = 0, reviewCount = 0))
        assertEquals("Every change on this device is in Actual.", pendingChangesDetail(pendingCount = 0, reviewCount = 0))
    }
}
