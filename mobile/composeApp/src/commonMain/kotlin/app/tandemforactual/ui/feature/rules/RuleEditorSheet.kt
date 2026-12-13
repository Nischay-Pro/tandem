@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.budget.deleteBudgetRule
import app.tandemforactual.ui.core.session.budget.editBudgetRule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.UsageTarget
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.core.usage.WhereUsedSheet
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.buttons.PrimaryButton
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.readablePadding
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.backProgress
import app.tandemforactual.ui.design.theme.rememberBackProgress
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.rules_add_action
import app.tandemforactual.ui.generated.resources.rules_add_condition
import app.tandemforactual.ui.generated.resources.rules_add_rule
import app.tandemforactual.ui.generated.resources.rules_all_match
import app.tandemforactual.ui.generated.resources.rules_all_match_detail
import app.tandemforactual.ui.generated.resources.rules_any_match
import app.tandemforactual.ui.generated.resources.rules_any_match_detail
import app.tandemforactual.ui.generated.resources.rules_delete
import app.tandemforactual.ui.generated.resources.rules_delete_rule
import app.tandemforactual.ui.generated.resources.rules_delete_rule_message
import app.tandemforactual.ui.generated.resources.rules_delete_rule_title
import app.tandemforactual.ui.generated.resources.rules_edit_rule
import app.tandemforactual.ui.generated.resources.rules_editor_unsupported
import app.tandemforactual.ui.generated.resources.rules_editor_update_server
import app.tandemforactual.ui.generated.resources.rules_if
import app.tandemforactual.ui.generated.resources.rules_keep_rule
import app.tandemforactual.ui.generated.resources.rules_new_rule
import app.tandemforactual.ui.generated.resources.rules_preview_count
import app.tandemforactual.ui.generated.resources.rules_preview_detail
import app.tandemforactual.ui.generated.resources.rules_preview_many
import app.tandemforactual.ui.generated.resources.rules_preview_none
import app.tandemforactual.ui.generated.resources.rules_problem_unreadable
import app.tandemforactual.ui.generated.resources.rules_run_order
import app.tandemforactual.ui.generated.resources.rules_save_rule
import app.tandemforactual.ui.generated.resources.rules_then
import app.tandemforactual.ui.generated.resources.rules_this_rule
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private fun closeRuleEditor(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    if (!mobileSession.isPerformingBudgetAction) {
        state.ruleEditorRuleId = null
        mobileSession.feedback.clearBudgetActionMessage()
    }
}

@Composable
private fun ruleEditorTitle(ruleId: String): String =
    stringResource(if (ruleId.isBlank()) Res.string.rules_new_rule else Res.string.rules_edit_rule)

/** The rule editor in the pane beside the rules list, for the rule [AppState.ruleEditorRuleId] names. */
@Composable
internal fun RuleEditorPane(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val ruleId = state.ruleEditorRuleId ?: return
    var hasChanges by remember { mutableStateOf(false) }
    val close = rememberDiscardChangesGuard(hasChanges) { closeRuleEditor(state, mobileSession) }
    val back = rememberBackProgress(active = true)
    TandemBackHandler(enabled = true, onBack = close, onBackProgress = back::update)
    Column(Modifier.fillMaxSize().backProgress(back)) {
        TandemModalHeader(
            title = ruleEditorTitle(ruleId),
            onClose = close,
            modifier = Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
        )
        RuleEditorContent(state, mobileSession, ruleId, { hasChanges = it }, onDone = { state.ruleEditorRuleId = null })
    }
}

@Composable
internal fun RuleEditorSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val target = state.ruleEditorRuleId
    var shownRuleId by remember { mutableStateOf("") }
    if (target != null) shownRuleId = target
    var hasChanges by remember { mutableStateOf(false) }
    val close = rememberDiscardChangesGuard(hasChanges) { closeRuleEditor(state, mobileSession) }
    TandemTaskSheet(
        visible = target != null,
        onDismissRequest = close,
        onDismissed = {},
        fullScreen = true,
    ) {
        Column(Modifier.fillMaxSize().background(tandemPalette.background)) {
            TandemModalHeader(
                title = ruleEditorTitle(shownRuleId),
                onClose = close,
                modifier = Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
            )
            RuleEditorContent(state, mobileSession, shownRuleId, { hasChanges = it }, onDone = { state.ruleEditorRuleId = null })
        }
    }
}

@Composable
private fun RuleEditorContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    onHasChanges: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val record = mobileSession.ruleRecords.firstOrNull { it.recordId == ruleId }
    val formatAmount: (Long) -> String = { formatAmount(it, state.budgetDisplaySettings) }
    val existing = remember(record) { record?.recordBody()?.toRuleDraftOrNull(formatAmount) }
    val unsupported = ruleId.isNotBlank() && record != null && existing == null
    var draft by remember(ruleId, existing == null) { mutableStateOf(existing ?: RuleDraft()) }
    SideEffect { onHasChanges(!unsupported && draft != (existing ?: RuleDraft())) }
    var error by remember(ruleId) { mutableStateOf<UiText?>(null) }
    var confirmDelete by remember(ruleId) { mutableStateOf(false) }
    val canEdit = mobileSession.canEditRules && !state.readOnlyMode
    val busy = mobileSession.isPerformingBudgetAction
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val choices = rememberRuleChoices(mobileSession)
    val dateRanges = ActualRelease.of(mobileSession.serverVersions?.actual).dateRanges

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(
                    horizontal = readablePadding(maxWidth, TandemSpacing.screen, TandemLayout.readableContentWidth),
                    vertical = TandemSpacing.medium,
                ),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        ) {
            if (!mobileSession.canEditRules) {
                InlineMessage(stringResource(Res.string.rules_editor_update_server), InlineMessageKind.WARNING)
            }
            if (unsupported) {
                InlineMessage(
                    stringResource(Res.string.rules_editor_unsupported),
                    InlineMessageKind.WARNING,
                )
            } else {
                RuleStageCard(draft) { draft = it }
                RuleConditionsCard(draft, choices, dateRanges, { draft = it }, { error = null })
                RuleActionsCard(draft, choices, { draft = it }, { error = null })
                RulePreview(state, mobileSession, draft)
                error?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
                mobileSession.budgetActionMessage?.let { InlineMessage(it.resolve(), mobileSession.feedback.budgetActionMessageKind) }
                PrimaryButton(
                    stringResource(if (ruleId.isBlank()) Res.string.rules_add_rule else Res.string.rules_save_rule),
                    enabled = canEdit && !busy,
                    loading = busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val body =
                        draft.toRequestBody { text -> state.parseAmountMinorUnits(text) }.getOrElse {
                            error = (it as? RuleDraftProblem)?.text ?: uiText(Res.string.rules_problem_unreadable)
                            return@PrimaryButton
                        }
                    scope.launch {
                        if (saveRule(mobileSession, state.selectedBudgetId, ruleId, body, password)) onDone()
                    }
                }
            }
            if (ruleId.isNotBlank()) RuleManageActions(state, mobileSession, ruleId, canEdit && !busy) { confirmDelete = true }
        }
    }
    if (confirmDelete) {
        val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.RULE, ruleId)
        DeleteRuleDialog(busy, usage, onDismiss = { confirmDelete = false }) {
            scope.launch {
                val deleted = mobileSession.budgetEdits.deleteBudgetRule(state.selectedBudgetId, ruleId, password)
                confirmDelete = false
                if (deleted) onDone()
            }
        }
    }
}

/** The where-used row and the delete button under a saved rule. */
@Composable
private fun RuleManageActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
) {
    var showUsage by remember(ruleId) { mutableStateOf(false) }
    SurfaceCard { WhereUsedRow { showUsage = true } }
    TandemActionButton(
        stringResource(Res.string.rules_delete_rule),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = canDelete,
        onClick = onDelete,
    )
    WhereUsedSheet(
        visible = showUsage,
        mobileSession = mobileSession,
        target = UsageTarget(state.selectedBudgetId, UsageSubject.RULE, ruleId, stringResource(Res.string.rules_this_rule)),
        links = UsageLinks(),
        onDismiss = { showUsage = false },
    )
}

private suspend fun saveRule(
    mobileSession: TandemMobileSession,
    budgetId: String,
    ruleId: String,
    body: JsonObject,
    password: String?,
): Boolean =
    if (ruleId.isBlank()) {
        mobileSession.budgetEdits.createBudgetRule(budgetId, body, password)
    } else {
        mobileSession.budgetEdits.editBudgetRule(budgetId, ruleId, body, password)
    }

/** Chooses whether the rule runs before, with or after the default rules. */
@Composable
private fun RuleStageCard(
    draft: RuleDraft,
    onDraftChange: (RuleDraft) -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_run_order)) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            SegmentedSelector(RuleStage.entries.map { stringResource(it.label) to (it == draft.stage) }) {
                onDraftChange(draft.copy(stage = RuleStage.entries[it]))
            }
            Text(stringResource(draft.stage.detail), color = tandemPalette.muted, fontSize = TandemTypography.caption)
        }
    }
}

/** The rule's conditions and whether all or any of them must match. */
@Composable
private fun RuleConditionsCard(
    draft: RuleDraft,
    choices: RuleChoices,
    dateRanges: Boolean,
    onDraftChange: (RuleDraft) -> Unit,
    onEdited: () -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_if)) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            SegmentedSelector(
                listOf(
                    stringResource(Res.string.rules_all_match) to draft.matchAll,
                    stringResource(Res.string.rules_any_match) to !draft.matchAll,
                ),
            ) {
                onDraftChange(draft.copy(matchAll = it == 0))
            }
            Text(
                stringResource(if (draft.matchAll) Res.string.rules_all_match_detail else Res.string.rules_any_match_detail),
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
        }
        Column {
            draft.conditions.forEachIndexed { index, condition ->
                DividerLine()
                RuleConditionEditor(
                    number = index + 1,
                    condition = condition,
                    choices = choices,
                    removable = draft.conditions.size > 1,
                    dateRanges = dateRanges,
                    onChange = { next ->
                        onDraftChange(draft.copy(conditions = draft.conditions.toMutableList().also { it[index] = next }))
                        onEdited()
                    },
                    onRemove = { onDraftChange(draft.copy(conditions = draft.conditions.filterIndexed { i, _ -> i != index })) },
                )
            }
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.rules_add_condition),
            leading = RowLeading.Icon(Lucide.Plus),
            options = ListRowOptions(dense = true),
            onClick = { onDraftChange(draft.copy(conditions = draft.conditions + RuleConditionDraft())) },
        )
    }
}

/** The actions the rule applies to matching transactions. */
@Composable
private fun RuleActionsCard(
    draft: RuleDraft,
    choices: RuleChoices,
    onDraftChange: (RuleDraft) -> Unit,
    onEdited: () -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_then)) {
        Column {
            draft.actions.forEachIndexed { index, action ->
                if (index > 0) DividerLine()
                RuleActionEditor(
                    number = index + 1,
                    action = action,
                    choices = choices,
                    removable = draft.actions.size > 1,
                    onChange = { next ->
                        onDraftChange(draft.copy(actions = draft.actions.toMutableList().also { it[index] = next }))
                        onEdited()
                    },
                    onRemove = { onDraftChange(draft.copy(actions = draft.actions.filterIndexed { i, _ -> i != index })) },
                )
            }
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.rules_add_action),
            leading = RowLeading.Icon(Lucide.Plus),
            options = ListRowOptions(dense = true),
            onClick = {
                val unused = RuleActionKind.entries.firstOrNull { kind -> draft.actions.none { it.kind == kind } }
                onDraftChange(draft.copy(actions = draft.actions + RuleActionDraft(unused ?: RuleActionKind.APPEND_NOTES)))
            },
        )
    }
}

/** Confirms deleting the rule being edited. */
@Composable
private fun DeleteRuleDialog(
    busy: Boolean,
    usage: UsageState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.rules_delete_rule_title),
        message = stringResource(Res.string.rules_delete_rule_message),
        confirmLabel = stringResource(Res.string.rules_delete),
        dismissLabel = stringResource(Res.string.rules_keep_rule),
        enabled = !busy && !usage.isChecking,
        content = { UsageSummary(usage, UsageSubject.RULE) },
        dismissEnabled = !busy,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

internal data class RuleChoices(
    val byField: Map<String, List<Pair<String, String>>>,
) {
    fun options(field: String): List<Pair<String, String>> = byField[field].orEmpty()

    fun name(
        field: String,
        id: String,
    ): String? = options(field).firstOrNull { it.first == id }?.second
}

@Composable
internal fun rememberRuleChoices(mobileSession: TandemMobileSession): RuleChoices {
    val payees = mobileSession.payeeRecords
    val accounts = mobileSession.accountRecords
    val categories = mobileSession.categoryRecords
    return remember(payees, accounts, categories) {
        fun List<BudgetRecordEntity>.named() =
            mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.sortedBy { it.second.lowercase() }
        RuleChoices(mapOf(PAYEE_FIELD to payees.named(), ACCOUNT_FIELD to accounts.named(), CATEGORY_FIELD to categories.named()))
    }
}

/** Shows which existing transactions the rule's conditions match while it's being edited. */
@Composable
private fun RulePreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: RuleDraft,
) {
    var matches by remember { mutableStateOf<List<app.tandemforactual.data.actual.HealthRow>?>(null) }
    androidx.compose.runtime.LaunchedEffect(draft) {
        kotlinx.coroutines.delay(400)
        val body = draft.toPreviewBody { text -> state.parseAmountMinorUnits(text) }
        matches =
            body?.let {
                mobileSession.insights.previewRule(
                    state.selectedBudgetId,
                    it,
                    state.encryptedPassword.takeIf { p ->
                        p.isNotBlank()
                    },
                )
            }
    }
    val found = matches ?: return
    SectionCard(
        when (found.size) {
            0 -> stringResource(Res.string.rules_preview_none)
            50 -> stringResource(Res.string.rules_preview_many)
            else -> pluralStringResource(Res.plurals.rules_preview_count, found.size, formatInteger(found.size))
        },
        stringResource(Res.string.rules_preview_detail),
    ) {
        Column {
            found.take(5).forEachIndexed { index, row ->
                if (index > 0) DividerLine()
                ListRow(
                    row.name ?: stringResource(Res.string.accounts_no_payee),
                    listOfNotNull(row.date?.let(::formatLiveDate), row.account).joinToString(" · "),
                    row.amount?.let(state::maskedCurrency),
                    leading = RowLeading.Payee(row.name),
                    options = ListRowOptions(showChevron = false, dense = true),
                )
            }
        }
    }
}
