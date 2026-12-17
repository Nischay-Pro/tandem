@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_month_spent
import org.jetbrains.compose.resources.stringResource

/** A row's spent amount with "Spent" under it, both aligned to the row's end. */
@Composable
internal fun SpentAmount(amount: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.End) {
        amount()
        Text(stringResource(Res.string.home_month_spent), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    }
}
