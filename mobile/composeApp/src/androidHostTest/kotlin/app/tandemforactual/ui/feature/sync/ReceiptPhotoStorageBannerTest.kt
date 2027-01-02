package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.removeWaitingReceiptPhotos
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhotoSettings
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiptPhotoStorageBannerTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<AppRoute>()
    private val navigation =
        AppNavigation(
            open = { opened += it },
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun showBanner(session: TandemMobileSession) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column { ReceiptPhotoStorageBanner(BUDGET, session, navigation) }
            }
        }
    }

    private fun waitForText(text: String) {
        composeTestRule.awaitWithMainLooper {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun waitingBannerShowsAndOpensReceiptPhotosWhenReviewIsTapped() {
        var now = 1_000L
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { now }))
        runBlocking {
            assertTrue(session.saveReceiptPhotoSettings(BUDGET, ReceiptPhotoSettings(keep = true, keepMonths = 3, limitMegabytes = 1)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("p1"), ByteArray(300_000)))
            now = 1_000L + 4 * MONTH
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("p2"), ByteArray(350_000)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("p3"), ByteArray(350_000)))
        }

        showBanner(session)
        waitForText("Receipt photos waiting for your OK")

        composeTestRule.onNodeWithText("1 photo is past your age or storage limit.").assertExists()
        composeTestRule.onAllNodesWithText("Receipt photos almost full").fetchSemanticsNodes().let { assertEquals(0, it.size) }

        composeTestRule.onNodeWithText("Review").performClick()
        assertEquals(listOf(AppRoute.RECEIPT_PHOTOS), opened)
    }

    @Test
    fun waitingBannerUsesPluralCountAndShowsAlmostFullOnceHandled() {
        var now = 1_000L
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { now }))
        runBlocking {
            assertTrue(session.saveReceiptPhotoSettings(BUDGET, ReceiptPhotoSettings(keep = true, keepMonths = 3, limitMegabytes = 1)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("old-1"), ByteArray(100_000)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("old-2"), ByteArray(100_000)))
            now = 1_000L + 4 * MONTH
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("fresh-1"), ByteArray(350_000)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("fresh-2"), ByteArray(350_000)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("fresh-3"), ByteArray(250_000)))
        }

        showBanner(session)
        waitForText("Receipt photos waiting for your OK")
        composeTestRule.onNodeWithText("2 photos are past your age or storage limit.").assertExists()

        runBlocking { assertTrue(session.removeWaitingReceiptPhotos(BUDGET, setOf("old-1", "old-2"))) }

        composeTestRule.awaitWithMainLooper {
            composeTestRule.onAllNodesWithText("Receipt photos waiting for your OK").fetchSemanticsNodes().isEmpty()
        }
        waitForText("Receipt photos almost full")
        composeTestRule.onNodeWithText("Manage").performClick()
        assertEquals(listOf(AppRoute.RECEIPT_PHOTOS), opened)
    }

    private companion object {
        const val MONTH = 2_629_800_000L
    }
}
