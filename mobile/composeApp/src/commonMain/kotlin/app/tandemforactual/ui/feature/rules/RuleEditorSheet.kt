@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.budget.editBudgetRule
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.session.rememberBudgetRelease
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.readablePadding
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.backProgress
import app.tandemforactual.ui.design.theme.rememberBackProgress
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_add_rule
import app.tandemforactual.ui.generated.resources.rules_edit_rule
import app.tandemforactual.ui.generated.resources.rules_editor_changed_elsewhere
import app.tandemforactual.ui.generated.resources.rules_editor_unsupported
import app.tandemforactual.ui.generated.resources.rules_editor_update_server
import app.tandemforactual.ui.generated.resources.rules_new_rule
import app.tandemforactual.ui.generated.resources.rules_problem_unreadable
import app.tandemforactual.ui.generated.resources.rules_save_rule
import app.tandemforactual.ui.generated.resources.session_rule_add_failed
import app.tandemforactual.ui.generated.resources.session_rule_save_failed
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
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
    onEditSchedule: (String) -> Unit,
) {
    val ruleId = state.ruleEditorRuleId ?: return
    var hasChanges by remember { mutableStateOf(false) }
    val close = rememberDiscardChangesGuard(hasChanges) { closeRuleEditor(state, mobileSession) }
    val back = rememberBackProgress(active = true)
    TandemBackHandler(enabled = true, onBack = close, onBackProgress = back::update)
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) {
        Column(Modifier.fillMaxSize().backProgress(back)) {
            TandemModalHeader(
                title = ruleEditorTitle(ruleId),
                onClose = close,
                modifier = Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
            )
            Box(Modifier.weight(1f)) {
                RuleEditorContent(state, mobileSession, ruleId, { hasChanges = it }, onEditSchedule, onDone = {
                    state.ruleEditorRuleId =
                        null
                })
            }
            NumberKeypadSlot()
        }
    }
}

@Composable
internal fun RuleEditorSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    onEditSchedule: (String) -> Unit,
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
        ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) {
            Column(Modifier.fillMaxSize().background(tandemPalette.background)) {
                TandemModalHeader(
                    title = ruleEditorTitle(shownRuleId),
                    onClose = close,
                    modifier = Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
                )
                Box(Modifier.weight(1f)) {
                    RuleEditorContent(state, mobileSession, shownRuleId, { hasChanges = it }, onEditSchedule, onDone = {
                        state.ruleEditorRuleId = null
                    })
                }
                NumberKeypadSlot()
            }
        }
    }
}

@Composable
private fun RuleEditorContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    onHasChanges: (Boolean) -> Unit,
    onEditSchedule: (String) -> Unit,
    onDone: () -> Unit,
) {
    val record = mobileSession.ruleRecords.firstOrNull { it.recordId == ruleId }
    CloseWhenRuleGone(ruleId, record == null, mobileSession.showsBudget(state.selectedBudgetId), onDone)
    ClosedWhenSubmitted(state, mobileSession, RULE_FORM, onDone)
    val source = rememberRuleSource(record, ruleId, state)
    val initial = source.initial
    val loaded = source.loaded
    val scheduleId = source.scheduleId
    val unsupported = source.unsupported
    val edit = state.paneMemory.rememberRuleEdit(RULE_DRAFT_MEMORY, ruleId, state.selectedBudgetId)
    var changedElsewhere by remember(ruleId) { mutableStateOf(false) }
    DropEditOfChangedRule(ruleId, loaded, initial, edit) { changedElsewhere = true }
    val draft = edit.value.draftOr(initial)
    var savedDraft by state.paneMemory.rememberSavedRuleDraft(RULE_SAVED_MEMORY, ruleId, state.selectedBudgetId)
    ForgetClosedRuleEffect(state, ruleId)
    val hasChanges = !unsupported && draft !in listOf(initial, savedDraft)
    SideEffect { onHasChanges(hasChanges) }
    var confirmDelete by remember(ruleId) { mutableStateOf(false) }
    val busy = mobileSession.isPerformingBudgetAction
    val canAct = loaded && mobileSession.canEditRules && !state.readOnlyMode && !busy
    RuleEditorColumn {
        if (!mobileSession.canEditRules) {
            InlineMessage(stringResource(Res.string.rules_editor_update_server), InlineMessageKind.WARNING)
        }
        if (changedElsewhere) InlineMessage(stringResource(Res.string.rules_editor_changed_elsewhere), InlineMessageKind.INFO)
        when {
            !loaded -> {}

            scheduleId != null -> {
                RuleOwnedByScheduleNotice(scheduleId, mobileSession.scheduleRecords, onEditSchedule)
            }

            unsupported -> {
                InlineMessage(stringResource(Res.string.rules_editor_unsupported), InlineMessageKind.WARNING)
            }

            else -> {
                val change = { typed: RuleDraft -> edit.value = RuleEdit(typed, edit.value?.base ?: initial) }
                RuleDraftEditor(state, mobileSession, ruleId, { draft }, canAct, change, { savedDraft = it }, onDone)
            }
        }
        if (ruleId.isNotBlank()) {
            RuleManageActions(state, mobileSession, ruleId, canAct, deletable = scheduleId == null) {
                confirmDelete =
                    true
            }
        }
    }
    if (confirmDelete) {
        DeleteRuleConfirmation(state, mobileSession, ruleId, busy, onDismiss = { confirmDelete = false }, onDeleted = onDone)
    }
}

/** Keeps a draft while the editor moves between its sheet and the pane, but not once it's closed. */
@Composable
private fun ForgetClosedRuleEffect(
    state: AppState,
    ruleId: String,
) {
    DisposableEffect(ruleId) {
        onDispose {
            if (state.ruleEditorRuleId == null) RULE_EDITOR_MEMORY.forEach(state.paneMemory::forget)
        }
    }
}

private const val RULE_FORM = "rule-editor"
private const val RULE_DRAFT_MEMORY = "rule-draft"
private const val RULE_SAVED_MEMORY = "rule-saved"
private val RULE_EDITOR_MEMORY = listOf(RULE_DRAFT_MEMORY, RULE_SAVED_MEMORY)

/** The stage, conditions, actions and preview of a rule this editor can change, and its save button. */
@Composable
private fun RuleDraftEditor(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    draftNow: () -> RuleDraft,
    canAct: Boolean,
    onDraftChange: (RuleDraft) -> Unit,
    onSaved: (RuleDraft) -> Unit,
    onDone: () -> Unit,
) {
    val draft = draftNow()
    val keypad = currentNumberKeypad()
    var error by remember(ruleId) { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val choices = rememberRuleChoices(mobileSession)
    val release = rememberBudgetRelease(mobileSession, state.selectedBudgetId)
    val apply = rememberApplyRuleOffer(state, mobileSession)
    RuleStageCard(draft, onDraftChange)
    RuleConditionsCard(draft, choices, release, state.budgetDisplaySettings, onDraftChange, { error = null })
    RuleActionsCard(draft, choices, onDraftChange, { error = null })
    RulePreview(state, mobileSession, draft, choices)
    RuleEditorMessages(error, mobileSession)
    SaveRuleButton(isNew = ruleId.isBlank(), enabled = canAct, busy = mobileSession.isPerformingBudgetAction) {
        if (!keypad.commit()) return@SaveRuleButton
        val saved = draftNow()
        val body =
            saved.toRequestBody { text -> state.parseAmountMinorUnits(text) }.getOrElse {
                error = (it as? RuleDraftProblem)?.text ?: uiText(Res.string.rules_problem_unreadable)
                return@SaveRuleButton
            }
        val budgetId = state.selectedBudgetId
        scope.launch {
            if (state.submitting(RULE_FORM) { saveRule(mobileSession, budgetId, ruleId, body, password) }) {
                onSaved(saved)
                apply.offer(body, onDone)
            }
        }
    }
}

@Composable
private fun RuleEditorColumn(content: @Composable ColumnScope.() -> Unit) {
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
            content = content,
        )
    }
}

@Composable
private fun RuleEditorMessages(
    error: UiText?,
    mobileSession: TandemMobileSession,
) {
    error?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
    mobileSession.budgetActionMessage?.let { InlineMessage(it.resolve(), mobileSession.feedback.budgetActionMessageKind) }
}

@Composable
private fun SaveRuleButton(
    isNew: Boolean,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    TandemActionButton(
        stringResource(if (isNew) Res.string.rules_add_rule else Res.string.rules_save_rule),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        loading = busy,
        onClick = onClick,
    )
}

private suspend fun saveRule(
    mobileSession: TandemMobileSession,
    budgetId: String,
    ruleId: String,
    body: JsonObject,
    password: String?,
): Boolean {
    val failure = if (ruleId.isBlank()) Res.string.session_rule_add_failed else Res.string.session_rule_save_failed
    return mobileSession.finishingEdit(budgetId, failure) { budget ->
        if (ruleId.isBlank()) {
            mobileSession.budgetEdits.createBudgetRule(budget, body, password)
        } else {
            mobileSession.budgetEdits.editBudgetRule(budget, ruleId, body, password)
        }
    }
}
