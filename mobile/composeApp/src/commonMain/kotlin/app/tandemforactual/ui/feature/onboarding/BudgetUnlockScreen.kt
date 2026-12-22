@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.restorePendingBudgetSelectionOrigin
import app.tandemforactual.ui.core.ui.BiometricPasswordCheckbox
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.feedback.HelpDisclosure
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_budget_encryption_password
import app.tandemforactual.ui.generated.resources.setup_budget_is_encrypted
import app.tandemforactual.ui.generated.resources.setup_budget_new_key
import app.tandemforactual.ui.generated.resources.setup_budget_password_help
import app.tandemforactual.ui.generated.resources.setup_budget_password_question
import app.tandemforactual.ui.generated.resources.setup_password
import app.tandemforactual.ui.generated.resources.setup_password_saved_with_biometrics
import app.tandemforactual.ui.generated.resources.setup_this_is_not_your_actual
import app.tandemforactual.ui.generated.resources.setup_unlock_budget
import app.tandemforactual.ui.generated.resources.setup_unlock_your_budget
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetUnlockScreen(
    state: AppState,
    navigation: AppNavigation,
    onOpenSelectedBudget: (BudgetCatalogItem) -> Unit,
) {
    val unlock = {
        if (state.encryptedPassword.isNotBlank()) {
            onOpenSelectedBudget(
                BudgetCatalogItem(
                    budgetId = state.selectedBudgetId,
                    name = state.selectedBudget,
                    isEncrypted = state.selectedBudgetEncrypted,
                ),
            )
        }
    }
    OnboardingLayout(
        content = {
            SetupStepHeader(
                step = 3,
                navigation = navigation,
                onBack = {
                    state.restorePendingBudgetSelectionOrigin()
                    navigation.back()
                },
            )
            SetupHeadline(
                stringResource(Res.string.setup_unlock_your_budget),
                stringResource(Res.string.setup_budget_is_encrypted, state.selectedBudget),
            )
            TextFieldCard(
                stringResource(Res.string.setup_budget_encryption_password),
                state.encryptedPassword,
                { state.encryptedPassword = it },
                TextFieldOptions(placeholder = stringResource(Res.string.setup_password), isSecret = true, onSubmit = unlock),
            )
            InfoBubble(stringResource(Res.string.setup_budget_new_key))
            HelpDisclosure(stringResource(Res.string.setup_budget_password_question), stringResource(Res.string.setup_budget_password_help))
            RememberPasswordChoice(state)
        },
        actions = {
            SetupPrimaryButton(
                stringResource(Res.string.setup_unlock_budget),
                modifier = Modifier.fillMaxWidth(),
                enabled = state.encryptedPassword.isNotBlank(),
                onClick = unlock,
            )
        },
    )
}

/** Whether this budget's password is kept behind biometrics, starting from what was chosen for it before. */
@Composable
private fun RememberPasswordChoice(state: AppState) {
    val authenticator = LocalDeviceAuthenticator.current
    val canRemember = authenticator?.canStoreSecrets() == true
    LaunchedEffect(state.selectedBudgetId) {
        val budgetId = state.selectedBudgetId
        val saved = authenticator?.hasStoredSecret(budgetPasswordSecretId(budgetId)) == true
        state.rememberBudgetPasswordWithBiometrics = saved || budgetId in state.biometricBudgetIds
    }
    InfoBubble(
        stringResource(
            if (canRemember && state.rememberBudgetPasswordWithBiometrics) {
                Res.string.setup_password_saved_with_biometrics
            } else {
                Res.string.setup_this_is_not_your_actual
            },
        ),
    )
    if (canRemember) {
        BiometricPasswordCheckbox(state.rememberBudgetPasswordWithBiometrics) { state.rememberBudgetPasswordWithBiometrics = it }
    }
}
