package app.tandemforactual.ui.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On a wide window a detail page takes the pane beside its list, under a header of its own. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h900dp")
class TwoPaneHeaderNamesTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun theTransactionPaneKeepsThePayeeOutOfItsHeaderWhileNamesAreHidden() {
        val state = sampleState()
        val database = databases.open()
        val body = """{"id":"t9","account":"checking","payee":"co-op","amount":-4250,"date":"2026-12-05"}"""
        runBlocking {
            database.budgetRecordDao().put(
                record("transaction", "t9", json = body).copy(
                    budgetId = "budget",
                    localJson = body,
                    recordDate = "2026-12-05",
                    accountId = "checking",
                    payeeId = "co-op",
                    amountMinor = -4_250,
                ),
            )
        }
        val session =
            databases.track(TandemMobileSession(TandemApiClient(), database, { 0L })).apply {
                payeeRecords = listOf(record("payee", "co-op", PAYEE, """{"id":"co-op","name":"$PAYEE"}""").copy(budgetId = "budget"))
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides (state.privacyModeEnabled && state.privacyMaskNames)) {
                    screenRegistry.getValue(AppRoute.ACCOUNTS)(sampleScreenContext(AppRoute.ACCOUNTS, state, session))
                }
            }
        }
        val row = hasText(PAYEE, substring = true) and hasClickAction()
        composeTestRule.waitUntil(10_000) { composeTestRule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onAllNodes(row).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle {
            state.privacyModeEnabled = true
            state.privacyMaskNames = true
        }
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithText(PAYEE, substring = true).fetchSemanticsNodes().size)
        composeTestRule.onAllNodesWithText(MASKED_NAME).onFirst().assertExists()
    }

    @Test
    fun theCategoryPaneKeepsTheCategoryOutOfItsHeaderWhileNamesAreHidden() {
        val state = sampleState()
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides (state.privacyModeEnabled && state.privacyMaskNames)) {
                    screenRegistry.getValue(AppRoute.BUDGET)(sampleScreenContext(AppRoute.BUDGET, state, session))
                }
            }
        }
        val row = hasText(LONG_CATEGORY, substring = true) and hasClickAction()
        composeTestRule.onAllNodes(row).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle {
            state.privacyModeEnabled = true
            state.privacyMaskNames = true
        }
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithText(LONG_CATEGORY, substring = true).fetchSemanticsNodes().size)
        composeTestRule.onAllNodesWithText(MASKED_NAME).onFirst().assertExists()
    }

    private companion object {
        const val PAYEE = "Corner Bakery"
    }
}
