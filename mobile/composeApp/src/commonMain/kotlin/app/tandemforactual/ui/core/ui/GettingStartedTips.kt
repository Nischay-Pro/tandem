@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.getting_started_add_transaction
import app.tandemforactual.ui.generated.resources.getting_started_add_transaction_detail
import app.tandemforactual.ui.generated.resources.getting_started_done
import app.tandemforactual.ui.generated.resources.getting_started_sync
import app.tandemforactual.ui.generated.resources.getting_started_sync_detail
import app.tandemforactual.ui.generated.resources.getting_started_tap_category
import app.tandemforactual.ui.generated.resources.getting_started_tap_category_detail
import app.tandemforactual.ui.generated.resources.getting_started_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Tags
import org.jetbrains.compose.resources.stringResource

/** The first-run tips, on the budget screen's card and in Settings. */
@Composable
internal fun GettingStartedTips() {
    GettingStartedTip(
        ConceptIcons.category,
        stringResource(Res.string.getting_started_tap_category),
        stringResource(Res.string.getting_started_tap_category_detail),
    )
    GettingStartedTip(
        Lucide.Plus,
        stringResource(Res.string.getting_started_add_transaction),
        stringResource(Res.string.getting_started_add_transaction_detail),
    )
    GettingStartedTip(
        Lucide.RefreshCw,
        stringResource(Res.string.getting_started_sync),
        stringResource(Res.string.getting_started_sync_detail),
    )
}

/** The tips in a sheet, opened from Settings without leaving it. */
@Composable
internal fun GettingStartedSheet(
    visible: Boolean,
    onClose: () -> Unit,
) {
    TandemTaskSheet(visible = visible, onDismissRequest = onClose, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(title = stringResource(Res.string.getting_started_title), onClose = onClose) },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.getting_started_done),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    onClick = onClose,
                )
            },
        ) {
            GettingStartedTips()
        }
    }
}

@Composable
private fun GettingStartedTip(
    icon: ImageVector,
    title: String,
    detail: String,
) {
    val palette = tandemPalette
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(title, color = palette.text, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.SemiBold)
            Text(detail, color = palette.muted, fontSize = TandemTypography.caption)
        }
    }
}
