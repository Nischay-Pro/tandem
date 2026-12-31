@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.SampleBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.installSampleBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_sample_detail
import app.tandemforactual.ui.generated.resources.setup_sample_envelope
import app.tandemforactual.ui.generated.resources.setup_sample_envelope_detail
import app.tandemforactual.ui.generated.resources.setup_sample_failed
import app.tandemforactual.ui.generated.resources.setup_sample_opening
import app.tandemforactual.ui.generated.resources.setup_sample_title
import app.tandemforactual.ui.generated.resources.setup_sample_tracking
import app.tandemforactual.ui.generated.resources.setup_sample_tracking_detail
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Picks the envelope or tracking sample, builds it on this device and opens it, all without a server. */
@Composable
internal fun SampleBudgetSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun open(sample: SampleBudget) {
        if (opening) return
        opening = true
        failed = false
        scope.launch {
            val budget =
                mobileSession.finishing("", failed = { it == null }, notice = { uiText(Res.string.setup_sample_failed) }) {
                    mobileSession.installSampleBudget(sample)
                }
            opening = false
            if (budget == null) {
                failed = true
                return@launch
            }
            state.budgetDisplaySettings = null
            state.selectedBudget = budget.name
            state.selectedBudgetId = budget.budgetId
            state.selectedBudgetEncrypted = false
            navigation.reset(AppRoute.HOME)
        }
    }
    TandemTaskSheet(visible = visible, onDismissRequest = { if (!opening) onDismiss() }, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(title = stringResource(Res.string.setup_sample_title), onClose = { if (!opening) onDismiss() }) },
        ) {
            BodyText(stringResource(if (opening) Res.string.setup_sample_opening else Res.string.setup_sample_detail))
            if (failed) InfoBubble(stringResource(Res.string.setup_sample_failed))
            ListRow(
                stringResource(Res.string.setup_sample_envelope),
                stringResource(Res.string.setup_sample_envelope_detail),
                leading = RowLeading.Icon(Lucide.WalletCards),
                onClick = { open(SampleBudget.ENVELOPE) }.takeUnless { opening },
            )
            DividerLine()
            ListRow(
                stringResource(Res.string.setup_sample_tracking),
                stringResource(Res.string.setup_sample_tracking_detail),
                leading = RowLeading.Icon(Lucide.ChartPie),
                onClick = { open(SampleBudget.TRACKING) }.takeUnless { opening },
            )
        }
    }
}
