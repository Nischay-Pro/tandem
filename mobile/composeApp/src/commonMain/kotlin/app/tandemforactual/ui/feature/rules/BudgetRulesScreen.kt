@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.format.RulePrivacy
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.ruleNamesByField
import app.tandemforactual.ui.core.format.ruleText
import app.tandemforactual.ui.core.state.RulesReferenceFilter
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.matches
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowAction
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_add_rule
import app.tandemforactual.ui.generated.resources.rules_count
import app.tandemforactual.ui.generated.resources.rules_count_filtered
import app.tandemforactual.ui.generated.resources.rules_find_rule
import app.tandemforactual.ui.generated.resources.rules_none
import app.tandemforactual.ui.generated.resources.rules_none_detail
import app.tandemforactual.ui.generated.resources.rules_none_matching
import app.tandemforactual.ui.generated.resources.rules_only_naming_it
import app.tandemforactual.ui.generated.resources.rules_show_all
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetRulesScreen(
    rules: List<BudgetRecordEntity>,
    accountRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    categoryGroupRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    scheduleRecords: List<BudgetRecordEntity>,
    displaySettings: BudgetDisplaySettings?,
    canAddRules: Boolean,
    onOpenRule: (String) -> Unit,
    selectedRuleId: String? = null,
    referenceFilter: RulesReferenceFilter? = null,
    onClearReferenceFilter: () -> Unit = {},
    hideAmounts: Boolean = false,
    shownTags: Set<String> = emptySet(),
    accountGroupRecords: List<BudgetRecordEntity> = emptyList(),
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val namesByField =
        remember(accountRecords, categoryRecords, categoryGroupRecords, payeeRecords, scheduleRecords, accountGroupRecords) {
            ruleNamesByField(
                accountRecords,
                categoryRecords,
                categoryGroupRecords,
                payeeRecords,
                scheduleRecords,
                accountGroupRecords,
            )
        }
    val activeRules = remember(rules, referenceFilter) { activeRules(rules, referenceFilter) }
    val privacy = RulePrivacy(hideAmounts, LocalMaskNames.current, shownTags)
    val summaries =
        remember(activeRules, namesByField, displaySettings, privacy) {
            activeRules.map { rule -> ruleSummary(rule, namesByField, displaySettings, privacy) }
        }
    val visibleRules = rememberMatchingRules(summaries, searchQuery)
    PageLazyColumn {
        item(key = "budget-rules-search") {
            ActivitySearchInput(searchQuery, onValueChange = { searchQuery = it }, placeholder = stringResource(Res.string.rules_find_rule))
        }
        referenceFilter?.let { filter ->
            item(key = "budget-rules-reference") { RulesReferenceRow(filter, onClearReferenceFilter) }
        }
        item(key = "budget-rules-summary") {
            RulesCountRow(searchQuery.isBlank(), visibleRules.size, summaries.size, canAddRules) { onOpenRule("") }
        }
        ruleItems(summaries.isEmpty(), visibleRules, selectedRuleId, onOpenRule)
    }
}

private fun LazyListScope.ruleItems(
    noRules: Boolean,
    visibleRules: List<RuleSummary>,
    selectedRuleId: String?,
    onOpenRule: (String) -> Unit,
) {
    when {
        noRules -> {
            item(key = "budget-rules-empty") {
                SurfaceCard {
                    EmptyState(
                        stringResource(Res.string.rules_none),
                        stringResource(Res.string.rules_none_detail),
                        modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                    )
                }
            }
        }

        visibleRules.isEmpty() -> {
            item(key = "budget-rules-no-matches") {
                SurfaceCard {
                    EmptyState(
                        stringResource(Res.string.rules_none_matching),
                        modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                    )
                }
            }
        }

        else -> {
            items(visibleRules.size, key = { index -> visibleRules[index].id }) { index ->
                val rule = visibleRules[index]
                SurfaceCard(highlighted = rule.id == selectedRuleId) {
                    ListRow(
                        rule.conditions.resolve(),
                        rule.actions.resolve(),
                        leading = RowLeading.Icon(Lucide.ListChecks),
                        options = ListRowOptions(titleBadge = rule.stage?.resolve()),
                        onClick = { onOpenRule(rule.id) },
                    )
                }
            }
        }
    }
}

/** The rules whose conditions or actions, in the device language, contain [searchQuery]. */
@Composable
internal fun rememberMatchingRules(
    summaries: List<RuleSummary>,
    searchQuery: String,
): List<RuleSummary> {
    val searchTexts = summaries.associate { it.id to normalisedText("${it.conditions.resolve()} ${it.actions.resolve()}") }
    return remember(summaries, searchTexts, searchQuery) {
        val needle = normalisedText(searchQuery.trim())
        if (needle.isEmpty()) summaries else summaries.filter { searchTexts[it.id].orEmpty().contains(needle) }
    }
}

private fun activeRules(
    rules: List<BudgetRecordEntity>,
    referenceFilter: RulesReferenceFilter?,
): List<BudgetRecordEntity> =
    rules.filter { rule ->
        rule.recordBody()?.booleanValue(TOMBSTONE_FIELD) != true && referenceFilter?.matches(rule) != false
    }

/** The filter the rules list was opened with from an item's where-used sheet, and the button that clears it. */
@Composable
private fun RulesReferenceRow(
    filter: RulesReferenceFilter,
    onClear: () -> Unit,
) {
    SurfaceCard {
        ListRow(
            filter.label.resolve(),
            stringResource(Res.string.rules_only_naming_it),
            leading = RowLeading.Icon(Lucide.Link),
            options =
                ListRowOptions(
                    showChevron = false,
                    trailingAction = ListRowAction(Lucide.X, stringResource(Res.string.rules_show_all), onClick = onClear),
                ),
        )
    }
}

private fun ruleSummary(
    rule: BudgetRecordEntity,
    namesByField: Map<String, Map<String, String>>,
    displaySettings: BudgetDisplaySettings?,
    privacy: RulePrivacy,
): RuleSummary {
    val text = ruleText(rule.recordBody(), namesByField, displaySettings, privacy)
    return RuleSummary(rule.recordId, text.conditions, text.actions, text.stage)
}

/** How many rules are shown, and the button to add one. */
@Composable
private fun RulesCountRow(
    searchBlank: Boolean,
    visibleCount: Int,
    totalCount: Int,
    canAddRules: Boolean,
    onAdd: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                searchBlank -> pluralStringResource(Res.plurals.rules_count, totalCount, totalCount)
                else -> pluralStringResource(Res.plurals.rules_count_filtered, totalCount, visibleCount, totalCount)
            },
            modifier = Modifier.weight(1f),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
        TandemIconButton(
            Lucide.Plus,
            stringResource(Res.string.rules_add_rule),
            enabled = canAddRules,
            tint = tandemPalette.accent,
            containerColor = tandemPalette.accentSurface,
        ) { onAdd() }
    }
}

internal data class RuleSummary(
    val id: String,
    val conditions: UiText,
    val actions: UiText,
    val stage: UiText?,
)
