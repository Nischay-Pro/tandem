@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.household

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import app.tandemforactual.api.client.BudgetPerson
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.HouseholdMonth
import app.tandemforactual.data.planning.HouseholdSpending
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.ui.CountingNotes
import app.tandemforactual.ui.design.feedback.CardErrorState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_month_detail
import app.tandemforactual.ui.generated.resources.household_month_edit
import app.tandemforactual.ui.generated.resources.household_month_joint
import app.tandemforactual.ui.generated.resources.household_month_joint_shared
import app.tandemforactual.ui.generated.resources.household_month_set_up
import app.tandemforactual.ui.generated.resources.household_month_set_up_detail
import app.tandemforactual.ui.generated.resources.household_month_shared_paid
import app.tandemforactual.ui.generated.resources.household_month_title
import app.tandemforactual.ui.generated.resources.household_people_detail
import app.tandemforactual.ui.generated.resources.household_people_title
import app.tandemforactual.ui.generated.resources.household_person_member
import app.tandemforactual.ui.generated.resources.household_person_owner
import app.tandemforactual.ui.generated.resources.household_settle_even
import app.tandemforactual.ui.generated.resources.household_settle_even_detail
import app.tandemforactual.ui.generated.resources.household_settle_owes
import app.tandemforactual.ui.generated.resources.household_settle_owes_detail
import app.tandemforactual.ui.generated.resources.household_unnamed_person
import app.tandemforactual.ui.generated.resources.loading_content_failed
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.User
import com.composables.icons.lucide.UserPlus
import org.jetbrains.compose.resources.stringResource

/** The people Actual lets open this budget, from its user directory. Hidden when the server keeps none. */
@Composable
internal fun PeopleWithAccessSection(people: List<BudgetPerson>) {
    if (people.isEmpty()) return
    SectionCard(stringResource(Res.string.household_people_title), stringResource(Res.string.household_people_detail)) {
        people.forEachIndexed { index, person ->
            if (index > 0) DividerLine()
            ListRow(
                person.name,
                stringResource(if (person.owner) Res.string.household_person_owner else Res.string.household_person_member),
                leading = RowLeading.Icon(Lucide.User),
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}

/** This month's spending by whose account paid it, and who owes whom to even out shared costs. */
@Composable
internal fun HouseholdSpendingSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    onSetUp: () -> Unit,
) {
    val household = mobileSession.planning.household?.takeIf { it.people.size >= 2 }
    SectionCard(stringResource(Res.string.household_month_title), stringResource(Res.string.household_month_detail)) {
        if (household == null) {
            ListRow(
                stringResource(Res.string.household_month_set_up),
                stringResource(Res.string.household_month_set_up_detail),
                leading = RowLeading.Icon(Lucide.UserPlus),
                onClick = onSetUp,
            )
            return@SectionCard
        }
        val counting = rememberAppCounting(state, mobileSession)
        val today = rememberTodayIsoDate()
        val (month, retry) =
            produceLoadState(counting, household, today) {
                HouseholdSpending.month(household, it.rows(it.window(it.monthStart.monthOf(today), today)))
            }
        LoadingContent(
            month.value,
            loading = { SkeletonRows(count = (household.people.size + 2).coerceIn(2, MAX_SKELETON_ROWS)) },
            error = { CardErrorState(stringResource(Res.string.loading_content_failed), retry) },
        ) { loaded ->
            Column {
                HouseholdMonthRows(state, household, loaded)
                if (loaded.uncategorized.count > 0 || loaded.unconverted.isNotEmpty()) {
                    SectionCardBody { CountingNotes(state, loaded.uncategorized, loaded.unconverted) }
                }
            }
        }
        DividerLine()
        ListRow(stringResource(Res.string.household_month_edit), leading = RowLeading.Icon(Lucide.Pencil), onClick = onSetUp)
    }
}

@Composable
private fun HouseholdMonthRows(
    state: AppState,
    household: Household,
    month: HouseholdMonth,
) {
    val names = householdNames(household)
    household.people.forEach { person ->
        val shared = month.sharedPaidBy[person.id] ?: 0
        ListRow(
            names.getValue(person.id),
            shared.takeIf { it != 0L }?.let { stringResource(Res.string.household_month_shared_paid, state.maskedCurrency(it)) },
            trailing = state.maskedCurrency(month.spentBy[person.id] ?: 0),
            leading = RowLeading.Icon(Lucide.User),
            options = ListRowOptions(showChevron = false),
        )
        DividerLine()
    }
    ListRow(
        stringResource(Res.string.household_month_joint),
        month.sharedFromJointMinor.takeIf { it != 0L }?.let {
            stringResource(Res.string.household_month_joint_shared, state.maskedCurrency(it))
        },
        trailing = state.maskedCurrency(month.spentBy[null] ?: 0),
        leading = RowLeading.Icon(Lucide.Landmark),
        options = ListRowOptions(showChevron = false),
    )
    DividerLine()
    if (month.settlements.isEmpty()) {
        ListRow(
            stringResource(Res.string.household_settle_even),
            stringResource(Res.string.household_settle_even_detail),
            leading = RowLeading.Icon(Lucide.Check),
            options = ListRowOptions(showChevron = false),
        )
    }
    month.settlements.forEachIndexed { index, settlement ->
        if (index > 0) DividerLine()
        ListRow(
            stringResource(
                Res.string.household_settle_owes,
                names.getValue(settlement.fromPersonId),
                names.getValue(settlement.toPersonId),
            ),
            stringResource(Res.string.household_settle_owes_detail),
            trailing = state.maskedCurrency(settlement.amountMinor),
            leading = RowLeading.Icon(Lucide.Scale),
            options = ListRowOptions(showChevron = false),
        )
    }
}

/** Each person's name by id, with a numbered stand-in for anyone left unnamed. */
@Composable
private fun householdNames(household: Household): Map<String, String> =
    household.people
        .mapIndexed { index, person ->
            person.id to person.name.ifBlank { stringResource(Res.string.household_unnamed_person, index + 1) }
        }.toMap()

private const val MAX_SKELETON_ROWS = 5
