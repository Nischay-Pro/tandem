@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.app.FloatingAction
import app.tandemforactual.ui.app.FloatingActionClearance
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_CATEGORY_SCOPE_SUFFIX
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.UNSELECTED_GROUP_DELETE_DESTINATION
import app.tandemforactual.ui.core.navigation.openRulesUsing
import app.tandemforactual.ui.core.session.DragReorderState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.budgetReorderStatus
import app.tandemforactual.ui.core.session.budget.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupDelete
import app.tandemforactual.ui.core.session.budget.resolveCategoryGroupId
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.budgetOrderForScreen
import app.tandemforactual.ui.core.session.shouldShowBudgetCreateAction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.AccountActionDropdown
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.UsageTarget
import app.tandemforactual.ui.core.usage.WhereUsedSheet
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.LocalFloatingActionClearance
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.budget.components.AddCategoryDialog
import app.tandemforactual.ui.feature.budget.components.CategoryGroupListContext
import app.tandemforactual.ui.feature.budget.components.CategoryGroupReorder
import app.tandemforactual.ui.feature.budget.components.CategoryGroupScreenState
import app.tandemforactual.ui.feature.budget.components.EditCategoryGroupDialog
import app.tandemforactual.ui.feature.budget.components.HiddenCategoryLists
import app.tandemforactual.ui.feature.budget.components.categoryGroupCategoryItems
import app.tandemforactual.ui.feature.budget.components.categoryGroupHeaderItems
import app.tandemforactual.ui.feature.budget.components.hiddenCategoryItems
import app.tandemforactual.ui.feature.budget.components.rememberCategoryGroupScreenState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add_category
import app.tandemforactual.ui.generated.resources.budget_choose_a_budget
import app.tandemforactual.ui.generated.resources.budget_choose_budget
import app.tandemforactual.ui.generated.resources.budget_choose_categories_detail
import app.tandemforactual.ui.generated.resources.budget_choose_destination
import app.tandemforactual.ui.generated.resources.budget_delete_group
import app.tandemforactual.ui.generated.resources.budget_delete_group_choose_destination
import app.tandemforactual.ui.generated.resources.budget_delete_group_empty
import app.tandemforactual.ui.generated.resources.budget_delete_group_message
import app.tandemforactual.ui.generated.resources.budget_delete_group_move
import app.tandemforactual.ui.generated.resources.budget_delete_group_unassigned
import app.tandemforactual.ui.generated.resources.budget_delete_named
import app.tandemforactual.ui.generated.resources.budget_keep_group
import app.tandemforactual.ui.generated.resources.budget_leave_unassigned
import app.tandemforactual.ui.generated.resources.budget_no_category_group
import app.tandemforactual.ui.generated.resources.budget_no_category_group_detail
import app.tandemforactual.ui.generated.resources.budget_reassign_to
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CategoryGroupScreen(
    state: AppState,
    navigation: AppNavigation,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        EmptyStateCard(
            stringResource(Res.string.budget_choose_a_budget),
            stringResource(Res.string.budget_choose_categories_detail),
            actionLabel = stringResource(Res.string.budget_choose_budget),
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
        return
    }
    val isTrackingBudget = isLiveBudget && state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
    val groups = liveBudgetMonth?.groups.orEmpty()
    val selectedGroupId = mobileSession.budgetQueue.resolveCategoryGroupId(state.selectedBudgetId, state.selectedCategoryGroupId)
    val group = groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull()
    val screen = rememberCategoryGroupScreenState(state.selectedBudgetId, group?.id, group?.name)
    val categoryScopeId = group?.id.orEmpty()
    val dragReorder = remember(state.selectedBudgetId, group?.id) { DragReorderState() }
    val orderedCategories = rememberOrderedCategories(state, mobileSession, group, dragReorder)
    val hiddenCategoryScopeId = "${group?.id.orEmpty()}$HIDDEN_CATEGORY_SCOPE_SUFFIX"
    val hiddenDrag = remember(state.selectedBudgetId, group?.id) { DragReorderState() }
    val hidden = rememberHiddenCategoryLists(state, mobileSession, group, hiddenCategoryScopeId, hiddenDrag)
    val reorder =
        CategoryGroupReorder(
            state = state,
            mobileSession = mobileSession,
            scope = scope,
            screen = screen,
            categoryScopeId = categoryScopeId,
            serverCategoryOrder = group?.categories.orEmpty().map { it.id },
            dragReorder = dragReorder,
            hiddenCategoryScopeId = hiddenCategoryScopeId,
            hiddenCategoryIds = hidden.hiddenCategoryRecords.map { it.recordId },
            hiddenDrag = hiddenDrag,
        )
    val context = CategoryGroupListContext(state, navigation, mobileSession, screen, reorder, isLiveBudget, isTrackingBudget)
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalFloatingActionClearance provides FloatingActionClearance) {
            CategoryGroupList(group, orderedCategories, hidden, context, scope)
        }
        if (group != null && shouldShowBudgetCreateAction(isLiveBudget, screen.selectedCategoryOrderId != null)) {
            AddCategoryAction(state, mobileSession, screen, Modifier.align(Alignment.BottomEnd))
        }
    }
    if (isLiveBudget && group != null) {
        EditCategoryGroupDialog(state, mobileSession, group, groups, screen, scope)
        if (screen.showDeleteGroupDialog) {
            DeleteCategoryGroupDialog(state, navigation, mobileSession, group, groups, screen, scope)
        }
        AddCategoryDialog(state, mobileSession, group, screen, scope)
        CategoryGroupUsageSheet(state, navigation, mobileSession, group, screen)
    }
}

@Composable
private fun AddCategoryAction(
    state: AppState,
    mobileSession: TandemMobileSession,
    screen: CategoryGroupScreenState,
    modifier: Modifier,
) {
    FloatingAction(
        compact = true,
        enabled = !state.readOnlyMode,
        label = stringResource(Res.string.budget_add_category),
        contentDescription = stringResource(Res.string.budget_add_category),
        icon = Lucide.Plus,
        outlined = true,
        onClick = {
            screen.newCategoryName = ""
            mobileSession.feedback.clearBudgetActionMessage()
            screen.showCreateCategoryDialog = true
        },
        modifier =
            modifier
                .padding(bottom = bottomBarOverlap())
                .padding(end = TandemSpacing.screen, bottom = TandemSpacing.screen),
    )
}

@Composable
private fun CategoryGroupUsageSheet(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
    screen: CategoryGroupScreenState,
) {
    WhereUsedSheet(
        visible = screen.showUsageSheet,
        mobileSession = mobileSession,
        target = UsageTarget(state.selectedBudgetId, UsageSubject.CATEGORY_GROUP, group.id, group.name),
        links =
            UsageLinks(
                rules = {
                    screen.showUsageSheet = false
                    val categoryIds =
                        mobileSession.categoryRecords
                            .filter { record ->
                                val body = record.recordBody()
                                (body?.stringValue(GROUP_FIELD) ?: body?.stringValue(GROUP_ID_COLUMN)) == group.id
                            }.map { it.recordId }
                    openRulesUsing(state, navigation, listOf(group.id) + group.categories.map { it.id } + categoryIds, group.name)
                },
            ),
        onDismiss = { screen.showUsageSheet = false },
    )
}

@Composable
private fun rememberOrderedCategories(
    state: AppState,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary?,
    dragReorder: DragReorderState,
): List<LiveCategorySummary> {
    val categoryScopeId = group?.id.orEmpty()
    val queuedCategoryMoves = mobileSession.budgetQueue.budgetReorderMovesFor(state.selectedBudgetId, categoryScopeId)
    val categoryMoveStatus = mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, categoryScopeId)
    val serverCategoryOrder = group?.categories.orEmpty().map { it.id }
    val queuedCategoryOrder = budgetOrderForScreen(serverCategoryOrder, categoryMoveStatus, queuedCategoryMoves)
    val categoryOrderIds = dragReorder.currentOrder(queuedCategoryOrder)
    return remember(group?.categories, categoryOrderIds) {
        val categories = group?.categories.orEmpty()
        val categoriesById = categories.associateBy { it.id }
        categoryOrderIds.mapNotNull(categoriesById::get) + categories.filterNot { it.id in categoryOrderIds }
    }
}

@Composable
private fun rememberHiddenCategoryLists(
    state: AppState,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary?,
    hiddenCategoryScopeId: String,
    hiddenDrag: DragReorderState,
): HiddenCategoryLists {
    val hiddenGroupRecords =
        remember(
            mobileSession.categoryGroupRecords,
            mobileSession.budgetQueue.categoryGroupVisibilityOverridesFor(state.selectedBudgetId),
        ) {
            val visibilityOverrides = mobileSession.budgetQueue.categoryGroupVisibilityOverridesFor(state.selectedBudgetId)
            mobileSession.categoryGroupRecords.filter { record ->
                visibilityOverrides[record.recordId] ?: (record.recordBody()?.booleanValue(HIDDEN_FIELD) == true)
            }
        }
    val categoryVisibilityOverrides = mobileSession.budgetQueue.categoryVisibilityOverridesFor(state.selectedBudgetId)
    val deletedCategoryIds = mobileSession.budgetQueue.deletedCategoryIdsFor(state.selectedBudgetId)
    val hiddenCategoryRecords =
        remember(mobileSession.categoryRecords, group?.id, categoryVisibilityOverrides, deletedCategoryIds) {
            mobileSession.categoryRecords.filter { record ->
                val body = record.recordBody()
                record.recordId !in deletedCategoryIds &&
                    (categoryVisibilityOverrides[record.recordId] ?: body?.booleanValue(HIDDEN_FIELD) ?: false) &&
                    (body?.stringValue(GROUP_FIELD) ?: body?.stringValue(GROUP_ID_COLUMN)) == group?.id
            }
        }
    val queuedHiddenCategoryMoves = mobileSession.budgetQueue.budgetReorderMovesFor(state.selectedBudgetId, hiddenCategoryScopeId)
    val hiddenCategoryMoveStatus = mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, hiddenCategoryScopeId)
    val queuedHiddenCategoryOrder =
        budgetOrderForScreen(
            hiddenCategoryRecords.map { it.recordId },
            hiddenCategoryMoveStatus,
            queuedHiddenCategoryMoves,
        )
    val hiddenCategoryOrder = hiddenDrag.currentOrder(queuedHiddenCategoryOrder)
    val orderedHiddenCategoryRecords =
        remember(hiddenCategoryRecords, hiddenCategoryOrder) {
            val recordsById = hiddenCategoryRecords.associateBy { it.recordId }
            hiddenCategoryOrder.mapNotNull(recordsById::get) + hiddenCategoryRecords.filterNot { it.recordId in hiddenCategoryOrder }
        }
    return HiddenCategoryLists(hiddenCategoryRecords, orderedHiddenCategoryRecords, hiddenGroupRecords, hiddenCategoryMoveStatus)
}

@Composable
private fun CategoryGroupList(
    group: LiveCategoryGroupSummary?,
    orderedCategories: List<LiveCategorySummary>,
    hidden: HiddenCategoryLists,
    context: CategoryGroupListContext,
    scope: CoroutineScope,
) {
    val categoryMoveStatus =
        context.mobileSession.budgetQueue.budgetReorderStatus(context.state.selectedBudgetId, context.reorder.categoryScopeId)
    PageLazyColumn {
        if (group == null) {
            item(key = "category-group-empty-message") {
                EmptyStateCard(
                    stringResource(Res.string.budget_no_category_group),
                    stringResource(Res.string.budget_no_category_group_detail),
                )
            }
        } else {
            categoryGroupHeaderItems(group, categoryMoveStatus, context)
            categoryGroupCategoryItems(group, orderedCategories, context)
            hiddenCategoryItems(group, hidden, context, scope)
        }
    }
}

@Composable
private fun DeleteCategoryGroupDialog(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
    groups: List<LiveCategoryGroupSummary>,
    screen: CategoryGroupScreenState,
    scope: CoroutineScope,
) {
    val groupDeleteDestinations = rememberGroupDeleteDestinations(groups, group)
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.CATEGORY_GROUP, group.id)
    val groupHasCategories = rememberGroupHasCategories(mobileSession, group)
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_delete_named, group.name),
        message = stringResource(if (groupHasCategories) Res.string.budget_delete_group_message else Res.string.budget_delete_group_empty),
        confirmLabel = stringResource(Res.string.budget_delete_group),
        dismissLabel = stringResource(Res.string.budget_keep_group),
        enabled =
            !state.readOnlyMode &&
                !mobileSession.isPerformingBudgetAction &&
                !usage.isChecking &&
                (!groupHasCategories || screen.deleteGroupDestinationId != UNSELECTED_GROUP_DELETE_DESTINATION),
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        content = {
            UsageSummary(usage, UsageSubject.CATEGORY_GROUP)
            if (groupHasCategories) {
                GroupDeleteDestinationPicker(screen, groupDeleteDestinations)
            }
            budgetActionFeedbackMessage(mobileSession)
        },
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) screen.showDeleteGroupDialog = false },
        onConfirm = {
            scope.launch {
                val deleted =
                    mobileSession.budgetQueue.enqueueBudgetCategoryGroupDelete(
                        state.selectedBudgetId,
                        group.id,
                        screen.deleteGroupDestinationId
                            .takeUnless {
                                it.isBlank() || it == UNSELECTED_GROUP_DELETE_DESTINATION
                            },
                        groups.map { it.id },
                        state.encryptedPassword.takeIf(String::isNotBlank),
                    )
                if (deleted) {
                    screen.showDeleteGroupDialog = false
                    navigation.back()
                }
            }
        },
    )
}

@Composable
private fun GroupDeleteDestinationPicker(
    screen: CategoryGroupScreenState,
    groupDeleteDestinations: List<SelectorItem>,
) {
    val deleteGroupDestinationId = screen.deleteGroupDestinationId
    val leaveUnassigned = stringResource(Res.string.budget_leave_unassigned)
    AccountActionDropdown(
        title = stringResource(Res.string.budget_reassign_to),
        selectedLabel =
            when {
                deleteGroupDestinationId == UNSELECTED_GROUP_DELETE_DESTINATION -> {
                    stringResource(Res.string.budget_choose_destination)
                }

                deleteGroupDestinationId.isBlank() -> {
                    leaveUnassigned
                }

                else -> {
                    groupDeleteDestinations.firstOrNull { it.id == deleteGroupDestinationId }?.label
                        ?: leaveUnassigned
                }
            },
        options =
            listOf(leaveUnassigned to null) +
                groupDeleteDestinations.map { it.label to it.id },
        onSelect = { screen.deleteGroupDestinationId = it.orEmpty() },
    )
    InlineMessage(
        when {
            deleteGroupDestinationId == UNSELECTED_GROUP_DELETE_DESTINATION -> {
                stringResource(Res.string.budget_delete_group_choose_destination)
            }

            deleteGroupDestinationId.isBlank() -> {
                stringResource(Res.string.budget_delete_group_unassigned)
            }

            else -> {
                stringResource(Res.string.budget_delete_group_move)
            }
        },
        InlineMessageKind.INFO,
    )
}

@Composable
private fun rememberGroupDeleteDestinations(
    groups: List<LiveCategoryGroupSummary>,
    group: LiveCategoryGroupSummary,
): List<SelectorItem> =
    remember(groups, group.id) {
        groups
            .filter { it.id != group.id && it.isIncome == group.isIncome }
            .flatMap { destinationGroup ->
                destinationGroup.categories.map { category ->
                    SelectorItem(category.id, "${category.name} · ${destinationGroup.name}")
                }
            }
    }

@Composable
private fun rememberGroupHasCategories(
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
): Boolean =
    remember(group.id, group.categories, mobileSession.categoryRecords) {
        group.categories.isNotEmpty() ||
            mobileSession.categoryRecords.any { record ->
                val body = record.recordBody()
                record.recordType == CATEGORY_RECORD &&
                    body?.booleanValue(DELETED_FIELD) != true &&
                    (body?.stringValue(GROUP_FIELD) ?: body?.stringValue(GROUP_ID_COLUMN)) == group.id
            }
    }
