@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.error_state_retry
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/**
 * Explains why a list or screen has nothing to show. With [icon] or [centered] it becomes a standalone placeholder;
 * [action] replaces the default button built from [actionLabel] and [onAction].
 */
@Composable
internal fun EmptyState(
    title: String,
    message: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    icon: ImageVector? = null,
    centered: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val button: (@Composable () -> Unit)? =
        if (action == null && actionLabel != null && onAction != null) {
            { TandemActionButton(actionLabel, TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth(), onClick = onAction) }
        } else {
            action
        }
    StatePlaceholder(
        title = title,
        message = message,
        modifier = modifier,
        icon = icon?.let { PlaceholderIcon(it, tandemPalette.accent) },
        centered = centered,
        action = button,
    )
}

@Composable
internal fun EmptyStateCard(
    title: String,
    message: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    SurfaceCard(modifier) {
        EmptyState(title, message, Modifier.fillMaxWidth().padding(TandemSpacing.large), actionLabel, onAction)
    }
}

/** An [ErrorState] that is a card's content, inset as the card's rows are. */
@Composable
internal fun CardErrorState(
    message: String,
    onRetry: (() -> Unit)?,
) {
    ErrorState(message, onRetry, Modifier.padding(TandemSpacing.large))
}

/** Something failed to load: says what went wrong and, with [onRetry], offers to try again. */
@Composable
internal fun ErrorState(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val retryLabel = stringResource(Res.string.error_state_retry)
    val retry: (@Composable () -> Unit)? =
        if (onRetry != null) {
            { TandemActionButton(retryLabel, TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth(), onClick = onRetry) }
        } else {
            null
        }
    StatePlaceholder(
        title = title,
        message = message,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        icon = PlaceholderIcon(Lucide.CircleAlert, tandemPalette.negative),
        centered = true,
        action = retry,
    )
}

private data class PlaceholderIcon(
    val imageVector: ImageVector,
    val tint: Color,
)

@Composable
private fun StatePlaceholder(
    title: String?,
    message: String?,
    modifier: Modifier,
    icon: PlaceholderIcon?,
    centered: Boolean,
    action: (@Composable () -> Unit)?,
) {
    val palette = tandemPalette
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .padding(bottom = TandemSpacing.small)
                    .size(TandemLayout.listRowLeadingSize)
                    .clip(CircleShape)
                    .background(icon.tint.copy(alpha = ICON_WASH)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon.imageVector, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = icon.tint)
            }
        }
        if (title != null) {
            Text(
                title,
                color = palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.SemiBold,
                textAlign = textAlign,
            )
        }
        if (message != null) {
            Text(amountAnnotatedString(message), color = palette.muted, style = TandemTextStyles.body, textAlign = textAlign)
        }
        if (action != null) {
            Box(Modifier.padding(top = TandemSpacing.small)) { action() }
        }
    }
}

private const val ICON_WASH = 0.14f
