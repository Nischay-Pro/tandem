package app.tandemforactual.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_storage_unavailable
import org.jetbrains.compose.resources.stringResource
import platform.UIKit.UIViewController

/** Shown instead of the app when iOS gives Tandem nowhere to keep its data, so it explains rather than closes. */
internal fun storageUnavailableViewController(): UIViewController =
    ComposeUIViewController {
        TandemTheme(mode = ThemeMode.SYSTEM, accent = AccentChoice.ACTUAL_PURPLE) {
            ErrorState(
                message = stringResource(Res.string.session_sync_storage_unavailable),
                onRetry = null,
                modifier = Modifier.fillMaxSize().background(tandemPalette.background).padding(TandemSpacing.screen),
            )
        }
    }
