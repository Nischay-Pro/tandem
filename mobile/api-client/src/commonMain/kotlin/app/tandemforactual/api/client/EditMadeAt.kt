package app.tandemforactual.api.client

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

internal class EditMadeAt(
    val epochMillis: Long,
) : AbstractCoroutineContextElement(EditMadeAt) {
    companion object Key : CoroutineContext.Key<EditMadeAt>
}

/**
 * Runs the budget edits in [block] as made at [epochMillis], however late they're sent. One that would replace a different
 * value another device wrote since fails with `changed_on_another_device` and changes nothing. Null doesn't check.
 */
suspend fun <T> madeAt(
    epochMillis: Long?,
    block: suspend () -> T,
): T = if (epochMillis == null) block() else withContext(EditMadeAt(epochMillis)) { block() }
