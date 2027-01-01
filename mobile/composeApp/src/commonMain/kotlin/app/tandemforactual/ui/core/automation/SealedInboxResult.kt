package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.inbox.OpenedEntry
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_sealed_unreadable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A saved transaction that couldn't be added and stays sealed; [amount] and [payee] are as they were typed. */
class HeldEntry internal constructor(
    val line: String,
    val id: String,
    val amount: String?,
    val payee: String?,
    val account: String?,
    val date: String?,
    /** False when it can't be read, so no later unlock adds it. */
    val retried: Boolean,
    internal val reason: UiText,
)

/** What opening a budget's inbox did; [held] entries couldn't be added and wait to be tried again or discarded. */
data class SealedInboxResult(
    val added: Int,
    val held: List<HeldEntry>,
)

private const val LINE_ID_LENGTH = 32

/** [id] is the line's own end when not even its header can be read. */
internal fun unreadableEntry(
    line: String,
    id: String = line.takeLast(LINE_ID_LENGTH),
) = HeldEntry(line, id, null, null, null, null, retried = false, uiText(Res.string.automation_sealed_unreadable))

internal fun heldEntry(
    line: String,
    entry: OpenedEntry,
    error: AutomationException,
): HeldEntry {
    val payload = sealedFields(entry)

    fun text(name: String) = (payload?.get(name) as? JsonPrimitive)?.contentOrNull
    return HeldEntry(
        line,
        entry.entryId,
        text(AMOUNT_FIELD),
        text(PAYEE_FIELD),
        text(ACCOUNT_FIELD),
        text(DATE_FIELD),
        retried = true,
        error.text,
    )
}

internal fun sealedFields(entry: OpenedEntry): JsonObject? =
    runCatching { Json.parseToJsonElement(entry.payload.decodeToString()) as? JsonObject }.getOrNull()
