package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.ui.app.sampleScreenContext
import app.tandemforactual.ui.app.screenRegistry
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.DebtTermsSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountBalanceDialog
import app.tandemforactual.ui.feature.retirement.RetirementSetupScreen
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PHONE = "w360dp-h640dp"
private const val SMALL = "w320dp-h520dp"

@RunWith(RobolectricTestRunner::class)
class KeypadFitsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private fun show(
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { content() }
            }
        }
    }

    private fun assertKeypadFits(
        field: String,
        footer: String?,
        windowHeight: Int,
    ) {
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG)
        keypad.assertExists()
        val pad = keypad.getUnclippedBoundsInRoot()
        val keys = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        val count = keys.fetchSemanticsNodes().size
        assertTrue(count >= 12, "the keypad has its keys, found $count")
        repeat(count) { index ->
            val key = keys[index].getUnclippedBoundsInRoot()
            assertTrue(key.top >= pad.top && key.bottom <= pad.bottom, "key $index $key lies inside the keypad $pad")
            assertTrue(key.top >= 0.dp && key.bottom <= windowHeight.dp, "key $index $key lies inside the window")
        }
        val active = composeTestRule.onAllNodes(hasContentDescription(field, substring = true) and hasClickAction())[0]
        val at = active.getUnclippedBoundsInRoot()
        assertTrue(at.top >= 0.dp && at.bottom <= pad.top, "the field $at is visible above the keypad $pad")
        footer?.let {
            val button = composeTestRule.onAllNodesWithText(it)[0].getUnclippedBoundsInRoot()
            assertTrue(button.top >= pad.bottom && button.bottom <= windowHeight.dp, "$it $button sits below the keypad $pad")
        }
    }

    private fun sheet() {
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = 25_075, dueDay = 9)
        show { DebtTermsSheet(loan, terms, null, emptyList(), onSave = {}, onDismiss = {}) }
    }

    private fun dialog() = show { AccountBalanceDialog(true, AppState(), 1_000L, false, onDismiss = {}, onSave = {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun aSheetShowsTheWholeKeypadAboveItsButtons() {
        sheet()
        composeTestRule.pressNumber("Minimum payment", "1")
        assertKeypadFits("Minimum payment", "Save", 640)
    }

    @Test
    @Config(qualifiers = SMALL)
    fun aSheetShowsTheWholeKeypadInASmallWindow() {
        sheet()
        composeTestRule.pressNumber("Minimum payment", "1")
        assertKeypadFits("Minimum payment", "Save", 520)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun aSheetShowsTheWholeKeypadAtDoubleTextSize() {
        val terms = DebtTerms("t", "loan", aprBasisPoints = 525, minimumPaymentMinor = 25_075, dueDay = 9)
        show(fontScale = 2f) { DebtTermsSheet(loan, terms, null, emptyList(), onSave = {}, onDismiss = {}) }
        composeTestRule.pressNumber("Minimum payment", "1")
        assertKeypadFits("Minimum payment", "Save", 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun aDialogShowsTheWholeKeypadAboveItsButtons() {
        dialog()
        composeTestRule.pressNumber("New balance", "1")
        assertKeypadFits("New balance", "Save", 640)
    }

    @Test
    @Config(qualifiers = SMALL)
    fun aDialogShowsTheWholeKeypadInASmallWindow() {
        dialog()
        composeTestRule.pressNumber("New balance", "1")
        assertKeypadFits("New balance", "Save", 520)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun aPageShowsTheWholeKeypadAtItsFoot() {
        val boat = SavingsGoal("boat", "Boat", 500_000, "USD", categoryId = "gifts")
        val month =
            LiveBudgetMonthSummary(
                null,
                null,
                null,
                null,
                listOf(LiveCategoryGroupSummary("fun", "Fun", listOf(LiveCategorySummary("gifts", "Gifts", 0, 0, 156_000)))),
            )
        runBlocking { session.planning.saveSavingsGoal(BUDGET, boat) }
        with(session.planning) { databases.scope().observe(BUDGET) }
        show {
            screenRegistry.getValue(
                AppRoute.GOAL_TIMELINE,
            )(sampleScreenContext(AppRoute.GOAL_TIMELINE, state, session, currentBudgetMonth = month))
        }
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Add a monthly amount").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.pressNumber("Each month", "1")
        assertKeypadFits("Each month", null, 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun theWizardShowsTheWholeKeypadAboveItsButtons() {
        val profiles = listOf(RetirementProfile(Hsa.id, family = true))
        with(session.planning) { databases.scope().observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, null)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
        show { RetirementSetupScreen(state, navigation, session, emptyList()) }
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasContentDescription("Year you were born:", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.pressNumber("Year you were born", "1")
        assertKeypadFits("Year you were born", "Finish", 640)
        composeTestRule.pressNumber("Year you were born", "290")
        composeTestRule.onNodeWithText("Enter a year from 1900 to", substring = true).assertExists()
    }
}
