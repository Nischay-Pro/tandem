@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.planning.MemberMonth
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_state_missing
import app.tandemforactual.ui.generated.resources.shared_bills_state_not_due
import app.tandemforactual.ui.generated.resources.shared_bills_state_not_tracked
import app.tandemforactual.ui.generated.resources.shared_bills_state_paid
import app.tandemforactual.ui.generated.resources.shared_bills_state_partly_paid
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun shareStateColor(state: ShareState): Color = shareStateColor(state, tandemPalette)

internal fun shareStateColor(
    state: ShareState,
    palette: TandemPalette,
): Color =
    when (state) {
        ShareState.PAID -> palette.positive
        ShareState.PARTLY_PAID -> palette.warning
        ShareState.NOT_YET_DUE -> palette.muted
        ShareState.MISSING -> palette.negative
        ShareState.NOT_TRACKED -> palette.muted
    }

/** Paid, partly paid, not due yet or missing, for one person's share this month. */
@Composable
internal fun ShareStateBadge(
    month: MemberMonth,
    money: (Long) -> String,
) {
    Badge(
        when (month.state) {
            ShareState.PAID -> {
                stringResource(Res.string.shared_bills_state_paid)
            }

            ShareState.PARTLY_PAID -> {
                stringResource(Res.string.shared_bills_state_partly_paid, money(month.paidMinor), money(month.shareMinor))
            }

            ShareState.NOT_YET_DUE -> {
                stringResource(Res.string.shared_bills_state_not_due)
            }

            ShareState.MISSING -> {
                stringResource(Res.string.shared_bills_state_missing)
            }

            ShareState.NOT_TRACKED -> {
                stringResource(Res.string.shared_bills_state_not_tracked)
            }
        },
        shareStateColor(month.state),
    )
}
