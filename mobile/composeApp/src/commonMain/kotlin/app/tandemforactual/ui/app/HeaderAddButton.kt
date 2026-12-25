@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.nav_add_transaction
import app.tandemforactual.ui.generated.resources.nav_read_only_on
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

private const val GREYED_ALPHA = 0.38f

/**
 * Adds a transaction from the header in a short window, where a floating button would cover the page. While blocked it
 * stays one tappable button, greyed, that says why; its label tells screen readers the same.
 */
@Composable
internal fun HeaderAddButton(
    enabled: Boolean,
    onClick: () -> Unit,
    onBlocked: () -> Unit = {},
) {
    TandemIconButton(
        Lucide.Plus,
        stringResource(if (enabled) Res.string.nav_add_transaction else Res.string.nav_read_only_on),
        iconSizeDp = 20,
        tint = tandemPalette.text.let { if (enabled) it else it.copy(alpha = GREYED_ALPHA) },
        onClick = if (enabled) onClick else onBlocked,
    )
}
