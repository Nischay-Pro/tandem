@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.selector_no_matches
import org.jetbrains.compose.resources.stringResource

/** What every searchable list says when nothing matches the search. */
@Composable
internal fun NoMatchesMessage(modifier: Modifier = Modifier) {
    EmptyState(stringResource(Res.string.selector_no_matches), modifier = modifier.padding(TandemSpacing.large))
}
