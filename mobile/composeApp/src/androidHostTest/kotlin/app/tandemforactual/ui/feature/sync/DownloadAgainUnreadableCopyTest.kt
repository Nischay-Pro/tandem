package app.tandemforactual.ui.feature.sync

import android.database.SQLException
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.DEVICE_COPY_UNREADABLE_ERROR
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetCopyReachedActual
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.data.database.SetAsideCopy
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.ApiFailureContext
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.LockedVault
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.SealedFilesOnDisk
import app.tandemforactual.ui.core.session.SyncPresentationState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.fakeServer
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedCachedBudget
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.session.unlockEncryptedBudget
import app.tandemforactual.ui.core.session.userFacingMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_failed
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val DAMAGED = "not a database"

/** A damaged copy with no room to set it aside still has a way out. */
@RunWith(RobolectricTestRunner::class)
class DownloadAgainUnreadableCopyTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private val context = RuntimeEnvironment.getApplication()
    private val device = AndroidActualBudgetFiles(context, AndroidSQLiteDriver())
    private val copy: File = context.noBackupFilesDir.resolve("actual/budget-1.sqlite")

    /** Reads the damaged files as SQLite would, without the test driver deleting them. */
    private val files =
        object : ActualBudgetFiles by device {
            override fun open(budgetId: String): ActualDatabase? = if (copy.isFile) damaged() else null

            override fun setAsideCopies(budgetId: String) = device.setAsideCopies(budgetId).map { SetAsideCopy(it.keyInfo) { damaged() } }

            private fun damaged(): Nothing = throw SQLException("file is not a database")
        }

    @Test
    fun theErrorLeadsToDownloadAgainWhichWarnsAndReplacesTheCopy() {
        val backups = copy.resolveSibling("backups").apply { mkdirs() }
        repeat(3) { backups.resolve("budget-1-reset-$it.sqlite").writeText(DAMAGED) }
        copy.writeText(DAMAGED)
        val session = runBlocking { signedInSession() }
        val refused =
            runBlocking {
                assertFailsWith<TandemApiException> { session.apiClient.budgetCopyReachedActual("budget-1", null) }
            }
        assertEquals(DEVICE_COPY_UNREADABLE_ERROR, refused.errorCode)
        assertTrue(copy.isFile)
        session.syncPresentation =
            SyncPresentationState(
                error = refused.userFacingMessage(uiText(Res.string.session_sync_failed), ApiFailureContext.SYNC),
                errorCode = refused.errorCode,
                budgetId = "budget-1",
            )
        var opened = false
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedBudget = "Household"
            }
        show(session, state, null) { opened = true }

        composeTestRule
            .onNode(hasText("Tandem can’t read its copy of this budget. Download it again.", substring = true))
            .assertExists()
        composeTestRule.onNode(hasText("Download again") and hasClickAction()).performScrollTo().performClick()
        val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()
        composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasText("Copies already set aside", substring = true)).assertExists()
        composeTestRule.onNode(confirm).performClick()
        composeTestRule.awaitWithMainLooper { opened }

        assertFalse(copy.exists())
        assertEquals(
            listOf("budget-1-reset-1.sqlite", "budget-1-reset-2.sqlite"),
            backups
                .list()
                .orEmpty()
                .filter { it.matches(Regex("budget-1-reset-[012]\\.sqlite")) }
                .sorted(),
        )
        assertEquals(3, device.setAsideCopies("budget-1").size)
    }

    private fun show(
        session: TandemMobileSession,
        state: AppState,
        vault: EncryptedBudgetVault?,
        opened: () -> Unit,
    ) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            CompositionLocalProvider(LocalEncryptedBudgetVault provides vault) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    SyncCenterScreen(state, session, navigation, emptyList(), null, emptyList(), {}) { opened() }
                }
            }
        }
    }

    @Test
    fun anEncryptedBudgetAtTheLimitIsDownloadedAgainFromStartOver() {
        val sealed = SealedFilesOnDisk()
        val aside = mutableListOf("reset-0", "reset-1", "reset-2")
        var damaged = false
        val encrypted =
            object : ActualBudgetFiles by sealed {
                override fun openSealed(
                    budgetId: String,
                    key: ByteArray,
                ): ActualDatabase? {
                    if (damaged) throw SQLException("file is not a database")
                    return sealed.openSealed(budgetId, key)
                }

                override fun setAsideCopies(budgetId: String) = aside.map { SetAsideCopy("{}") { error("No key for it") } }

                override fun retire(
                    budgetId: String,
                    label: String,
                ) {
                    damaged = false
                    aside += label
                    aside.removeAt(0)
                }
            }
        val server = EncryptedActualServer()
        val vault =
            object : EncryptedBudgetVault by LockedVault {
                private val store = newDatabase()

                override fun hasStore(budgetId: String) = true

                override suspend fun open(
                    budgetId: String,
                    password: String,
                    vaultKey: ByteArray?,
                ) = store
            }

        suspend fun unlocked(): TandemMobileSession {
            val session = signedInSession(TandemApiClient(http = server.http, budgetFiles = encrypted))
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, "budget-1", SEALED_COPY_PASSWORD))
            return session
        }
        runBlocking { unlocked() }
        damaged = true
        val session = runBlocking { unlocked() }
        var opened = false
        show(session, encryptedState(), vault) { opened = true }

        val startOver = hasText("Reset sync state") and hasClickAction()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(startOver)
        composeTestRule.onNode(startOver).performClick()
        val confirm = hasText("Download again") and hasClickAction() and hasAnyAncestor(isDialog()) and isEnabled()
        composeTestRule.awaitWithMainLooper { composeTestRule.onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasText("Copies already set aside", substring = true)).assertExists()
        composeTestRule.onNode(confirm).performClick()
        composeTestRule.awaitWithMainLooper { opened }

        assertEquals(listOf("reset-1", "reset-2"), aside.take(2))
        assertEquals(3, aside.size)
        assertFalse(damaged)
    }

    private fun encryptedState() =
        AppState().apply {
            selectedBudgetId = "budget-1"
            selectedBudget = "Home"
            encryptedPassword = SEALED_COPY_PASSWORD
        }

    private suspend fun signedInSession(
        client: TandemApiClient = TandemApiClient(http = fakeServer(listOf("budget-1")), budgetFiles = files),
    ): TandemMobileSession {
        val preferences = AppPreferencesStore(database)
        seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, preferences, withPendingWrite = false, saveOwner = false)
        preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
        val session = TandemMobileSession(client, database, { 1_000L })
        assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
        return session
    }
}
