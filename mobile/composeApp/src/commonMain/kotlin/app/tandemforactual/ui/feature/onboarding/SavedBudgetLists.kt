package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.SavedServerCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.encryptedBudgetsHere
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.unlistedSavedServerCopies
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.cachedBudgetsWithLocalSnapshots
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog

/** The budgets with a copy here for this sign-in, by their last known names; a locked one counts too. */
@Composable
internal fun rememberSavedBudgets(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<BudgetCatalogItem> {
    val vault = LocalEncryptedBudgetVault.current
    val cached by mobileSession.cachedBudgetsState.collectAsState()
    val known = remember(state.cachedBudgetCatalogJson) { decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson) }
    val locked by produceState(emptyList<BudgetCatalogItem>(), known, vault, cached) {
        value = expectedResult { mobileSession.encryptedBudgetsHere(known, vault) }.getOrDefault(emptyList())
    }
    return remember(known, cached, locked) {
        (cachedBudgetsWithLocalSnapshots(known, cached) + locked).distinctBy { it.budgetId }
    }
}

/** The copies here from saved servers that no longer list them, by their last known names. */
@Composable
internal fun rememberUnlistedCopies(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<SavedServerCopy> {
    val cached by mobileSession.cachedBudgetsState.collectAsState()
    val known = remember(state.cachedBudgetCatalogJson) { decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson) }
    val copies by produceState(
        emptyList<SavedServerCopy>(),
        listOf(mobileSession, mobileSession.savedServers, mobileSession.budgetCatalogVersion, cached),
    ) { value = expectedResult { mobileSession.unlistedSavedServerCopies() }.getOrDefault(emptyList()) }
    return remember(copies, known) {
        copies.map { copy -> copy.copy(budget = cachedBudgetsWithLocalSnapshots(known, listOf(copy.budget)).single()) }
    }
}
