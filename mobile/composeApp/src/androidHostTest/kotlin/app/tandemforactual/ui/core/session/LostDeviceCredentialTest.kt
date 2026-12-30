package app.tandemforactual.ui.core.session

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.BACKUP_NOW
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.PlanningRecoveryKeyScreen
import app.tandemforactual.ui.feature.settings.PlanningRecoveryKeySettingsRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A store holding a value that can never be read again, until something replaces it. */
private class LostStore : DeviceCredentialStore {
    private var value: String? = null
    var replaced = false

    override fun read(): String? = if (replaced) value else throw LostDeviceCredentialException()

    override fun write(value: String) {
        this.value = value
        replaced = true
    }

    override fun clear() {
        value = null
        replaced = true
    }
}

private val stillNavigation =
    AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

@RunWith(RobolectricTestRunner::class)
class LostDeviceCredentialTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun lostPlanningKeysAreMissingUntilNewOnesAreMade() {
        val store = LostStore()
        val keyring = PlanningKeyring(store)

        assertEquals(null, keyring.existingKey("budget"))
        assertTrue(!store.replaced)

        val recovery = keyring.recoveryKey("budget")

        assertTrue(recovery.contentEquals(keyring.recoveryKey("budget")))
    }

    @Test
    fun aLostBudgetPasswordIsAskedForAgain() {
        assertTrue(BackgroundBudgetKey.missingFor(LostStore(), "budget"))
    }

    @Test
    fun lostSavedServersCanBeSavedAgain() =
        runBlocking {
            val store = LostStore()
            val rig = SavedServerRig(savedStore = store)

            assertTrue(rig.session.loadSavedServers())
            assertTrue(rig.session.forgetSavedServers())
        }

    @Test
    fun signingOutAndErasingWorksWithALostSignIn() =
        withDatabase { database ->
            val store = LostStore()
            val session = TandemMobileSession(TandemApiClient(), database, { 0L }, store)

            assertTrue(session.signOutAndClearLocalData())

            assertEquals(null, store.read())
        }

    @Test
    fun openingSettingsWithALostStoreMakesNoRecoveryKeyAndShowsNone() {
        val store = LostStore()
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.planning.keyring = PlanningKeyring(store)
        session.planning.syncStatus = PlanningSyncStatus.WAITING
        val state = AppState().apply { selectedBudgetId = "budget" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    PlanningRecoveryKeySettingsRow(state, stillNavigation, session)
                    PlanningRecoveryKeyScreen(state, session)
                }
            }
        }

        composeTestRule.onNodeWithText("Show as QR").assertDoesNotExist()
        composeTestRule.onNodeWithText("Save your recovery key").assertDoesNotExist()
        composeTestRule.onAllNodes(hasText("Planning recovery key") and hasClickAction()).onLast().performClick()
        composeTestRule.onNodeWithText("The key shows here once planning details have synced.").assertExists()
        composeTestRule.runOnIdle { assertTrue(!store.replaced) }
    }

    @Test
    fun aLostPassphraseStillCountsAsOn() {
        assertTrue(BackupSecrets(LostStore(), LostStore()).hasPassphrase())
    }

    @Test
    fun anAutomaticBackupAsksForALostPassphraseAndWritesNothing() =
        withDatabase { database ->
            val store = AppPreferencesStore(database)
            store.putValue(AutomaticBackupSettings.ENABLED, "true")
            store.putValue(AutomaticBackupSettings.FOLDER, "content://backups")
            store.putValue("selectedBudgetId", "budget")

            val result = runAutomaticBackup(database, LostPassphrase(), BACKUP_NOW)

            assertEquals(AutomaticBackupResult.skipped(BackupProblem.PASSPHRASE_LOST), result)
        }

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }
}

/** A signed-in device with a plain copy of the budget, whose backup passphrase is lost. */
private class LostPassphrase : AutomaticBackupPlatform {
    private val copies = AndroidActualBudgetFiles(RuntimeEnvironment.getApplication(), AndroidSQLiteDriver())

    override fun storedSession(): String = storedSession(FIRST_SERVER, FIRST_PRINCIPAL)

    override fun backgroundPassword(budgetId: String): String = "password"

    override fun passphrase(): String = throw LostDeviceCredentialException()

    override fun planningKeys(): DeviceCredentialStore = error("not reached")

    override fun apiClient(): TandemApiClient =
        TandemApiClient(
            http = fakeServer(emptyList()),
            budgetFiles =
                object : ActualBudgetFiles by copies {
                    override fun sealedKeyInfo(budgetId: String): String = "key"
                },
        )

    override suspend fun openVault(
        budgetId: String,
        password: String,
    ): TandemDatabase? = null

    override fun folder(location: String): BackupFolderAccess = error("not reached")

    override val queueWebDav: (suspend (String, String, String, ByteArray) -> Unit)? = null

    override fun stamp(): String = "2026-12-30-1200"
}
