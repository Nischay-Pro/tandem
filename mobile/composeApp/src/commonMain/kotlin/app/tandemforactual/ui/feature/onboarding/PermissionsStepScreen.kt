@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.BackgroundAlertsNotice
import app.tandemforactual.ui.core.ui.DevicePermission
import app.tandemforactual.ui.core.ui.DevicePermissionsCard
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_setup_detail
import app.tandemforactual.ui.generated.resources.permissions_setup_title
import app.tandemforactual.ui.generated.resources.setup_continue
import org.jetbrains.compose.resources.stringResource

/**
 * Asks for what a person could otherwise miss, once, after the first sync. Nothing here blocks setup, and allowing
 * notifications only reveals the alert choices, which all stay off until turned on.
 */
@Composable
internal fun PermissionsStepScreen(
    state: AppState,
    navigation: AppNavigation,
    notificationsAllowed: Boolean,
    permissions: List<DevicePermission>,
    backgroundSyncSupported: Boolean,
) {
    LaunchedEffect(Unit) { state.permissionsReviewed = true }
    val leave = {
        if (state.permissionsFromStartup) {
            state.permissionsFromStartup = false
            navigation.back()
        } else {
            continueSetup(state, navigation)
        }
    }
    OnboardingLayout(
        content = {
            SetupStepHeader(step = 4, navigation = navigation, optional = true)
            SetupHeadline(stringResource(Res.string.permissions_setup_title), stringResource(Res.string.permissions_setup_detail))
            if (permissions.isNotEmpty()) DevicePermissionsCard(permissions, offerNotNow = true)
            AnimatedReveal(notificationsAllowed) {
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                    BackgroundAlertsNotice(state, backgroundSyncSupported)
                    SetupAlertsSection(state, backgroundSyncSupported && state.backgroundSyncEnabled)
                }
            }
        },
        actions = { SetupPrimaryButton(stringResource(Res.string.setup_continue), Modifier.fillMaxWidth(), onClick = leave) },
    )
}
