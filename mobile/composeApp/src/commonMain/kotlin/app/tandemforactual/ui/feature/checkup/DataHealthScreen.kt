@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.checkup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.RulePrivacy
import app.tandemforactual.ui.core.format.RuleText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.ruleNamesByField
import app.tandemforactual.ui.core.format.ruleText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.deleteBudgetRule
import app.tandemforactual.ui.core.session.budget.editBudgetRule
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.memberTags
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.checkup_hide
import app.tandemforactual.ui.generated.resources.checkup_merge_failed
import app.tandemforactual.ui.generated.resources.checkup_merge_notice
import app.tandemforactual.ui.generated.resources.checkup_not_shown
import app.tandemforactual.ui.generated.resources.checkup_show
import app.tandemforactual.ui.generated.resources.checkup_show_more
import app.tandemforactual.ui.generated.resources.checkup_unnamed
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A checkup of the budget's bookkeeping: what looks off and where, with each item one tap away. */
@Composable
internal fun DataHealthScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
) {
    val cached =
        mobileSession.insights.dataHealthCache
            ?.takeIf { it.first == state.selectedBudgetId }
            ?.second
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
    val shown = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(state.selectedBudgetId, reload) {
        loading = true
        loadCheckup(mobileSession, state)
        loading = false
    }
    val ignored =
        mobileSession.planning.settings.ignoredChecks
            .toSet()
    val issues = cached?.let { visibleIssues(it, ignored) }
    val ruleFindings = visibleRuleFindings(mobileSession, state.selectedBudgetId, ignored)
    val ruleTexts = rememberRuleTexts(mobileSession, state.budgetDisplaySettings, state.privacyModeEnabled)
    var acting by remember { mutableStateOf<Pair<HealthIssue, HealthRow>?>(null) }
    var openFinding by remember { mutableStateOf<RuleFinding?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    PageLazyColumn(isRefreshing = loading && issues != null && reload > 0, onRefresh = { reload++ }) {
        val found = issues
        item(key = "summary") { DataHealthSummary(state.selectedBudget, found, ruleFindings.size, loading) }
        failure?.let { text -> failureItem(text) { failure = null } }
        dataHealthStatusItem(found, ruleFindings.size, loading)
        found?.forEach { issue ->
            item(key = issue.kind.name) {
                val open = issue.kind.name in expanded
                val limit = shown[issue.kind.name] ?: PAGE
                Box(tandemListItemModifier(tandemReduceMotion)) {
                    HealthIssueCard(
                        issue,
                        open = open,
                        limit = limit,
                        onToggle = { expanded = if (open) expanded - issue.kind.name else expanded + issue.kind.name },
                        onShowMore = { shown[issue.kind.name] = limit + PAGE },
                        state = state,
                        liveTransactions = liveTransactions,
                        onAct = { row -> actOnRow(issue, row, state, navigation) { acting = it } },
                    ) { item -> openTransaction(state, navigation, item, isLive = true) }
                }
            }
        }
        if (ruleFindings.isNotEmpty()) {
            ruleFindingsItem(ruleFindings, ruleTexts, open = RULES_KEY in expanded, { openFinding = it }) { open ->
                expanded = if (open) expanded - RULES_KEY else expanded + RULES_KEY
            }
        }
    }
    CheckupActions(state, navigation, mobileSession, liveTransactions, acting, { acting = null }) { failure = it }
    RuleFindingActions(state, navigation, mobileSession, openFinding, ruleTexts, { openFinding = null }, { reload++ }) { failure = it }
}

private fun LazyListScope.failureItem(
    text: String,
    onDismiss: () -> Unit,
) {
    item(key = "failure") {
        Box(tandemListItemModifier(tandemReduceMotion)) {
            InlineMessage(text, InlineMessageKind.ERROR, onDismiss = onDismiss)
        }
    }
}

private fun LazyListScope.ruleFindingsItem(
    ruleFindings: List<RuleFinding>,
    ruleTexts: Map<String, RuleText>,
    open: Boolean,
    onOpenFinding: (RuleFinding) -> Unit,
    onToggle: (open: Boolean) -> Unit,
) {
    item(key = "rules") {
        Box(tandemListItemModifier(tandemReduceMotion)) {
            RuleFindingsSection(
                ruleFindings,
                ruleTexts,
                open = open,
                onToggle = { onToggle(open) },
                onOpen = onOpenFinding,
            )
        }
    }
}

/** Issues with their ignored rows left out, likely duplicates in pairs, and issues with nothing left dropped. */
private fun visibleIssues(
    issues: List<HealthIssue>,
    ignored: Set<String>,
): List<HealthIssue> =
    issues.mapNotNull { issue ->
        val rows = issue.rows.filterNot { "${issue.kind.name}:${it.id}" in ignored }
        val ordered = if (issue.kind == HealthIssueKind.POSSIBLE_DUPLICATES) rows.sortedWith(duplicateOrder) else rows
        ordered.takeIf { it.isNotEmpty() }?.let { HealthIssue(issue.kind, it) }
    }

private suspend fun loadCheckup(
    mobileSession: TandemMobileSession,
    state: AppState,
) {
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    mobileSession.insights.loadDataHealth(state.selectedBudgetId, password)
    mobileSession.insights.loadRuleFindings(state.selectedBudgetId, password)
}

private fun visibleRuleFindings(
    mobileSession: TandemMobileSession,
    budgetId: String,
    ignored: Set<String>,
): List<RuleFinding> =
    mobileSession.insights.ruleFindingsCache
        ?.takeIf { it.first == budgetId }
        ?.second
        .orEmpty()
        .filterNot { it.key in ignored }

@Composable
private fun rememberRuleTexts(
    mobileSession: TandemMobileSession,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
): Map<String, RuleText> {
    val rules = mobileSession.ruleRecords
    val accounts = mobileSession.accountRecords
    val categories = mobileSession.categoryRecords
    val groups = mobileSession.categoryGroupRecords
    val payees = mobileSession.payeeRecords
    val accountGroups = mobileSession.accountGroupRecords
    val names =
        remember(accounts, categories, groups, payees, accountGroups) {
            ruleNamesByField(accounts, categories, groups, payees, accountGroupRecords = accountGroups)
        }
    val privacy = RulePrivacy(hideAmounts, LocalMaskNames.current, mobileSession.planning.sharedBills.memberTags())
    return remember(rules, names, displaySettings, privacy) {
        rules.associate { it.recordId to ruleText(it.recordBody(), names, displaySettings, privacy) }
    }
}

@Composable
private fun RuleFindingActions(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    finding: RuleFinding?,
    rules: Map<String, RuleText>,
    onDone: () -> Unit,
    onChanged: () -> Unit,
    onFailure: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val budgetId = state.selectedBudgetId
    val mergeFailed = stringResource(Res.string.checkup_merge_failed)
    RuleFindingDialog(
        finding,
        rules,
        canEdit = mobileSession.canEditRules && !state.readOnlyMode,
        onDismiss = onDone,
        onEdit = { id ->
            onDone()
            state.ruleEditorRuleId = id
            navigation.open(AppRoute.BUDGET_RULES)
        },
        onMerge = { shown ->
            onDone()
            scope.launch {
                val edits = mobileSession.budgetEdits
                val merged =
                    // Not finishingEdit: a rule changed whose sync failed still leaves the duplicates to delete.
                    mobileSession.finishing(budgetId, notice = { uiText(Res.string.checkup_merge_notice) }) { budget ->
                        val kept = shown.merged?.let { edits.editBudgetRule(budget, shown.ruleId, it, password) } ?: true
                        val done = kept && shown.related.all { edits.deleteBudgetRule(budget, it, password) }
                        if (done) mobileSession.insights.dropRuleFindings(setOf(shown.key))
                        done
                    }
                if (merged) {
                    onChanged()
                } else {
                    onFailure(mobileSession.budgetActionMessage?.load(state.namesHidden) ?: mergeFailed)
                }
            }
        },
        onIgnore = { shown ->
            onDone()
            scope.launch {
                mobileSession.finishing(
                    budgetId,
                    failed = { false },
                ) { budget -> mobileSession.planning.ignoreChecks(budget, listOf(shown.key)) }
            }
        },
    )
}

/** One kind of issue, expandable to its rows a page at a time. */
@Composable
internal fun HealthIssueCard(
    issue: HealthIssue,
    open: Boolean,
    limit: Int,
    onToggle: () -> Unit,
    onShowMore: () -> Unit,
    state: AppState,
    liveTransactions: List<TransactionItem>,
    onAct: (HealthRow) -> Unit,
    onOpen: (TransactionItem) -> Unit,
) {
    SectionCard(
        pluralStringResource(issue.kind.title(), issue.rows.size, issue.rows.size),
        stringResource(issue.kind.detail()),
        onClick = onToggle,
        actionContent = { CheckupRevealToggle(open, issue.kind.name) },
    ) {
        AnimatedReveal(visible = open) {
            Column {
                issue.rows.take(limit).forEachIndexed { index, row ->
                    if (index > 0) DividerLine()
                    val transaction = transactionFor(row, duplicatesOf(issue, row), liveTransactions)
                    val acts = issue.kind.hasActions() || issue.kind.opensAccount()
                    HealthRowItem(issue.kind, row, state, transaction != null || acts) {
                        when {
                            acts -> onAct(row)
                            transaction != null -> onOpen(transaction)
                        }
                    }
                }
                if (issue.rows.size > limit) {
                    DividerLine()
                    ListRow(
                        stringResource(Res.string.checkup_show_more, minOf(PAGE, issue.rows.size - limit)),
                        stringResource(Res.string.checkup_not_shown, issue.rows.size - limit),
                        leading = RowLeading.Icon(Lucide.ChevronDown),
                        options = ListRowOptions(showChevron = false, dense = true),
                        onClick = onShowMore,
                    )
                }
            }
        }
    }
}

private const val PAGE = 25
private const val RULES_KEY = "RULES"

/** The Show or Hide label and turning chevron on a Budget Checkup card that opens to list its rows. */
@Composable
internal fun CheckupRevealToggle(
    open: Boolean,
    key: String,
) {
    val palette = tandemPalette
    val chevronRotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
        label = "checkup-chevron-$key",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(
            stringResource(if (open) Res.string.checkup_hide else Res.string.checkup_show),
            color = palette.accent,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            Lucide.ChevronDown,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small).graphicsLayer { rotationZ = chevronRotation },
            tint = palette.accent,
        )
    }
}

@Composable
private fun HealthRowItem(
    kind: HealthIssueKind,
    row: HealthRow,
    state: AppState,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val detail =
        listOfNotNull(row.date?.let(::formatLiveDate), row.account?.let { maskedName(it) })
            .joinToString(" · ")
            .ifBlank { null }
    ListRow(
        row.name
            ?.takeIf(String::isNotBlank)
            ?.let { maskedName(it) }
            ?: stringResource(if (row.amount != null) Res.string.accounts_no_payee else Res.string.checkup_unnamed),
        detail,
        row.amount?.let(state::maskedCurrency),
        leading = RowLeading.Icon(kind.icon()),
        options = ListRowOptions(showChevron = clickable),
        onClick = if (clickable) onClick else null,
    )
}
