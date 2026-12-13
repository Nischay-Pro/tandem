@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.PlanningHistory
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.automation.automatedTransactionSources
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.platformFormatTimeAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.changeHistory
import app.tandemforactual.ui.core.session.planning.undoChange
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import app.tandemforactual.ui.generated.resources.sync_history_and_more
import app.tandemforactual.ui.generated.resources.sync_history_another_device
import app.tandemforactual.ui.generated.resources.sync_history_empty_detail
import app.tandemforactual.ui.generated.resources.sync_history_empty_title
import app.tandemforactual.ui.generated.resources.sync_history_error_detail
import app.tandemforactual.ui.generated.resources.sync_history_error_title
import app.tandemforactual.ui.generated.resources.sync_history_filter_all
import app.tandemforactual.ui.generated.resources.sync_history_filter_other_devices
import app.tandemforactual.ui.generated.resources.sync_history_filter_setup
import app.tandemforactual.ui.generated.resources.sync_history_filter_transactions
import app.tandemforactual.ui.generated.resources.sync_history_hide_details
import app.tandemforactual.ui.generated.resources.sync_history_show_details
import app.tandemforactual.ui.generated.resources.sync_history_undo_action
import app.tandemforactual.ui.generated.resources.sync_history_undo_confirm
import app.tandemforactual.ui.generated.resources.sync_history_undo_dismiss
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_message
import app.tandemforactual.ui.generated.resources.sync_history_undo_message_extension
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import app.tandemforactual.ui.generated.resources.sync_history_undo_partial
import app.tandemforactual.ui.generated.resources.sync_history_undo_title
import app.tandemforactual.ui.generated.resources.sync_section_budget
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Puzzle
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Wand
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Every recent edit to the budget, newest first, from this device and others, with undo. */
@Composable
internal fun ChangeHistoryScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    var history by remember(state.selectedBudgetId) { mutableStateOf<BudgetChangeHistory?>(null) }
    var extension by remember(state.selectedBudgetId) { mutableStateOf<PlanningHistory?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(ChangeFilter.ALL) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Pair<String, InlineMessageKind>?>(null) }
    var confirmingUndo by remember { mutableStateOf<ChangeSet?>(null) }
    var sources by remember(state.selectedBudgetId) { mutableStateOf(emptyMap<String, String>()) }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    LaunchedEffect(state.selectedBudgetId, reload) {
        loading = true
        history = mobileSession.insights.loadChangeHistory(state.selectedBudgetId, password)
        extension = mobileSession.planning.changeHistory(state.selectedBudgetId)
        sources = mobileSession.automationSources(state.selectedBudgetId)
        loading = false
    }
    val names = rememberRecordNames(mobileSession)
    val texts = ChangeTexts(ChangeDescriber(names, state), ExtensionChangeDescriber(names, state))
    val undoTexts = undoNoticeTexts()
    val visible = (visibleChangeSets(history, filter) + visibleExtensionSets(extension, filter)).sortedByDescending { it.millis }
    PageLazyColumn(
        verticalSpacing = TandemSpacing.small,
        isRefreshing = loading && history != null,
        onRefresh = { reload++ },
    ) {
        item(key = "filters") {
            FilterPills(
                ChangeFilter.entries.map { it to stringResource(it.label) },
                filter,
                { filter = it },
                contentPadding = PaddingValues(bottom = TandemSpacing.small),
            )
        }
        notice?.let { (text, kind) -> item(key = "notice") { InlineMessage(text, kind, onDismiss = { notice = null }) } }
        changeHistoryStatusItems(history, loading, visible.isEmpty())
        var lastDay: String? = null
        visible.forEach { set ->
            val day = platformIsoDateAtEpochMilliseconds(set.millis)
            if (day != lastDay) {
                lastDay = day
                item(key = "day-$day") { DayHeader(day) }
            }
            item(key = if (set.extension) "extension-${set.id}" else set.id) {
                val thisDevice = if (set.extension) extension?.node else history?.deviceNode
                ChangeRow(
                    set = set,
                    texts = texts,
                    deviceLabel = changeLabel(set, thisDevice, mobileSession.planning.deviceNames, sources),
                    expanded = expanded == set.id,
                    canUndo = !state.readOnlyMode,
                    undoing = mobileSession.isPerformingBudgetAction,
                    onToggle = { expanded = if (expanded == set.id) null else set.id },
                    onUndo = { confirmingUndo = set },
                )
            }
        }
    }
    confirmingUndo?.let { set ->
        UndoChangeDialog(texts.title(set), set.extension, onDismiss = { confirmingUndo = null }) {
            confirmingUndo = null
            scope.launch {
                val result = mobileSession.undoChangeSet(state.selectedBudgetId, set, password)
                notice = undoNotice(result, mobileSession.budgetActionMessage?.load().takeUnless { set.extension }, undoTexts)
                expanded = null
                reload++
            }
        }
    }
}

/** Payee, category and account names by id, for describing changes. */
@Composable
private fun rememberRecordNames(mobileSession: TandemMobileSession): Map<String, String> =
    remember(mobileSession.payeeRecords, mobileSession.categoryRecords, mobileSession.accountRecords) {
        (mobileSession.payeeRecords + mobileSession.categoryRecords + mobileSession.accountRecords)
            .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
            .toMap()
    }

/** Budget and extension changes, each described in its own words. */
private class ChangeTexts(
    private val budget: ChangeDescriber,
    private val extension: ExtensionChangeDescriber,
) {
    @Composable
    fun title(set: ChangeSet) = if (set.extension) extension.title(set) else budget.title(set)

    @Composable
    fun details(
        set: ChangeSet,
        row: RowChange,
    ) = if (set.extension) extension.details(row) else budget.details(row)
}

private suspend fun TandemMobileSession.undoChangeSet(
    budgetId: String,
    set: ChangeSet,
    password: String?,
): UndoResult? = if (set.extension) planning.undoChange(budgetId, set.id) else insights.undoChange(budgetId, set.id, password)

@Composable
private fun UndoChangeDialog(
    title: String,
    extension: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_history_undo_title),
        message =
            stringResource(
                if (extension) Res.string.sync_history_undo_message_extension else Res.string.sync_history_undo_message,
                title,
            ),
        confirmLabel = stringResource(Res.string.sync_history_undo_confirm),
        dismissLabel = stringResource(Res.string.sync_history_undo_dismiss),
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun changeDeviceLabel(
    node: String,
    thisDevice: String?,
    deviceNames: Map<String, String>,
): String =
    if (node == thisDevice) {
        stringResource(Res.string.sync_conflict_this_device)
    } else {
        deviceNames[node] ?: stringResource(Res.string.sync_history_another_device)
    }

private suspend fun TandemMobileSession.automationSources(budgetId: String): Map<String, String> =
    storage?.database?.let { automatedTransactionSources(it, budgetId) }.orEmpty()

/** Which device made [set], and the automation app, such as Tasker, when one added a transaction in it. */
@Composable
private fun changeLabel(
    set: ChangeSet,
    thisDevice: String?,
    deviceNames: Map<String, String>,
    sources: Map<String, String>,
): String {
    val source =
        set.rows.firstNotNullOfOrNull { row ->
            row.current["financial_id"]?.let(sources::get)?.takeIf { row.dataset == TRANSACTIONS_FIELD }
        }
    return listOfNotNull(changeDeviceLabel(set.node, thisDevice, deviceNames), source).joinToString(" · ")
}

private fun visibleChangeSets(
    history: BudgetChangeHistory?,
    filter: ChangeFilter,
): List<ChangeSet> =
    history
        ?.changes
        .orEmpty()
        .mapNotNull { set ->
            set.copy(rows = set.rows.filter { it.dataset !in INTERNAL_DATASETS }).takeIf { it.rows.isNotEmpty() }
        }.filter { set ->
            when (filter) {
                ChangeFilter.ALL -> true
                ChangeFilter.TRANSACTIONS -> set.rows.any { it.dataset == TRANSACTIONS_FIELD }
                ChangeFilter.BUDGET -> set.rows.any { it.dataset in BUDGET_DATASETS }
                ChangeFilter.SETUP -> set.rows.any { it.dataset in SETUP_DATASETS }
                ChangeFilter.OTHER_DEVICES -> set.node != history?.deviceNode
            }
        }

/** Extension changes belong under All and Other devices; the other filters are for budget data. */
private fun visibleExtensionSets(
    extension: PlanningHistory?,
    filter: ChangeFilter,
): List<ChangeSet> =
    extension?.changes.orEmpty().filter { set ->
        when (filter) {
            ChangeFilter.ALL -> true
            ChangeFilter.OTHER_DEVICES -> set.node != extension?.node
            ChangeFilter.TRANSACTIONS, ChangeFilter.BUDGET, ChangeFilter.SETUP -> false
        }
    }

private fun LazyListScope.changeHistoryStatusItems(
    history: BudgetChangeHistory?,
    loading: Boolean,
    isEmpty: Boolean,
) {
    when {
        history == null && loading -> {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(TandemSpacing.extraLarge), contentAlignment = Alignment.Center) {
                    TandemLoadingIndicator(Modifier.size(24.dp), tandemPalette.accent, 2.dp)
                }
            }
        }

        history == null -> {
            item(key = "error") {
                EmptyStateCard(stringResource(Res.string.sync_history_error_title), stringResource(Res.string.sync_history_error_detail))
            }
        }

        isEmpty -> {
            item(key = "empty") {
                EmptyStateCard(stringResource(Res.string.sync_history_empty_title), stringResource(Res.string.sync_history_empty_detail))
            }
        }
    }
}

private class UndoNoticeTexts(
    val failed: String,
    val nothing: String,
    val partial: String,
    val done: String,
)

@Composable
private fun undoNoticeTexts() =
    UndoNoticeTexts(
        failed = stringResource(Res.string.sync_history_undo_failed),
        nothing = stringResource(Res.string.sync_history_undo_nothing),
        partial = stringResource(Res.string.sync_history_undo_partial),
        done = stringResource(Res.string.sync_history_undo_done),
    )

private fun undoNotice(
    result: UndoResult?,
    budgetActionMessage: String?,
    texts: UndoNoticeTexts,
): Pair<String, InlineMessageKind> =
    when {
        result == null -> {
            (budgetActionMessage ?: texts.failed) to
                InlineMessageKind.ERROR
        }

        result.skipped > 0 && result.reverted == 0 -> {
            texts.nothing to InlineMessageKind.WARNING
        }

        result.skipped > 0 -> {
            texts.partial to
                InlineMessageKind.SUCCESS
        }

        else -> {
            texts.done to InlineMessageKind.SUCCESS
        }
    }

private enum class ChangeFilter(
    val label: StringResource,
) {
    ALL(Res.string.sync_history_filter_all),
    TRANSACTIONS(Res.string.sync_history_filter_transactions),
    BUDGET(Res.string.sync_section_budget),
    SETUP(Res.string.sync_history_filter_setup),
    OTHER_DEVICES(Res.string.sync_history_filter_other_devices),
}

private val INTERNAL_DATASETS =
    setOf(
        "payee_mapping",
        "category_mapping",
        "preferences",
        "messages_clock",
        "schedules_next_date",
        "schedules_json_paths",
        "zero_budget_months",
    )

private val BUDGET_DATASETS = setOf("zero_budgets", "reflect_budgets", "zero_budget_months", "categories", "category_groups")

private val SETUP_DATASETS = setOf("payees", "rules", "schedules", "payee_mapping", "category_mapping")

@Composable
private fun DayHeader(isoDay: String) {
    val today = platformTodayIsoDate()
    val dateLabels = transactionDateLabels()
    Text(
        when (isoDay) {
            today -> dateLabels.today
            else -> formatLiveDate(isoDay)
        },
        Modifier.padding(top = TandemSpacing.medium, bottom = TandemSpacing.xxSmall),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun ChangeRow(
    set: ChangeSet,
    texts: ChangeTexts,
    deviceLabel: String,
    expanded: Boolean,
    canUndo: Boolean,
    undoing: Boolean,
    onToggle: () -> Unit,
    onUndo: () -> Unit,
) {
    val palette = tandemPalette
    val primary = set.rows.first()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TandemShapes.large))
            .background(if (expanded) palette.surface else palette.background)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (expanded) Res.string.sync_history_hide_details else Res.string.sync_history_show_details),
                onClick = onToggle,
            ).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.medium),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(palette.surface), contentAlignment = Alignment.Center) {
                Icon(datasetIcon(primary.dataset), null, Modifier.size(TandemIconSize.medium), tint = palette.text)
            }
            Column(Modifier.weight(1f).padding(start = TandemSpacing.medium)) {
                Text(
                    texts.title(set),
                    color = palette.text,
                    fontSize = TandemTypography.action,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "${platformFormatTimeAtEpochMilliseconds(set.millis)} · $deviceLabel",
                    color = palette.muted,
                    fontSize = TandemTypography.label,
                )
                if (set.extension) ExtensionChangeLabel(Modifier.padding(top = TandemSpacing.xxSmall))
            }
        }
        AnimatedReveal(visible = expanded) {
            Column(Modifier.padding(top = TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                set.rows.take(MAX_DETAIL_ROWS).forEach { row ->
                    texts.details(set, row).forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(0.4f), color = palette.muted, fontSize = TandemTypography.compactBody)
                            Text(
                                value,
                                Modifier.weight(0.6f),
                                color = palette.text,
                                fontSize = TandemTypography.compactBody,
                            )
                        }
                    }
                }
                if (set.rows.size > MAX_DETAIL_ROWS) {
                    Text(
                        stringResource(Res.string.sync_history_and_more, set.rows.size - MAX_DETAIL_ROWS),
                        color = palette.muted,
                        fontSize = TandemTypography.compactBody,
                    )
                }
                TandemActionButton(
                    stringResource(Res.string.sync_history_undo_action),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth().padding(top = TandemSpacing.small),
                    icon = Lucide.Undo2,
                    enabled = canUndo && !undoing,
                    loading = undoing,
                    onClick = onUndo,
                )
            }
        }
    }
}

private const val MAX_DETAIL_ROWS = 6

private fun datasetIcon(dataset: String): ImageVector =
    when (dataset) {
        TRANSACTIONS_FIELD -> Lucide.Receipt
        "payees", "payee_mapping" -> Lucide.Store
        CATEGORIES_FIELD, "category_groups", "category_mapping" -> Lucide.Tags
        ACCOUNTS_SCOPE -> Lucide.WalletCards
        "rules" -> Lucide.Wand
        "schedules" -> Lucide.CalendarClock
        "dashboard" -> Lucide.LayoutDashboard
        "zero_budgets", "reflect_budgets", "zero_budget_months" -> Lucide.PiggyBank
        else -> if (dataset.startsWith("planning.") || dataset.startsWith("profile.")) Lucide.Puzzle else Lucide.FileText
    }
