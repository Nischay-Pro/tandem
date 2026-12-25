@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.DebtTermsSheet
import app.tandemforactual.ui.core.ui.ReimbursementCard
import app.tandemforactual.ui.design.templates.KEYPAD_ROWS
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountBalanceDialog
import app.tandemforactual.ui.feature.accounts.AccountForeignFeeSection
import app.tandemforactual.ui.feature.accounts.AccountReconcileDialog
import app.tandemforactual.ui.feature.accounts.HoldingSheet
import app.tandemforactual.ui.feature.currency.ExchangeRateDialog
import app.tandemforactual.ui.feature.residence.RelocationScreen
import app.tandemforactual.ui.feature.retirement.PublicPensionsScreen
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormBody
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PAGE_BUDGET = "keypad-pages"
private const val LANDSCAPE = "w930dp-h415dp"
private const val SMALL_LANDSCAPE = "w530dp-h360dp"
private const val FEWEST_KEYS = 12
private const val MIN_KEY = 48

@RunWith(RobolectricTestRunner::class)
class KeypadPagesFitTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
    private val state =
        AppState().apply {
            selectedBudgetId = PAGE_BUDGET
            budgetDisplaySettings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, null, false)
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
    }

    private fun married() {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1965))
        with(session.planning) { databases.scope().observe(PAGE_BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(PAGE_BUDGET, listOf("US"), profiles, MaritalStatus.MARRIED)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles || session.planning.maritalStatus != MaritalStatus.MARRIED) delay(10)
            }
        }
    }

    private fun field(label: String): SemanticsNodeInteraction =
        composeTestRule.onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[0]

    private fun inside(
        bounds: DpRect,
        width: Int,
        height: Int,
    ) = bounds.left >= 0.dp && bounds.top >= 0.dp && bounds.right <= width.dp && bounds.bottom <= height.dp

    private fun assertTypingFits(
        label: String,
        width: Int,
        height: Int,
    ) {
        runCatching { field(label).performScrollTo() }
        field(label).performClick()
        composeTestRule.waitForIdle()
        val pad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        val keys = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        val bounds = keys.fetchSemanticsNodes().indices.map { keys[it].getUnclippedBoundsInRoot() }
        assertTrue(bounds.size >= FEWEST_KEYS, "the keypad has all its keys, found ${bounds.size}")
        assertEquals(KEYPAD_ROWS, bounds.map { it.top }.distinct().size, "every row is there")
        bounds.forEach { key ->
            assertTrue(inside(key, width, height), "the key $key lies inside the window ${width}x$height")
            assertTrue(key.width >= MIN_KEY.dp && key.height >= MIN_KEY.dp, "the key $key is at least 48 dp")
        }
        val typed = field(label).getUnclippedBoundsInRoot()
        assertTrue(inside(typed, width, height), "the field $label $typed stays on screen beside the keypad $pad")
        assertTrue(typed.right <= pad.left + 1.dp || typed.bottom <= pad.top + 1.dp, "the field $typed is not under the keypad $pad")
    }

    private fun assertSaveReachable(
        label: String,
        width: Int,
        height: Int,
    ) {
        val save = composeTestRule.onNodeWithText(label)
        save.performScrollTo()
        val bounds = save.getUnclippedBoundsInRoot()
        val pad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        assertTrue(inside(bounds, width, height), "$label $bounds is reachable in one scroll inside the window ${width}x$height")
        assertTrue(bounds.right <= pad.left + 1.dp || bounds.bottom <= pad.top + 1.dp, "$label $bounds is not under the keypad $pad")
    }

    private fun publicPension(
        width: Int,
        height: Int,
        scale: Float,
    ) {
        married()
        show(scale) { PublicPensionsScreen(state, navigation, session) }
        assertTypingFits("Spouse’s birth year", width, height)
        assertTypingFits("Spouse’s monthly benefit at full retirement age", width, height)
        assertSaveReachable("Save estimates", width, height)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun publicPensionsKeepTheFieldAndEveryKeyInView() = publicPension(930, 415, 1f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun publicPensionsKeepTheFieldAndEveryKeyInViewAtLargeText() = publicPension(930, 415, 1.3f)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun publicPensionsKeepTheFieldAndEveryKeyInViewInTheSmallestLandscape() = publicPension(530, 360, 1f)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun publicPensionsKeepTheFieldAndEveryKeyInViewInTheSmallestLandscapeAtLargeText() = publicPension(530, 360, 1.3f)

    private fun moving(
        width: Int,
        height: Int,
        scale: Float,
    ) {
        show(scale) { RelocationScreen(state, session, navigation) }
        assertTypingFits("Year", width, height)
        assertSaveReachable("Save the move", width, height)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun movingCountriesKeepTheYearAndEveryKeyInView() = moving(930, 415, 1f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun movingCountriesKeepTheYearAndEveryKeyInViewAtLargeText() = moving(930, 415, 1.3f)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun movingCountriesKeepTheYearAndEveryKeyInViewInTheSmallestLandscape() = moving(530, 360, 1f)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun movingCountriesKeepTheYearAndEveryKeyInViewInTheSmallestLandscapeAtLargeText() = moving(530, 360, 1.3f)

    private fun reimbursement(
        width: Int,
        height: Int,
        scale: Float,
    ) {
        val owing =
            AppState().apply {
                selectedBudgetId = PAGE_BUDGET
                selectedTransactionRecordId = "t1"
                selectedTransactionAmountMinor = -2_399
                transactionPayee = "Online Marketplace"
                transactionDate = "2026-12-01"
            }
        with(session.planning) { databases.scope().observe(PAGE_BUDGET) }
        show(scale) { ReimbursementCard(owing, session, navigation) }
        composeTestRule.onNodeWithText("Expect a reimbursement").performClick()
        composeTestRule.waitForIdle()
        assertTypingFits("Amount owed", width, height)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theReimbursementDialogShowsAllFiveRowsInPortrait() = reimbursement(411, 891, 1f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theReimbursementDialogShowsAllFiveRowsInLandscape() = reimbursement(930, 415, 1f)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theReimbursementDialogShowsAllFiveRowsInTheSmallestLandscape() = reimbursement(530, 360, 1f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theReimbursementDialogShowsAllFiveRowsInLandscapeAtLargeText() = reimbursement(930, 415, 1.3f)

    private fun scheduleFields(
        label: String,
        values: ScheduleDraftValues,
    ) {
        val draft = ScheduleEditDraft(values)
        show(1f) {
            ProvideNumberKeypad(DecimalSeparators('.', ',')) { shared ->
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        ScheduleFormBody(AppState(), session, draft, ScheduleFormOptions(emptyList(), emptyList(), emptyList()), shared)
                    }
                    NumberKeypadSlot()
                }
            }
        }
        runCatching { field(label).performScrollTo() }
        composeTestRule.onAllNodes(hasContentDescription(label, substring = true) and hasSetTextAction()).let {
            assertEquals(0, it.fetchSemanticsNodes().size, "$label has no system text input")
        }
        field(label).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h923dp")
    fun everyOpensTandemsKeypad() = scheduleFields("Every", ScheduleDraftValues(date = "2026-03-01"))

    @Test
    @Config(qualifiers = "w411dp-h923dp")
    fun numberOfRepeatsOpensTandemsKeypad() =
        scheduleFields("Number of repeats", ScheduleDraftValues(date = "2026-03-01", endMode = "after_n_occurrences"))

    private val loan = LiveAccountSummary("loan", "Car loan", -1_084_995, AccountKind.LOAN, false)
    private val card = LiveAccountSummary("visa", "Travel card", -12_000L, AccountKind.CREDIT_CARD, offBudget = false)
    private val month =
        LiveBudgetMonthSummary(
            null,
            null,
            null,
            null,
            listOf(LiveCategoryGroupSummary("bills", "Bills", listOf(LiveCategorySummary("fees", "Bank fees", 0, 0, 0)))),
        )

    @Composable
    private fun CaseContent(name: String) {
        var statement by remember { mutableStateOf("") }
        when (name) {
            "balance" -> {
                AccountBalanceDialog(true, AppState(), 1_000L, false, onDismiss = {}, onSave = {})
            }

            "rate" -> {
                ExchangeRateDialog("EUR", "USD", null, emptyList(), onDismiss = {}, onSave = { _, _ -> })
            }

            "debt" -> {
                DebtTermsSheet(loan, null, null, emptyList(), onSave = {}, onDismiss = {})
            }

            "holding" -> {
                HoldingSheet(true, null, "brokerage", "USD", AppState(), "2026-12-23", onDismiss = {}, onSave = { true })
            }

            "foreignFee" -> {
                AccountForeignFeeSection(card, null, month, state, session)
            }

            else -> {
                AccountReconcileDialog(
                    state = AppState(),
                    accountName = "Everyday checking",
                    clearedBalanceMinor = 0,
                    transactions = emptyList(),
                    hasMoreTransactions = false,
                    loadingMoreTransactions = false,
                    onLoadMoreTransactions = {},
                    selectedIds = emptySet(),
                    statementBalance = statement,
                    busy = false,
                    message = null,
                    onStatementBalanceChange = { statement = it },
                    onSelectedChange = { _, _ -> },
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
    }

    private fun dialog(
        name: String,
        label: String,
        width: Int,
        height: Int,
    ) {
        with(session.planning) { databases.scope().observe(PAGE_BUDGET) }
        show(1f) { CaseContent(name) }
        if (name == "foreignFee") composeTestRule.onNodeWithText("Fee and how it’s recorded").performClick()
        composeTestRule.waitForIdle()
        assertTypingFits(label, width, height)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theBalanceDialogFitsInLandscape() = dialog("balance", "New balance", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theBalanceDialogFitsInTheSmallestLandscape() = dialog("balance", "New balance", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theBalanceDialogFitsInPortrait() = dialog("balance", "New balance", 411, 891)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theRateDialogFitsInLandscape() = dialog("rate", "1 EUR in USD", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theRateDialogFitsInTheSmallestLandscape() = dialog("rate", "1 EUR in USD", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theRateDialogFitsInPortrait() = dialog("rate", "1 EUR in USD", 411, 891)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theDebtTermsSheetFitsInLandscape() = dialog("debt", "APR (%)", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theDebtTermsSheetFitsInTheSmallestLandscape() = dialog("debt", "APR (%)", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theDebtTermsSheetFitsInPortrait() = dialog("debt", "APR (%)", 411, 891)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theHoldingSheetFitsInLandscape() = dialog("holding", "Shares or units", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theHoldingSheetFitsInTheSmallestLandscape() = dialog("holding", "Shares or units", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theHoldingSheetFitsInPortrait() = dialog("holding", "Shares or units", 411, 891)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theReconcileDialogFitsInLandscape() = dialog("reconcile", "Statement balance", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theReconcileDialogFitsInTheSmallestLandscape() = dialog("reconcile", "Statement balance", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theReconcileDialogFitsInPortrait() = dialog("reconcile", "Statement balance", 411, 891)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theForeignFeeSheetFitsInLandscape() = dialog("foreignFee", "Percent of each purchase", 930, 415)

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun theForeignFeeSheetFitsInTheSmallestLandscape() = dialog("foreignFee", "Percent of each purchase", 530, 360)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theForeignFeeSheetFitsInPortrait() = dialog("foreignFee", "Percent of each purchase", 411, 891)
}
