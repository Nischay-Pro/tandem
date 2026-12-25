@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.nav_add_transaction
import app.tandemforactual.ui.generated.resources.nav_read_only_on
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Adds a transaction from the header in a short window, where a floating button would cover the page. */
@Composable
internal fun HeaderAddButton(
    enabled: Boolean,
    onClick: () -> Unit,
    onBlocked: () -> Unit = {},
) {
    Box(Modifier.clickable(enabled = !enabled, onClick = onBlocked)) {
        TandemIconButton(
            Lucide.Plus,
            stringResource(if (enabled) Res.string.nav_add_transaction else Res.string.nav_read_only_on),
            enabled = enabled,
            iconSizeDp = 20,
            onClick = onClick,
        )
    }
}
