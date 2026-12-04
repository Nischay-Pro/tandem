@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.mainCloudStatusAccessibilityDescription
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.rememberBreathingEmphasis
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.nav_open_sync_center
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MainCloudStatusButton(
    syncStatus: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val cloudTint by
        animateColorAsState(
            targetValue =
                when (syncStatus) {
                    MainCloudStatus.OFF -> palette.muted
                    MainCloudStatus.SYNCED -> palette.positive
                    MainCloudStatus.SYNCING -> palette.syncing
                    MainCloudStatus.WAITING -> palette.muted
                    MainCloudStatus.ERROR -> palette.negative
                },
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
            label = "cloud-tint",
        )
    val emphasis =
        rememberBreathingEmphasis(
            active = syncStatus == MainCloudStatus.SYNCING,
            durationMillis = 800,
            label = "cloud-breath",
        )
    TandemIconButton(
        modifier =
            Modifier.graphicsLayer {
                alpha = 0.45f + 0.55f * emphasis
                scaleX = 0.9f + 0.1f * emphasis
                scaleY = 0.9f + 0.1f * emphasis
            },
        icon =
            when (syncStatus) {
                MainCloudStatus.OFF -> Lucide.CloudOff
                MainCloudStatus.ERROR -> Lucide.CloudAlert
                MainCloudStatus.WAITING -> Lucide.CloudUpload
                else -> Lucide.Cloud
            },
        contentDescription = mainCloudStatusAccessibilityDescription(syncStatus, pendingWriteStatuses).resolve(),
        onClickLabel = stringResource(Res.string.nav_open_sync_center),
        onClick = onClick,
        iconSizeDp = 25,
        tint = cloudTint,
    )
}
