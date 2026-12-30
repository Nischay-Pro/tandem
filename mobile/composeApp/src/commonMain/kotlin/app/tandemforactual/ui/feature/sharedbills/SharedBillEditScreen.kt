@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HALF_YEAR_MONTHS
import app.tandemforactual.ui.core.MAX_PERSON_NAME_LENGTH
import app.tandemforactual.ui.core.MAX_SHORT_NUMBER_DIGITS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.QUARTER_MONTHS
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.UnsavedChangesGuard
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.newRowId
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_add_person
import app.tandemforactual.ui.generated.resources.shared_bills_bill
import app.tandemforactual.ui.generated.resources.shared_bills_bill_detail
import app.tandemforactual.ui.generated.resources.shared_bills_bill_name_placeholder
import app.tandemforactual.ui.generated.resources.shared_bills_cancel
import app.tandemforactual.ui.generated.resources.shared_bills_delete
import app.tandemforactual.ui.generated.resources.shared_bills_delete_bill
import app.tandemforactual.ui.generated.resources.shared_bills_delete_message
import app.tandemforactual.ui.generated.resources.shared_bills_delete_title
import app.tandemforactual.ui.generated.resources.shared_bills_due_day
import app.tandemforactual.ui.generated.resources.shared_bills_due_day_placeholder
import app.tandemforactual.ui.generated.resources.shared_bills_every_2_months
import app.tandemforactual.ui.generated.resources.shared_bills_every_3_months
import app.tandemforactual.ui.generated.resources.shared_bills_every_month
import app.tandemforactual.ui.generated.resources.shared_bills_how_often
import app.tandemforactual.ui.generated.resources.shared_bills_member_name_placeholder
import app.tandemforactual.ui.generated.resources.shared_bills_monthly_share
import app.tandemforactual.ui.generated.resources.shared_bills_name
import app.tandemforactual.ui.generated.resources.shared_bills_payment_text
import app.tandemforactual.ui.generated.resources.shared_bills_payment_text_placeholder
import app.tandemforactual.ui.generated.resources.shared_bills_people_count
import app.tandemforactual.ui.generated.resources.shared_bills_person
import app.tandemforactual.ui.generated.resources.shared_bills_person_detail
import app.tandemforactual.ui.generated.resources.shared_bills_remove
import app.tandemforactual.ui.generated.resources.shared_bills_twice_a_year
import app.tandemforactual.ui.generated.resources.shared_bills_yearly
import app.tandemforactual.ui.generated.resources.templates_save
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserPlus
import kotlin.random.Random
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private class MemberDraft(
    name: String = "",
    share: String = "",
    match: String = "",
    val tag: String = "",
    private val ruleFor: String? = null,
    everyMonths: Int = 1,
) {
    val id = newRowId()
    val ruleCreated: Boolean get() = ruleFor != null && ruleFor == match.trim()

    var name by mutableStateOf(name)
    var share by mutableStateOf(share)
    var match by mutableStateOf(match)
    var everyMonths by mutableStateOf(everyMonths)
}

/** Creates or edits a shared bill and the people who pay into it. */
@Composable
internal fun SharedBillEditScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val existing = mobileSession.planning.sharedBills.firstOrNull { it.id == state.selectedSharedBillId }
    val settings = state.budgetDisplaySettings
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var dueDay by rememberSaveable(existing?.id) { mutableStateOf(existing?.dueDay?.toString().orEmpty()) }
    val members = remember(existing?.id) { memberDrafts(existing, settings) }
    val baseline =
        remember(existing?.id) {
            billEdits(existing?.name.orEmpty(), existing?.dueDay?.toString().orEmpty(), memberDrafts(existing, settings))
        }
    UnsavedChangesGuard(state, AppRoute.SHARED_BILL_EDIT, billEdits(name, dueDay, members) != baseline)
    val scope = rememberCoroutineScope()
    val budgetId = state.selectedBudgetId
    var confirmingDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && members.any { it.name.isNotBlank() } && (dueDay.isBlank() || dueDay.toIntOrNull() in 1..28)
    NumberKeypadPage(settings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            BillDetailsCard(name, dueDay, { name = it.take(MAX_BILL_NAME_LENGTH) }, { dueDay = it })
            MemberEditors(members, settings)
            TandemActionButton(
                stringResource(Res.string.templates_save),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = valid && !state.readOnlyMode,
                loading = saving,
            ) {
                if (saving || !keypad.commit()) return@TandemActionButton
                saving = true
                val bill = buildSharedBill(existing, name, dueDay, members, settings, mobileSession.planning.sharedBills)
                scope.launch {
                    try {
                        if (mobileSession.finishing(budgetId) { mobileSession.planning.saveSharedBill(it, bill) }) {
                            state.selectedSharedBillId = bill.id
                            state.unsavedChangesRoute = null
                            navigation.back()
                        }
                    } finally {
                        saving = false
                    }
                }
            }
            if (existing != null) DeleteBillButton(enabled = !state.readOnlyMode) { confirmingDelete = true }
        }
    }
    if (existing != null && confirmingDelete) {
        DeleteSharedBillDialog(existing, onDismiss = { confirmingDelete = false }) {
            confirmingDelete = false
            scope.launch {
                if (mobileSession.finishing(budgetId) { mobileSession.planning.deleteSharedBill(it, existing.id) }) {
                    state.unsavedChangesRoute = null
                    navigation.backToList()
                }
            }
        }
    }
}

@Composable
private fun MemberEditors(
    members: SnapshotStateList<MemberDraft>,
    settings: BudgetDisplaySettings?,
) {
    val keypad = currentNumberKeypad()
    members.forEachIndexed { index, member ->
        key(member.id) {
            MemberEditor(index, member, settings, removable = members.size > 1) {
                keypad.close()
                members.remove(member)
            }
        }
    }
    TandemActionButton(
        stringResource(Res.string.shared_bills_add_person),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = Lucide.UserPlus,
    ) {
        members.add(MemberDraft())
    }
}

@Composable
private fun DeleteBillButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.shared_bills_delete_bill),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        icon = Lucide.Trash2,
        onClick = onClick,
    )
}

@Composable
internal fun DeleteSharedBillDialog(
    bill: SharedBill,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.shared_bills_delete_title, maskedName(bill.name)),
        message = stringResource(Res.string.shared_bills_delete_message),
        confirmLabel = stringResource(Res.string.shared_bills_delete),
        dismissLabel = stringResource(Res.string.shared_bills_cancel),
        content = {
            if (LocalMaskNames.current) {
                BodyText(pluralStringResource(Res.plurals.shared_bills_people_count, bill.members.size, bill.members.size))
            }
        },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun MemberEditor(
    index: Int,
    member: MemberDraft,
    settings: BudgetDisplaySettings?,
    removable: Boolean,
    onRemove: () -> Unit,
) {
    SectionCard(stringResource(Res.string.shared_bills_person, index + 1), stringResource(Res.string.shared_bills_person_detail)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            TextFieldCard(
                stringResource(Res.string.shared_bills_name),
                member.name,
                { member.name = it.take(MAX_PERSON_NAME_LENGTH) },
                TextFieldOptions(placeholder = stringResource(Res.string.shared_bills_member_name_placeholder)),
            )
            AmountTextField(
                settings,
                "share.${member.id}",
                stringResource(Res.string.shared_bills_monthly_share),
                member.share,
                { member.share = it },
            )
            TextFieldCard(
                stringResource(Res.string.shared_bills_payment_text),
                member.match,
                { member.match = it.take(MAX_PAYMENT_TEXT_LENGTH) },
                TextFieldOptions(placeholder = stringResource(Res.string.shared_bills_payment_text_placeholder)),
            )
            Text(stringResource(Res.string.shared_bills_how_often), color = tandemPalette.muted, fontSize = TandemTypography.label)
            WrappingFilterPills(
                listOf(
                    1 to stringResource(Res.string.shared_bills_every_month),
                    2 to stringResource(Res.string.shared_bills_every_2_months),
                    QUARTER_MONTHS to stringResource(Res.string.shared_bills_every_3_months),
                    HALF_YEAR_MONTHS to stringResource(Res.string.shared_bills_twice_a_year),
                    MONTHS_PER_YEAR to stringResource(Res.string.shared_bills_yearly),
                ),
                member.everyMonths,
                { member.everyMonths = it },
            )
            if (removable) {
                TandemActionButton(
                    stringResource(Res.string.shared_bills_remove),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    icon = Lucide.Trash2,
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
private fun BillDetailsCard(
    name: String,
    dueDay: String,
    onName: (String) -> Unit,
    onDueDay: (String) -> Unit,
) {
    SectionCard(stringResource(Res.string.shared_bills_bill), stringResource(Res.string.shared_bills_bill_detail)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            TextFieldCard(
                stringResource(Res.string.shared_bills_name),
                name,
                onName,
                TextFieldOptions(placeholder = stringResource(Res.string.shared_bills_bill_name_placeholder)),
            )
            FormNumberField(
                "bill.dueDay",
                stringResource(Res.string.shared_bills_due_day),
                wholeSpec(MAX_SHORT_NUMBER_DIGITS),
                dueDay.ifEmpty { null },
                { onDueDay(it.orEmpty()) },
                placeholder = stringResource(Res.string.shared_bills_due_day_placeholder),
            )
        }
    }
}

private fun memberDrafts(
    existing: SharedBill?,
    settings: BudgetDisplaySettings?,
) = mutableStateListOf<MemberDraft>().apply {
    existing?.members?.forEach {
        add(
            MemberDraft(
                it.name,
                formatAmount(it.shareMinor, settings),
                it.matchText,
                it.tag,
                it.matchText.takeIf { _ ->
                    it.ruleCreated
                },
                it.everyMonths,
            ),
        )
    }
    if (isEmpty()) add(MemberDraft())
}

private fun billEdits(
    name: String,
    dueDay: String,
    members: List<MemberDraft>,
) = listOf(name, dueDay) + members.flatMap { listOf(it.name, it.share, it.match, it.everyMonths.toString()) }

private fun buildSharedBill(
    existing: SharedBill?,
    name: String,
    dueDay: String,
    members: List<MemberDraft>,
    settings: BudgetDisplaySettings?,
    saved: List<SharedBill>,
): SharedBill {
    val currentMonth = platformTodayIsoDate().take(7)
    val bill =
        SharedBill(
            id = existing?.id ?: "shared-${Random.nextLong().toULong().toString(36)}",
            name = name.trim(),
            tag = existing?.tag.orEmpty(),
            members =
                members.filter { it.name.isNotBlank() }.map { draft ->
                    SharedBillMember(
                        name = draft.name.trim(),
                        tag = draft.tag,
                        shareMinor = parseAmountMinorUnits(draft.share, settings)?.coerceAtLeast(0) ?: 0,
                        matchText = draft.match.trim(),
                        ruleCreated = draft.ruleCreated,
                        everyMonths = draft.everyMonths,
                    )
                },
            dueDay = dueDay.toIntOrNull(),
            startMonth = existing?.startMonth ?: currentMonth,
        )
    return SharedBills.withEdits(existing, SharedBills.withTags(bill, saved), currentMonth)
}

private const val MAX_BILL_NAME_LENGTH = 40

private const val MAX_PAYMENT_TEXT_LENGTH = 60
