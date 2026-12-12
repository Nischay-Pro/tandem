@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.rows.FLAG_TEST_TAG
import app.tandemforactual.ui.design.theme.TandemSpacing

/** The country's flag before a heading that names it, on its first baseline and hidden from screen readers. */
@Composable
internal fun Flagged(
    region: Region,
    fontSize: TextUnit,
    content: @Composable () -> Unit,
) {
    val flag = flagEmoji(region.flagCode.orEmpty())
    if (flag.isEmpty()) {
        content()
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(flag, Modifier.alignByBaseline().clearAndSetSemantics { testTag = FLAG_TEST_TAG }, fontSize = fontSize)
        Column(Modifier.weight(1f).alignByBaseline()) { content() }
    }
}
