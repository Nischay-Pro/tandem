package app.tandemforactual.ui.feature.auth

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EncryptedBudgetUnlockerTest {
    @Test
    fun aFailedUnlockCheckNeverLeavesTheButtonsStuckOnUnlocking() {
        val vault =
            object : EncryptedBudgetVault {
                override fun hasStore(budgetId: String) = true

                override suspend fun open(
                    budgetId: String,
                    password: String,
                ): TandemDatabase? = error("vault unavailable")

                override suspend fun create(
                    budgetId: String,
                    password: String,
                ): PendingEncryptedBudget = error("not used")

                override fun delete(budgetId: String) = Unit

                override fun deleteAll() = Unit
            }
        val progress = EncryptedBudgetUnlockProgress()
        val unlocker =
            EncryptedBudgetUnlocker(
                state = AppState().apply { selectedBudgetId = "budget-1" },
                mobileSession = TandemMobileSession(TandemApiClient(), null, { 1_000L }),
                authenticator = null,
                vault = vault,
                lockState = AppLockState(),
                onUnlocked = {},
                form = EncryptedBudgetUnlockForm(hasStoredPassword = false, rememberWithBiometrics = false, error = null),
                progress = progress,
                scope = CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> }),
                canUseBiometrics = false,
                retryAtMillis = 0L,
                prompts = UnlockPromptTitles("Unlock", "Speed up", "Remember"),
            )

        unlocker.submit("password", fromBiometrics = false)

        assertFalse(progress.checking)
    }
}
