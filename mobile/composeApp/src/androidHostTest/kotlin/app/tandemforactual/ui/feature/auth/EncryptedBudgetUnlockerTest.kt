package app.tandemforactual.ui.feature.auth

import app.tandemforactual.api.client.BudgetKeyWork
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.SealedCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.dropUnlock
import app.tandemforactual.ui.core.session.markVaultUnsentEdits
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EncryptedBudgetUnlockerTest {
    @Test
    fun aFailedUnlockCheckNeverLeavesTheButtonsStuckOnUnlocking(): Unit =
        runBlocking {
            val progress = EncryptedBudgetUnlockProgress()
            val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })

            unlocker(session, AppState(), form(), progress) { error("vault unavailable") }.submit("password", fromBiometrics = false)

            withTimeout(5_000) { while (progress.checking) delay(5) }
        }

    @Test
    fun cancellingASlowCheckFreesTheButtons(): Unit =
        runBlocking {
            val progress = EncryptedBudgetUnlockProgress()
            val client = TandemApiClient(budgetFiles = SealedCopy, keyWork = BudgetKeyWork { awaitCancellation() })
            val session = TandemMobileSession(client, null, { 1_000L })
            unlocker(session, AppState(), form(), progress) { null }.submit("password", fromBiometrics = false)
            delay(50)
            assertTrue(progress.checking)

            progress.cancel()

            withTimeout(5_000) { while (progress.checking) delay(5) }
        }

    @Test
    fun cancellingWhileTheVaultOpensForgetsItsKey(): Unit =
        runBlocking {
            val main = newDatabase()
            val saved = newDatabase()
            val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
            val state = AppState()
            val progress = EncryptedBudgetUnlockProgress()
            val opening = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val forgotten = mutableListOf<String>()
            unlocker(session, state, form(), progress, forgotten = forgotten) {
                opening.complete(Unit)
                release.await()
                saved
            }.submit(SEALED_COPY_PASSWORD, fromBiometrics = false)
            opening.await()
            val check = checkNotNull(progress.check)

            progress.cancel()
            release.complete(Unit)
            withTimeout(5_000) { check.join() }

            assertEquals(listOf("budget-1"), forgotten)
            assertNull(session.boundEncryptedBudgetId)
            assertNull(session.scheduleActionEncryptionPasswords["budget-1"])
            assertEquals(0, state.unlockFailureCount)
            session.stopWork()
            main.close()
            saved.close()
        }

    @Test
    fun aSavedPasswordIsKeptWhileThereIsAVaultItMayOpen(): Unit =
        runBlocking {
            for ((unsent, hasVault) in listOf(true to true, false to true, false to false)) {
                val main = newDatabase()
                val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
                session.markVaultUnsentEdits("budget-1", unsent)
                val authenticator = SecretKeeper()
                val state = AppState()
                val form = form()
                val progress = EncryptedBudgetUnlockProgress()

                unlocker(session, state, form, progress, authenticator, hasVault) { null }.submit("saved", fromBiometrics = true)
                withTimeout(5_000) { while (form.error == null) delay(5) }

                assertFalse(progress.checking)
                assertEquals(if (hasVault) 0 else 1, authenticator.deleted)
                assertEquals(hasVault, form.hasStoredPassword)
                assertTrue(form.usePassword)
                assertEquals(1, state.unlockFailureCount)
                assertEquals(1, form.rejections)
                session.stopWork()
                main.close()
            }
        }

    @Test
    fun aCheckThatEndsAfterTheNextLockOpensNothing(): Unit =
        runBlocking {
            for (late in listOf(true, false)) {
                val main = newDatabase()
                val saved = newDatabase()
                val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
                session.encryptedStorageRequired = setOf("budget-1")
                val state = AppState()
                val progress = EncryptedBudgetUnlockProgress()
                val opening = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()

                unlocker(session, state, form(), progress, lockState = lock) {
                    opening.complete(Unit)
                    release.await()
                    saved
                }.submit(SEALED_COPY_PASSWORD, fromBiometrics = false)
                opening.await()
                leaveFor(if (late) DELAY else DELAY - 1)
                release.complete(Unit)
                withTimeout(5_000) { while (progress.checking || (!late && !lock.unlocked)) delay(5) }

                assertEquals(!late, lock.unlocked)
                assertEquals(if (late) "" else SEALED_COPY_PASSWORD, state.encryptedPassword)
                assertEquals(if (late) null else "budget-1", session.boundEncryptedBudgetId)
                if (late) assertNull(session.scheduleActionEncryptionPasswords["budget-1"])
                session.stopWork()
                main.close()
                saved.close()
            }
        }

    @Test
    fun cancellingWhileALateCheckIsDroppedStillDropsIt(): Unit =
        runBlocking {
            val main = newDatabase()
            val saved = newDatabase()
            val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
            session.bindEncryptedBudgetDatabase("budget-1", saved)
            session.scheduleActionEncryptionPasswords["budget-1"] = SEALED_COPY_PASSWORD
            session.synchronizationMutex.lock()
            val dropping = launch(Dispatchers.Unconfined) { session.dropUnlock("budget-1") }

            dropping.cancel()
            session.synchronizationMutex.unlock()
            withTimeout(5_000) { dropping.join() }

            assertNull(session.boundEncryptedBudgetId)
            assertNull(session.scheduleActionEncryptionPasswords["budget-1"])
            session.stopWork()
            main.close()
            saved.close()
        }

    @Test
    fun aFingerprintAnswerAfterTheNextLockIsIgnored() {
        val authenticator = SlowAnswers()
        val state = AppState()
        val progress = EncryptedBudgetUnlockProgress()
        val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
        val unlocker = unlocker(session, state, form(), progress, authenticator, lockState = lock) { error("nothing should be checked") }

        unlocker.unlockWithBiometrics()
        leaveFor(DELAY)
        authenticator.read(SEALED_COPY_PASSWORD)

        assertFalse(progress.prompting || progress.checking)
        assertEquals("", state.encryptedPassword)
    }

    @Test
    fun savingThePasswordAfterTheNextLockOpensNothing(): Unit =
        runBlocking {
            val main = newDatabase()
            val saved = newDatabase()
            val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
            val authenticator = SlowAnswers()
            val state = AppState()
            val form = EncryptedBudgetUnlockForm(hasStoredPassword = false, rememberWithBiometrics = true, error = null)
            val progress = EncryptedBudgetUnlockProgress()
            unlocker(
                session,
                state,
                form,
                progress,
                authenticator,
                lockState = lock,
            ) { saved }.submit(SEALED_COPY_PASSWORD, fromBiometrics = false)
            withTimeout(5_000) { authenticator.saving.await() }

            leaveFor(DELAY)
            authenticator.store(DeviceAuthResult.SUCCESS)

            assertFalse(lock.unlocked)
            assertEquals("", state.encryptedPassword)
            session.stopWork()
            main.close()
            saved.close()
        }

    private var clock = 0L
    private val lock = AppLockState { clock }

    private fun leaveFor(millis: Long) {
        lock.onForegroundChanged(foreground = false, DELAY)
        clock += millis
        lock.onForegroundChanged(foreground = true, DELAY)
    }

    /** Answers its prompts only when the test does. */
    private class SlowAnswers : DeviceAuthenticator {
        lateinit var read: (String?) -> Unit
        lateinit var store: (DeviceAuthResult) -> Unit
        val saving = CompletableDeferred<Unit>()

        override fun isAvailable() = true

        override fun canStoreSecrets() = true

        override fun authenticate(
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) = error("not used")

        override fun readSecret(
            id: String,
            title: String,
            onResult: (String?) -> Unit,
        ) {
            read = onResult
        }

        override fun storeSecret(
            id: String,
            secret: String,
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) {
            store = onResult
            saving.complete(Unit)
        }
    }

    private companion object {
        const val DELAY = 60_000L
    }

    private class SecretKeeper : DeviceAuthenticator {
        var deleted = 0

        override fun isAvailable() = true

        override fun authenticate(
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) = onResult(DeviceAuthResult.SUCCESS)

        override fun deleteSecret(id: String) {
            deleted += 1
        }
    }

    private fun form() = EncryptedBudgetUnlockForm(hasStoredPassword = true, rememberWithBiometrics = false, error = null)

    private fun unlocker(
        session: TandemMobileSession,
        state: AppState,
        form: EncryptedBudgetUnlockForm,
        progress: EncryptedBudgetUnlockProgress,
        authenticator: DeviceAuthenticator? = null,
        hasVault: Boolean = true,
        lockState: AppLockState = AppLockState(),
        forgotten: MutableList<String> = mutableListOf(),
        open: suspend () -> TandemDatabase?,
    ) = EncryptedBudgetUnlocker(
        state = state.apply { selectedBudgetId = "budget-1" },
        mobileSession = session,
        authenticator = authenticator,
        vault = ScriptedVault(hasVault, forgotten, open),
        lockState = lockState,
        onUnlocked = {},
        form = form,
        progress = progress,
        scope = CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> }),
        canUseBiometrics = authenticator?.canStoreSecrets() == true,
        prompts = UnlockPromptTitles("Unlock", "Speed up", "Remember"),
    )

    private class ScriptedVault(
        private val hasVault: Boolean,
        private val forgotten: MutableList<String>,
        private val onOpen: suspend () -> TandemDatabase?,
    ) : EncryptedBudgetVault {
        override fun hasStore(budgetId: String) = hasVault

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = onOpen()

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget = error("not used")

        override fun forgetKey(budgetId: String) {
            forgotten += budgetId
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }
}
