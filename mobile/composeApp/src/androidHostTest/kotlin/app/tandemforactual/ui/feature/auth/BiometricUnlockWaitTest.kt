package app.tandemforactual.ui.feature.auth

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.UnlockWait
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BiometricUnlockWaitTest {
    @Test
    fun biometricsArentOfferedUntilTheWrongPasswordWaitEnds() {
        val prompts = mutableListOf<String>()
        val authenticator =
            object : DeviceAuthenticator {
                override fun isAvailable() = true

                override fun authenticate(
                    title: String,
                    onResult: (DeviceAuthResult) -> Unit,
                ) = onResult(DeviceAuthResult.SUCCESS)

                override fun readSecret(
                    id: String,
                    title: String,
                    onResult: (String?) -> Unit,
                ) {
                    prompts += id
                }
            }

        unlocker(authenticator, elapsedMillis = 30_999L).unlockWithBiometrics()
        assertEquals(emptyList<String>(), prompts)

        unlocker(authenticator, elapsedMillis = 31_000L).unlockWithBiometrics()
        assertEquals(1, prompts.size)
    }

    private fun unlocker(
        authenticator: DeviceAuthenticator,
        elapsedMillis: Long,
    ): EncryptedBudgetUnlocker {
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                unlockWait = UnlockWait(millis = 30_000L, startedAt = 1_000L)
            }
        return EncryptedBudgetUnlocker(
            state = state,
            mobileSession = TandemMobileSession(TandemApiClient(), null, { 1_000L }),
            authenticator = authenticator,
            vault = null,
            lockState = AppLockState(),
            onUnlocked = {},
            form = EncryptedBudgetUnlockForm(hasStoredPassword = true, rememberWithBiometrics = true, error = null),
            progress = EncryptedBudgetUnlockProgress(),
            scope = CoroutineScope(Dispatchers.Unconfined),
            canUseBiometrics = true,
            prompts = UnlockPromptTitles("Unlock", "Speed up", "Remember"),
            elapsedMillis = { elapsedMillis },
        )
    }
}
