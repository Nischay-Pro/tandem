package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage

/** Changes made to a suggested group before merging: payees left out or added, the one kept and the final name. */
internal data class PayeeGroupEdit(
    val left: Set<String> = emptySet(),
    val added: List<PayeeUsage> = emptyList(),
    val keepId: String? = null,
    val name: String? = null,
)

/** The group as edited, or null once fewer than two payees are left to merge. */
internal fun PayeeDuplicateGroup.edited(edit: PayeeGroupEdit): PayeeDuplicateGroup? {
    val included = (members + edit.added).distinctBy { it.id }.filter { it.id !in edit.left }
    if (included.size < 2) return null
    val ids = included.map { it.id }
    val keep = listOfNotNull(edit.keepId, keepId).firstOrNull { it in ids } ?: included.maxBy { it.transactions }.id
    val newName = edit.name?.trim()?.takeIf { it.isNotEmpty() } ?: name
    return copy(name = newName, keepId = keep, members = included)
}
