package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.MigrationCommitResult
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationWizardTextTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aNewBudgetIsNotNamedAfterTheOpenOne() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SourceStepContent(MigrationSource.MINT, true, "Demo household", {}, {})
            }
        }

        composeTestRule.onNodeWithText("New budget").assertExists()
        composeTestRule.onNodeWithText("New budget (Demo household)").assertDoesNotExist()
        assertEquals("Imported from YNAB", runBlocking { importedBudgetName(MigrationSource.YNAB) })
    }

    @Test
    fun theFileStepDoesNotSendADesktopExportToTheWeb() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FileStepContent(MigrationSource.YNAB4, null, enabled = true, onPickFile = {})
            }
        }

        composeTestRule.onNodeWithText("Choose the file you exported from YNAB, then continue.").assertExists()
    }

    @Test
    fun theSummarySaysWhichBudgetAmountsStayed() =
        runBlocking {
            val result = MigrationCommitResult(MigrationSource.YNAB4, 0, 0, 3, 0, monthlyAllocationsKept = 2)

            assertEquals(
                "Imported 3 transactions (0 new accounts, 0 new categories, 0 skipped). " +
                    "2 budget amounts you already had stayed as they were.",
                formatMigrationSummary(result),
            )
        }
}
