package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.hasDeviceCopy
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BudgetNeed
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MARK_PREFIX = "internal:earlier-copy:"
private const val KEPT_PREFIX = "internal:kept-earlier-copy:"

/** An old, unencrypted copy of the budget now called [name]; [need] is why it can't be removed. */
internal data class EarlierCopy(
    val budgetId: String,
    val name: String,
    val need: BudgetNeed? = null,
    /** Set for an encrypted old copy whose plans are still in its vault. */
    val vaultPlans: VaultPlans? = null,
    /** Saved transactions still waiting for the vault a reset replaced, [locked] with its old password. */
    val waiting: Int = 0,
    val locked: Boolean = false,
)

/** Why plans are still in an old vault. */
internal enum class VaultPlans {
    /** Another password locks them, and giving that one again brings them over. */
    AWAIT_PASSWORD,

    /** Another password locks them, and giving it again would leave newer plans behind. */
    LOCKED,

    /** The vault opened and some of them couldn't move. */
    LEFT,
}

internal class EarlierCopyState {
    var question by mutableStateOf<EarlierCopy?>(null)

    /** Earlier vault to budget, where it didn't open or kept something, so it isn't opened again at every sync. */
    val triedVaults = mutableSetOf<Pair<String, String>>()

    /** Copies whose last removal failed. */
    var failed by mutableStateOf(emptySet<String>())

    /** Follows [watchedVault], the bound vault once it's saved, noting that it holds plans. */
    var plansWatch: Job? = null
    var watchedVault: TandemDatabase? = null

    /** Bumped when a mark changes, so the lists read them again. */
    var marks by mutableIntStateOf(0)

    /** The budget whose new vault isn't saved yet. */
    var uncommittedVault: String? = null

    /** Copies whose question was closed without an answer, asked about again at a later start. */
    val closed = mutableSetOf<String>()

    /** Copies found to hold changes, so those aren't counted again at every sync. */
    val holding = mutableMapOf<String, BudgetNeed>()
}

/** Whether the question about [budgetId] may come up by itself: no other one is up, and it was neither closed nor kept. */
internal suspend fun TandemMobileSession.mayAskAbout(budgetId: String): Boolean =
    earlierCopies.question == null &&
        budgetId !in earlierCopies.closed &&
        preferencesStore?.read()?.containsKey(KEPT_PREFIX + budgetId) == false

internal suspend fun TandemMobileSession.keepEarlierCopy(copy: EarlierCopy) {
    preferencesStore?.putValue(KEPT_PREFIX + copy.budgetId, copy.name)
    earlierCopies.question = null
}

/** Keeps [copy] in the session's own scope, which outlasts the question and the page. */
internal fun TandemMobileSession.startKeepingEarlierCopy(copy: EarlierCopy) {
    sessionScope.launch { expectedResult { keepEarlierCopy(copy) } }
}

/**
 * Removes [copy] in the session's own scope, which outlasts the question and the page. When [asked] by the question and
 * the copy stays, the question comes back saying why.
 */
internal fun TandemMobileSession.startRemovingEarlierCopy(
    copy: EarlierCopy,
    asked: Boolean,
) {
    earlierCopies.failed -= copy.budgetId
    sessionScope.launch {
        val result = expectedResult { removeEarlierCopy(copy) }
        if (result.isFailure) {
            earlierCopies.failed += copy.budgetId
            earlierCopies.marks += 1
        }
        val need = result.getOrNull()
        if (asked && (result.isFailure || need != null)) earlierCopies.question = copy.copy(need = need)
    }
}

internal fun TandemMobileSession.closeEarlierCopyQuestion(copy: EarlierCopy) {
    earlierCopies.closed += copy.budgetId
    earlierCopies.question = null
}

/** Notes that [copy] is on this device unencrypted, for the budget lists to say. */
internal suspend fun TandemMobileSession.markEarlierCopy(copy: EarlierCopy) {
    preferencesStore?.putValue(MARK_PREFIX + copy.budgetId, copy.name)
    earlierCopies.marks += 1
}

/**
 * The unencrypted old copies still on this device that this sign-in may see, each with why it has to stay now. A note
 * left about a copy that's gone is dropped.
 */
internal suspend fun TandemMobileSession.markedEarlierCopies(): List<EarlierCopy> {
    val (here, gone) =
        preferencesStore
            ?.read()
            .orEmpty()
            .filterKeys { it.startsWith(MARK_PREFIX) }
            .map { (key, name) -> EarlierCopy(key.removePrefix(MARK_PREFIX), name) }
            .filter { mayShowBudget(it.budgetId) }
            .partition { apiClient.hasDeviceCopy(it.budgetId) }
    gone.forEach { expectedResult { forgetEarlierCopy(it.budgetId) } }
    return here.map { it.copy(need = needOf(it.budgetId)) }
}

/** Drops the notes about [budgetId] once its copy is gone from this device. */
internal suspend fun TandemMobileSession.forgetEarlierCopy(budgetId: String) {
    preferencesStore?.remove(KEPT_PREFIX + budgetId)
    preferencesStore?.remove(MARK_PREFIX + budgetId)
    earlierCopies.marks += 1
}
