@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.deletePlanningWithUndo
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.currency_missing_rates
import app.tandemforactual.ui.generated.resources.debt_overview_add_terms
import app.tandemforactual.ui.generated.resources.debt_overview_credit_use
import app.tandemforactual.ui.generated.resources.debt_overview_estimate
import app.tandemforactual.ui.generated.resources.debt_overview_minimum_too_low
import app.tandemforactual.ui.generated.resources.debt_terms_summary_apr
import app.tandemforactual.ui.generated.resources.module_debt_overview
import app.tandemforactual.ui.generated.resources.planning_debt_saved
import app.tandemforactual.ui.generated.resources.planning_goal_deleted
import app.tandemforactual.ui.generated.resources.planning_goal_saved
import app.tandemforactual.ui.generated.resources.planning_sync_budget_password_detail
import app.tandemforactual.ui.generated.resources.planning_sync_busy_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_access_lost_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_full_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_missing_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_rejected_detail
import app.tandemforactual.ui.generated.resources.planning_sync_key_move_detail
import app.tandemforactual.ui.generated.resources.planning_sync_no_access_detail
import app.tandemforactual.ui.generated.resources.planning_sync_recovery_key_detail
import app.tandemforactual.ui.generated.resources.planning_sync_sign_in_expired_detail
import app.tandemforactual.ui.generated.resources.planning_sync_storage_full_detail
import app.tandemforactual.ui.generated.resources.planning_sync_synced_detail
import app.tandemforactual.ui.generated.resources.planning_sync_waiting_detail
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.sync_center_folder_access_lost
import app.tandemforactual.ui.generated.resources.sync_center_folder_full
import app.tandemforactual.ui.generated.resources.sync_center_folder_missing
import app.tandemforactual.ui.generated.resources.sync_center_folder_rejected
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Parses a percentage such as "19.99" into basis points exactly, without floating point. */
internal fun parseRateBasisPoints(value: String): Int? {
    val text = value.trim().removeSuffix("%").trim()
    if (!Regex("""^\d{1,3}(\.\d{1,2})?$""").matches(text)) return null
    val (whole, fraction) = (text.split('.') + "").let { it[0] to it[1].padEnd(2, '0') }
    return (whole.toInt() * BASIS_POINTS_PER_PERCENT + fraction.toInt()).takeIf { it <= MAX_RATE_BASIS_POINTS }
}

/** A typed percentage such as "5.25" in basis points (525), or null when it is empty or above 100. */
internal fun String?.toRateBasisPoints(): Int? = toHundredths()?.toInt()?.takeIf { it in 0..MAX_RATE_BASIS_POINTS }

internal fun formatRateBasisPoints(basisPoints: Int): String =
    "${basisPoints / BASIS_POINTS_PER_PERCENT}.${(basisPoints % BASIS_POINTS_PER_PERCENT).toString().padStart(2, '0')}%"

/** How much a goal has: its linked category's balance, else its linked account's balance, else unknown. */
internal fun SavingsGoal.saved(
    month: LiveBudgetMonthSummary?,
    accounts: List<LiveAccountSummary>,
): Long? =
    (
        categoryId?.let { id ->
            month
                ?.groups
                ?.flatMap { it.categories }
                ?.firstOrNull { it.id == id }
                ?.balanceMinor
        }
            ?: accountId?.let { id -> accounts.firstOrNull { it.id == id }?.balanceMinor }
    )?.coerceAtLeast(0)

@Composable
internal fun DebtOverviewCard(
    debts: List<LiveAccountSummary>,
    terms: List<DebtTerms>,
    settings: BudgetDisplaySettings?,
    privacy: Boolean,
    money: @Composable (Long) -> Unit,
    onEdit: (LiveAccountSummary) -> Unit,
) {
    SectionCard(stringResource(Res.string.module_debt_overview)) {
        debts.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val owed = -(account.balanceMinor ?: 0)
            val term = terms.firstOrNull { it.accountId == account.id }
            val apr = term?.aprBasisPoints
            val minimum = term?.minimumPaymentMinor
            val detail =
                when {
                    apr == null || minimum == null -> {
                        stringResource(Res.string.debt_overview_add_terms)
                    }

                    privacy -> {
                        stringResource(Res.string.debt_terms_summary_apr, formatRateBasisPoints(apr))
                    }

                    else -> {
                        val payoff = PlanningMath.payoff(owed, apr, minimum)
                        if (payoff != null) {
                            pluralStringResource(
                                Res.plurals.debt_overview_estimate,
                                payoff.months,
                                payoff.months,
                                formatCurrency(payoff.totalInterestMinor, settings),
                            )
                        } else {
                            stringResource(Res.string.debt_overview_minimum_too_low, formatRateBasisPoints(apr))
                        }
                    }
                }
            val credit =
                term
                    ?.creditLimitMinor
                    ?.takeUnless { privacy }
                    ?.let { creditUse(owed, it) }
                    ?.let { (available, used) ->
                        stringResource(Res.string.debt_overview_credit_use, formatCurrency(available, settings), used)
                    }
            ListRow(
                account.name,
                listOfNotNull(credit, detail).joinToString(" · "),
                leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name, account.kind)),
                trailingContent = { money(owed) },
                onClick = { onEdit(account) },
            )
        }
    }
}

/** Saves or deletes a savings goal with the same undo notice as a budget edit; undoing a delete saves the goal again. */
internal suspend fun TandemMobileSession.saveGoalWithUndo(
    budgetId: String,
    goal: SavingsGoal,
    delete: Boolean,
) {
    if (delete) {
        deletePlanningWithUndo(
            budgetId,
            uiText(Res.string.planning_goal_deleted, named(goal.name)),
            failure = uiText(Res.string.session_undo_change_failed),
            delete = {
                planning.deleteSavingsGoal(budgetId, goal.id)
                true
            },
            restore = { planning.saveSavingsGoal(budgetId, goal) },
        )
    } else {
        savePlanningWithUndo(budgetId, uiText(Res.string.planning_goal_saved, named(goal.name))) {
            planning.saveSavingsGoal(budgetId, goal)
            true
        }
    }
}

/** Saves a debt's terms with the same notice and undo as a savings goal. */
internal suspend fun TandemMobileSession.saveDebtTermsWithUndo(
    budgetId: String,
    terms: DebtTerms,
    accountName: String,
) {
    savePlanningWithUndo(budgetId, uiText(Res.string.planning_debt_saved, named(accountName))) {
        planning.saveDebtTerms(budgetId, terms)
        true
    }
}

/** Opens the planning sheets from Home and saves through the session. */
@Composable
internal fun rememberPlanningEditors(
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary?,
    screen: String,
): PlanningEditors {
    val scope = rememberCoroutineScope()
    val editors = remember { PlanningEditors().also { editors -> state.takePlanningEditors(screen)?.let(editors::restore) } }
    PlanningEditorsSnapshotEffect(state, mobileSession, editors, screen)
    val settings = mobileSession.budgetDisplaySettings
    val startedRead = rememberSaveable(editors.count) { mobileSession.planning.planningRead }
    val restore =
        SheetRestore(
            state.selectedBudgetId,
            editors.count,
            mobileSession.planning.planningRead,
            editors.changedElsewhere,
            startedRead,
            editors::reload,
            editors::reopen,
        )
    ClosedWhenSubmitted(state, mobileSession, "savings-goal") { editors.goalVisible = false }
    ClosedWhenSubmitted(state, mobileSession, "debt-terms") { editors.debtAccount = null }
    SavingsGoalSheet(
        editors.goal,
        editors.goalVisible,
        month,
        settings,
        restore,
        onSave = { goal ->
            scope.launch {
                state.submitting("savings-goal") {
                    mobileSession.saveGoalWithUndo(state.selectedBudgetId, goal, delete = false)
                    true
                }
            }
            editors.goalVisible = false
        },
        onDelete = { goal ->
            scope.launch { mobileSession.saveGoalWithUndo(state.selectedBudgetId, goal, delete = true) }
            editors.goalVisible = false
        },
        onDismiss = { editors.goalVisible = false },
    )
    DebtTermsSheet(
        editors.debtAccount,
        mobileSession.planning.debtTerms.firstOrNull { it.accountId == editors.debtAccount?.id },
        settings,
        month?.groups.orEmpty().flatMap { it.categories },
        restore,
        onSave = { terms ->
            val name = editors.debtAccount?.name.orEmpty()
            scope.launch {
                state.submitting("debt-terms") {
                    mobileSession.saveDebtTermsWithUndo(state.selectedBudgetId, terms, name)
                    true
                }
            }
            editors.debtAccount = null
        },
        onDismiss = { editors.debtAccount = null },
    )
    return editors
}

internal class PlanningEditors {
    var goal by mutableStateOf<SavingsGoal?>(null)
    var goalVisible by mutableStateOf(false)
    var debtAccount by mutableStateOf<LiveAccountSummary?>(null)
    var count by mutableIntStateOf(0)
    var changedElsewhere by mutableStateOf(false)

    /** True while a sheet the system restored hasn't yet been compared with its goal as it is now. */
    var restoredUnchecked = false

    fun editGoal(goal: SavingsGoal?) {
        this.goal = goal
        goalVisible = true
        count += 1
        changedElsewhere = false
    }

    fun editDebt(account: LiveAccountSummary) {
        debtAccount = account
        count += 1
        changedElsewhere = false
    }

    /** Starts the open sheet again from the record as it is now, without a notice. */
    fun reload() {
        count += 1
    }

    /** Opens the open sheet again from the record as it is now, dropping what was typed. */
    fun reopen() {
        count += 1
        changedElsewhere = true
    }
}

/** What the planning sync status means for the person, or null when planning sync is off. */
internal fun planningSyncDetail(status: PlanningSyncStatus): StringResource? =
    when (status) {
        PlanningSyncStatus.OFF -> null

        PlanningSyncStatus.SYNCED -> Res.string.planning_sync_synced_detail

        PlanningSyncStatus.WAITING -> Res.string.planning_sync_waiting_detail

        PlanningSyncStatus.SIGN_IN_EXPIRED -> Res.string.planning_sync_sign_in_expired_detail

        PlanningSyncStatus.NO_ACCESS -> Res.string.planning_sync_no_access_detail

        PlanningSyncStatus.BUSY -> Res.string.planning_sync_busy_detail

        PlanningSyncStatus.STORAGE_FULL -> Res.string.planning_sync_storage_full_detail

        PlanningSyncStatus.NEEDS_RECOVERY_KEY -> Res.string.planning_sync_recovery_key_detail

        PlanningSyncStatus.NEEDS_BUDGET_PASSWORD -> Res.string.planning_sync_budget_password_detail

        PlanningSyncStatus.NEEDS_KEY_MOVE -> Res.string.planning_sync_key_move_detail

        PlanningSyncStatus.FOLDER_FULL,
        PlanningSyncStatus.FOLDER_REJECTED,
        PlanningSyncStatus.FOLDER_ACCESS_LOST,
        PlanningSyncStatus.FOLDER_MISSING,
        -> planningFolderMessage(status).detail
    }

internal data class PlanningFolderMessage(
    val title: StringResource,
    val detail: StringResource,
)

internal fun planningFolderMessage(status: PlanningSyncStatus): PlanningFolderMessage =
    when (status) {
        PlanningSyncStatus.FOLDER_FULL -> {
            PlanningFolderMessage(
                title = Res.string.sync_center_folder_full,
                detail = Res.string.planning_sync_folder_full_detail,
            )
        }

        PlanningSyncStatus.FOLDER_REJECTED -> {
            PlanningFolderMessage(
                title = Res.string.sync_center_folder_rejected,
                detail = Res.string.planning_sync_folder_rejected_detail,
            )
        }

        PlanningSyncStatus.FOLDER_ACCESS_LOST -> {
            PlanningFolderMessage(
                title = Res.string.sync_center_folder_access_lost,
                detail = Res.string.planning_sync_folder_access_lost_detail,
            )
        }

        PlanningSyncStatus.FOLDER_MISSING -> {
            PlanningFolderMessage(
                title = Res.string.sync_center_folder_missing,
                detail = Res.string.planning_sync_folder_missing_detail,
            )
        }

        else -> {
            error("Not a folder planning sync status: $status")
        }
    }

/** Notes the accounts left out of a total because their currency has no exchange rate. */
@Composable
internal fun MissingRatesMessage(currencies: List<String>) {
    if (currencies.isNotEmpty()) {
        InlineMessage(stringResource(Res.string.currency_missing_rates, currencies.joinToString()), InlineMessageKind.WARNING)
    }
}

internal const val MAX_RATE_BASIS_POINTS = PERCENT * BASIS_POINTS_PER_PERCENT
