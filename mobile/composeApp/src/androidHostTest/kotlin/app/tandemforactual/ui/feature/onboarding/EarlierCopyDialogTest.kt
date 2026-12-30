package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.EarlierCopy
import app.tandemforactual.ui.core.session.LockedVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val TITLE = "Remove old copy?"
private val COPY = EarlierCopy("budget-before-encryption", "Household")

@RunWith(RobolectricTestRunner::class)
class EarlierCopyDialogTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val database: TandemDatabase = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private var quiet by mutableStateOf(true)
    private var otherDialog by mutableStateOf(false)

    @Test
    fun theQuestionWaitsForAQuietScreenWithNothingOpen() {
        quiet = false
        otherDialog = true
        show()
        compose.onNodeWithText(TITLE).assertDoesNotExist()

        quiet = true
        compose.onNodeWithText(TITLE).assertDoesNotExist()

        otherDialog = false
        compose.onNodeWithText(TITLE).assertExists()
    }

    @Test
    fun closingTheQuestionRecordsNoChoice() {
        show()

        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()

        assertEquals(null, session.earlierCopies.question)
        assertFalse(kept())
    }

    @Test
    fun onlyTheKeepButtonKeeps() {
        show()

        compose.onNodeWithText("Keep").performClick()

        compose.waitUntil { kept() }
    }

    @Test
    fun plansStillInAnOldVaultSayHowToGetThemBack() {
        val vaulted = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }, budgetVault = LockedVault))
        runBlocking {
            AppPreferencesStore(database).putValue("internal:stranded-plans:budget-1", "true")
            AppPreferencesStore(database).putValue("internal:old-vault-name:budget-1", "Household")
            AppPreferencesStore(database).putValue("internal:vault-plans:budget-1", "true")
        }
        compose.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) { KeptCopyNotices(vaulted) }
        }

        val notice = "To get plans from before the reset of Household back, give it its old password again in Actual."
        compose.waitUntil { compose.onAllNodesWithText(notice).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun aBudgetNobodyCanNameStillGivesAWholeSentence() {
        val vaulted = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }, budgetVault = LockedVault))
        runBlocking {
            AppPreferencesStore(database).putValue("internal:stranded-plans:budget-1", "")
            AppPreferencesStore(database).putValue("internal:vault-plans:budget-1", "true")
        }
        compose.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) { KeptCopyNotices(vaulted) }
        }

        val notice = "To get plans from before the reset of this budget back, give it its old password again in Actual."
        compose.waitUntil { compose.onAllNodesWithText(notice).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun kept() = runBlocking { AppPreferencesStore(database).read().keys.any { it.startsWith("internal:kept-earlier-copy:") } }

    private fun show() {
        session.earlierCopies.question = COPY
        compose.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) {
                TandemChoiceDialog(visible = otherDialog, onDismissRequest = {}) {}
                EarlierCopyDialog(session, quiet)
            }
        }
    }
}
