@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** [label] with [value] at its end, or [value] under it once the two no longer fit side by side. */
@Composable
internal fun LabelAndValue(
    modifier: Modifier = Modifier,
    value: @Composable () -> Unit,
    label: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth()) { ListRowBody(value, label) }
}
