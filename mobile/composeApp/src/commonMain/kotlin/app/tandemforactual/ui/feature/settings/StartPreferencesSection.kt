@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.startPageChoices
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.ChoiceRow as DesignChoiceRow
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.settings_last_account_used
import app.tandemforactual.ui.generated.resources.settings_month_start_calendar
import app.tandemforactual.ui.generated.resources.settings_month_start_nd
import app.tandemforactual.ui.generated.resources.settings_month_start_rd
import app.tandemforactual.ui.generated.resources.settings_month_start_st
import app.tandemforactual.ui.generated.resources.settings_month_start_th
import app.tandemforactual.ui.generated.resources.settings_month_starts_on
import app.tandemforactual.ui.generated.resources.settings_new_transactions_go_to
import app.tandemforactual.ui.generated.resources.settings_open_on
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights_detail
import app.tandemforactual.ui.generated.resources.settings_start_and_new_transactions
import app.tandemforactual.ui.generated.resources.settings_start_on_weekday
import app.tandemforactual.ui.generated.resources.settings_start_on_weekday_detail
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

/** Open accounts a new transaction can start in, as (id, name). */
internal fun defaultAccountChoices(accounts: List<BudgetRecordEntity>): List<Pair<String, String>> =
    accounts.mapNotNull { record ->
        val open = !record.localDeleted && record.recordBody()?.booleanValue(CLOSED_FIELD) != true
        record.recordName()?.takeIf { open }?.let { record.recordId to it }
    }

/** Which tab the app opens on and which account new transactions start in. */
@Composable
internal fun StartPreferencesSection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val accounts = defaultAccountChoices(mobileSession.accountRecords)
    SectionCard(stringResource(Res.string.settings_start_and_new_transactions)) {
        ChoiceRow(
            stringResource(Res.string.settings_open_on),
            Lucide.House,
            startPageChoices.map { it.name to stringResource(it.title) },
            state.startPageName.ifBlank { startPageChoices.first().name },
        ) { state.startPageName = it }
        DividerLine()
        ChoiceRow(
            stringResource(Res.string.settings_new_transactions_go_to),
            ConceptIcons.account,
            listOf("" to stringResource(Res.string.settings_last_account_used)) + accounts,
            state.defaultTransactionAccountId.takeIf { id -> accounts.any { it.first == id } }.orEmpty(),
        ) { state.defaultTransactionAccountId = it }
    }
}

/** When reports and insights start each month, for budgets that run from payday to payday. */
@Composable
internal fun MonthStartSection(state: AppState) {
    SectionCard(stringResource(Res.string.settings_reports_and_insights), stringResource(Res.string.settings_reports_and_insights_detail)) {
        ChoiceRow(
            stringResource(Res.string.settings_month_starts_on),
            Lucide.CalendarDays,
            (1..MonthStart.MAX_DAY).map { it.toString() to monthStartLabel(it).resolve() },
            state.monthStartDay.toString(),
        ) { state.monthStartDay = it.toInt() }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.settings_start_on_weekday),
            stringResource(Res.string.settings_start_on_weekday_detail),
            state.monthStartPreviousWorkingDay,
            leadingIcon = Lucide.BriefcaseBusiness,
        ) { state.monthStartPreviousWorkingDay = it }
    }
}

internal fun monthStartLabel(day: Int): UiText {
    if (day == 1) return uiText(Res.string.settings_month_start_calendar)
    val ordinal =
        when {
            day in 11..13 -> Res.string.settings_month_start_th
            day % 10 == 1 -> Res.string.settings_month_start_st
            day % 10 == 2 -> Res.string.settings_month_start_nd
            day % 10 == 3 -> Res.string.settings_month_start_rd
            else -> Res.string.settings_month_start_th
        }
    return uiText(ordinal, day)
}

@Composable
internal fun ChoiceRow(
    title: String,
    icon: ImageVector,
    choices: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean = true,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ListRow(
        title,
        trailing = choices.firstOrNull { it.first == selected }?.second,
        leading = RowLeading.Icon(icon),
        options = ListRowOptions(muted = !enabled),
        onClick = if (enabled) ({ expanded = true }) else null,
    )
    TandemChoiceDialog(visible = expanded, onDismissRequest = { expanded = false }) {
        SheetCard(
            maxWidth = 420.dp,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = title,
                    titleSize = TandemTypography.cardTitle,
                    onClose = { expanded = false },
                    leadingIcon = icon,
                )
            },
        ) {
            choices.forEach { (key, label) ->
                DesignChoiceRow(
                    title = label,
                    selected = key == selected,
                    onClick = {
                        onSelect(key)
                        expanded = false
                    },
                )
            }
        }
    }
}
