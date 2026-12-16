@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_extension_label
import app.tandemforactual.ui.generated.resources.sync_extension_label_description
import org.jetbrains.compose.resources.stringResource

/**
 * Marks a change to Tandem extension data, such as a savings goal, so it reads apart from budget data in Actual. The row
 * it sits in already leads with the extension sync icon, so this is the word alone, which doesn't rely on colour.
 */
@Composable
internal fun ExtensionChangeLabel(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.sync_extension_label_description)
    Text(
        stringResource(Res.string.sync_extension_label),
        modifier.clearAndSetSemantics { contentDescription = description },
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        fontWeight = FontWeight.Medium,
    )
}
