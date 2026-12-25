@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.HorizontalPageIndicator
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.money
import app.tandemforactual.wear.PAGE_DOTS_ABOVE_ADD
import app.tandemforactual.wear.R
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The glance, with upcoming bills one swipe to the side. */
@Composable
fun GlancePager(
    summary: WatchSummary?,
    waiting: Int,
    waitingForUnlock: Int,
    unlockReason: String?,
    link: GlanceLink,
    onCategory: (String) -> Unit,
    onAdd: () -> Unit,
    onRefresh: () -> Unit,
    onSendNow: suspend () -> Unit,
    onLink: () -> Unit,
) {
    val pagerState = rememberPagerState { 2 }
    val addShown = summary?.quickAdd == true && link.status != LinkStatus.UNLINKED && pagerState.currentPage == 0
    HorizontalPagerScaffold(
        pagerState = pagerState,
        pageIndicator = {
            HorizontalPageIndicator(pagerState, Modifier.padding(bottom = if (addShown) PAGE_DOTS_ABOVE_ADD.dp else 0.dp))
        },
    ) {
        HorizontalPager(state = pagerState) { page ->
            AnimatedPage(page, pagerState) {
                if (page == 0) {
                    GlanceScreen(
                        summary,
                        Waiting(waiting, waitingForUnlock, unlockReason, onSendNow),
                        link,
                        onCategory,
                        onAdd,
                        onRefresh,
                        onLink,
                    )
                } else {
                    BillsScreen(summary)
                }
            }
        }
    }
}

@Composable
private fun GlanceScreen(
    summary: WatchSummary?,
    waiting: Waiting,
    link: GlanceLink,
    onCategory: (String) -> Unit,
    onAdd: () -> Unit,
    onRefresh: () -> Unit,
    onLink: () -> Unit,
) {
    val unlinked = link.status == LinkStatus.UNLINKED
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val canAdd = summary?.quickAdd == true && !unlinked
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            if (canAdd) {
                EdgeButton(onClick = onAdd) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.watch_add_transaction))
                }
            }
        },
    ) { padding ->
        val roundInset = roundScreenInset(padding)
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(summary?.budgetName ?: stringResource(R.string.app_name), maxLines = Int.MAX_VALUE)
                }
            }
            item { LeftToSpend(summary, unlinked, Modifier.transformedHeight(this, spec)) }
            link.outOfReach?.let { line -> item { OutOfReach(line, Modifier.transformedHeight(this, spec)) } }
            lostItem(link, spec)
            refusedItem(link, spec)
            linkPrompt(summary, link.status, spec, onRefresh, onLink)
            nextBillItem(summary, spec, roundInset)
            summary?.categories?.takeIf { summary.categoriesOnGlance }?.forEach { category ->
                item(key = category.id) {
                    CategoryCard(
                        summary,
                        category,
                        Modifier.transformedHeight(this, spec),
                        SurfaceTransformation(spec),
                    ) { onCategory(category.id) }
                }
            }
            if (waiting.count > 0) {
                item { WaitingButton(waiting, Modifier.fillMaxWidth().transformedHeight(this, spec), SurfaceTransformation(spec)) }
            }
            if (link.status == LinkStatus.LINKED) {
                item {
                    OutlinedButton(
                        onClick = onLink,
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        label = { Text(stringResource(R.string.watch_phone_link), maxLines = Int.MAX_VALUE) },
                    )
                }
            }
        }
    }
}

/** Links an unlinked watch, offers to link again when the phone no longer knows it, or to check again for a summary. */
private fun TransformingLazyColumnScope.linkPrompt(
    summary: WatchSummary?,
    status: LinkStatus,
    spec: TransformationSpec,
    onRefresh: () -> Unit,
    onLink: () -> Unit,
) {
    val label: @Composable RowScope.() -> Unit
    val secondary: (@Composable RowScope.() -> Unit)?
    val action: () -> Unit
    when {
        status == LinkStatus.UNLINKED -> {
            label = { Text(stringResource(R.string.watch_link_phone), maxLines = Int.MAX_VALUE) }
            secondary = null
            action = onLink
        }

        status == LinkStatus.LINK_AGAIN -> {
            label = { Text(stringResource(R.string.watch_link_again), maxLines = Int.MAX_VALUE) }
            secondary = { Text(stringResource(R.string.watch_link_again_detail), maxLines = Int.MAX_VALUE) }
            action = onLink
        }

        summary == null || summary.state == WatchState.LOCKED -> {
            label = { Text(stringResource(R.string.watch_check_again), maxLines = Int.MAX_VALUE) }
            secondary = null
            action = onRefresh
        }

        else -> {
            return
        }
    }
    item {
        FilledTonalButton(
            onClick = action,
            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
            transformation = SurfaceTransformation(spec),
            label = label,
            secondaryLabel = secondary,
        )
    }
}

@Composable
private fun OutOfReach(
    line: String,
    modifier: Modifier,
) {
    Text(
        line,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = WearColors.muted,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LeftToSpend(
    summary: WatchSummary?,
    unlinked: Boolean,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            unlinked -> {
                Hint(stringResource(R.string.watch_link_needed))
            }

            summary == null -> {
                Hint(stringResource(R.string.watch_no_budget))
            }

            summary.state == WatchState.LOCKED -> {
                Hint(stringResource(R.string.watch_locked_detail))
            }

            else -> {
                val res = LocalResources.current
                val headline = WatchText.headline(res, summary)
                FitAmountText(
                    summary.money(headline.minor),
                    style = MaterialTheme.typography.displayMedium,
                    color = if ((headline.minor ?: 0) < 0) WearColors.over else MaterialTheme.colorScheme.onSurface,
                )
                Text(headline.label, style = MaterialTheme.typography.labelMedium, color = WearColors.muted)
                headline.secondary?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = WearColors.muted, textAlign = TextAlign.Center)
                }
                WatchText.synced(res, summary)?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = WearColors.muted)
                }
            }
        }
    }
}

private fun TransformingLazyColumnScope.nextBillItem(
    summary: WatchSummary?,
    spec: TransformationSpec,
    roundInset: Dp,
) {
    val nextBill = summary?.takeIf { it.nextBillOnGlance && it.state != WatchState.LOCKED }?.bills?.firstOrNull()
    if (summary != null && nextBill != null) {
        item(key = "next-bill") {
            NextBill(
                summary,
                nextBill,
                Modifier.transformedHeight(this, spec).padding(horizontal = roundInset),
                SurfaceTransformation(spec),
            ) { modifier -> NextBillPanel(summary, nextBill, modifier, SurfaceTransformation(spec)) }
        }
    }
}

/** Sits low on the glance, so it's centred and kept inside the curve on round screens. */
@Composable
private fun NextBillPanel(
    summary: WatchSummary,
    bill: WatchBill,
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    Panel(modifier, transformation, Alignment.CenterHorizontally) {
        Row(
            Modifier.padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.watch_next, bill.name),
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = Int.MAX_VALUE,
            )
            Text(
                WatchText.billAmountText(LocalResources.current, summary, bill),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            WatchText.billDue(LocalResources.current, bill.date),
            style = MaterialTheme.typography.labelSmall,
            color = WearColors.muted,
        )
    }
}

@Composable
fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = WearColors.muted,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun CategoryCard(
    summary: WatchSummary,
    category: WatchCategory,
    modifier: Modifier,
    transformation: SurfaceTransformation,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = modifier.fillMaxWidth(), transformation = transformation) {
        Row {
            Text(
                category.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                maxLines = Int.MAX_VALUE,
            )
            Text(
                WatchText.categoryStatus(LocalResources.current, summary, category),
                style = MaterialTheme.typography.labelMedium,
                color = if (category.over && summary.amountsShown) WearColors.over else WearColors.muted,
            )
        }
        if (summary.amountsShown) {
            Spacer(Modifier.height(6.dp))
            SpendBar(category.progress, category.over)
        }
    }
}

/** How much of a category is spent; it turns to the warning colour once it's over. */
@Composable
fun SpendBar(
    progress: Float,
    over: Boolean,
) {
    val shown by animateFloatAsState(progress, tween(durationMillis = 600), label = "spent")
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(shape)
            .background(WearColors.track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(shown)
                .height(4.dp)
                .clip(shape)
                .background(if (over) WearColors.over else WearColors.accent),
        )
    }
}

/** Entries still on the watch; [forUnlock] of them the phone held back, saying [reason]. */
private class Waiting(
    val count: Int,
    val forUnlock: Int,
    val reason: String?,
    val sendNow: suspend () -> Unit,
)

/** Says why entries are still on the watch, and sends them again when tapped. */
@Composable
private fun WaitingButton(
    waiting: Waiting,
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    val label =
        if (waiting.forUnlock == waiting.count) {
            waiting.reason ?: pluralStringResource(R.plurals.watch_waiting_unlock, waiting.count, waiting.count)
        } else {
            pluralStringResource(R.plurals.watch_waiting, waiting.count, waiting.count)
        }
    FilledTonalButton(
        onClick = {
            if (!sending) {
                sending = true
                scope.launch {
                    try {
                        val started = System.currentTimeMillis()
                        waiting.sendNow()
                        delay((MIN_SENDING_MS - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                    } finally {
                        sending = false
                    }
                }
            }
        },
        modifier = modifier,
        enabled = !sending,
        transformation = transformation,
        label = { Text(label, maxLines = Int.MAX_VALUE) },
        secondaryLabel = { Text(stringResource(if (sending) R.string.watch_sending else R.string.watch_send_now)) },
    )
}

private const val MIN_SENDING_MS = 800L
