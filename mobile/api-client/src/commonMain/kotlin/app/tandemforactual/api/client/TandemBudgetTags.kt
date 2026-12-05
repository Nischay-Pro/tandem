package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createTag
import app.tandemforactual.data.actual.deleteTag
import app.tandemforactual.data.actual.discoverTags
import app.tandemforactual.data.actual.saveTag

suspend fun TandemApiClient.createBudgetTag(
    budgetId: String,
    tag: String,
    color: String?,
    description: String?,
    encryptionPassword: String?,
): String = edit(budgetId, encryptionPassword) { it.createTag(tag, color, description) }

suspend fun TandemApiClient.saveBudgetTag(
    budgetId: String,
    tagId: String,
    tag: String,
    color: String?,
    description: String?,
    hidden: Boolean,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.saveTag(tagId, tag, color, description, hidden) }

suspend fun TandemApiClient.deleteBudgetTag(
    budgetId: String,
    tagId: String,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.deleteTag(tagId) }

suspend fun TandemApiClient.discoverBudgetTags(
    budgetId: String,
    encryptionPassword: String?,
): Int = edit(budgetId, encryptionPassword) { it.discoverTags() }
