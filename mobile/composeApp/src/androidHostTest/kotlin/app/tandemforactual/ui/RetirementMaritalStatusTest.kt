package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.MaritalStatusRecord
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.retirement.dcfsa.DependentCareFsa
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.PlanLimitsScreen
import app.tandemforactual.ui.feature.retirement.RetirementSetupScreen
import app.tandemforactual.ui.feature.retirement.maritalOptions
import app.tandemforactual.ui.feature.retirement.parsedShare
import app.tandemforactual.ui.feature.retirement.spouseNote
import app.tandemforactual.ui.feature.sync.extensionFieldLabel
import app.tandemforactual.ui.feature.sync.extensionNoun
import app.tandemforactual.ui.feature.sync.extensionValueLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_note_au_spouse
import app.tandemforactual.ui.generated.resources.retirement_note_ira_separate
import app.tandemforactual.ui.generated.resources.retirement_note_riester_spouse
import app.tandemforactual.ui.generated.resources.retirement_note_spousal_ira
import app.tandemforactual.ui.generated.resources.retirement_note_spousal_rrsp
import app.tandemforactual.ui.generated.resources.retirement_status_married
import app.tandemforactual.ui.generated.resources.retirement_status_married_separately
import app.tandemforactual.ui.generated.resources.retirement_status_single
import app.tandemforactual.ui.generated.resources.sync_history_field_family_share
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_marital_status
import app.tandemforactual.ui.generated.resources.sync_history_value_married_separately
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementMaritalStatusTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun setUp(
        profiles: List<RetirementProfile>,
        status: MaritalStatus?,
        regions: List<String> = listOf("US"),
    ) {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, regions, profiles, status)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles.toSet() != profiles.toSet() ||
                    session.planning.maritalStatus != status
                ) {
                    delay(10)
                }
            }
        }
    }

    @Test
    fun setupAsksForTheFilingStatusAndTheHsaSplit() {
        setUp(listOf(RetirementProfile(Hsa.id, family = true)), null)
        show { RetirementSetupScreen(state, navigation, session, emptyList()) }

        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Tax filing status").performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Single or head of household").performScrollTo().assertExists()
        composeTestRule
            .onNodeWithText("Married filing jointly")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Married filing jointly").assertIsSelected()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        composeTestRule.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextReplacement("60")
        composeTestRule.onNodeWithText("Finish").performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.maritalStatus == MaritalStatus.MARRIED &&
                session.planning.retirementProfiles
                    .singleOrNull()
                    ?.familySharePercent == 60
        }
    }

    @Test
    fun outsideTheUsSetupOffersMarriedAssessedSeparately() {
        setUp(listOf(RetirementProfile(Ruerup.id)), MaritalStatus.MARRIED, listOf("DE"))
        show { RetirementSetupScreen(state, navigation, session, emptyList()) }

        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Marital status").performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Married or in a civil partnership").performScrollTo().assertIsSelected()
        composeTestRule
            .onNodeWithText("Married or in a civil partnership, assessed separately")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Married or in a civil partnership, assessed separately").assertIsSelected()
        composeTestRule.onNodeWithText("Finish").performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { session.planning.maritalStatus == MaritalStatus.MARRIED_SEPARATELY }
    }

    @Test
    fun theLimitsScreenSaysWhyALimitChanged() {
        setUp(
            listOf(RetirementProfile(DependentCareFsa.id), RetirementProfile(Hsa.id, family = true, familySharePercent = 60)),
            MaritalStatus.MARRIED_SEPARATELY,
        )
        show { PlanLimitsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Halved: married filing separately").performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Shared with your spouse: your 60% of the family limit").performScrollTo().assertExists()
    }

    @Test
    fun spouseNotesAndChoicesFollowTheStatus() {
        assertEquals(3, maritalOptions(filingStatus = true).size)
        assertEquals(MaritalStatus.entries, maritalOptions(filingStatus = false).map { it.first })
        assertEquals(Res.string.retirement_status_married_separately, maritalOptions(filingStatus = false).last().second)
        assertEquals(Res.string.retirement_note_spousal_ira, spouseNote(Ira, MaritalStatus.MARRIED))
        assertEquals(Res.string.retirement_note_ira_separate, spouseNote(Ira, MaritalStatus.MARRIED_SEPARATELY))
        assertNull(spouseNote(Ira, MaritalStatus.SINGLE))
        assertNull(spouseNote(Ira, null))
        assertEquals(Res.string.retirement_note_riester_spouse, spouseNote(Riester, MaritalStatus.MARRIED))
        assertEquals(Res.string.retirement_note_riester_spouse, spouseNote(Riester, MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(Res.string.retirement_note_spousal_rrsp, spouseNote(Rrsp, MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(Res.string.retirement_note_au_spouse, spouseNote(AuSuperNonConcessional, MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(Res.string.retirement_note_spousal_rrsp, spouseNote(Rrsp, MaritalStatus.MARRIED))
        assertEquals(Res.string.retirement_note_au_spouse, spouseNote(AuSuperNonConcessional, MaritalStatus.MARRIED))
        assertNull(spouseNote(K401, MaritalStatus.MARRIED))
        assertNull(spouseNote(K401, MaritalStatus.MARRIED_SEPARATELY))
        assertNull(spouseNote(Hsa, MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(100, parsedShare("250"))
        assertEquals(40, parsedShare("40"))
        assertNull(parsedShare(""))
    }

    @Test
    fun changeHistoryNamesTheStatusInWords() {
        assertEquals(Res.plurals.sync_history_noun_ext_marital_status, extensionNoun(MaritalStatusRecord.TYPE))
        assertEquals(Res.string.sync_history_field_family_share, extensionFieldLabel("familySharePercent"))
        assertEquals(Res.string.retirement_status_single, extensionValueLabel(MaritalStatusRecord.FIELD, "SINGLE"))
        assertEquals(Res.string.retirement_status_married, extensionValueLabel(MaritalStatusRecord.FIELD, "MARRIED"))
        assertEquals(Res.string.sync_history_value_married_separately, extensionValueLabel(MaritalStatusRecord.FIELD, "MARRIED_SEPARATELY"))
        assertNull(extensionValueLabel(MaritalStatusRecord.FIELD, "OTHER"))
        assertNull(extensionValueLabel("name", "SINGLE"))
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
