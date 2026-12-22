@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import app.tandemforactual.ui.core.LIST_ROW_CHEVRON_TAG
import app.tandemforactual.ui.design.inputs.TandemRadio
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide

/** The chevron of a row that opens something, for custom trailing content to end with. */
@Composable
internal fun RowChevron(icon: ImageVector = Lucide.ChevronRight) {
    Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(TandemIconSize.medium).clearAndSetSemantics { testTag = LIST_ROW_CHEVRON_TAG },
        tint = tandemPalette.muted,
    )
}

/** The radio button of a row chosen from a list, after an [icon] for what choosing it takes. */
@Composable
internal fun RowChoice(
    chosen: Boolean,
    icon: ImageVector?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        icon?.let { RowChevron(it) }
        TandemRadio(chosen)
    }
}
