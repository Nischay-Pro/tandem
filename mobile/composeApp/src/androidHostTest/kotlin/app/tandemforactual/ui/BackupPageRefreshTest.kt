package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.session.AutomaticBackupResult
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.BackupDestination
import app.tandemforactual.ui.core.session.BackupProblem
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.export.AutomaticBackupsSection
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.BackupNowCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupPageRefreshTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theOpenPageFollowsWhatTheBackgroundCheckRecords() {
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        try {
            val store = AppPreferencesStore(database)
            val state =
                AppState().apply {
                    selectedBudgetId = "b1"
                    automaticBackup =
                        AutomaticBackupSettings(
                            enabled = true,
                            intervalHours = 24,
                            folder = "content://tree/Documents",
                            folderLabel = "Documents",
                        )
                }
            val encryption = BackupEncryption(null, false)
            composeTestRule.setContent {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Column {
                        BackupNowCard(state, encryption, backingUp = false, onBackUp = {})
                        AutomaticBackupsSection(state, store, encryption)
                    }
                }
            }
            composeTestRule.onNodeWithText("Next backup soon", substring = true).assertExists()

            val now = System.currentTimeMillis()
            val saved = AutomaticBackupResult(AutomaticBackupResult.Outcome.SAVED, savedTo = setOf(BackupDestination.FOLDER))
            val failed = AutomaticBackupResult.failed(BackupProblem.FOLDER)
            runBlocking {
                store.putValue(AutomaticBackupResult.KEY, failed.encode())
            }
            composeTestRule.waitUntil(WAIT_MS) {
                composeTestRule.countOf("reach the backup folder") > 0
            }

            runBlocking {
                store.putValue(AutomaticBackupResult.KEY, saved.encode())
                store.putValue(AutomaticBackupSettings.LAST_RUN, now.toString())
                store.putValue(AutomaticBackupSettings.LAST_MADE, now.toString())
                store.putValue(AutomaticBackupSettings.LAST_DESTINATION, "content://tree/Documents")
            }
            composeTestRule.waitUntil(WAIT_MS) {
                composeTestRule.countOf("automatic") > 0
            }
            composeTestRule.onNodeWithText("Next backup after", substring = true).assertExists()
        } finally {
            database.close()
        }
    }

    @Test
    fun aClosedStoreLeavesThePageStanding() {
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        val store = AppPreferencesStore(database)
        database.close()
        val state = AppState().apply { automaticBackup = AutomaticBackupSettings(enabled = true, folder = "content://tree/Documents") }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column { AutomaticBackupsSection(state, store, BackupEncryption(null, false)) }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Back up").assertExists()
    }

    private fun ComposeContentTestRule.countOf(text: String): Int = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
