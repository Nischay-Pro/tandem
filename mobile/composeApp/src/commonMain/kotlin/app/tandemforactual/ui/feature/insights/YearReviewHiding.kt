@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveYearReviewChoice
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_hide
import app.tandemforactual.ui.generated.resources.insights_year_review_hide_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_hide_this_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_multiple_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_show_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_undo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Which purchases the review doesn't name, and the ways to change that. */
internal class YearReviewHiding(
    val hidden: Set<String>,
    /** The one hidden last, which can be taken back. */
    val justHidden: String?,
    /** False where a change would be refused, as in a locked or sample budget. */
    val canChange: Boolean,
    val hide: (String) -> Unit,
    val show: (Set<String>) -> Unit,
)

/** Null where nothing can be hidden. */
internal val LocalYearReviewHiding = compositionLocalOf<YearReviewHiding?> { null }

@Composable
internal fun rememberYearReviewHiding(
    budgetId: String,
    mobileSession: TandemMobileSession,
    canChange: Boolean,
): YearReviewHiding {
    var justHidden by rememberSaveable(budgetId) { mutableStateOf<String?>(null) }
    val page = rememberCoroutineScope()
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(justHidden) {
        if (justHidden == null) return@LaunchedEffect
        val shown =
            accessibility?.calculateRecommendedTimeoutMillis(UNDO_ACTION_NOTICE_MILLIS, containsText = true, containsControls = true)
        delay(shown ?: UNDO_ACTION_NOTICE_MILLIS)
        justHidden = null
    }
    return YearReviewHiding(
        hidden = mobileSession.planning.hiddenPurchases(budgetId),
        justHidden = justHidden,
        canChange = canChange,
        hide = { id ->
            mobileSession.saveYearReviewChoice(budgetId, { hidePurchase(budgetId, id) }) { saved ->
                if (saved) page.launch { justHidden = id }
            }
        },
        show = { ids ->
            mobileSession.saveYearReviewChoice(budgetId, { showPurchases(budgetId, ids) }) { saved ->
                if (saved) page.launch { justHidden = null }
            }
        },
    )
}

/** Under the purchase shown: Hide, or for a while after one was hidden, that it was and Undo. */
@Composable
internal fun YearReviewHideSlot(
    state: AppState,
    purchase: YearReviewPurchase?,
    undoable: String?,
) {
    val hiding = LocalYearReviewHiding.current?.takeIf { it.canChange } ?: return
    if (purchase == null && undoable == null) return
    val description = purchase?.takeIf { undoable == null }?.let { hideDescription(state, it) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (undoable != null) {
            YearReviewCaption(
                stringResource(Res.string.insights_year_review_hidden),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                TandemTypography.body,
            )
        }
        // One button for both, so that a screen reader's focus stays on it.
        TandemActionButton(
            stringResource(if (undoable == null) Res.string.insights_year_review_hide else Res.string.insights_year_review_undo),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.semantics { description?.let { contentDescription = it } },
        ) {
            if (undoable != null) hiding.show(setOf(undoable)) else purchase?.let { hiding.hide(it.id) }
        }
    }
}

/** Read aloud, Hide says what goes, unless that is to stay private. */
@Composable
private fun hideDescription(
    state: AppState,
    purchase: YearReviewPurchase,
): String {
    if (state.namesHidden || state.privacyModeEnabled) return stringResource(Res.string.insights_year_review_hide_this_purchase)
    val payee =
        if (purchase.multiplePayees) {
            stringResource(Res.string.insights_year_review_multiple_payees)
        } else {
            purchase.payee
        }
    return stringResource(Res.string.insights_year_review_hide_purchase, payee, state.maskedCurrency(purchase.amountMinor))
}

@Composable
internal fun YearReviewShowHidden(ids: Set<String>) {
    val hiding = LocalYearReviewHiding.current?.takeIf { it.canChange } ?: return
    if (ids.isEmpty()) return
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TandemActionButton(stringResource(Res.string.insights_year_review_show_hidden), TandemActionButtonTone.NEUTRAL) {
            hiding.show(ids)
        }
    }
}

/** The hidden ones among this year's purchases; one since deleted is not. */
@Composable
internal fun yearReviewHiddenHere(report: YearReviewFigures): Set<String> {
    val hidden = LocalYearReviewHiding.current?.hidden.orEmpty()
    return report.largestPurchases.mapNotNullTo(mutableSetOf()) { item -> item.id.takeIf { it in hidden } }
}

/** This year's hidden purchases, for the menu to bring back. */
internal val LocalYearReviewHiddenHere = compositionLocalOf<Set<String>> { emptySet() }

@Composable
internal fun YearReviewOfferHidden(
    report: YearReviewFigures?,
    content: @Composable () -> Unit,
) {
    val hidden = report?.let { yearReviewHiddenHere(it) }.orEmpty()
    CompositionLocalProvider(LocalYearReviewHiddenHere provides hidden, content = content)
}
