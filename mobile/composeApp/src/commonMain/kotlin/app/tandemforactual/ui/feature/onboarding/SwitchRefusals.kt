@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearServerSwitchError
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.switch_budget_not_downloaded_message
import app.tandemforactual.ui.generated.resources.switch_budget_not_downloaded_title
import app.tandemforactual.ui.generated.resources.switch_budget_open_named
import app.tandemforactual.ui.generated.resources.switch_budget_refused_title
import org.jetbrains.compose.resources.stringResource

/**
 * Why a tapped budget didn't open, over the list wherever it is scrolled to: it isn't here and there's no connection, or
 * leaving this server was refused. When one of [budgets] holds that up, it can be opened from here.
 */
@Composable
internal fun SwitchRefusals(
    mobileSession: TandemMobileSession,
    budgets: List<BudgetCatalogItem>,
    notDownloaded: MutableState<BudgetCatalogItem?>,
    onOpen: (BudgetCatalogItem) -> Unit,
) {
    val missing = notDownloaded.value
    val refused = mobileSession.serverSwitchError
    when {
        missing != null -> {
            RefusalDialog(
                stringResource(Res.string.switch_budget_not_downloaded_title),
                stringResource(Res.string.switch_budget_not_downloaded_message, missing.name),
                onDismiss = { notDownloaded.value = null },
            )
        }

        refused != null -> {
            val holding = budgets.firstOrNull { it.budgetId == mobileSession.serverSwitchHeldUpBy }
            RefusalDialog(
                stringResource(Res.string.switch_budget_refused_title),
                refused.resolve(),
                onDismiss = mobileSession::clearServerSwitchError,
                openLabel = holding?.let { stringResource(Res.string.switch_budget_open_named, it.name) },
            ) {
                mobileSession.clearServerSwitchError()
                holding?.let(onOpen)
            }
        }
    }
}

@Composable
private fun RefusalDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    openLabel: String? = null,
    onOpen: () -> Unit = {},
) {
    TandemChoiceDialog(visible = true, onDismissRequest = onDismiss) {
        SheetCard(
            header = { TandemModalHeader(title = title, titleSize = TandemTypography.cardTitle, onClose = onDismiss) },
            actions = {
                Column(Modifier.fillMaxWidth()) {
                    if (openLabel == null) {
                        TandemActionButton(
                            stringResource(Res.string.common_close),
                            TandemActionButtonTone.NEUTRAL,
                            Modifier.fillMaxWidth(),
                            onClick = onDismiss,
                        )
                    } else {
                        TandemActionButton(openLabel, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = onOpen)
                    }
                }
            },
        ) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) { BodyText(message) }
        }
    }
}
