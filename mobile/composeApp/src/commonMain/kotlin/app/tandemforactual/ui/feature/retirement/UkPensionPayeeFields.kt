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
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.inputs.ToggleFilterPills
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_no_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees_detail
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_hmrc
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_now
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees_detail
import org.jetbrains.compose.resources.stringResource

/** Payees of the money paid into the UK pension accounts, by id and name, plus any already chosen. */
@Composable
internal fun rememberUkPensionPayees(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
    drafts: AllowanceDrafts,
): Map<String, String> {
    var movements by remember(state.selectedBudgetId) { mutableStateOf<Map<String, List<AccountMovement>>>(emptyMap()) }
    val accountIds = profiles.flatMap { it.accountIds }.distinct()
    LaunchedEffect(state.selectedBudgetId, accountIds) {
        movements =
            mobileSession.insights.loadAccountMovements(
                state.selectedBudgetId,
                accountIds,
                state.encryptedPassword.takeIf { it.isNotBlank() },
            )
    }
    val found = UkPensionPayees.depositPayees(profiles, movements)
    val chosen = (drafts.reliefPayees.orEmpty() + drafts.transferPayees) - found.keys
    val named =
        mobileSession.payeeRecords
            .filter { it.recordId in chosen }
            .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
    return found + named
}

/** When the provider adds relief, which payees' deposits are relief-at-source credits, and which are pensions transferred in. */
@Composable
internal fun UkPensionPayeeFields(
    drafts: AllowanceDrafts,
    payees: Map<String, String>,
) {
    val palette = tandemPalette
    Text(stringResource(Res.string.retirement_limits_uk_relief_timing), color = palette.muted, fontSize = TandemTypography.label)
    FilterPills(
        listOf(
            false to stringResource(Res.string.retirement_limits_uk_relief_timing_hmrc),
            true to stringResource(Res.string.retirement_limits_uk_relief_timing_now),
        ),
        drafts.reliefStraightAway,
        { drafts.reliefStraightAway = it },
    )
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees), color = palette.muted, fontSize = TandemTypography.label)
    if (payees.isEmpty()) {
        Text(stringResource(Res.string.retirement_limits_uk_no_payees), color = palette.muted, fontSize = TandemTypography.label)
        return
    }
    val options = payees.toList()
    val relief = drafts.reliefPayees ?: UkPensionPayees.guessRelief(payees)
    ToggleFilterPills(options, relief) { id -> drafts.reliefPayees = if (id in relief) relief - id else relief + id }
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees), color = palette.muted, fontSize = TandemTypography.label)
    val transfers = drafts.transferPayees
    ToggleFilterPills(options, transfers) { id -> drafts.transferPayees = if (id in transfers) transfers - id else transfers + id }
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
}
