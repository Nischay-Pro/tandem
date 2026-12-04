@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.R
import app.tandemforactual.wear.data.WatchText

/** Read out as one item; round screens stack it, square ones use [singleRow]. */
@Composable
internal fun NextBill(
    summary: WatchSummary,
    bill: WatchBill,
    modifier: Modifier,
    transformation: SurfaceTransformation,
    singleRow: @Composable (Modifier) -> Unit,
) {
    val merged = modifier.semantics(mergeDescendants = true) {}
    if (LocalConfiguration.current.isScreenRound) {
        StackedNextBillPanel(summary, bill, merged, transformation)
    } else {
        singleRow(merged)
    }
}

/** The next bill for round screens: the payee gets its own line so it isn't squeezed by the amount. */
@Composable
private fun StackedNextBillPanel(
    summary: WatchSummary,
    bill: WatchBill,
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    Panel(modifier, transformation, Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.watch_next, bill.name),
            modifier = Modifier.padding(vertical = 2.dp),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                WatchText.billAmount(summary, bill.amountMinor),
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                WatchText.billDate(bill.date),
                style = MaterialTheme.typography.labelSmall,
                color = WearColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
