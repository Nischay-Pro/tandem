package app.tandemforactual.ui.feature.auth

import app.tandemforactual.api.client.BudgetKeyWork
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.SealedCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.markVaultUnsentEdits
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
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
        open: suspend () -> TandemDatabase?,
    ) = EncryptedBudgetUnlocker(
        state = state.apply { selectedBudgetId = "budget-1" },
        mobileSession = session,
        authenticator = authenticator,
        vault = ScriptedVault(hasVault, open),
        lockState = AppLockState(),
        onUnlocked = {},
        form = form,
        progress = progress,
        scope = CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> }),
        canUseBiometrics = false,
        retryAtMillis = 0L,
        prompts = UnlockPromptTitles("Unlock", "Speed up", "Remember"),
    )

    private class ScriptedVault(
        private val hasVault: Boolean,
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

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }
}
