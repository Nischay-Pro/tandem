package app.tandemforactual.ui.feature.auth

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.EncryptedBudgetUnlockResult
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.SealedCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.markVaultUnsentEdits
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.reopenWithKeptPassword
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReplacedVaultUnlockTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val main = newDatabase()
    private val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
    private val state =
        AppState().apply {
            selectedBudgetId = "budget-1"
            selectedBudget = "Home"
            selectedBudgetEncrypted = true
        }
    private val vault = OtherPasswordVault("other", newDatabase())

    @AfterTest
    fun closeDatabase() {
        runBlocking { session.stopWork() }
        main.close()
    }

    @Test
    fun theSavedPasswordOpensTheOldVaultWithoutAsking() {
        val authenticator = SavedPassword("other")
        val opened = unlocker(authenticator, savedMayOpen = true) { it.trySaved() }

        assertEquals(listOf(SEALED_COPY_PASSWORD), opened)
        assertEquals(SEALED_COPY_PASSWORD, vault.password)
    }

    @Test
    fun aSavedPasswordThatDoesntOpenItIsKeptAndTheOldOneIsAskedFor() {
        val authenticator = SavedPassword("nope")
        val opened = unlocker(authenticator, savedMayOpen = true) { it.trySaved() }

        assertEquals(emptyList(), opened)
        assertEquals(false, form.savedMayOpenVault)
        assertEquals(true, form.savedWasRefused)
        assertEquals(0, authenticator.deleted)
        assertEquals(0, state.unlockFailureCount)
        assertEquals("other", vault.password)
    }

    @Test
    fun aPasswordKeptForBackgroundWorkIsTriedOnTheOldVaultToo(): Unit =
        runBlocking {
            for (kept in listOf("other-budget" to "other", "budget-1" to SEALED_COPY_PASSWORD)) {
                val store = memoryCredentialStore(BackgroundBudgetKey.encode(kept.first, kept.second))
                assertNull(session.reopenWithKeptPassword(vault, "budget-1", SEALED_COPY_PASSWORD, store))
            }
            val useless = memoryCredentialStore(BackgroundBudgetKey.encode("budget-1", "nope"))
            val refused = session.reopenWithKeptPassword(vault, "budget-1", SEALED_COPY_PASSWORD, useless)
            assertEquals(EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG, refused)
            assertEquals("other", vault.password)

            val store = memoryCredentialStore(BackgroundBudgetKey.encode("budget-1", "other"))
            val opened = session.reopenWithKeptPassword(vault, "budget-1", SEALED_COPY_PASSWORD, store)
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, opened)
        }

    @Test
    fun aRefusedSavedPasswordGoesWhenTheRightOneIsntSavedInstead() {
        for (refused in listOf(true, false)) {
            val authenticator = SavedPassword("nope").apply { stores = false }
            val asked = EncryptedBudgetUnlockForm(hasStoredPassword = true, rememberWithBiometrics = true, error = null)
            asked.savedWasRefused = refused

            unlockerFor(asked, authenticator).rememberChoice(SEALED_COPY_PASSWORD, fromBiometrics = false)

            assertEquals(if (refused) 1 else 0, authenticator.deleted)
            assertEquals(SEALED_COPY_PASSWORD, state.encryptedPassword)
        }
    }

    @Test
    fun anOldPasswordAcceptedAfterTheNextLockOpensNothing(): Unit =
        runBlocking {
            session.encryptedStorageRequired = setOf("budget-1")
            val opened = mutableListOf<String>()
            vault.beforeChange = {
                lockState.onForegroundChanged(foreground = false, delayMillis = 1_000L)
                clock += 1_000L
                lockState.onForegroundChanged(foreground = true, delayMillis = 1_000L)
            }

            replaced(null) { opened += it }.submit("other")
            withTimeout(5_000) { while (progress.checking) delay(5) }

            assertEquals(emptyList(), opened)
            assertNull(session.boundEncryptedBudgetId)
            assertEquals(SEALED_COPY_PASSWORD, vault.password, "the copy already takes the right password")
        }

    @Test
    fun aBudgetsBiometricsChoiceIsItsOwn() {
        for (appLock in listOf(true, false)) {
            state.biometricLockEnabled = appLock
            for (keep in listOf(true, false)) {
                state.biometricBudgetIds = setOf("budget-2") + if (keep) emptySet() else setOf("budget-1")
                val form = EncryptedBudgetUnlockForm(hasStoredPassword = false, rememberWithBiometrics = keep, error = null)

                val authenticator = SavedPassword("other")
                unlockerFor(form, authenticator).rememberChoice(SEALED_COPY_PASSWORD, fromBiometrics = false)

                assertEquals(if (keep) 1 else 0, authenticator.savePrompts, "only a ticked box asks for biometrics")
                assertEquals(if (keep) setOf("budget-1", "budget-2") else setOf("budget-2"), state.biometricBudgetIds)
                assertEquals(appLock, state.biometricLockEnabled)
            }
        }
    }

    @Test
    fun aWrongOldPasswordCountsAsATry() {
        assertEquals(emptyList(), unlocker(null, savedMayOpen = false) { it.submit("nope") })

        assertEquals(1, state.unlockFailureCount)
        assertEquals(1, form.rejections)
    }

    @Test
    fun goingWithoutTheOldCopyIsAlwaysOfferedAndNeedsAConfirmation() {
        form.savedMayOpenVault = true
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReplacedVaultForm(form, checking = false, waitSeconds = 0L, "Home", waiting = 2, replaced(null) {})
            }
        }

        composeTestRule.onNodeWithText("Try the saved password").assertExists()
        composeTestRule.onNodeWithText("Open without the old copy").performClick()

        composeTestRule.onNodeWithText("Open without the old copy?").assertExists()
        composeTestRule.onNodeWithText("2 saved transactions waiting here can’t be read afterwards.").assertExists()
        composeTestRule.onNodeWithText("Go back").performClick()
        composeTestRule.onNodeWithText("Open without the old copy?").assertDoesNotExist()
        assertEquals(0, vault.created)
    }

    @Test
    fun theAppLockForgetsThePasswordAndAWrongOneStaysLocked() {
        val lockState = AppLockState(monotonicMillis = { clock })
        lockState.unlock()
        state.encryptedPassword = SEALED_COPY_PASSWORD
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AppLockGate(state, session, AppRoute.BUDGET, null, lockState, appInForeground = true, onChooseBudget = {
                }, vault = vault, startupLoaded = true)
            }
        }
        composeTestRule.runOnIdle {
            lockState.onForegroundChanged(foreground = false, delayMillis = 1_000L)
            clock = 2_000L
            lockState.onForegroundChanged(foreground = true, delayMillis = 1_000L)
        }

        composeTestRule.waitUntil(5_000) { composeTestRule.runOnIdle { state.encryptedPassword.isEmpty() } }
        composeTestRule.onNodeWithText("Unlock").assertExists()
        val wrong = EncryptedBudgetUnlockForm(hasStoredPassword = false, rememberWithBiometrics = false, error = null)
        unlockerFor(wrong).submit("wrong", fromBiometrics = false)
        composeTestRule.waitUntil(5_000) { composeTestRule.runOnIdle { wrong.error != null } }
        assertEquals("", state.encryptedPassword)
        assertEquals("other", vault.password)
    }

    private var clock = 0L
    private val lockState = AppLockState { clock }
    private val form =
        EncryptedBudgetUnlockForm(hasStoredPassword = true, rememberWithBiometrics = false, error = null).apply {
            provenPassword = SEALED_COPY_PASSWORD
        }
    private val progress = EncryptedBudgetUnlockProgress()

    private fun replaced(
        authenticator: DeviceAuthenticator?,
        onUnlocked: (String) -> Unit,
    ) = ReplacedVaultUnlocker(
        state,
        session,
        authenticator,
        vault,
        lockState,
        form,
        progress,
        CoroutineScope(Dispatchers.Unconfined),
        "Unlock",
        onUnlocked = onUnlocked,
    )

    private fun unlocker(
        authenticator: DeviceAuthenticator?,
        savedMayOpen: Boolean,
        act: (ReplacedVaultUnlocker) -> Unit,
    ): List<String> {
        val opened = mutableListOf<String>()
        runBlocking {
            session.markVaultUnsentEdits("budget-1", unsent = true)
            form.savedMayOpenVault = savedMayOpen
            act(replaced(authenticator) { opened += it })
            withTimeout(5_000) { while (progress.checking) delay(5) }
        }
        return opened
    }

    private fun unlockerFor(
        form: EncryptedBudgetUnlockForm,
        authenticator: DeviceAuthenticator? = null,
    ) = EncryptedBudgetUnlocker(
        state = state,
        mobileSession = session,
        authenticator = authenticator,
        vault = vault,
        lockState = AppLockState(),
        onUnlocked = {},
        form = form,
        progress = EncryptedBudgetUnlockProgress(),
        scope = CoroutineScope(Dispatchers.Unconfined),
        canUseBiometrics = authenticator != null,
        prompts = UnlockPromptTitles("Unlock", "Speed up", "Remember"),
    )

    private class SavedPassword(
        private val password: String,
    ) : DeviceAuthenticator {
        var deleted = 0
        var stores = true
        var savePrompts = 0

        override fun isAvailable() = true

        override fun authenticate(
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) = onResult(DeviceAuthResult.SUCCESS)

        override fun readSecret(
            id: String,
            title: String,
            onResult: (String?) -> Unit,
        ) = onResult(password)

        override fun storeSecret(
            id: String,
            secret: String,
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) {
            savePrompts += 1
            onResult(if (stores) DeviceAuthResult.SUCCESS else DeviceAuthResult.UNAVAILABLE)
        }

        override fun deleteSecret(id: String) {
            deleted += 1
        }
    }

    private class OtherPasswordVault(
        var password: String,
        private val saved: TandemDatabase,
    ) : EncryptedBudgetVault {
        var created = 0
        var beforeChange = {}

        override fun hasStore(budgetId: String) = true

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = saved.takeIf { password == this.password }

        override suspend fun changePassword(
            budgetId: String,
            oldPassword: String,
            oldKey: ByteArray?,
            newPassword: String,
        ): Boolean {
            beforeChange()
            return (oldPassword == password).also { if (it) password = newPassword }
        }

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            created += 1
            error("Nothing should be created")
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }
}
