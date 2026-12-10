@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_extension_label
import app.tandemforactual.ui.generated.resources.sync_extension_label_description
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Puzzle
import org.jetbrains.compose.resources.stringResource

/**
 * Marks a change to Tandem extension data, such as a savings goal, so it reads apart from budget data in Actual. It uses
 * the extension sync icon next to a word, so it doesn't rely on colour.
 */
@Composable
internal fun ExtensionChangeLabel(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.sync_extension_label_description)
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Puzzle, null, Modifier.size(TandemIconSize.small), tint = tandemPalette.muted)
        Text(
            stringResource(Res.string.sync_extension_label),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.Medium,
        )
    }
}
