package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_RANGE_MINOR_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.retryRequestFor
import app.tandemforactual.ui.core.session.longValue
import app.tandemforactual.ui.core.session.schedules.queuedScheduleActionPayload
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_value_new_payee
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource

/** The name typed into a queued schedule change, for a schedule Actual doesn't have. */
internal fun savedScheduleName(operation: OutboxOperationEntity): String? {
    // A rename holds the name by itself; a create or edit holds it with the other fields.
    val payload = queuedScheduleActionPayload(operation) ?: return null
    val name = payload.text(NAME_FIELD) ?: (payload[FIELDS_FIELD] as? JsonObject)?.text(NAME_FIELD)
    return name?.takeIf { it.isNotBlank() }
}

/** The payee, amount and date a queued schedule create or edit holds; null for one that holds none. */
@Composable
internal fun savedScheduleDetail(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
): String? {
    val fields = queuedScheduleActionPayload(operation)?.get(FIELDS_FIELD) as? JsonObject ?: return null
    val payee = fields.text(PAYEE_ID_FIELD)?.let { savedPayee(it, mobileSession) }
    val date = fields.text(DATE_FIELD) ?: (fields[DATE_FIELD] as? JsonObject)?.text(START_FIELD)
    val range = fields[AMOUNT_RANGE_MINOR_FIELD] as? JsonObject
    val amounts =
        listOfNotNull(fields.longValue(AMOUNT_MINOR_FIELD), range?.longValue(NUM1_FIELD), range?.longValue(NUM2_FIELD))
            .joinToString(" – ") { state.maskedCurrency(it) }
    return listOfNotNull(payee, amounts.ifEmpty { null }, date?.let(::formatLiveDate)).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun savedPayee(
    id: String,
    mobileSession: TandemMobileSession,
): String =
    mobileSession.payeeRecords
        .firstOrNull { it.recordId == id }
        ?.recordName()
        .let { it ?: mobileSession.typedPayeeName(id) }
        ?.let { maskedName(it) }
        ?: stringResource(Res.string.sync_value_new_payee)

/** The name typed for a payee Actual never created. */
private fun TandemMobileSession.typedPayeeName(id: String): String? =
    pendingWrites
        .firstOrNull { it.recordId == id && it.action == BudgetReorderKind.CREATE_PAYEE.name }
        ?.let { budgetQueue.retryRequestFor(it)?.name }

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
