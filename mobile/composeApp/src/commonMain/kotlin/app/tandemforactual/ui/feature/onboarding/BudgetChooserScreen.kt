@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.budgetChoicesForSelection
import app.tandemforactual.ui.core.state.cachedBudgetsWithLocalSnapshots
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_ask_the_budget_owner_to
import app.tandemforactual.ui.generated.resources.setup_available_budgets
import app.tandemforactual.ui.generated.resources.setup_available_on_this_server
import app.tandemforactual.ui.generated.resources.setup_choose_a_budget
import app.tandemforactual.ui.generated.resources.setup_choose_a_saved_budget
import app.tandemforactual.ui.generated.resources.setup_choose_a_server_budget_or
import app.tandemforactual.ui.generated.resources.setup_connect_this_device_to_your
import app.tandemforactual.ui.generated.resources.setup_continue
import app.tandemforactual.ui.generated.resources.setup_encrypted_actual_budget
import app.tandemforactual.ui.generated.resources.setup_encrypted_budget_saved_on_this
import app.tandemforactual.ui.generated.resources.setup_loading_budgets
import app.tandemforactual.ui.generated.resources.setup_no_budgets_available
import app.tandemforactual.ui.generated.resources.setup_saved_on_this_device
import app.tandemforactual.ui.generated.resources.setup_saved_with_unsent_changes
import app.tandemforactual.ui.generated.resources.setup_select_the_actual_budget_to
import app.tandemforactual.ui.generated.resources.setup_select_the_budget_saved_on
import app.tandemforactual.ui.generated.resources.setup_sign_in
import app.tandemforactual.ui.generated.resources.setup_sign_in_first
import app.tandemforactual.ui.generated.resources.setup_try_again
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetChooserScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRefreshBudgets: () -> Unit,
    onPrepareBudgetUnlock: (BudgetCatalogItem) -> Unit,
    onOpenSelectedBudget: (BudgetCatalogItem) -> Unit,
) {
    val cachedCatalog = rememberCachedCatalog(state, mobileSession)
    val selectableBudgets =
        budgetChoicesForSelection(mobileSession.budgets, cachedCatalog, mobileSession.budgetCatalogLoaded)
    val usingCachedCatalog = !mobileSession.budgetCatalogLoaded && cachedCatalog.isNotEmpty()
    val keepingChanges = rememberBudgetsKeepingChanges(mobileSession)
    val showSavedOnly = usingCachedCatalog || (mobileSession.budgets.isEmpty() && cachedCatalog.isNotEmpty())
    val hasCachedOnlyBudgets = cachedCatalog.any { cached -> mobileSession.budgets.none { it.budgetId == cached.budgetId } }
    var chooserSelectedBudgetId by rememberSaveable(state.selectedBudgetId) { mutableStateOf(state.selectedBudgetId) }
    LaunchedEffect(selectableBudgets, state.selectedBudgetId) {
        if (selectableBudgets.none { it.budgetId == chooserSelectedBudgetId }) {
            chooserSelectedBudgetId =
                selectableBudgets.firstOrNull { it.budgetId == state.selectedBudgetId }?.budgetId
                    ?: selectableBudgets.firstOrNull()?.budgetId.orEmpty()
        }
    }
    val selectedBudget = selectableBudgets.firstOrNull { it.budgetId == chooserSelectedBudgetId }
    val cachedBudgetSelected = isCachedBudget(selectedBudget, cachedCatalog)
    val selectedBudgetIsAvailable = selectedBudget != null
    val vaultAvailable = LocalEncryptedBudgetVault.current != null
    val needsEncryptionPassword = needsBudgetPassword(selectedBudget, state)
    val scope = rememberCoroutineScope()

    fun chooseBudget(budget: BudgetCatalogItem) {
        chooserSelectedBudgetId = budget.budgetId
    }

    OnboardingLayout(
        content = {
            SetupStepHeader(step = 3, navigation = navigation)
            BudgetChooserHeadline(showSavedOnly, usingCachedCatalog, hasCachedOnlyBudgets)
            KeptChangesNotice(keepingChanges)
            LabelText(stringResource(Res.string.setup_available_budgets))
            BudgetChoices(
                mobileSession,
                selectableBudgets,
                showSavedOnly,
                keepingChanges,
                chooserSelectedBudgetId,
                onChoose = ::chooseBudget,
                onRefreshBudgets = onRefreshBudgets,
                onSignIn = { navigation.open(AppRoute.SIGN_IN) },
            ) { NewBudgetOption(state, mobileSession, scope, onOpenSelectedBudget) }
            HeldBudgetNotices(mobileSession)
            mobileSession.budgetError?.takeIf { selectableBudgets.isNotEmpty() }?.let { error ->
                InlineMessage(error.resolve(), InlineMessageKind.ERROR)
            }
        },
        actions = {
            SetupPrimaryButton(
                stringResource(Res.string.setup_continue),
                modifier = Modifier.fillMaxWidth(),
                enabled = selectedBudgetIsAvailable && (!mobileSession.isLoadingBudgets || cachedBudgetSelected),
                onClick = {
                    selectedBudget?.let { budget ->
                        if (needsEncryptionPassword && !vaultAvailable) onPrepareBudgetUnlock(budget) else onOpenSelectedBudget(budget)
                    }
                },
            )
        },
    )
}

private fun isCachedBudget(
    budget: BudgetCatalogItem?,
    cachedCatalog: List<BudgetCatalogItem>,
): Boolean = budget != null && cachedCatalog.any { it.budgetId == budget.budgetId }

private fun needsBudgetPassword(
    budget: BudgetCatalogItem?,
    state: AppState,
): Boolean =
    budgetPasswordRequired(
        isEncrypted = budget?.isEncrypted == true,
        hasUnlockedPassword = budget?.budgetId == state.selectedBudgetId && state.encryptedPassword.isNotBlank(),
    )

@Composable
private fun rememberCachedCatalog(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<BudgetCatalogItem> {
    val cachedBudgets by mobileSession.cachedBudgetsState.collectAsState()
    return remember(state.cachedBudgetCatalogJson, cachedBudgets) {
        cachedBudgetsWithLocalSnapshots(
            decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson),
            cachedBudgets,
        )
    }
}

/** Whether to choose a saved budget or one from the server, and why. */
@Composable
private fun BudgetChooserHeadline(
    showSavedOnly: Boolean,
    usingCachedCatalog: Boolean,
    hasCachedOnlyBudgets: Boolean,
) {
    SetupHeadline(
        if (showSavedOnly) {
            stringResource(Res.string.setup_choose_a_saved_budget)
        } else {
            stringResource(Res.string.setup_choose_a_budget)
        },
        if (usingCachedCatalog) {
            stringResource(Res.string.setup_select_the_budget_saved_on)
        } else if (hasCachedOnlyBudgets) {
            stringResource(Res.string.setup_choose_a_server_budget_or)
        } else {
            stringResource(Res.string.setup_select_the_actual_budget_to)
        },
    )
}

@Composable
private fun BudgetChoiceCard(
    budgets: List<BudgetCatalogItem>,
    row: @Composable (BudgetCatalogItem) -> Unit,
) {
    SurfaceCard {
        budgets.forEachIndexed { index, budget ->
            if (index > 0) DividerLine()
            row(budget)
        }
    }
}

/** The budgets to choose from, or why there are none yet. */
@Composable
private fun BudgetChoices(
    mobileSession: TandemMobileSession,
    selectableBudgets: List<BudgetCatalogItem>,
    showSavedOnly: Boolean,
    keepingChanges: Set<String>,
    chooserSelectedBudgetId: String,
    onChoose: (BudgetCatalogItem) -> Unit,
    onRefreshBudgets: () -> Unit,
    onSignIn: () -> Unit,
    newBudget: @Composable () -> Unit,
) {
    val savedCopyTimes = rememberSavedCopyTimes(mobileSession, selectableBudgets)
    when {
        showSavedOnly -> {
            BudgetChoiceCard(selectableBudgets) { budget ->
                ChoiceRow(
                    budget.name,
                    savedCopyDetail(
                        budgetDetail(isOnServer = false, budget.isEncrypted, budget.budgetId in keepingChanges),
                        savedCopyTimes[budget.budgetId],
                    ),
                    selected = chooserSelectedBudgetId == budget.budgetId,
                ) { onChoose(budget) }
            }
        }

        selectableBudgets.isNotEmpty() -> {
            BudgetChoiceCard(selectableBudgets) { budget ->
                val isOnServer = mobileSession.budgets.any { it.budgetId == budget.budgetId }
                ChoiceRow(
                    budget.name,
                    savedCopyDetail(
                        budgetDetail(isOnServer, budget.isEncrypted, budget.budgetId in keepingChanges),
                        savedCopyTimes[budget.budgetId],
                    ),
                    selected = chooserSelectedBudgetId == budget.budgetId,
                ) {
                    onChoose(budget)
                }
            }
        }

        mobileSession.isLoadingBudgets -> {
            BodyText(stringResource(Res.string.setup_loading_budgets))
        }

        mobileSession.budgets.isEmpty() && mobileSession.isAuthenticated -> {
            NoServerBudgets(mobileSession, onRefreshBudgets, onSignIn, newBudget)
        }

        mobileSession.budgets.isEmpty() -> {
            SignInFirst(onSignIn)
        }
    }
}

@Composable
private fun budgetDetail(
    isOnServer: Boolean,
    isEncrypted: Boolean,
    keepsChanges: Boolean,
): String =
    when {
        keepsChanges -> stringResource(Res.string.setup_saved_with_unsent_changes)
        !isOnServer && isEncrypted -> stringResource(Res.string.setup_encrypted_budget_saved_on_this)
        !isOnServer -> stringResource(Res.string.setup_saved_on_this_device)
        isEncrypted -> stringResource(Res.string.setup_encrypted_actual_budget)
        else -> stringResource(Res.string.setup_available_on_this_server)
    }

/** Why the server offers no budgets, with a way to start one, try again or sign in again. */
@Composable
private fun NoServerBudgets(
    mobileSession: TandemMobileSession,
    onRefreshBudgets: () -> Unit,
    onSignIn: () -> Unit,
    newBudget: @Composable () -> Unit,
) {
    mobileSession.budgetError?.let { error ->
        InlineMessage(error.resolve(), InlineMessageKind.ERROR)
    }
        ?: EmptyStateCard(
            stringResource(Res.string.setup_no_budgets_available),
            stringResource(Res.string.setup_ask_the_budget_owner_to),
        )
    newBudget()
    SecondaryButton(stringResource(Res.string.setup_try_again), onClick = onRefreshBudgets)
    SecondaryButton(stringResource(Res.string.setup_sign_in), onClick = onSignIn)
}

@Composable
private fun SignInFirst(onSignIn: () -> Unit) {
    SurfaceCard {
        Column(
            Modifier.padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            LabelText(stringResource(Res.string.setup_sign_in_first))
            BodyText(stringResource(Res.string.setup_connect_this_device_to_your))
        }
    }
    SecondaryButton(stringResource(Res.string.setup_sign_in), onClick = onSignIn)
}
