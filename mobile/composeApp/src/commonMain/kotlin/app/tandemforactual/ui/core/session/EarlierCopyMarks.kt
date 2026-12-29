package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.hasDeviceCopy
import app.tandemforactual.data.store.BudgetNeed

private const val MARK_PREFIX = "internal:earlier-copy:"
private const val KEPT_PREFIX = "internal:kept-earlier-copy:"

/** An old, unencrypted copy of the budget now called [name]; [need] is why it can't be removed. */
internal data class EarlierCopy(
    val budgetId: String,
    val name: String,
    val need: BudgetNeed? = null,
)

internal class EarlierCopyState {
    var question by mutableStateOf<EarlierCopy?>(null)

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

internal fun TandemMobileSession.closeEarlierCopyQuestion(copy: EarlierCopy) {
    earlierCopies.closed += copy.budgetId
    earlierCopies.question = null
}

/** Notes that [copy] is on this device unencrypted, for the budget lists to say. */
internal suspend fun TandemMobileSession.markEarlierCopy(copy: EarlierCopy) {
    preferencesStore?.putValue(MARK_PREFIX + copy.budgetId, copy.name)
    earlierCopies.marks += 1
}

/** The unencrypted old copies still on this device that this sign-in may see, each with why it has to stay now. */
internal suspend fun TandemMobileSession.markedEarlierCopies(): List<EarlierCopy> =
    preferencesStore
        ?.read()
        .orEmpty()
        .filterKeys { it.startsWith(MARK_PREFIX) }
        .map { (key, name) -> EarlierCopy(key.removePrefix(MARK_PREFIX), name) }
        .filter { mayShowBudget(it.budgetId) && apiClient.hasDeviceCopy(it.budgetId) }
        .map { it.copy(need = needOf(it.budgetId)) }

/** Drops the notes about [budgetId] once its copy is gone from this device. */
internal suspend fun TandemMobileSession.forgetEarlierCopy(budgetId: String) {
    preferencesStore?.remove(MARK_PREFIX + budgetId)
    preferencesStore?.remove(KEPT_PREFIX + budgetId)
    earlierCopies.marks += 1
}
