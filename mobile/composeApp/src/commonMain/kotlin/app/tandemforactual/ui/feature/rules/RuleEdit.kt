package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import app.tandemforactual.ui.core.state.PaneMemory
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.state.rememberAcrossPanes

/** What was typed in a rule form, and the values the form started from, to tell whether the rule changed meanwhile. */
internal data class RuleEdit(
    val typed: RuleDraft,
    val base: RuleDraft,
)

private fun RuleDraft.encode(): List<Any> = listOf(stage.name, matchAll, conditions.map { it.encode() }, actions.map { it.encode() })

private fun RuleConditionDraft.encode(): List<Any> = listOf(field.name, op, text, ids, amountText, amountMaxText, date, dateTo)

private fun RuleActionDraft.encode(): List<Any> = listOf(kind.name, id, text, cleared)

private fun decodeDraft(saved: Any?): RuleDraft? =
    readSaved(saved) {
        val stageName = string()
        val stage = RuleStage.entries.firstOrNull { it.name == stageName }
        val matchAll = bool()
        val conditions = list().map { decodeCondition(it) }
        val actions = list().map { decodeAction(it) }
        if (stage == null || conditions.any { it == null } || actions.any { it == null }) {
            null
        } else {
            RuleDraft(stage, matchAll, conditions.filterNotNull(), actions.filterNotNull())
        }
    }

private fun decodeCondition(saved: Any?): RuleConditionDraft? =
    readSaved(saved) {
        val fieldName = string()
        val field = RuleConditionField.entries.firstOrNull { it.name == fieldName }
        val op = string()
        val text = string()
        val ids = list().filterIsInstance<String>()
        val amountText = string()
        val amountMaxText = string()
        val date = string()
        val dateTo = string()
        field?.let { RuleConditionDraft(it, op, text, ids, amountText, amountMaxText, date, dateTo) }
    }

private fun decodeAction(saved: Any?): RuleActionDraft? =
    readSaved(saved) {
        val kindName = string()
        val kind = RuleActionKind.entries.firstOrNull { it.name == kindName }
        val id = string()
        val text = string()
        val cleared = bool()
        kind?.let { RuleActionDraft(it, id, text, cleared) }
    }

internal val RuleEditSaver: Saver<MutableState<RuleEdit?>, Any> =
    Saver(
        save = { state -> state.value?.let { listOf(it.typed.encode(), it.base.encode()) } ?: emptyList<Any>() },
        restore = { saved ->
            val values = saved as? List<*>
            if (values?.isEmpty() == true) {
                mutableStateOf<RuleEdit?>(null)
            } else {
                readSaved(values) {
                    val typed = decodeDraft(nullableAny())
                    val base = decodeDraft(nullableAny())
                    if (typed == null || base == null) null else mutableStateOf<RuleEdit?>(RuleEdit(typed, base))
                }
            }
        },
    )

private val SavedRuleDraftSaver: Saver<MutableState<RuleDraft?>, Any> =
    Saver(
        save = { state -> state.value?.let { listOf(it.encode()) } ?: emptyList<Any>() },
        restore = { saved ->
            val values = saved as? List<*>
            if (values?.isEmpty() == true) {
                mutableStateOf<RuleDraft?>(null)
            } else {
                values?.let { decodeDraft(it.first()) }?.let { mutableStateOf<RuleDraft?>(it) }
            }
        },
    )

/** The rule being typed, kept while the editor moves between its sheet and its pane and when the system restarts the app. */
@Composable
internal fun PaneMemory.rememberRuleEdit(
    id: String,
    ruleId: String,
    budgetId: String,
): MutableState<RuleEdit?> {
    val saver = RuleEditSaver.forBudget(budgetId)
    return rememberAcrossPanes(id, ruleId, saver = saver) { mutableStateOf<RuleEdit?>(null) }
}

/** The draft as last saved, so saving it again isn't taken for an unsaved change. */
@Composable
internal fun PaneMemory.rememberSavedRuleDraft(
    id: String,
    ruleId: String,
    budgetId: String,
): MutableState<RuleDraft?> {
    val saver = SavedRuleDraftSaver.forBudget(budgetId)
    return rememberAcrossPanes(id, ruleId, saver = saver) { mutableStateOf<RuleDraft?>(null) }
}

/** The rule's own values (or a blank rule) a typed edit is compared against. */
internal fun RuleEdit?.draftOr(initial: RuleDraft): RuleDraft = this?.typed ?: initial
