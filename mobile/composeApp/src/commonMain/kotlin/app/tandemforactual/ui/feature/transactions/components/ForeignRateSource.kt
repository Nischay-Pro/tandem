@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_fx_about_rate
import app.tandemforactual.ui.generated.resources.transactions_fx_market_about
import app.tandemforactual.ui.generated.resources.transactions_fx_saved_about
import app.tandemforactual.ui.generated.resources.transactions_fx_source_market
import app.tandemforactual.ui.generated.resources.transactions_fx_source_saved
import app.tandemforactual.ui.generated.resources.transactions_fx_source_yours
import app.tandemforactual.ui.generated.resources.transactions_fx_use_market
import app.tandemforactual.ui.generated.resources.transactions_fx_use_saved
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.TrendingUp
import org.jetbrains.compose.resources.stringResource

/**
 * Where the rate in the field comes from: the market rate looked up for the day, the rate saved in Tandem, or the
 * person's own; with their own, a way back to the market or saved rate.
 */
@Composable
internal fun ForeignRateSource(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    val palette = tandemPalette
    var explained by rememberSaveable { mutableStateOf(false) }
    val yours = entry.origin == RateOrigin.TYPED || entry.origin == RateOrigin.CHARGED
    val shown = if (yours) RateOrigin.TYPED else entry.origin
    val label =
        when (shown) {
            RateOrigin.FETCHED -> stringResource(Res.string.transactions_fx_source_market, displayTransactionDate(entry.rateDate))
            RateOrigin.SAVED -> stringResource(Res.string.transactions_fx_source_saved, displayTransactionDate(entry.rateDate))
            RateOrigin.TYPED -> stringResource(Res.string.transactions_fx_source_yours)
            else -> return
        }
    val about =
        when (shown) {
            RateOrigin.FETCHED -> stringResource(Res.string.transactions_fx_market_about, rateSourceName(state))
            RateOrigin.SAVED -> stringResource(Res.string.transactions_fx_saved_about)
            else -> null
        }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        RateSourceRow(shown, label, about) { explained = !explained }
        AnimatedReveal(visible = explained && about != null) {
            Text(about.orEmpty(), color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        UseFoundRateButton(state, form, visible = yours && entry.foundOrigin != RateOrigin.NONE)
    }
}

@Composable
private fun RateSourceRow(
    shown: RateOrigin,
    label: String,
    about: String?,
    onToggleAbout: () -> Unit,
) {
    val palette = tandemPalette
    val aboutLabel = stringResource(Res.string.transactions_fx_about_rate)
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(TandemShapes.small))
                .then(
                    if (about != null) {
                        Modifier.clickable(role = Role.Button, onClickLabel = aboutLabel, onClick = onToggleAbout)
                    } else {
                        Modifier
                    },
                ).padding(vertical = TandemSpacing.xxSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(
            when (shown) {
                RateOrigin.FETCHED -> Lucide.TrendingUp
                RateOrigin.SAVED -> Lucide.History
                else -> Lucide.Pencil
            },
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small),
            tint = palette.muted,
        )
        Text(
            label,
            modifier = Modifier.weight(1f, fill = false),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.Medium,
        )
        if (about != null) {
            Icon(Lucide.Info, contentDescription = aboutLabel, modifier = Modifier.size(TandemIconSize.small), tint = palette.muted)
        }
    }
}

@Composable
private fun UseFoundRateButton(
    state: AppState,
    form: ForeignAmountForm,
    visible: Boolean,
) {
    val entry = form.entry
    val back = if (entry.foundOrigin == RateOrigin.SAVED) Res.string.transactions_fx_use_saved else Res.string.transactions_fx_use_market
    AnimatedReveal(visible = visible) {
        TandemActionButton(
            stringResource(back),
            TandemActionButtonTone.NEUTRAL,
            icon = Lucide.RotateCcw,
        ) {
            entry.useFoundRate(state, form.account)
        }
    }
}
