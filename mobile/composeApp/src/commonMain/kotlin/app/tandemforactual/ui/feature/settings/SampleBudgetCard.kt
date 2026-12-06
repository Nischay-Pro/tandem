@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.removeBudgetFromDevice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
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
            Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
                TandemActionButton(
                    stringResource(Res.string.settings_sample_remove),
                    TandemActionButtonTone.DESTRUCTIVE,
                    Modifier.weight(1f),
                    icon = Lucide.Trash2,
                    enabled = !removing,
                ) {
                    removing = true
                    scope.launch {
                        mobileSession.removeBudgetFromDevice(state.selectedBudgetId, vault = null)
                        state.selectedBudgetId = ""
                        state.selectedBudget = ""
                        navigation.reset(AppRoute.WELCOME)
                    }
                }
                TandemActionButton(
                    stringResource(Res.string.setup_get_started),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.weight(1f),
                    icon = Lucide.Link,
                    enabled = !removing,
                ) { navigation.open(AppRoute.SERVER_ADDRESS) }
            }
        }
    }
}
