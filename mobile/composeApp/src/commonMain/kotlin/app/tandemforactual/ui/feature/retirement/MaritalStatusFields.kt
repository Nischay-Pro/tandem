@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.LimitReason
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.ui.core.MAX_PERCENT_DIGITS
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_note_au_spouse
import app.tandemforactual.ui.generated.resources.retirement_note_ira_separate
import app.tandemforactual.ui.generated.resources.retirement_note_riester_spouse
import app.tandemforactual.ui.generated.resources.retirement_note_spousal_ira
import app.tandemforactual.ui.generated.resources.retirement_note_spousal_rrsp
import app.tandemforactual.ui.generated.resources.retirement_reason_doubled
import app.tandemforactual.ui.generated.resources.retirement_reason_halved
import app.tandemforactual.ui.generated.resources.retirement_reason_shared
import app.tandemforactual.ui.generated.resources.retirement_setup_filing_status
import app.tandemforactual.ui.generated.resources.retirement_setup_hsa_share
import app.tandemforactual.ui.generated.resources.retirement_setup_hsa_share_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_marital_detail
import app.tandemforactual.ui.generated.resources.retirement_setup_marital_status
import app.tandemforactual.ui.generated.resources.retirement_status_married
import app.tandemforactual.ui.generated.resources.retirement_status_married_separately
import app.tandemforactual.ui.generated.resources.retirement_status_single
import app.tandemforactual.ui.generated.resources.retirement_status_us_joint
import app.tandemforactual.ui.generated.resources.retirement_status_us_separate
import app.tandemforactual.ui.generated.resources.retirement_status_us_single
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Asks whether the person is single or married, as a US tax filing status when they save in the US, and how a shared HSA
 * family limit is split with a spouse when [showHsaShare].
 */
@Composable
internal fun MaritalStatusFields(
    status: MaritalStatus?,
    onStatusChange: (MaritalStatus?) -> Unit,
    filingStatus: Boolean,
    showHsaShare: Boolean,
    hsaShare: String,
    onHsaShareChange: (String) -> Unit,
) {
    val palette = tandemPalette
    Text(
        stringResource(if (filingStatus) Res.string.retirement_setup_filing_status else Res.string.retirement_setup_marital_status),
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
    PillGrid(
        maritalOptions(filingStatus).map { (value, label) -> value to stringResource(label) },
        status,
        onStatusChange,
        columns = 1,
    )
    InlineMessage(stringResource(Res.string.retirement_setup_marital_detail), InlineMessageKind.INFO)
    if (!showHsaShare) return
    TextFieldCard(
        stringResource(Res.string.retirement_setup_hsa_share),
        hsaShare,
        { onHsaShareChange(it.filter(Char::isDigit).take(MAX_PERCENT_DIGITS)) },
        TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)),
    )
    Text(stringResource(Res.string.retirement_setup_hsa_share_detail), color = palette.muted, fontSize = TandemTypography.caption)
}

/** The choices offered: US filing statuses, where head of household counts as single, or single, married and married assessed separately. */
internal fun maritalOptions(filingStatus: Boolean): List<Pair<MaritalStatus, StringResource>> =
    if (filingStatus) {
        listOf(
            MaritalStatus.SINGLE to Res.string.retirement_status_us_single,
            MaritalStatus.MARRIED to Res.string.retirement_status_us_joint,
            MaritalStatus.MARRIED_SEPARATELY to Res.string.retirement_status_us_separate,
        )
    } else {
        listOf(
            MaritalStatus.SINGLE to Res.string.retirement_status_single,
            MaritalStatus.MARRIED to Res.string.retirement_status_married,
            MaritalStatus.MARRIED_SEPARATELY to Res.string.retirement_status_married_separately,
        )
    }

/** A typed share of the family limit, in percent and at most all of it, or null when blank. */
internal fun parsedShare(text: String): Int? = text.toIntOrNull()?.coerceAtMost(PERCENT)

/** Why the limit shown differs from one person's published limit, such as "Halved: married filing separately". */
@Composable
internal fun limitReasonText(
    change: LimitChange,
    sharePercent: Int,
): String =
    when (change.reason) {
        LimitReason.HALVED_MARRIED_SEPARATELY -> stringResource(Res.string.retirement_reason_halved)
        LimitReason.SHARED_WITH_SPOUSE -> stringResource(Res.string.retirement_reason_shared, "$sharePercent%")
        LimitReason.DOUBLED_MARRIED -> stringResource(Res.string.retirement_reason_doubled)
    }

/** The reason a limit changed, under the limit it explains. */
@Composable
internal fun LimitReasonNote(
    change: LimitChange,
    sharePercent: Int,
) {
    Text(limitReasonText(change, sharePercent), color = tandemPalette.muted, fontSize = TandemTypography.caption)
}

/** A rule about a spouse that changes no number but is worth knowing for [plan]; null when none applies. */
internal fun spouseNote(
    plan: RetirementPlan,
    status: MaritalStatus?,
): StringResource? =
    when {
        status == null || status == MaritalStatus.SINGLE -> null
        plan == Ira && status == MaritalStatus.MARRIED -> Res.string.retirement_note_spousal_ira
        plan == Ira -> Res.string.retirement_note_ira_separate
        plan == Riester -> Res.string.retirement_note_riester_spouse
        plan == Rrsp -> Res.string.retirement_note_spousal_rrsp
        plan == AuSuperNonConcessional -> Res.string.retirement_note_au_spouse
        else -> null
    }
