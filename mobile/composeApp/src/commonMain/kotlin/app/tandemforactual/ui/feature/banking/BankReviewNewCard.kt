@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_review_new
import app.tandemforactual.ui.generated.resources.bank_review_new_detail
import org.jetbrains.compose.resources.stringResource

/** Actual's flag that tags new bank transactions `#unreviewed`, so each waits under To approve; hidden until loaded. */
@Composable
internal fun BankReviewNewCard(
    reviews: Boolean?,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    if (reviews == null) return
    SurfaceCard {
        ToggleRow(
            stringResource(Res.string.bank_review_new),
            stringResource(Res.string.bank_review_new_detail),
            checked = reviews,
            enabled = enabled,
            onChange = onChange,
        )
    }
}
