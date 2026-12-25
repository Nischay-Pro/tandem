@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.isTightWidth

/** [items] in equal columns, or one under the other at large text, where a column no longer holds a word or an amount whole. */
@Composable
internal fun SideBySideOrStacked(
    items: List<@Composable (Modifier) -> Unit>,
    modifier: Modifier = Modifier,
) {
    if (isTightWidth()) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            items.forEach { it(Modifier.fillMaxWidth()) }
        }
    } else {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            items.forEach { it(Modifier.weight(1f)) }
        }
    }
}
