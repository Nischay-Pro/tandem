@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveYearReviewChoice
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_hide
import app.tandemforactual.ui.generated.resources.insights_year_review_hide_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_hide_this_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_multiple_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_show_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_show_hidden_short
import app.tandemforactual.ui.generated.resources.insights_year_review_undo
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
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

/**
 * Under the purchase shown: Hide, with Show hidden beside it once something is hidden. For a while after hiding, that it
 * was and Undo instead. Every state stands on one line, so nothing moves between them.
 */
@Composable
internal fun YearReviewHideSlot(
    state: AppState,
    purchase: YearReviewPurchase?,
    undoable: String?,
    hidden: Set<String>,
) {
    val hiding = LocalYearReviewHiding.current?.takeIf { it.canChange } ?: return
    val offersShow = undoable == null && hidden.isNotEmpty()
    val offersFirst = purchase != null || undoable != null
    if (!offersFirst && !offersShow) return
    val showDescription = stringResource(Res.string.insights_year_review_show_hidden)
    YearReviewSlotLine { text ->
        if (undoable != null) {
            YearReviewCaption(
                stringResource(Res.string.insights_year_review_hidden),
                text.semantics { liveRegion = LiveRegionMode.Polite },
                TandemTypography.body,
                TextAlign.Center,
            )
        }
        if (offersFirst) YearReviewHideOrUndo(state, hiding, purchase, undoable)
        if (offersShow) {
            YearReviewPill(
                Lucide.Eye,
                stringResource(Res.string.insights_year_review_show_hidden_short),
                Modifier.semantics { contentDescription = showDescription },
            ) { hiding.show(hidden) }
        }
    }
}

/** One button for both, so that a screen reader's focus stays on it. */
@Composable
private fun YearReviewHideOrUndo(
    state: AppState,
    hiding: YearReviewHiding,
    purchase: YearReviewPurchase?,
    undoable: String?,
) {
    val description = purchase?.takeIf { undoable == null }?.let { hideDescription(state, it) }
    YearReviewPill(
        if (undoable == null) Lucide.EyeOff else Lucide.Undo2,
        stringResource(if (undoable == null) Res.string.insights_year_review_hide else Res.string.insights_year_review_undo),
        Modifier.semantics { description?.let { contentDescription = it } },
    ) {
        if (undoable != null) hiding.show(setOf(undoable)) else purchase?.let { hiding.hide(it.id) }
    }
}

/** Side by side and centred, or below each other for large text. [content] gets the modifier for wrapping text. */
@Composable
private fun YearReviewSlotLine(content: @Composable (Modifier) -> Unit) {
    if (LocalDensity.current.fontScale >= YEAR_REVIEW_LARGE_TEXT_SCALE) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { content(Modifier) }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content(Modifier.weight(1f, fill = false))
        }
    }
}

/** A slim outlined button that sits on the scene, with a full touch target around it. A fill would cost contrast. */
@Composable
private fun YearReviewPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = yearReviewScene.content
    val shape = RoundedCornerShape(TandemShapes.pill)
    TouchTarget(TouchTargetAction(onClick, onClickLabel = label), modifier) { pressed ->
        Row(
            Modifier
                .clip(shape)
                .border(PILL_OUTLINE_WIDTH, color.copy(alpha = PILL_OUTLINE), shape)
                .then(pressed)
                .heightIn(min = PILL_HEIGHT)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.small), tint = color)
            Text(label, color = color, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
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

/** The hidden ones among the purchases this year could name; one since deleted is not. */
@Composable
internal fun yearReviewHiddenHere(report: YearReviewFigures): Set<String> {
    val hidden = LocalYearReviewHiding.current?.hidden.orEmpty()
    return yearReviewNamedPurchases(report).mapNotNullTo(mutableSetOf()) { item -> item.id.takeIf { it in hidden } }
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

private const val PILL_OUTLINE = 0.45f
private val PILL_OUTLINE_WIDTH = 1.dp
private val PILL_HEIGHT = 36.dp
