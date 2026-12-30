@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.LINK_SCHEDULE_ACTION
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedNameOr
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_owned_by_schedule
import app.tandemforactual.ui.generated.resources.schedule_menu_edit
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** The schedule a rule belongs to, as Actual links each schedule to its own rule; null for a rule of its own. */
internal fun JsonObject.owningScheduleId(): String? =
    (this[ACTIONS_FIELD] as? JsonArray)
        ?.mapNotNull { it as? JsonObject }
        ?.firstOrNull { it.stringValue(OP_FIELD) == LINK_SCHEDULE_ACTION }
        ?.stringValue(VALUE_FIELD)

/** Says the rule is part of a schedule and opens that schedule's editor, where Actual changes it too. */
@Composable
internal fun RuleOwnedByScheduleNotice(
    scheduleId: String,
    scheduleRecords: List<BudgetRecordEntity>,
    onEditSchedule: (String) -> Unit,
) {
    val name =
        maskedNameOr(
            scheduleRecords.firstOrNull { it.recordId == scheduleId }?.recordName(),
            stringResource(Res.string.schedules_unnamed),
        )
    InlineMessage(
        stringResource(Res.string.rules_owned_by_schedule, name),
        InlineMessageKind.INFO,
        actionLabel = stringResource(Res.string.schedule_menu_edit),
        onAction = { onEditSchedule(scheduleId) },
    )
}
