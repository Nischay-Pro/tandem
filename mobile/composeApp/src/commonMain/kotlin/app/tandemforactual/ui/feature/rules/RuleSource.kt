package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordBody

/** What the rule editor opened on [ruleId] starts from: the rule as stored, if it is stored and readable. */
internal class RuleSource(
    val initial: RuleDraft,
    val loaded: Boolean,
    val scheduleId: String?,
    val unsupported: Boolean,
)

@Composable
internal fun rememberRuleSource(
    record: BudgetRecordEntity?,
    ruleId: String,
    state: AppState,
): RuleSource {
    val body = remember(record) { record?.recordBody() }
    val existing = remember(body) { body?.toRuleDraftOrNull { formatAmount(it, state.budgetDisplaySettings) } }
    val scheduleId = remember(body) { body?.owningScheduleId() }
    val unsupported = ruleId.isNotBlank() && record != null && existing == null
    return RuleSource(existing ?: RuleDraft(), ruleId.isBlank() || record != null, scheduleId, unsupported)
}
