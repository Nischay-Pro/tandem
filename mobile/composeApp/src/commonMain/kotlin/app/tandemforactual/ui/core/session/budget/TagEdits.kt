package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.createBudgetTag
import app.tandemforactual.api.client.deleteBudgetTag
import app.tandemforactual.api.client.discoverBudgetTags
import app.tandemforactual.api.client.saveBudgetTag
import app.tandemforactual.data.store.noteTagName
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_tag_delete_failed
import app.tandemforactual.ui.generated.resources.session_tag_discover_failed
import app.tandemforactual.ui.generated.resources.session_tag_name_invalid
import app.tandemforactual.ui.generated.resources.session_tag_save_failed

/** What the tag editor saves: [name] without its `#`, and [color] as Actual stores it. */
internal data class TagDraft(
    val name: String,
    val color: String?,
    val description: String,
    val hidden: Boolean = false,
)

private fun BudgetEdits.validName(name: String): String? {
    val clean = noteTagName(name)
    if (clean == null) host.feedback.budgetActionMessage = uiText(Res.string.session_tag_name_invalid)
    return clean
}

/** Saves a new tag in Actual's tags table; false when it was refused or couldn't be sent. */
internal suspend fun BudgetEdits.createBudgetTag(
    budgetId: String,
    draft: TagDraft,
    encryptionPassword: String?,
): Boolean {
    val name = validName(draft.name) ?: return false
    return host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_tag_save_failed)) {
        host.apiClient.createBudgetTag(budgetId, name, draft.color, draft.description.ifBlank { null }, encryptionPassword)
    }
}

/** Saves a tag's changes; a new name is rewritten in every transaction's notes, as Actual does. */
internal suspend fun BudgetEdits.saveBudgetTag(
    budgetId: String,
    tagId: String,
    draft: TagDraft,
    encryptionPassword: String?,
): Boolean {
    val name = validName(draft.name) ?: return false
    return host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_tag_save_failed)) {
        host.apiClient.saveBudgetTag(
            budgetId,
            tagId,
            name,
            draft.color,
            draft.description.ifBlank { null },
            draft.hidden,
            encryptionPassword,
        )
    }
}

/** Deletes the saved tag; transactions keep the tag in their notes. */
internal suspend fun BudgetEdits.deleteBudgetTag(
    budgetId: String,
    tagId: String,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_tag_delete_failed)) {
        host.apiClient.deleteBudgetTag(budgetId, tagId, encryptionPassword)
    }

/** Saves every tag used in notes that isn't saved yet. */
internal suspend fun BudgetEdits.discoverBudgetTags(
    budgetId: String,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_tag_discover_failed)) {
        host.apiClient.discoverBudgetTags(budgetId, encryptionPassword)
    }
