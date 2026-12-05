@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.ui.GettingStartedTips
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_getting_started
import app.tandemforactual.ui.generated.resources.budget_getting_started_dismiss
import app.tandemforactual.ui.generated.resources.budget_got_it
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

/** Dismissible card with first-run tips for the budget screen. */
@Composable
internal fun GettingStartedCard(onDismiss: () -> Unit) {
    val palette = tandemPalette
    SurfaceCard {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.budget_getting_started),
                    Modifier.weight(1f),
                    color = palette.text,
                    fontSize = TandemTypography.action,
                    fontWeight = FontWeight.SemiBold,
                )
                TandemIconButton(
                    Lucide.X,
                    stringResource(Res.string.budget_getting_started_dismiss),
                    sizeDp = 36,
                    iconSizeDp = 16,
                    onClick = onDismiss,
                )
            }
            GettingStartedTips()
            TouchTarget(TouchTargetAction(onDismiss), Modifier.align(Alignment.End)) { pressed ->
                Text(
                    stringResource(Res.string.budget_got_it),
                    Modifier
                        .clip(RoundedCornerShape(TandemShapes.capsule))
                        .background(palette.accent.copy(alpha = 0.16f))
                        .then(pressed)
                        .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
                    color = palette.accent,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
