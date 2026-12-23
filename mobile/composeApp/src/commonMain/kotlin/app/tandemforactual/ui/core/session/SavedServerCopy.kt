package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_saved_budget
import app.tandemforactual.ui.generated.resources.session_saved_budget_currency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/** A budget's copy here from saved [server], which no longer lists it. */
internal data class SavedServerCopy(
    val server: SavedServer,
    val budget: BudgetCatalogItem,
)

/** The copies here that came from a saved server but aren't in its list, whichever server is signed in to. */
internal suspend fun TandemMobileSession.unlistedSavedServerCopies(): List<SavedServerCopy> {
    val repository = mainStorage?.repository ?: return emptyList()
    val vaults = vaultsWithUnsentEdits()
    val copies = repository.findCachedBudgetIds() + vaults
    val owners = budgetServerMap()
    return savedServers.flatMap { server ->
        val listed = server.budgets.map { it.budgetId }
        copies
            .distinct()
            .filter { owners[it] == server.owner && it !in listed }
            .map { SavedServerCopy(server, unnamedCopy(it, repository, isEncrypted = it in vaults)) }
    }
}

/** The encrypted budgets among [known] with a copy here that this sign-in may open, though they're still locked. */
internal suspend fun TandemMobileSession.encryptedBudgetsHere(
    known: List<BudgetCatalogItem>,
    vault: EncryptedBudgetVault?,
): List<BudgetCatalogItem> = known.filter { it.isEncrypted && vault.holdsCopyOf(it.budgetId) && mayShowBudget(it.budgetId) }

/** Whether the vault keeps a copy of [budgetId], read off the main thread as it may load the vault's file. */
internal suspend fun EncryptedBudgetVault?.holdsCopyOf(budgetId: String): Boolean =
    this != null && withContext(Dispatchers.Default) { hasStore(budgetId) }

/** A copy here whose own name isn't known, told apart by its currency. */
internal suspend fun unnamedCopy(
    budgetId: String,
    repository: LocalBudgetRepository?,
    isEncrypted: Boolean,
): BudgetCatalogItem {
    val currencyCode = repository?.readBudgetDisplaySettings(budgetId)?.currencyCode?.ifEmpty { null }
    val name =
        sampleBudgetName(budgetId)?.let { getString(it) }
            ?: currencyCode?.let { getString(Res.string.session_saved_budget_currency, it) }
            ?: getString(Res.string.session_saved_budget)
    return BudgetCatalogItem(budgetId, name, isEncrypted)
}
