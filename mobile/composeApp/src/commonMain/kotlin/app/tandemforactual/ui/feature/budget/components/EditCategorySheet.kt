@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryMoveToGroup
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryRename
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryVisibilityChange
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.NamedItem
import app.tandemforactual.ui.core.state.automaticCategoryIcon
import app.tandemforactual.ui.core.state.categoriesInGroup
import app.tandemforactual.ui.core.state.categoryIconVector
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.IconPickerSheet
import app.tandemforactual.ui.core.ui.categoryIconLibrary
import app.tandemforactual.ui.core.ui.colorFor
import app.tandemforactual.ui.core.ui.iconChoiceText
import app.tandemforactual.ui.core.ui.thesvgIconResourceForChoice
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.transactionCountText
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind.ERROR
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_category_group
import app.tandemforactual.ui.generated.resources.budget_category_moved_not_renamed
import app.tandemforactual.ui.generated.resources.budget_category_name_taken
import app.tandemforactual.ui.generated.resources.budget_delete
import app.tandemforactual.ui.generated.resources.budget_edit_category
import app.tandemforactual.ui.generated.resources.budget_hide
import app.tandemforactual.ui.generated.resources.budget_icon
import app.tandemforactual.ui.generated.resources.budget_icon_automatic
import app.tandemforactual.ui.generated.resources.budget_name
import app.tandemforactual.ui.generated.resources.budget_save
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sheet for renaming a category, moving it to another group and choosing its icon. */
@Composable
internal fun EditCategorySheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    category: LiveCategorySummary?,
    selectedGroup: LiveCategoryGroupSummary?,
    currentIncomeType: Boolean,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
    onHidden: () -> Unit,
) {
    val fields = listOf(sheets.editName, sheets.editCategoryGroupId, sheets.selectedIconChoice)
    val close = rememberFormDiscardGuard(sheets.showEditDialog, fields, saved = true) { sheets.showEditDialog = false }
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) close() },
        onDismissed = {},
    ) {
        if (category != null) {
            SurfaceCard(
                Modifier
                    .padding(horizontal = TandemSpacing.large)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = 720.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(TandemSpacing.large),
                    verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                ) {
                    TandemModalHeader(
                        title = stringResource(Res.string.budget_edit_category),
                        onClose = close,
                        enabled = !mobileSession.isPerformingBudgetAction,
                    )
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    ) {
                        CategoryNameField(mobileSession, liveBudgetMonth, category, sheets)
                        val destinationGroups =
                            liveBudgetMonth?.groups.orEmpty().filter { candidateGroup ->
                                candidateGroup.isIncome == currentIncomeType
                            }
                        CategoryGroupPicker(state, destinationGroups, sheets)
                        CategoryIconPicker(state, category, sheets)
                        BudgetActionFeedbackMessage(mobileSession)
                    }
                    EditCategoryActions(state, mobileSession, liveBudgetMonth, category, selectedGroup, sheets, scope, close, onHidden)
                }
            }
        }
    }
}

@Composable
private fun CategoryNameField(
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
) {
    TextFieldCard(
        stringResource(Res.string.budget_name),
        sheets.editName,
        { sheets.editName = it },
        TextFieldOptions(placeholder = category.name),
    )
    rememberCategoryRenameClash(mobileSession, liveBudgetMonth, category, sheets)?.let {
        InlineMessage(stringResource(Res.string.budget_category_name_taken, it.name), ERROR)
    }
}

/** The category the new name or destination group would clash with, as Actual refuses two same-named categories in a group. */
@Composable
private fun rememberCategoryRenameClash(
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
): NamedItem? {
    val groups = liveBudgetMonth?.groups.orEmpty()
    val siblings =
        remember(sheets.editCategoryGroupId, groups, mobileSession.categoryRecords) {
            categoriesInGroup(sheets.editCategoryGroupId, groups, mobileSession.categoryRecords)
        }
    return nameClash(sheets.editName, siblings, category.id)
}

@Composable
private fun CategoryGroupPicker(
    state: AppState,
    destinationGroups: List<LiveCategoryGroupSummary>,
    sheets: CategoryDetailSheetState,
) {
    var categoryGroupMenuExpanded by rememberSaveable(state.selectedBudgetId, state.selectedCategoryId) { mutableStateOf(false) }
    CompositionLocalProvider(*rowsAmongFields) {
        ListRow(
            stringResource(Res.string.budget_category_group),
            destinationGroups.firstOrNull { it.id == sheets.editCategoryGroupId }?.name,
            leading = RowLeading.Icon(ConceptIcons.categoryGroup),
            onClick = { categoryGroupMenuExpanded = true },
        )
    }
    DropdownMenu(
        expanded = categoryGroupMenuExpanded,
        onDismissRequest = { categoryGroupMenuExpanded = false },
    ) {
        destinationGroups.forEach { candidateGroup ->
            DropdownMenuItem(
                onClick = {
                    sheets.editCategoryGroupId = candidateGroup.id
                    categoryGroupMenuExpanded = false
                },
            ) {
                Text(candidateGroup.name, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
            }
        }
    }
}

@Composable
private fun CategoryIconPicker(
    state: AppState,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
) {
    var choosing by rememberSaveable(category.id) { mutableStateOf(false) }
    val choice = sheets.selectedIconChoice.takeUnless { it == "Automatic" }
    val automatic = state.automaticCategoryIcon(category.id, category.name)
    val color = tandemPalette.colorFor(category.id)
    val thesvgIcon = thesvgIconResourceForChoice(choice)
    CompositionLocalProvider(*rowsAmongFields) {
        ListRow(
            stringResource(Res.string.budget_icon),
            choice?.let { iconChoiceText(it) } ?: stringResource(Res.string.budget_icon_automatic),
            leading =
                thesvgIcon?.let { RowLeading.Merchant(it, automatic) }
                    ?: RowLeading.Icon(choice?.let(::categoryIconVector) ?: automatic, tint = color),
            onClick = if (state.readOnlyMode) null else ({ choosing = true }),
        )
    }
    IconPickerSheet(
        visible = choosing,
        itemName = category.name,
        choices = categoryIconLibrary,
        selectedKey = choice,
        automaticIcon = automatic,
        tint = color,
        onPick = { sheets.selectedIconChoice = it ?: "Automatic" },
        onDismiss = { choosing = false },
    )
}

@Composable
private fun EditCategoryActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    category: LiveCategorySummary,
    selectedGroup: LiveCategoryGroupSummary?,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
    onCancel: () -> Unit,
    onHidden: () -> Unit,
) {
    var confirmingHide by rememberSaveable(category.id) { mutableStateOf(false) }
    val nameAvailable = rememberCategoryRenameClash(mobileSession, liveBudgetMonth, category, sheets) == null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        SheetActions(
            label = stringResource(Res.string.budget_save),
            onClick = {
                scope.launch { saveCategoryEdits(state, mobileSession, category, selectedGroup, sheets) }
            },
            enabled = !state.readOnlyMode && sheets.editName.isNotBlank() && nameAvailable,
            icon = Lucide.Check,
            secondary = SheetSecondary(stringResource(Res.string.budget_cancel), onCancel),
        )
        TandemActionButton(
            stringResource(Res.string.budget_hide),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.fillMaxWidth(),
            icon = Lucide.EyeOff,
            enabled = !state.readOnlyMode,
        ) { confirmingHide = true }
        TandemActionButton(
            stringResource(Res.string.budget_delete),
            TandemActionButtonTone.DESTRUCTIVE,
            modifier = Modifier.fillMaxWidth(),
            icon = Lucide.Trash2,
            enabled = !state.readOnlyMode,
        ) {
            sheets.showEditDialog = false
            sheets.deleteDestinationId = null
            mobileSession.feedback.clearBudgetActionMessage()
            sheets.showDeleteDialog = true
        }
    }
    HideConfirmationDialog(
        confirmingHide,
        category.name,
        group = false,
        hint = { transactionCountText(mobileSession, state.selectedBudgetId, UsageSubject.CATEGORY, category.id) },
        onDismissRequest = { confirmingHide = false },
    ) {
        confirmingHide = false
        scope.launch {
            val groupId = selectedGroup?.id ?: state.selectedCategoryGroupId
            val saved =
                mobileSession.budgetQueue.enqueueBudgetCategoryVisibilityChange(
                    budgetId = state.selectedBudgetId,
                    categoryId = category.id,
                    groupId = groupId,
                    hidden = true,
                    currentOrder = mobileSession.categoryOrderOf(state.selectedBudgetId, selectedGroup),
                    encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            if (saved) {
                sheets.showEditDialog = false
                onHidden()
            }
        }
    }
}

private suspend fun saveCategoryEdits(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    selectedGroup: LiveCategoryGroupSummary?,
    sheets: CategoryDetailSheetState,
) {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val groupId = sheets.editCategoryGroupId
    val moves = groupId != (selectedGroup?.id ?: state.selectedCategoryGroupId)
    val name = sheets.editName
    val icon = sheets.selectedIconChoice
    val keepIcon = { state.setCategoryIconChoice(category.id, icon, budgetId) }
    var moved = false
    val failure = {
        uiText(if (moved) Res.string.budget_category_moved_not_renamed else Res.string.session_change_save_failed)
    }
    val saved =
        mobileSession.finishing(budgetId, notice = failure) { budget ->
            moved = moves && mobileSession.budgetQueue.enqueueBudgetCategoryMoveToGroup(budget, category.id, groupId, password)
            val renamed =
                (!moves || moved) &&
                    (
                        name.trim() == category.name ||
                            mobileSession.budgetQueue.enqueueBudgetCategoryRename(budget, category.id, name, password)
                    )
            if (renamed) keepIcon()
            renamed
        }
    if ((saved || moved) && state.selectedBudgetId == budgetId) state.selectedCategoryGroupId = groupId
    if (saved) sheets.showEditDialog = false
}
