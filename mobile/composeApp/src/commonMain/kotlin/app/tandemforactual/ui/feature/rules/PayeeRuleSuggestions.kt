@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.data.database.ImportedTextCount
import app.tandemforactual.data.store.cleanPayeeName
import app.tandemforactual.data.store.observeImportedTexts
import app.tandemforactual.ui.core.CONTAINS_OPERATOR
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_add_rule
import app.tandemforactual.ui.generated.resources.rules_payees_need_rule
import app.tandemforactual.ui.generated.resources.rules_payees_need_rule_detail
import app.tandemforactual.ui.generated.resources.rules_suggestion_caught_all
import app.tandemforactual.ui.generated.resources.rules_suggestion_caught_some
import app.tandemforactual.ui.generated.resources.rules_suggestion_names_hidden
import app.tandemforactual.ui.generated.resources.rules_suggestion_title
import app.tandemforactual.ui.generated.resources.session_rule_add_failed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The counted pairs without the bank texts that are blank by Kotlin's rule, which the query's trim doesn't see. */
internal fun importedTextHistory(counts: List<ImportedTextCount>): Map<ImportedText, Int> =
    counts.filter { it.importedPayee.isNotBlank() }.associate { ImportedText(it.payeeId, it.importedPayee) to it.total }

/** A transaction's payee and the text its bank sent for it. */
internal data class ImportedText(
    val payeeId: String,
    val text: String,
)

/**
 * A rule that would set [payeeId] whenever the imported text contains [match], tried on the budget's own history: it
 * [catches] that many of the payee's transactions, misses [misses] of them, and touches no other payee's.
 */
internal data class PayeeRuleSuggestion(
    val payeeId: String,
    val payeeName: String,
    val match: String,
    val catches: Int,
    val misses: Int,
)

/**
 * Payees whose bank text doesn't read as their name, with no rule yet, and a rename rule that holds up on history.
 * [history] counts each payee and bank text pair, in the order each first appears.
 */
internal fun payeeRuleSuggestions(
    history: Map<ImportedText, Int>,
    names: Map<String, String>,
    inRules: Set<String>,
): List<PayeeRuleSuggestion> =
    history.entries
        .groupBy { it.key.payeeId }
        .mapNotNull { (payeeId, own) ->
            val name = names[payeeId]?.takeIf { payeeId !in inRules } ?: return@mapNotNull null
            val unresolved =
                own.filterNot {
                    it.key.text
                        .trim()
                        .equals(name, ignoreCase = true)
                }
            val match = commonCleanedText(unresolved) ?: return@mapNotNull null
            val hits = history.filterKeys { it.text.contains(match, ignoreCase = true) }
            val catches = hits.filterKeys { it.payeeId == payeeId }.values.sum()
            if (catches < MIN_CATCHES || hits.keys.any { it.payeeId != payeeId }) return@mapNotNull null
            PayeeRuleSuggestion(payeeId, name, match, catches, own.sumOf { it.value } - catches)
        }.sortedWith(compareByDescending<PayeeRuleSuggestion> { it.catches }.thenBy { it.payeeName })

/** The longest run of leading words from the most common cleaned name that the raw bank text still contains. */
private fun commonCleanedText(texts: List<Map.Entry<ImportedText, Int>>): String? {
    if (texts.sumOf { it.value } < MIN_CATCHES) return null
    val words =
        texts
            .groupingBy { cleanPayeeName(it.key.text, emptySet()).name }
            .fold(0) { total, entry -> total + entry.value }
            .maxByOrNull { it.value }
            ?.key
            ?.split(' ')
            .orEmpty()
    return words.indices
        .reversed()
        .map { words.subList(0, it + 1).joinToString(" ") }
        .firstOrNull { match -> texts.filter { it.key.text.contains(match, ignoreCase = true) }.sumOf { it.value } >= MIN_CATCHES }
        ?.takeIf { it.length >= MIN_MATCH_LENGTH }
}

internal fun PayeeRuleSuggestion.toRuleDraft(): RuleDraft =
    RuleDraft(
        stage = RuleStage.PRE,
        conditions = listOf(RuleConditionDraft(RuleConditionField.IMPORTED_PAYEE, CONTAINS_OPERATOR, text = match)),
        actions = listOf(RuleActionDraft(RuleActionKind.SET_PAYEE, id = payeeId)),
    )

/** Rename rules for payees the bank names differently, each with what it would and wouldn't have caught. */
@Composable
internal fun PayeeRuleSuggestionsCard(
    payees: List<Pair<String, String>>,
    inRules: Set<String>,
    enabled: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val budgetId = state.selectedBudgetId
    val suggestions by produceState<List<PayeeRuleSuggestion>>(emptyList(), budgetId, payees, inRules, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeImportedTexts(budgetId).collectLatest { counts ->
            value =
                withContext(Dispatchers.Default) {
                    payeeRuleSuggestions(
                        importedTextHistory(counts),
                        payees.toMap(),
                        inRules,
                    )
                }
        }
    }
    if (suggestions.isEmpty()) return
    // Both sides of a masked suggestion are dots, so it can't be added without seeing what it matches.
    val canAdd = enabled && !LocalMaskNames.current
    SectionCard(
        stringResource(Res.string.rules_payees_need_rule),
        detail =
            stringResource(
                if (LocalMaskNames.current) Res.string.rules_suggestion_names_hidden else Res.string.rules_payees_need_rule_detail,
            ),
    ) {
        suggestions.take(MAX_SUGGESTIONS).forEachIndexed { index, suggestion ->
            if (index > 0) DividerLine()
            ListRow(
                stringResource(Res.string.rules_suggestion_title, maskedName(suggestion.match), maskedName(suggestion.payeeName)),
                suggestionTally(suggestion).resolve(),
                trailing = if (LocalMaskNames.current) null else stringResource(Res.string.rules_add_rule),
                leading = RowLeading.Icon(Lucide.Wand),
                options = ListRowOptions(muted = !enabled),
                onClick =
                    if (canAdd) {
                        {
                            suggestion.toRuleDraft().toRequestBody { null }.getOrNull()?.let { body ->
                                val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                                scope.launch {
                                    mobileSession.finishingEdit(budgetId, Res.string.session_rule_add_failed) { budget ->
                                        mobileSession.budgetEdits.createBudgetRule(budget, body, password)
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    },
            )
        }
    }
}

internal fun suggestionTally(suggestion: PayeeRuleSuggestion): UiText =
    if (suggestion.misses == 0) {
        pluralUiText(Res.plurals.rules_suggestion_caught_all, suggestion.catches, suggestion.catches)
    } else {
        pluralUiText(Res.plurals.rules_suggestion_caught_some, suggestion.catches, suggestion.catches, suggestion.misses)
    }

private const val MIN_CATCHES = 2
private const val MIN_MATCH_LENGTH = 3
private const val MAX_SUGGESTIONS = 8
