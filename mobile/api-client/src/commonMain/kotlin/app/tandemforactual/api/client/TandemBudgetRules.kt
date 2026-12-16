package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.data.actual.create
import app.tandemforactual.data.actual.createRule
import app.tandemforactual.data.actual.deletePayee
import app.tandemforactual.data.actual.deleteRule
import app.tandemforactual.data.actual.mergePayee
import app.tandemforactual.data.actual.post
import app.tandemforactual.data.actual.renamePayee
import app.tandemforactual.data.actual.restore
import app.tandemforactual.data.actual.setPayeeDefaultCategory
import app.tandemforactual.data.actual.unpost
import app.tandemforactual.data.actual.unskip
import app.tandemforactual.data.actual.updateRule
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * [action] is rename, edit, create, skip, unskip, post, unpost, delete or restore; [fields] carries an edit's changes or a new
 * schedule or the id a post gives its transaction, and [expectedPosted] how many transactions a post found already
 * linked on its date.
 */
@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.manageBudgetSchedule(
    budgetId: String,
    scheduleId: String,
    action: String,
    name: String?,
    encryptionPassword: String?,
    fields: JsonObject? = null,
    expectedNextDate: String? = null,
    idempotencyKeyOverride: String? = null,
    expectedPosted: Int = 0,
) {
    require(action !in setOf("post", "skip", "unpost", "unskip") || !expectedNextDate.isNullOrBlank()) {
        "Posting or skipping a schedule requires its displayed next date"
    }
    edit(budgetId, encryptionPassword) { edits ->
        when (action) {
            "rename" -> edits.schedules.rename(scheduleId, name.orEmpty())
            "edit" -> edits.schedules.edit(scheduleId, withName(fields, name))
            "create" -> edits.schedules.create(scheduleId, withName(fields, name))
            "skip" -> edits.schedules.skip(scheduleId, expectedNextDate!!)
            "post" -> edits.schedules.post(scheduleId, expectedNextDate!!, expectedPosted, postedTransactionId(fields))
            "unpost" -> edits.schedules.unpost(scheduleId, expectedNextDate!!, postedTransactionId(fields))
            "unskip" -> edits.schedules.unskip(scheduleId, expectedNextDate!!)
            "delete" -> edits.schedules.delete(scheduleId)
            "restore" -> edits.schedules.restore(scheduleId)
            else -> throw ActualEditException("Choose a schedule action")
        }
    }
}

private fun postedTransactionId(fields: JsonObject?): String? =
    (fields?.get(SCHEDULE_POST_TRANSACTION_ID_FIELD) as? JsonPrimitive)?.contentOrNull

private fun withName(
    fields: JsonObject?,
    name: String?,
) = JsonObject(fields.orEmpty() + (name?.let { mapOf("name" to JsonPrimitive(it)) } ?: emptyMap()))

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.createBudgetRule(
    budgetId: String,
    rule: JsonObject,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) {
    edit(budgetId, encryptionPassword) { it.createRule(rule) }
}

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.manageBudgetRule(
    budgetId: String,
    ruleId: String,
    action: String,
    rule: JsonObject?,
    encryptionPassword: String?,
    idempotencyKeyOverride: String? = null,
) {
    edit(budgetId, encryptionPassword) { edits ->
        val refusal =
            when (action) {
                "edit" -> {
                    rule?.let { edits.updateRule(ruleId, it) }
                    "A rule needs conditions".takeIf { rule == null }
                }

                "delete" -> {
                    "This rule belongs to a schedule. Delete the schedule instead.".takeUnless { edits.deleteRule(ruleId) }
                }

                else -> {
                    "Choose a rule action"
                }
            }
        refusal?.let { throw ActualEditException(it) }
    }
}

/** [action] is rename, merge, delete or default-category, as the gateway accepted. */
@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.manageBudgetPayee(
    budgetId: String,
    payeeId: String,
    action: String,
    name: String?,
    targetPayeeId: String?,
    encryptionPassword: String?,
    categoryId: String? = null,
    idempotencyKeyOverride: String? = null,
) {
    edit(budgetId, encryptionPassword) { edits ->
        when (action) {
            "rename" -> edits.renamePayee(payeeId, name.orEmpty())
            "merge" -> edits.mergePayee(payeeId, targetPayeeId ?: throw ActualEditException("Choose a payee to merge into"))
            "delete" -> edits.deletePayee(payeeId)
            "default-category" -> edits.setPayeeDefaultCategory(payeeId, categoryId)
            else -> throw ActualEditException("Choose a payee action")
        }
    }
}
