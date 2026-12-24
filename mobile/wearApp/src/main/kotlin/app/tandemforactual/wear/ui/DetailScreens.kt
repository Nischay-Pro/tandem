@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.money
import app.tandemforactual.wear.R
import app.tandemforactual.wear.data.WatchText

@Composable
fun BillsScreen(summary: WatchSummary?) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.watch_upcoming_bills))
                }
            }
            val bills = summary?.bills.orEmpty()
            when {
                summary == null -> item { Hint(stringResource(R.string.watch_no_budget)) }
                summary.state == WatchState.LOCKED -> item { Hint(stringResource(R.string.watch_locked_detail)) }
                bills.isEmpty() -> item { Hint(stringResource(R.string.watch_no_bills)) }
            }
            val res = LocalResources.current
            bills.forEach { bill ->
                item {
                    Panel(Modifier.transformedHeight(this, spec), SurfaceTransformation(spec)) {
                        LabelledRow(bill.name, WatchText.billAmountText(res, checkNotNull(summary), bill))
                        Text(WatchText.billDue(res, bill.date), style = MaterialTheme.typography.labelSmall, color = WearColors.muted)
                    }
                }
            }
            if (summary != null && summary.billsMore > 0) {
                item { Hint(pluralStringResource(R.plurals.watch_bills_more, summary.billsMore, summary.billsMore)) }
            }
        }
    }
}

@Composable
fun CategoryScreen(
    summary: WatchSummary?,
    category: WatchCategory?,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(category?.name ?: stringResource(R.string.watch_category), maxLines = Int.MAX_VALUE)
                }
            }
            if (summary == null || category == null) {
                item { Hint(stringResource(R.string.watch_category_gone)) }
                return@TransformingLazyColumn
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).transformedHeight(this, spec)) {
                    LabelledRow(stringResource(R.string.watch_budgeted), summary.money(category.budgetedMinor))
                    LabelledRow(stringResource(R.string.watch_spent), summary.money(category.spentMinor))
                    LabelledRow(
                        stringResource(if (category.over) R.string.watch_over else R.string.watch_left),
                        summary.money(category.leftMinor?.let { kotlin.math.abs(it) }),
                        category.over,
                    )
                    if (summary.amountsShown) SpendBar(category.progress, category.over)
                }
            }
            if (category.recent.isNotEmpty()) {
                item {
                    ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                        Text(stringResource(R.string.watch_recent), color = WearColors.muted)
                    }
                }
            }
            category.recent.forEach { transaction ->
                item {
                    Panel(Modifier.transformedHeight(this, spec), SurfaceTransformation(spec)) {
                        LabelledRow(transaction.payee, summary.money(transaction.amountMinor))
                        Text(WatchText.billDate(transaction.date), style = MaterialTheme.typography.labelSmall, color = WearColors.muted)
                    }
                }
            }
        }
    }
}

/** A quiet, untappable surface for figures that don't lead anywhere; it shrinks and fades at the screen's edges like the cards. */
@Composable
fun Panel(
    modifier: Modifier,
    transformation: SurfaceTransformation,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val fill = remember { ColorPainter(WearColors.surface) }
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer { with(transformation) { applyContainerTransformation() } }
            .paint(transformation.createContainerPainter(fill, MaterialTheme.shapes.large))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .graphicsLayer { with(transformation) { applyContentTransformation() } },
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

@Composable
fun LabelledRow(
    label: String,
    value: String,
    warn: Boolean = false,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = Int.MAX_VALUE,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            color = if (warn) WearColors.over else MaterialTheme.colorScheme.onSurface,
        )
    }
}
