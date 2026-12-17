@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.counting_uncategorized_note
import org.jetbrains.compose.resources.pluralStringResource

/** What a total leaves out: uncategorized payments, which aren’t spending, and amounts with no exchange rate. */
@Composable
internal fun CountingNotes(
    state: AppState,
    uncategorized: UncategorizedOutflow?,
    unconverted: Map<String, Long>,
) {
    if (uncategorized != null && uncategorized.count > 0) {
        InlineMessage(
            pluralStringResource(
                Res.plurals.counting_uncategorized_note,
                uncategorized.count,
                uncategorized.count,
                state.maskedCurrency(uncategorized.amountMinor),
            ),
            InlineMessageKind.INFO,
        )
    }
    MissingRatesMessage(unconverted.keys.filter { it.isNotBlank() }.sorted())
}
