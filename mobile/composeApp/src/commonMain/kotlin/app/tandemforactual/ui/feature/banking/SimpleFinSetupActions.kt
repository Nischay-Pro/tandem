package app.tandemforactual.ui.feature.banking

import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Opens the SimpleFIN setup sheet and saves or removes the token it's given. */
internal class SimpleFinSetupActions(
    private val ui: BankConnectionsState,
    private val scope: CoroutineScope,
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val onSaved: () -> Unit,
) {
    fun openSimpleFinSetup(current: BankCredentialSource?) {
        ui.simpleFinSetup = SimpleFinSetup(current, checkingServerAccess = true)
        scope.launch {
            val access =
                expectedResult { mobileSession.banking.canManageServerBankCredentials() }.fold(
                    { it to false },
                    { false to true },
                )
            ui.simpleFinSetup =
                ui.simpleFinSetup?.copy(
                    allowServer = access.first,
                    checkingServerAccess = false,
                    serverAccessCheckFailed = access.second,
                )
        }
    }

    fun saveSimpleFinToken(
        token: String,
        target: BankCredentialSource,
    ) = updateSimpleFin { mobileSession.banking.saveSimpleFinToken(state.selectedBudgetId, token, target) }

    fun removeSimpleFinBudgetToken() = updateSimpleFin { mobileSession.banking.removeSimpleFinBudgetToken(state.selectedBudgetId) }

    private fun updateSimpleFin(change: suspend () -> Unit) {
        ui.simpleFinSetup = ui.simpleFinSetup?.copy(saving = true, error = null) ?: return
        mobileSession.sessionScope.launch {
            try {
                expectedResult { change() }.fold(
                    {
                        ui.simpleFinSetup = null
                        onSaved()
                    },
                    { ui.simpleFinSetup = ui.simpleFinSetup?.copy(saving = false, error = credentialFailure(it)) },
                )
            } catch (error: CancellationException) {
                ui.simpleFinSetup = ui.simpleFinSetup?.copy(saving = false)
                throw error
            }
        }
    }
}
