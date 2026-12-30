@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.removeBudgetFromDevice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.settings_sample_data
import app.tandemforactual.ui.generated.resources.settings_sample_data_detail
import app.tandemforactual.ui.generated.resources.settings_sample_remove
import app.tandemforactual.ui.generated.resources.setup_get_started
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Shown while the sample budget is open: how to leave it, by removing it or connecting a real server. */
@Composable
internal fun SampleBudgetCard(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    var removing by remember { mutableStateOf(false) }
    SectionCard(
        stringResource(Res.string.settings_sample_data),
        detail = stringResource(Res.string.settings_sample_data_detail),
    ) {
        SectionCardBody {
            ActionButtonRow {
                TandemActionButton(
                    stringResource(Res.string.settings_sample_remove),
                    TandemActionButtonTone.DESTRUCTIVE,
                    icon = Lucide.Trash2,
                    enabled = !removing,
                ) {
                    removing = true
                    val sample = state.selectedBudgetId
                    val forget = {
                        if (state.selectedBudgetId == sample) {
                            state.selectedBudgetId = ""
                            state.selectedBudget = ""
                        }
                    }
                    scope.launch {
                        var error: UiText? = null
                        mobileSession.finishing(sample, notice = { error ?: uiText(Res.string.session_change_save_failed) }) { budget ->
                            error = mobileSession.removeBudgetFromDevice(budget, vault = null)
                            forget()
                            error == null
                        }
                        navigation.reset(AppRoute.WELCOME)
                    }
                }
                TandemActionButton(
                    stringResource(Res.string.setup_get_started),
                    TandemActionButtonTone.PRIMARY,
                    icon = Lucide.Link,
                    enabled = !removing,
                ) { navigation.open(AppRoute.SERVER_ADDRESS) }
            }
        }
    }
}
