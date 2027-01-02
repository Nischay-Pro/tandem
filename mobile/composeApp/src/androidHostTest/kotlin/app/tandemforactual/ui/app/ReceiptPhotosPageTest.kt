package app.tandemforactual.ui.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhotoSettings
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.SyncCenterServices
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ReceiptPhotosPageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<AppRoute>()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var database: TandemDatabase? = null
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

    @Before
    fun clearQuickActions() = resetQuickActionEvents()

    @After
    fun closeDatabase() {
        resetQuickActionEvents()
        database?.close()
    }

    private fun keptPhotos(): TandemMobileSession {
        val planning = newPlanningTestDatabase().also { database = it }
        val session = TandemMobileSession(TandemApiClient(), planning, { 1_000L })
        runBlocking {
            assertTrue(session.saveReceiptPhotoSettings(BUDGET, ReceiptPhotoSettings(keep = true)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("t1"), ByteArray(2_048) { it.toByte() }))
        }
        return session
    }

    private fun show(
        route: AppRoute,
        session: TandemMobileSession = TandemMobileSession(TandemApiClient(), null, { 0L }),
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                screenRegistry.getValue(route)(sampleScreenContext(route, state, session, navigation))
            }
        }
    }

    private fun receiptRow() = composeTestRule.onNode(hasText("Receipt photos") and hasClickAction())

    private fun waitForText(text: String) {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun theSettingsRowSummarisesTheSettingsAndOpensThePage() {
        show(AppRoute.SETTINGS, keptPhotos())

        receiptRow().performScrollTo()
        waitForText("Greyscale · Kept until you delete them · 1 photo, ")
        composeTestRule.onAllNodesWithText("Keep receipt photos").assertCountEquals(0)

        receiptRow().performClick()
        assertEquals(listOf(AppRoute.RECEIPT_PHOTOS), opened)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun theSettingsRowSaysWhenPhotosArentKept() {
        show(AppRoute.SETTINGS)

        receiptRow().performScrollTo()
        composeTestRule.onNodeWithText("Photos aren’t kept").assertExists()
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun theSampleBudgetHasNoReceiptPhotosRow() {
        state.selectedBudgetId = "demo-household"
        show(AppRoute.SETTINGS)

        composeTestRule.onNode(hasText("Local data and storage") and hasClickAction()).performScrollTo()
        composeTestRule.onAllNodesWithText("Receipt photos").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun searchingForAReceiptSettingOpensThePage() {
        show(AppRoute.SETTINGS)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("greyscale")
        receiptRow().performClick()
        assertEquals(listOf(AppRoute.RECEIPT_PHOTOS), opened)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun searchWithNoBudgetOpenLeavesReceiptPhotosOut() {
        state.selectedBudgetId = ""
        show(AppRoute.SETTINGS)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("greyscale")
        composeTestRule.onAllNodesWithText("Receipt photos").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun thePageAsksForYourOwnBudgetOnTheSample() {
        state.selectedBudgetId = "demo-household"
        show(AppRoute.RECEIPT_PHOTOS)

        composeTestRule.onNodeWithText("Open your own budget").assertExists()
        composeTestRule.onAllNodesWithText("Keep receipt photos").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun thePageAsksForYourOwnBudgetWhenNoneIsOpen() {
        state.selectedBudgetId = ""
        show(AppRoute.RECEIPT_PHOTOS)

        composeTestRule.onNodeWithText("Open your own budget").assertExists()
        composeTestRule.onAllNodesWithText("Keep receipt photos").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun thePageShowsEveryReceiptPhotoSetting() {
        show(AppRoute.RECEIPT_PHOTOS, keptPhotos())

        waitForText("Photo size")
        composeTestRule.onNodeWithText("What Tandem keeps").assertExists()
        composeTestRule.onNodeWithText("Keep receipt photos").assertExists()
        composeTestRule.onNodeWithText("Delete photos older than").performScrollTo()
        composeTestRule.onNodeWithText("Include in backups").performScrollTo()
        composeTestRule.onNodeWithText("Delete all receipt photos").performScrollTo()
    }

    @Test
    @Config(qualifiers = WindowPresets.LARGE)
    fun wideSettingsOpenThePageBesideTheList() {
        show(AppRoute.SETTINGS)

        receiptRow().performScrollTo().performClick()
        composeTestRule.onNodeWithText("What Tandem keeps").assertExists()
        receiptRow().assertIsSelected()
        assertEquals(emptyList(), opened)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun fullPlanningStorageLeadsToReceiptPhotos() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.planning.syncStatus = PlanningSyncStatus.STORAGE_FULL
        var receipts = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterServices(
                    state,
                    session,
                    onRecoveryKey = {},
                    onSyncPreferences = {},
                    onReceiptPhotos = { receipts += 1 },
                    onBudgetPassword = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Planning storage on your server is full").performClick()
        assertEquals(1, receipts)
    }

    @Test
    fun theReceiptPhotoCleanUpLinkOpensThePage() {
        assertTrue(QuickActionEvents.openLink("app.tandemforactual://open/receipt-photos"))
        assertEquals(QuickAction.RECEIPT_PHOTOS, QuickActionEvents.consumeDestination())
    }
}
