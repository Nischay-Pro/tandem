@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_cancel
import org.jetbrains.compose.resources.stringResource

/** A form's Cancel, the same width whether adding or editing, in the transaction form and the schedule form. */
@Composable
internal fun FormCancelButton(onCancel: () -> Unit) {
    TandemActionButton(
        stringResource(Res.string.setup_cancel),
        TandemActionButtonTone.NEUTRAL,
        Modifier
            .widthIn(min = 112.dp)
            .heightIn(min = 56.dp)
            .width(IntrinsicSize.Max)
            .fillMaxWidth(),
        onClick = onCancel,
    )
}
