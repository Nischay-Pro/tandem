package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.TARGET_PAYEE_ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_another_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_change
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category_group_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_payee_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_merge_payee_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_account_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_payee_unnamed
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_to
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reopen_account
import org.jetbrains.compose.resources.stringResource

/** What a change calls its item when no name is known: its type, a deleted item, or a generic budget change. */
@Composable
internal fun unnamedItemName(mutation: QueuedBudgetReorder?): String =
    mutation?.let { budgetTypeItemText(it) }
        ?: mutation?.let { importedItemText(it) }
        ?: mutation?.let { deletedItemTarget(it.kind) }?.let { stringResource(it.deleted) }
        ?: stringResource(Res.string.sync_mutation_budget_change)

/** Kinds whose title already says what the item is, so one whose name is unknown leaves the name out. */
private val unnamedTitles =
    mapOf(
        BudgetReorderKind.DELETE_PAYEE to Res.string.sync_mutation_change_delete_payee_unnamed,
        BudgetReorderKind.DELETE_CATEGORY to Res.string.sync_mutation_change_delete_category_unnamed,
        BudgetReorderKind.DELETE_CATEGORY_GROUP to Res.string.sync_mutation_change_delete_category_group_unnamed,
        BudgetReorderKind.RENAME_PAYEE to Res.string.sync_mutation_change_rename_payee_unnamed,
        BudgetReorderKind.RENAME_ACCOUNT to Res.string.sync_mutation_change_rename_account_unnamed,
        BudgetReorderKind.CLOSE_ACCOUNT to Res.string.sync_mutation_summary_close_account,
        BudgetReorderKind.REOPEN_ACCOUNT to Res.string.sync_mutation_summary_reopen_account,
    )

private val renames = setOf(BudgetReorderKind.RENAME_PAYEE, BudgetReorderKind.RENAME_ACCOUNT)

@Composable
internal fun unnamedChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    mobileSession: TandemMobileSession,
): String? {
    val target = deletedItemTarget(mutation.kind) ?: return null
    if (itemName != stringResource(target.deleted)) return null
    if (mutation.kind in renames && (mutationPayload(mutation)?.stringValue(NAME_FIELD) ?: mutation.name) != null) return null
    return if (mutation.kind == BudgetReorderKind.MERGE_PAYEE) {
        stringResource(Res.string.sync_mutation_change_merge_payee_unnamed, mergeTargetName(mutation, mobileSession))
    } else {
        unnamedTitles[mutation.kind]?.let { stringResource(it) }
    }
}

@Composable
internal fun mergeTargetName(
    mutation: QueuedBudgetReorder,
    mobileSession: TandemMobileSession,
): String {
    val id = mutationPayload(mutation)?.stringValue(TARGET_PAYEE_ID_FIELD)
    val name = mobileSession.storedPayeeRecords.firstOrNull { it.recordId == id }?.recordName()
    return name?.let { maskedName(it) } ?: stringResource(Res.string.sync_mutation_another_payee)
}

/** The device may already show the new name, so a rename whose old name is unknown says only what it renames to. */
@Composable
internal fun renameTitle(
    oldName: String,
    newName: String,
): String =
    if (oldName == newName) {
        stringResource(Res.string.sync_mutation_change_rename_to, newName)
    } else {
        stringResource(Res.string.sync_mutation_change_rename, oldName, newName)
    }
