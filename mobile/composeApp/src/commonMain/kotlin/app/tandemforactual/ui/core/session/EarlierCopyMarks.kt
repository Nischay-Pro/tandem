package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.hasDeviceCopy
import app.tandemforactual.data.store.BudgetNeed

private const val MARK_PREFIX = "internal:earlier-copy:"
private const val KEPT_PREFIX = "internal:kept-earlier-copy:"
private const val MARK_SEPARATOR = '|'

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
    val holding = mutableSetOf<String>()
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
    val value = "${copy.need?.name.orEmpty()}$MARK_SEPARATOR${copy.name}"
    preferencesStore?.putValue(MARK_PREFIX + copy.budgetId, value)
    earlierCopies.marks += 1
}

/** The unencrypted old copies still on this device that this sign-in may see. */
internal suspend fun TandemMobileSession.markedEarlierCopies(): List<EarlierCopy> =
    preferencesStore
        ?.read()
        .orEmpty()
        .filterKeys { it.startsWith(MARK_PREFIX) }
        .map { (key, value) ->
            val need = value.substringBefore(MARK_SEPARATOR)
            EarlierCopy(
                key.removePrefix(MARK_PREFIX),
                value.substringAfter(MARK_SEPARATOR),
                BudgetNeed.entries.firstOrNull { it.name == need },
            )
        }.filter { mayShowBudget(it.budgetId) && apiClient.hasDeviceCopy(it.budgetId) }

/** Drops the notes about [budgetId] once its copy is gone from this device. */
internal suspend fun TandemMobileSession.forgetEarlierCopy(budgetId: String) {
    preferencesStore?.remove(MARK_PREFIX + budgetId)
    preferencesStore?.remove(KEPT_PREFIX + budgetId)
    earlierCopies.marks += 1
}
