@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SuperBalance
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.nonconcessional.BringForward
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_au_balance_entered
import app.tandemforactual.ui.generated.resources.retirement_au_balance_missing
import app.tandemforactual.ui.generated.resources.retirement_au_bring_forward_none
import app.tandemforactual.ui.generated.resources.retirement_au_bring_forward_years
import app.tandemforactual.ui.generated.resources.retirement_au_carry_add
import app.tandemforactual.ui.generated.resources.retirement_au_carry_balance_too_high
import app.tandemforactual.ui.generated.resources.retirement_au_carry_own
import app.tandemforactual.ui.generated.resources.retirement_au_guarantee
import app.tandemforactual.ui.generated.resources.retirement_au_nil_cap
import app.tandemforactual.ui.generated.resources.retirement_au_preservation
import org.jetbrains.compose.resources.stringResource

/**
 * The concessional card's notes: the Super Guarantee rate, unused cap carried forward while [balance] allows it, the
 * total super balance, and the preservation age.
 */
@Composable
internal fun SuperNotes(
    profile: RetirementProfile,
    year: Int,
    label: String,
    carried: Boolean,
    balance: SuperBalance?,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
    val rate = AuSuper.guaranteeRate(year)
    val percent = if (rate % 100 == 0) "${rate / 100}%" else "${rate / 100}.${rate % 100 / 10}%"
    PlanNote(stringResource(Res.string.retirement_au_guarantee, percent, label))
    when {
        balance != null && !AuSuper.canCarryForward(balance.minor) -> {
            val limit = planMoney(AuSuper.CARRY_FORWARD_BALANCE_LIMIT, AuSuper.currency)
            PlanNote(stringResource(Res.string.retirement_au_carry_balance_too_high, year, money(balance.minor), limit))
        }

        carried -> {
            PlanNote(stringResource(Res.string.retirement_au_carry_own))
        }

        else -> {
            PlanNoteLink(stringResource(Res.string.retirement_au_carry_add), onOpenLimits)
        }
    }
    BalanceSource(year, balance, onOpenLimits)
    profile.birthYear?.let { PlanNote(stringResource(Res.string.retirement_au_preservation, AuSuper.preservationAge(it))) }
}

/** The non-concessional card's notes: how much can be brought forward, or a nil cap, from [balance]. */
@Composable
internal fun SuperNonConcessionalNotes(
    year: Int,
    balance: SuperBalance?,
    money: (Long) -> String,
    onOpenLimits: () -> Unit,
) {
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
    BalanceSource(year, balance, onOpenLimits)
}

/** Where the total super balance came from: entered by hand, or missing from the linked accounts. */
@Composable
private fun BalanceSource(
    year: Int,
    balance: SuperBalance?,
    onOpenLimits: () -> Unit,
) {
    when {
        balance == null -> PlanNoteLink(stringResource(Res.string.retirement_au_balance_missing, year), onOpenLimits)
        balance.entered -> PlanNote(stringResource(Res.string.retirement_au_balance_entered, year))
        else -> Unit
    }
}
