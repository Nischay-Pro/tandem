@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.checkup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.format.RulePrivacy
import app.tandemforactual.ui.core.format.RuleText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.ruleNamesByField
import app.tandemforactual.ui.core.format.ruleText
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.deleteBudgetRule
import app.tandemforactual.ui.core.session.budget.editBudgetRule
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyStateCard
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
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemBreathing
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.checkup_all_clear
import app.tandemforactual.ui.generated.resources.checkup_all_clear_detail
import app.tandemforactual.ui.generated.resources.checkup_all_clear_title
import app.tandemforactual.ui.generated.resources.checkup_checked_now
import app.tandemforactual.ui.generated.resources.checkup_checking
import app.tandemforactual.ui.generated.resources.checkup_checking_again
import app.tandemforactual.ui.generated.resources.checkup_checking_progress
import app.tandemforactual.ui.generated.resources.checkup_checking_short
import app.tandemforactual.ui.generated.resources.checkup_delete_failed
import app.tandemforactual.ui.generated.resources.checkup_failed_message
import app.tandemforactual.ui.generated.resources.checkup_failed_short
import app.tandemforactual.ui.generated.resources.checkup_failed_title
import app.tandemforactual.ui.generated.resources.checkup_hide
import app.tandemforactual.ui.generated.resources.checkup_issue_duplicates
import app.tandemforactual.ui.generated.resources.checkup_issue_duplicates_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_future_dated
import app.tandemforactual.ui.generated.resources.checkup_issue_future_dated_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_missing_payee
import app.tandemforactual.ui.generated.resources.checkup_issue_missing_payee_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_not_reconciled
import app.tandemforactual.ui.generated.resources.checkup_issue_not_reconciled_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_old_uncleared
import app.tandemforactual.ui.generated.resources.checkup_issue_old_uncleared_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_uncategorized
import app.tandemforactual.ui.generated.resources.checkup_issue_uncategorized_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_unused_payees
import app.tandemforactual.ui.generated.resources.checkup_issue_unused_payees_detail
import app.tandemforactual.ui.generated.resources.checkup_merge_failed
import app.tandemforactual.ui.generated.resources.checkup_not_shown
import app.tandemforactual.ui.generated.resources.checkup_show
import app.tandemforactual.ui.generated.resources.checkup_show_more
import app.tandemforactual.ui.generated.resources.checkup_things_to_look_at
import app.tandemforactual.ui.generated.resources.checkup_unnamed
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.UserX
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private fun HealthIssueKind.icon(): ImageVector =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> Lucide.Tags
        HealthIssueKind.POSSIBLE_DUPLICATES -> Lucide.Copy
        HealthIssueKind.FUTURE_DATED -> Lucide.CalendarClock
        HealthIssueKind.OLD_UNCLEARED -> Lucide.CircleDashed
        HealthIssueKind.NOT_RECONCILED -> Lucide.Scale
        HealthIssueKind.MISSING_PAYEE -> Lucide.UserX
        HealthIssueKind.UNUSED_PAYEES -> Lucide.Store
    }

private fun HealthIssueKind.title(): PluralStringResource =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> Res.plurals.checkup_issue_uncategorized
        HealthIssueKind.POSSIBLE_DUPLICATES -> Res.plurals.checkup_issue_duplicates
        HealthIssueKind.FUTURE_DATED -> Res.plurals.checkup_issue_future_dated
        HealthIssueKind.OLD_UNCLEARED -> Res.plurals.checkup_issue_old_uncleared
        HealthIssueKind.NOT_RECONCILED -> Res.plurals.checkup_issue_not_reconciled
        HealthIssueKind.MISSING_PAYEE -> Res.plurals.checkup_issue_missing_payee
        HealthIssueKind.UNUSED_PAYEES -> Res.plurals.checkup_issue_unused_payees
    }

private fun HealthIssueKind.detail(): StringResource =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> Res.string.checkup_issue_uncategorized_detail
        HealthIssueKind.POSSIBLE_DUPLICATES -> Res.string.checkup_issue_duplicates_detail
        HealthIssueKind.FUTURE_DATED -> Res.string.checkup_issue_future_dated_detail
        HealthIssueKind.OLD_UNCLEARED -> Res.string.checkup_issue_old_uncleared_detail
        HealthIssueKind.NOT_RECONCILED -> Res.string.checkup_issue_not_reconciled_detail
        HealthIssueKind.MISSING_PAYEE -> Res.string.checkup_issue_missing_payee_detail
        HealthIssueKind.UNUSED_PAYEES -> Res.string.checkup_issue_unused_payees_detail
    }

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
        failure?.let { text ->
            item(key = "failure") {
                Box(tandemListItemModifier(tandemReduceMotion)) {
                    InlineMessage(text, InlineMessageKind.ERROR, onDismiss = { failure = null })
                }
            }
        }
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
                        onAct = { row -> acting = issue to row },
                    ) { item -> openTransaction(state, navigation, item, isLive = true) }
                }
            }
        }
        if (ruleFindings.isNotEmpty()) {
            item(key = "rules") {
                val open = RULES_KEY in expanded
                Box(tandemListItemModifier(tandemReduceMotion)) {
                    RuleFindingsSection(
                        ruleFindings,
                        ruleTexts,
                        open = open,
                        onToggle = { expanded = if (open) expanded - RULES_KEY else expanded + RULES_KEY },
                    ) { openFinding = it }
                }
            }
        }
    }
    CheckupActions(state, navigation, mobileSession, liveTransactions, acting, { acting = null }) { failure = it }
    RuleFindingActions(state, navigation, mobileSession, openFinding, ruleTexts, { openFinding = null }, { reload++ }) { failure = it }
}

private fun LazyListScope.dataHealthStatusItem(
    found: List<HealthIssue>?,
    ruleFindingsCount: Int,
    loading: Boolean,
) {
    when {
        found == null && loading -> {
            item(key = "loading") { Box(tandemListItemModifier(tandemReduceMotion)) { DataHealthCheckingState() } }
        }

        found == null -> {
            item(key = "error") {
                Box(tandemListItemModifier(tandemReduceMotion)) {
                    EmptyStateCard(
                        stringResource(Res.string.checkup_failed_title),
                        stringResource(Res.string.checkup_failed_message),
                    )
                }
            }
        }

        found.isEmpty() && ruleFindingsCount == 0 -> {
            item(key = "clear") { Box(tandemListItemModifier(tandemReduceMotion)) { DataHealthAllClearCard() } }
        }
    }
}

@Composable
internal fun DataHealthCheckingState() {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.extraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        TandemLogoLoader(Modifier.size(72.dp), contentDescription = stringResource(Res.string.checkup_checking))
        Text(stringResource(Res.string.checkup_checking_progress), color = palette.muted, fontSize = TandemTypography.compactBody)
    }
}

@Composable
internal fun DataHealthAllClearCard() {
    val palette = tandemPalette
    SectionCard(
        stringResource(Res.string.checkup_all_clear_title),
        stringResource(Res.string.checkup_all_clear_detail),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TandemLayout.listRowMinHeight)
                .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemLayout.listRowVerticalInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
        ) {
            Box(
                Modifier
                    .size(TandemLayout.listRowLeadingSize)
                    .tandemBreathing(
                        minScale = 0.94f,
                        minAlpha = 0.78f,
                        durationMillis = TandemMotion.CALM_BREATH_MILLIS,
                        label = "checkup-clear-breath",
                    ).clip(CircleShape)
                    .background(palette.positive.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Lucide.CircleCheck,
                    contentDescription = null,
                    modifier = Modifier.size(TandemLayout.compactListRowIconSize),
                    tint = palette.positive,
                )
            }
            Text(
                stringResource(Res.string.checkup_checked_now),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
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
    val names = remember(accounts, categories, groups, payees) { ruleNamesByField(accounts, categories, groups, payees) }
    val privacy = RulePrivacy(hideAmounts, LocalMaskNames.current)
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
                val kept = shown.merged?.let { edits.editBudgetRule(budgetId, shown.ruleId, it, password) } ?: true
                val merged = kept && shown.related.all { edits.deleteBudgetRule(budgetId, it, password) }
                if (merged) {
                    mobileSession.insights.dropRuleFindings(setOf(shown.key))
                    onChanged()
                } else {
                    onFailure(mobileSession.budgetActionMessage?.load() ?: mergeFailed)
                }
            }
        },
        onIgnore = { shown ->
            onDone()
            scope.launch { mobileSession.planning.ignoreChecks(budgetId, listOf(shown.key)) }
        },
    )
}

@Composable
private fun CheckupActions(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
    acting: Pair<HealthIssue, HealthRow>?,
    onDone: () -> Unit,
    onFailure: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val deleteFailed = stringResource(Res.string.checkup_delete_failed)
    val transaction = acting?.let { (issue, row) -> transactionFor(row, duplicatesOf(issue, row), liveTransactions) }
    CheckupActionDialog(
        acting,
        acting?.first?.kind?.icon(),
        canOpen = transaction != null,
        onDismiss = onDone,
        onOpen = {
            onDone()
            transaction?.let { openTransaction(state, navigation, it, isLive = true) }
        },
        onDelete = { group ->
            val (issue, row) = acting ?: return@CheckupActionDialog
            onDone()
            scope.launch {
                val deleted =
                    if (issue.kind == HealthIssueKind.UNUSED_PAYEES) {
                        mobileSession.budgetEdits.manageBudgetPayee(state.selectedBudgetId, row.id, DELETE_ACTION, null, null, password)
                    } else {
                        mobileSession.transactions.deleteTransactionsWithUndo(
                            state.selectedBudgetId,
                            setOf(transaction?.recordId ?: row.id),
                        )
                    }
                if (deleted) {
                    mobileSession.insights.dropHealthRows(
                        issue.kind,
                        if (group.size <=
                            2
                        ) {
                            group.map { it.id }.toSet()
                        } else {
                            setOf(row.id)
                        },
                    )
                }
                if (!deleted) {
                    onFailure(
                        (mobileSession.transactionWriteMessage ?: mobileSession.budgetActionMessage)?.load()
                            ?: deleteFailed,
                    )
                }
            }
        },
        onIgnore = { group ->
            val kind = acting?.first?.kind ?: return@CheckupActionDialog
            onDone()
            scope.launch { mobileSession.planning.ignoreChecks(state.selectedBudgetId, group.map { "${kind.name}:${it.id}" }) }
        },
    )
}

/** The budget name and how many things the checkup found. */
@Composable
private fun DataHealthSummary(
    budgetName: String,
    found: List<HealthIssue>?,
    ruleFindings: Int,
    loading: Boolean,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            if (loading && found != null) stringResource(Res.string.checkup_checking_again) else budgetName,
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            when {
                found == null && loading -> {
                    stringResource(Res.string.checkup_checking_short)
                }

                found == null -> {
                    stringResource(Res.string.checkup_failed_short)
                }

                found.isEmpty() && ruleFindings == 0 -> {
                    stringResource(Res.string.checkup_all_clear)
                }

                else -> {
                    val count = found.sumOf { it.rows.size } + ruleFindings
                    pluralStringResource(Res.plurals.checkup_things_to_look_at, count, count)
                }
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
        )
    }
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
                    HealthRowItem(issue.kind, row, state, transaction != null || issue.kind.hasActions()) {
                        when {
                            issue.kind.hasActions() -> onAct(row)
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
    val detail = listOfNotNull(row.date?.let(::formatLiveDate), row.account).joinToString(" · ").ifBlank { null }
    ListRow(
        row.name ?: stringResource(if (row.amount != null) Res.string.accounts_no_payee else Res.string.checkup_unnamed),
        detail,
        row.amount?.let(state::maskedCurrency),
        leading = RowLeading.Icon(kind.icon()),
        options = ListRowOptions(showChevron = clickable),
        onClick = if (clickable) onClick else null,
    )
}
