@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_rrsp_room_for
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_contributions
import app.tandemforactual.ui.generated.resources.retirement_rrsp_unused_contributions_kept
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_confirm
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_dismiss
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_message
import app.tandemforactual.ui.generated.resources.retirement_rrsp_use_limits_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UseLimitsButton(
    enabled: Boolean,
    onConfirm: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.retirement_rrsp_use_limits),
        DestructiveConfirmation(
            stringResource(Res.string.retirement_rrsp_use_limits_title),
            stringResource(Res.string.retirement_rrsp_use_limits_message),
            stringResource(Res.string.retirement_rrsp_use_limits_confirm),
            stringResource(Res.string.retirement_rrsp_use_limits_dismiss),
        ),
        Modifier.fillMaxWidth(),
        enabled = enabled,
        onConfirm = onConfirm,
    )
}

@Composable
internal fun RrspRoomFor(
    inputs: RrspInputs?,
    year: Int,
) {
    inputs?.let { entered ->
        Text(
            stringResource(
                Res.string.retirement_rrsp_room_for,
                year.toString(),
                planMoney(
                    Rrsp.personalRoom(year, entered.earnedIncomeMinor, entered.pensionAdjustmentMinor, entered.carryForwardMinor),
                    Rrsp.currency,
                ),
            ),
            color = tandemPalette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
            style = tabularTextStyle,
        )
    }
}

@Composable
internal fun UnusedContributionsNote(
    keptMinor: Long,
    year: Int,
) {
    Text(
        if (keptMinor > 0) {
            stringResource(Res.string.retirement_rrsp_unused_contributions_kept, planMoney(keptMinor, Rrsp.currency), year.toString())
        } else {
            stringResource(Res.string.retirement_rrsp_unused_contributions)
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
}
