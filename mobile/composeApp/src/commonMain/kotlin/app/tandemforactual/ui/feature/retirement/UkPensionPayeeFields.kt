@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.naturalCompare
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.inputs.ToggleFilterPills
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_loading_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_no_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees_detail
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_hmrc
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_now
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees_detail
import org.jetbrains.compose.resources.stringResource

/** The payees to pick from, sorted by name, and Tandem's guess at the relief payees from the deposits alone. */
internal class UkPayeeOptions(
    val names: Map<String, String>,
    val guess: Set<String>,
)

/** What's picked for the budget's one UK relief setting, starting from [saved]; [relief] is null while Tandem's guess stands. */
internal class UkReliefDraft(
    saved: UkPensionPayees?,
) {
    var relief by mutableStateOf(saved?.relief)
    var transfers by mutableStateOf(saved?.transfers.orEmpty())
    var straightAway by mutableStateOf(saved?.reliefStraightAway == true)
    var guess: Set<String> = emptySet()

    /** The setting to save, or null to leave a never-saved setting unsaved so the guess keeps applying. */
    fun settings(): UkPensionPayees? =
        UkPensionPayees(relief ?: guess, transfers, straightAway).takeIf { relief != null || transfers.isNotEmpty() || straightAway }
}

/** Payees of the money paid into the UK pension accounts plus any already chosen; null while the payments load. */
@Composable
internal fun rememberUkPensionPayees(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
    draft: UkReliefDraft,
): UkPayeeOptions? {
    var movements by remember(state.selectedBudgetId) { mutableStateOf<Map<String, List<AccountMovement>>?>(null) }
    val accountIds = profiles.flatMap { it.accountIds }.distinct()
    LaunchedEffect(state.selectedBudgetId, accountIds) {
        movements =
            mobileSession.insights.loadAccountMovements(
                state.selectedBudgetId,
                accountIds,
                state.encryptedPassword.takeIf { it.isNotBlank() },
            )
    }
    val found = UkPensionPayees.depositPayees(profiles, movements ?: return null)
    val chosen = (draft.relief.orEmpty() + draft.transfers) - found.keys
    val named =
        mobileSession.payeeRecords
            .filter { it.recordId in chosen }
            .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
    val names = (found.toList() + named).sortedWith { a, b -> naturalCompare(a.second, b.second) }.toMap()
    return UkPayeeOptions(names, UkPensionPayees.guessRelief(found))
}

/** When the provider adds relief, which payees' deposits are relief-at-source credits, and which are pensions transferred in. */
@Composable
internal fun UkPensionPayeeFields(
    draft: UkReliefDraft,
    payees: UkPayeeOptions?,
) {
    val palette = tandemPalette
    if (payees == null) {
        Text(stringResource(Res.string.retirement_limits_uk_loading_payees), color = palette.muted, fontSize = TandemTypography.label)
        return
    }
    draft.guess = payees.guess
    val relief = draft.relief ?: payees.guess
    Text(stringResource(Res.string.retirement_limits_uk_relief_timing), color = palette.muted, fontSize = TandemTypography.label)
    FilterPills(
        listOf(
            false to stringResource(Res.string.retirement_limits_uk_relief_timing_hmrc),
            true to stringResource(Res.string.retirement_limits_uk_relief_timing_now),
        ),
        draft.straightAway,
        { draft.straightAway = it },
    )
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees), color = palette.muted, fontSize = TandemTypography.label)
    if (payees.names.isEmpty()) {
        Text(stringResource(Res.string.retirement_limits_uk_no_payees), color = palette.muted, fontSize = TandemTypography.label)
        return
    }
    val options = payees.names.toList()
    ToggleFilterPills(options, relief) { id -> draft.relief = if (id in relief) relief - id else relief + id }
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees), color = palette.muted, fontSize = TandemTypography.label)
    val transfers = draft.transfers
    ToggleFilterPills(options, transfers) { id -> draft.transfers = if (id in transfers) transfers - id else transfers + id }
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
}
