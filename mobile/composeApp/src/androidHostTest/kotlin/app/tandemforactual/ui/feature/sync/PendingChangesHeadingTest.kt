package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingChangesHeadingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun changesNeedingReviewAreNeverReportedAsInActual() {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts =
                listOf(
                    pendingChangesTitle(pendingCount = 0, reviewCount = 1),
                    pendingChangesDetail(pendingCount = 0, reviewCount = 1),
                    pendingChangesDetail(pendingCount = 0, reviewCount = 3),
                )
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                "Nothing waiting to sync.",
                "One change needs review before it can reach Actual.",
                "3 changes need review before they can reach Actual.",
            ),
            texts,
        )
    }

    @Test
    fun waitingChangesAndAnEmptyQueueKeepTheirMessages() {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts =
                listOf(
                    pendingChangesTitle(pendingCount = 2, reviewCount = 1),
                    pendingChangesDetail(pendingCount = 1, reviewCount = 0),
                    pendingChangesDetail(pendingCount = 2, reviewCount = 4),
                    pendingChangesTitle(pendingCount = 0, reviewCount = 0),
                    pendingChangesDetail(pendingCount = 0, reviewCount = 0),
                )
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                "Pending changes.",
                "One change is saved on this device. It syncs within a minute, or now.",
                "2 changes are saved on this device. They sync within a minute, or now.",
                "All caught up.",
                "Every change on this device is in Actual.",
            ),
            texts,
        )
    }

    @Test
    fun changesOfAReplacedBudgetAreNeverSaidToSyncLater() {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts =
                listOf(true, false).map { offline ->
                    pendingChangesDetail(pendingCount = 2, reviewCount = 0, offline = offline, budgetReplaced = true)
                }
        }
        composeTestRule.waitForIdle()

        val expected =
            "2 changes are saved on this device. They can’t sync, because this server no longer has their budget or you can’t open it there."
        assertEquals(listOf(expected, expected), texts)
    }

    @Test
    fun waitingChangesSyncOnReconnectingWhileTheDeviceIsOffline() {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts =
                listOf(
                    pendingChangesDetail(pendingCount = 1, reviewCount = 0, offline = true),
                    pendingChangesDetail(pendingCount = 2, reviewCount = 0, offline = true),
                    pendingChangesDetail(pendingCount = 0, reviewCount = 1, offline = true),
                )
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                "1 change is saved on this device. It syncs when you reconnect.",
                "2 changes are saved on this device. They sync when you reconnect.",
                "One change needs review before it can reach Actual.",
            ),
            texts,
        )
    }
}
