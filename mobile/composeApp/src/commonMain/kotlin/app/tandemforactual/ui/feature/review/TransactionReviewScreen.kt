@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.state.uncategorized
import app.tandemforactual.ui.core.ui.maskedWhen
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.templates.pageContentPadding
import app.tandemforactual.ui.design.templates.passesUnderBottomBar
import app.tandemforactual.ui.design.templates.readablePadding
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemBreathing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_done
import app.tandemforactual.ui.generated.resources.review_all_caught_up
import app.tandemforactual.ui.generated.resources.review_all_done
import app.tandemforactual.ui.generated.resources.review_categorize
import app.tandemforactual.ui.generated.resources.review_categorize_failed
import app.tandemforactual.ui.generated.resources.review_categorize_failed_detail
import app.tandemforactual.ui.generated.resources.review_categorized
import app.tandemforactual.ui.generated.resources.review_open_transaction
import app.tandemforactual.ui.generated.resources.review_remaining
import app.tandemforactual.ui.generated.resources.review_revisit_skipped
import app.tandemforactual.ui.generated.resources.review_skip_for_now
import app.tandemforactual.ui.generated.resources.review_undo_failed
import app.tandemforactual.ui.generated.resources.review_undo_failed_detail
import app.tandemforactual.ui.generated.resources.review_use_category
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * New uncategorized transactions as a stack of cards: swipe right or tap the main button to categorize (or take the
 * suggested category) or swipe left to skip; each categorization can be undone from the undo notice. Skipped ones can be revisited at the end.
 */
@Composable
internal fun TransactionReviewScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    transactions: List<TransactionItem>,
    month: LiveBudgetMonthSummary?,
) {
    val waiting = remember(transactions) { transactions.uncategorized().filter { it.recordId != null } }
    val seen = remember { HashMap<String, TransactionItem>() }
    val byId: Map<String, TransactionItem> = remember(waiting) { seen.apply { waiting.forEach { put(it.recordId!!, it) } } }
    var queue by remember { mutableStateOf(ReviewQueue(waiting.mapNotNull { it.recordId })) }
    LaunchedEffect(waiting) {
        queue = queue.refresh(waiting.mapNotNull { it.recordId })
    }
    ReviewWindowEffects(mobileSession, skipped = queue.skipped.size, shown = waiting.size)
    var picking by rememberBudgetFlag(state.selectedBudgetId, "review-picking")
    val scope = rememberCoroutineScope()
    val current = queue.current?.let(byId::get)
    val suggestion = rememberSuggestion(state, mobileSession, current)
    val categories = month?.groups.orEmpty().flatMap { group -> group.categories.map { it.id to it.name } }
    val categoryName = { id: String -> categories.firstOrNull { it.first == id }?.second }

    fun categorize(categoryId: String) {
        if (state.readOnlyMode) return
        val item = current ?: return
        val id = item.recordId ?: return
        val budgetId = state.selectedBudgetId
        queue = queue.categorize(categoryId)
        scope.launch {
            if (!mobileSession.setReviewCategory(state, item, categoryId)) {
                queue = queue.restore(id)
                mobileSession.showCategorizeFailed(budgetId, undo = false)
                return@launch
            }
            val name = categoryName(categoryId)
            mobileSession.transactions.showUndoNotice(
                uiText(
                    Res.string.review_categorized,
                    listOfNotNull(item.payee, name)
                        .map {
                            it.maskedWhen(state.namesHidden)
                        }.joinToString(" → "),
                ),
                budgetId,
            ) {
                queue = queue.restore(id)
                if (!mobileSession.setReviewCategory(state, item, null)) {
                    queue = queue.markCategorized(id, categoryId)
                    mobileSession.showCategorizeFailed(budgetId, undo = true)
                }
            }
        }
    }

    ReviewScreenBody(
        pendingCount = mobileSession.pendingReview(queue, waiting.size),
        skippedCount = queue.skipped.size,
        reading = mobileSession.readingNextWindow(queue, waiting.size),
        current = current,
        amountText = current?.let { state.maskedSignedCurrency(it.amountMinorUnits) }.orEmpty(),
        suggestedCategory = suggestion?.let(categoryName),
        readOnly = state.readOnlyMode,
        onSkip = { queue = queue.skip() },
        onAccept = { if (!state.readOnlyMode) suggestion?.let(::categorize) ?: run { picking = true } },
        onPickCategory = { picking = true },
        onOpen = { current?.let { openTransaction(state, navigation, it, isLive = true) } },
        onRevisit = { queue = queue.revisitSkipped() },
        onDone = { navigation.back() },
    )
    ReviewCategoryPicker(picking, categories, state.selectedBudgetId, onDismiss = { picking = false }) {
        picking = false
        categorize(it)
    }
}

@Composable
private fun ReviewScreenBody(
    pendingCount: Int,
    skippedCount: Int,
    reading: Boolean,
    current: TransactionItem?,
    amountText: String,
    suggestedCategory: String?,
    readOnly: Boolean,
    onSkip: () -> Unit,
    onAccept: () -> Unit,
    onPickCategory: () -> Unit,
    onOpen: () -> Unit,
    onRevisit: () -> Unit,
    onDone: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().passesUnderBottomBar()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(pageContentPadding(readablePadding(maxWidth, TandemSpacing.screen, TandemLayout.readableContentWidth))),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.large),
        ) {
            ReviewHeader(pendingCount)
            if (current == null) {
                if (reading) {
                    ReviewReading()
                    return@Column
                }
                AllCaughtUp(skippedCount, onRevisit = onRevisit, onDone = onDone)
                return@Column
            }
            val accept =
                suggestedCategory?.let { stringResource(Res.string.review_use_category, it) }
                    ?: stringResource(Res.string.review_categorize)
            ReviewCard(
                current,
                amountText,
                accept,
                footer = { ReviewCardFooter(suggestedCategory, enabled = !readOnly, onPick = onPickCategory) },
                onSkip = onSkip,
                onAccept = onAccept,
                acceptEnabled = !readOnly,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            )
            ReviewButtons(
                accept,
                acceptEnabled = !readOnly,
                onSkip = onSkip,
                onAccept = onAccept,
                onOpen = onOpen,
            )
        }
    }
}

private fun TandemMobileSession.showCategorizeFailed(
    budgetId: String,
    undo: Boolean,
) = transactions.showSaveNotice(
    budgetId,
    uiText(if (undo) Res.string.review_undo_failed else Res.string.review_categorize_failed),
    transactionWriteMessage ?: uiText(if (undo) Res.string.review_undo_failed_detail else Res.string.review_categorize_failed_detail),
    InlineMessageKind.ERROR,
    null,
)

@Composable
private fun ReviewButtons(
    accept: String,
    acceptEnabled: Boolean,
    onSkip: () -> Unit,
    onAccept: () -> Unit,
    onOpen: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().reservesNoticeSpace(),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.large),
    ) {
        ActionButtonRow {
            TandemActionButton(
                stringResource(Res.string.review_skip_for_now),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                onClick = onSkip,
            )
            TandemActionButton(
                accept,
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = acceptEnabled,
                onClick = onAccept,
            )
        }
        TandemActionButton(
            stringResource(Res.string.review_open_transaction),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            onClick = onOpen,
        )
    }
}

@Composable
private fun rememberSuggestion(
    state: AppState,
    mobileSession: TandemMobileSession,
    item: TransactionItem?,
): String? {
    var suggestion by remember(item?.recordId) { mutableStateOf<String?>(null) }
    LaunchedEffect(item?.recordId) {
        suggestion = item?.payeeId?.let { mobileSession.suggestedReviewCategory(state.selectedBudgetId, it) }
    }
    return suggestion
}

@Composable
private fun ReviewHeader(remaining: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (remaining == 0) {
                stringResource(Res.string.review_all_done)
            } else {
                pluralStringResource(Res.plurals.review_remaining, remaining, remaining)
            },
            Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AllCaughtUp(
    skipped: Int,
    onRevisit: () -> Unit,
    onDone: () -> Unit,
) {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Spacer(Modifier.size(48.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(96.dp)
                    .tandemBreathing(
                        minScale = 0.94f,
                        minAlpha = 0.80f,
                        durationMillis = TandemMotion.CALM_BREATH_MILLIS,
                        label = "review-caught-up-breath",
                    ).clip(CircleShape)
                    .background(palette.positive.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.CircleCheck, null, Modifier.size(64.dp), tint = palette.positive)
            }
        }
        Text(
            stringResource(Res.string.review_all_caught_up),
            Modifier.fillMaxWidth(),
            color = palette.text,
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.size(48.dp))
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            if (skipped > 0) {
                TandemActionButton(
                    pluralStringResource(Res.plurals.review_revisit_skipped, skipped, skipped),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    onClick = onRevisit,
                )
            }
            TandemActionButton(
                stringResource(Res.string.menu_done),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                onClick = onDone,
            )
        }
    }
}
