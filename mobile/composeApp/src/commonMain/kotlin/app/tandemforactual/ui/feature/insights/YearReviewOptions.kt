@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.HeaderMenuAction
import app.tandemforactual.ui.app.TandemHeaderMenu
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveYearReviewChoice
import app.tandemforactual.ui.core.session.planning.yearReviewCanChange
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_options
import app.tandemforactual.ui.generated.resources.insights_year_review_show_hidden
import app.tandemforactual.ui.generated.resources.insights_year_review_turn_off
import app.tandemforactual.ui.generated.resources.insights_year_review_turn_off_cancel
import app.tandemforactual.ui.generated.resources.insights_year_review_turn_off_confirm
import app.tandemforactual.ui.generated.resources.insights_year_review_turn_off_message
import app.tandemforactual.ui.generated.resources.insights_year_review_turn_off_title
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Asks to turn this budget's review off; null where it can't be turned off from. */
private val LocalYearReviewTurnOff = compositionLocalOf<(() -> Unit)?> { null }

/**
 * Gives [content] the ways to hide purchases and to turn this budget's review off, which goes back to where it was opened
 * from. Opened while off, as from an old reminder, it leaves for the switch in Settings. Nothing shows before the choice is
 * known.
 */
@Composable
internal fun YearReviewSwitchable(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    content: @Composable () -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val off = mobileSession.planning.yearReviewOff(budgetId)
    val known = mobileSession.planning.yearReviewLoaded(budgetId) || mobileSession.planning.planningStore(budgetId) == null
    val canChange = yearReviewCanChange(state)
    val hiding = rememberYearReviewHiding(budgetId, mobileSession, canChange)
    var leaving by remember(budgetId) { mutableStateOf(false) }
    LaunchedEffect(off) { if (off && !leaving) navigation.replaceTop(AppRoute.SETTINGS) }
    var asking by rememberSaveable(budgetId) { mutableStateOf(false) }
    val page = rememberCoroutineScope()
    if (known && (!off || leaving)) {
        CompositionLocalProvider(
            LocalYearReviewTurnOff provides { asking = true }.takeIf { canChange },
            LocalYearReviewHiding provides hiding,
            content = content,
        )
    }
    TurnOffDialog(asking, onDismiss = { asking = false }) {
        // The dialog can be tapped again while it closes, which would go back twice.
        if (leaving) return@TurnOffDialog
        asking = false
        leaving = true
        mobileSession.saveYearReviewChoice(budgetId, { setYearReviewOff(budgetId, true) }) { saved ->
            // Does nothing once the page has been left.
            page.launch { if (saved) navigation.back() else leaving = false }
        }
    }
}

/** The review's menu, at the top right. */
@Composable
internal fun YearReviewOptionsMenu() {
    val turnOff = LocalYearReviewTurnOff.current ?: return
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        TandemIconButton(
            Lucide.EllipsisVertical,
            stringResource(Res.string.insights_year_review_options),
            tint = yearReviewScene.content,
            onClick = { expanded = true },
        )
        TandemHeaderMenu(expanded = expanded, onDismiss = { expanded = false }) {
            val hidden = LocalYearReviewHiddenHere.current
            val hiding = LocalYearReviewHiding.current
            if (hidden.isNotEmpty() && hiding != null) {
                HeaderMenuAction(Lucide.Eye, stringResource(Res.string.insights_year_review_show_hidden)) {
                    expanded = false
                    hiding.show(hidden)
                }
            }
            HeaderMenuAction(Lucide.EyeOff, stringResource(Res.string.insights_year_review_turn_off)) {
                expanded = false
                turnOff()
            }
        }
    }
}

@Composable
private fun TurnOffDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible, onDismiss) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(title = stringResource(Res.string.insights_year_review_turn_off_title), onClose = onDismiss)
            },
            actions = {
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(Res.string.insights_year_review_turn_off_cancel),
                        TandemActionButtonTone.NEUTRAL,
                        onClick = onDismiss,
                    )
                    TandemActionButton(
                        stringResource(Res.string.insights_year_review_turn_off_confirm),
                        TandemActionButtonTone.NEUTRAL,
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            BodyText(stringResource(Res.string.insights_year_review_turn_off_message))
        }
    }
}
