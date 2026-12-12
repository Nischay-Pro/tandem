@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SuperYear
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.nonconcessional.BringForward
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_au_balance_entered
import app.tandemforactual.ui.generated.resources.retirement_au_balance_missing
import app.tandemforactual.ui.generated.resources.retirement_au_bring_forward_none
import app.tandemforactual.ui.generated.resources.retirement_au_bring_forward_years
import app.tandemforactual.ui.generated.resources.retirement_au_carry_add
import app.tandemforactual.ui.generated.resources.retirement_au_carry_balance_too_high
import app.tandemforactual.ui.generated.resources.retirement_au_carry_own
import app.tandemforactual.ui.generated.resources.retirement_au_deduction_add
import app.tandemforactual.ui.generated.resources.retirement_au_deduction_own
import app.tandemforactual.ui.generated.resources.retirement_au_guarantee
import app.tandemforactual.ui.generated.resources.retirement_au_history_failed
import app.tandemforactual.ui.generated.resources.retirement_au_nil_cap
import app.tandemforactual.ui.generated.resources.retirement_au_preservation
import org.jetbrains.compose.resources.stringResource

/**
 * What an Australian super card shares with the other one: the year's figures once the accounts' history is in ([year] is
 * null until [load] is loaded), and whether a deduction claim for the year can still be entered.
 */
internal data class SuperCard(
    val year: SuperYear?,
    val load: HistoryLoad,
    val claimable: Boolean,
)

/**
 * The concessional card's notes: the Super Guarantee rate, unused cap carried forward while the balance allows it, a
 * deduction claim, the total super balance, and the preservation age. Nothing about the year's figures while they load.
 */
@Composable
internal fun SuperNotes(
    profile: RetirementProfile,
    year: Int,
    label: String,
    room: PlanYearRoom,
    card: SuperCard?,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    val rate = AuSuper.guaranteeRate(year)
    val percent = if (rate % 100 == 0) "${rate / 100}%" else "${rate / 100}.${rate % 100 / 10}%"
    PlanNote(stringResource(Res.string.retirement_au_guarantee, percent, label))
    val figures = card?.year
    val balance = figures?.balance
    when {
        card?.load == HistoryLoad.FAILED -> {
            PlanNote(stringResource(Res.string.retirement_au_history_failed))
        }

        figures == null -> {
            Unit
        }

        balance != null && !AuSuper.canCarryForward(balance.minor) -> {
            val limit = planMoney(AuSuper.CARRY_FORWARD_BALANCE_LIMIT, AuSuper.currency)
            PlanNote(stringResource(Res.string.retirement_au_carry_balance_too_high, year, money(balance.minor), limit))
        }

        room.carriesForward -> {
            PlanNote(stringResource(Res.string.retirement_au_carry_own))
        }

        else -> {
            PlanNoteLink(stringResource(Res.string.retirement_au_carry_add), onOpenLimits)
        }
    }
    YearFigureNotes(year, card, money, onOpenLimits)
    profile.birthYear?.let { PlanNote(stringResource(Res.string.retirement_au_preservation, AuSuper.preservationAge(it))) }
}

/** The non-concessional card's notes: how much can be brought forward or a nil cap, a deduction claim, and the balance. */
@Composable
internal fun SuperNonConcessionalNotes(
    year: Int,
    card: SuperCard?,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    if (card?.load == HistoryLoad.FAILED) PlanNote(stringResource(Res.string.retirement_au_history_failed))
    val balance = card?.year?.balance
    if (balance != null) {
        val amount = money(balance.minor)
        val note =
            when (val band = AuSuperNonConcessional.bringForward(year, balance.minor)) {
                BringForward.NIL_CAP -> {
                    val cap = planMoney(AuSuperNonConcessional.transferBalanceCap(year), AuSuperNonConcessional.currency)
                    stringResource(Res.string.retirement_au_nil_cap, amount, year, cap)
                }

                BringForward.NONE -> {
                    stringResource(Res.string.retirement_au_bring_forward_none, amount, year)
                }

                else -> {
                    val cap = money(AuSuperNonConcessional.bringForwardCap(year, balance.minor))
                    stringResource(Res.string.retirement_au_bring_forward_years, amount, year, cap, band.years)
                }
            }
        PlanNote(note)
    }
    YearFigureNotes(year, card, money, onOpenLimits)
}

/**
 * The deduction claimed, or a link to enter one when there are personal contributions and the year can still take a claim,
 * and where the total super balance came from. Nothing until the year's figures are in.
 */
@Composable
private fun YearFigureNotes(
    year: Int,
    card: SuperCard?,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    val shared = card ?: return
    val figures = shared.year ?: return
    val label = planYearLabel(AuSuper, year).resolve()
    if (figures.claimMinor != null) {
        PlanNote(stringResource(Res.string.retirement_au_deduction_own, money(figures.claimedMinor), label))
    } else if (figures.personalMinor > 0 && shared.claimable) {
        PlanNoteLink(stringResource(Res.string.retirement_au_deduction_add, label), onOpenLimits)
    }
    val balance = figures.balance
    when {
        balance == null -> PlanNoteLink(stringResource(Res.string.retirement_au_balance_missing, year), onOpenLimits)
        balance.entered -> PlanNote(stringResource(Res.string.retirement_au_balance_entered, year))
        else -> Unit
    }
}
