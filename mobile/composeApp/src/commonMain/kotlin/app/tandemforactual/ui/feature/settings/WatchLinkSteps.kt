@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import app.tandemforactual.ui.core.WATCH_LINK_CODE_GROUP
import app.tandemforactual.ui.core.WATCH_LINK_CODE_LENGTH
import app.tandemforactual.ui.core.platform.CameraAccess
import app.tandemforactual.ui.core.platform.CameraAccessStatus
import app.tandemforactual.ui.core.platform.QrCodeCamera
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.rememberCameraAccess
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.watch_link_allow_camera
import app.tandemforactual.ui.generated.resources.watch_link_camera_denied
import app.tandemforactual.ui.generated.resources.watch_link_camera_reason
import app.tandemforactual.ui.generated.resources.watch_link_checking
import app.tandemforactual.ui.generated.resources.watch_link_code_hint
import app.tandemforactual.ui.generated.resources.watch_link_code_label
import app.tandemforactual.ui.generated.resources.watch_link_done
import app.tandemforactual.ui.generated.resources.watch_link_done_detail
import app.tandemforactual.ui.generated.resources.watch_link_enter_instead
import app.tandemforactual.ui.generated.resources.watch_link_link
import app.tandemforactual.ui.generated.resources.watch_link_no_camera
import app.tandemforactual.ui.generated.resources.watch_link_notice_code_kept
import app.tandemforactual.ui.generated.resources.watch_link_notice_expired
import app.tandemforactual.ui.generated.resources.watch_link_notice_incomplete
import app.tandemforactual.ui.generated.resources.watch_link_notice_lost
import app.tandemforactual.ui.generated.resources.watch_link_notice_not_genuine
import app.tandemforactual.ui.generated.resources.watch_link_notice_not_link_qr
import app.tandemforactual.ui.generated.resources.watch_link_notice_not_saved
import app.tandemforactual.ui.generated.resources.watch_link_notice_shows_code
import app.tandemforactual.ui.generated.resources.watch_link_notice_shows_qr
import app.tandemforactual.ui.generated.resources.watch_link_notice_update
import app.tandemforactual.ui.generated.resources.watch_link_notice_wrong_code
import app.tandemforactual.ui.generated.resources.watch_link_open_settings
import app.tandemforactual.ui.generated.resources.watch_link_scan_hint
import app.tandemforactual.ui.generated.resources.watch_link_scan_instead
import app.tandemforactual.ui.generated.resources.watch_link_slow
import app.tandemforactual.ui.generated.resources.watch_link_start_again
import app.tandemforactual.ui.generated.resources.watch_link_too_many
import app.tandemforactual.ui.generated.resources.watch_link_waiting
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ScanQrCode
import com.composables.icons.lucide.Settings
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Runs one [WatchLinkFlow] while shown, closing its window when it goes; [onChecking] says whether a watch is being checked. */
@Composable
internal fun WatchLinkSteps(
    linking: WatchLinking,
    onLinked: () -> Unit,
    onDone: () -> Unit,
    onChecking: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val flow = remember(linking) { WatchLinkFlow(linking, scope) }
    val linked by rememberUpdatedState(onLinked)
    val checking by rememberUpdatedState(onChecking)
    DisposableEffect(flow) {
        flow.start()
        onDispose {
            flow.close()
            checking(false)
        }
    }
    val state by flow.state.collectAsState()
    LaunchedEffect(state.stage) { checking(state.stage == LinkStage.CHECKING) }
    LaunchedEffect(state.stage) { if (state.stage == LinkStage.LINKED) linked() }
    WatchLinkStepsContent(state, rememberCameraAccess(), WatchLinkActions(flow::scanned, flow::typed, flow::useMode, flow::start, onDone))
}

@Composable
internal fun WatchLinkStepsContent(
    state: LinkFlowState,
    camera: CameraAccess,
    actions: WatchLinkActions,
) {
    val reduceMotion = tandemReduceMotion
    AnimatedContent(
        state.stage == LinkStage.LINKED || state.stage == LinkStage.TOO_MANY_ATTEMPTS,
        transitionSpec = {
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.FADE_THROUGH_MILLIS)) togetherWith
                fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.FADE_THROUGH_MILLIS))
        },
        label = "watch-link-stage",
    ) { ended ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            when {
                !ended -> LinkingStep(state, camera, actions)
                state.stage == LinkStage.LINKED -> LinkedStep(actions.done)
                else -> TooManyStep(actions.startAgain)
            }
        }
    }
}

@Composable
private fun LinkingStep(
    state: LinkFlowState,
    camera: CameraAccess,
    actions: WatchLinkActions,
) {
    BodyText(stringResource(Res.string.watch_link_waiting))
    AnimatedReveal(state.slow) { InlineMessage(stringResource(Res.string.watch_link_slow), InlineMessageKind.INFO) }
    AnimatedReveal(state.notice != null) {
        state.notice?.let { InlineMessage(stringResource(linkNoticeText(it), WATCH_LINK_CODE_LENGTH), linkNoticeKind(it)) }
    }
    val reduceMotion = tandemReduceMotion
    AnimatedContent(
        state.mode,
        transitionSpec = {
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) togetherWith
                fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS))
        },
        label = "watch-link-mode",
    ) { mode ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            if (mode == WatchProofKind.QR_CODE) {
                WatchScanner(camera, actions.scanned)
            } else {
                WatchCodeField(state.stage == LinkStage.CHECKING, actions.typed)
            }
        }
    }
    AnimatedReveal(state.stage == LinkStage.CHECKING) { CheckingLine() }
    val other = if (state.mode == WatchProofKind.QR_CODE) WatchProofKind.CODE else WatchProofKind.QR_CODE
    TandemActionButton(
        stringResource(if (other == WatchProofKind.CODE) Res.string.watch_link_enter_instead else Res.string.watch_link_scan_instead),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = if (other == WatchProofKind.CODE) Lucide.Keyboard else Lucide.ScanQrCode,
    ) { actions.useMode(other) }
}

@Composable
private fun WatchScanner(
    camera: CameraAccess,
    onScanned: (String) -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    when {
        failed || camera.status == CameraAccessStatus.UNAVAILABLE -> {
            InlineMessage(stringResource(Res.string.watch_link_no_camera), InlineMessageKind.WARNING)
        }

        camera.status == CameraAccessStatus.ALLOWED -> {
            QrCodeCamera(
                onCode = onScanned,
                onUnavailable = { failed = true },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(TandemShapes.large))
                        .background(tandemPalette.raised),
            )
            Text(stringResource(Res.string.watch_link_scan_hint), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
        }

        camera.status == CameraAccessStatus.ASK -> {
            BodyText(stringResource(Res.string.watch_link_camera_reason))
            TandemActionButton(
                stringResource(Res.string.watch_link_allow_camera),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.Camera,
                onClick = camera.request,
            )
        }

        else -> {
            InlineMessage(stringResource(Res.string.watch_link_camera_denied), InlineMessageKind.WARNING)
            TandemActionButton(
                stringResource(Res.string.watch_link_open_settings),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Settings,
                onClick = camera.request,
            )
        }
    }
}

@Composable
private fun WatchCodeField(
    checking: Boolean,
    onTyped: (String) -> Boolean,
) {
    var code by remember { mutableStateOf(TextFieldValue("")) }
    val submit = { onTyped(code.text) }
    TextFieldCard(
        stringResource(Res.string.watch_link_code_label),
        code,
        onValueChange = { typed ->
            val grouped = groupedWatchCode(typed.text)
            code = TextFieldValue(grouped, TextRange(grouped.length))
        },
        TextFieldOptions(
            placeholder = stringResource(Res.string.watch_link_code_hint, WATCH_LINK_CODE_LENGTH, WATCH_LINK_CODE_GROUP),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            onSubmit = { submit() },
            autoFocus = true,
            monospace = true,
        ),
    )
    TandemActionButton(
        stringResource(Res.string.watch_link_link),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        loading = checking,
    ) { submit() }
}

@Composable
private fun CheckingLine() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        TandemLoadingIndicator(Modifier.size(TandemIconSize.medium), tandemPalette.accent, TandemSpacing.xxSmall)
        Text(stringResource(Res.string.watch_link_checking), color = tandemPalette.muted, fontSize = TandemTypography.body)
    }
}

@Composable
private fun LinkedStep(onDone: () -> Unit) {
    InlineMessage(stringResource(Res.string.watch_link_done_detail), InlineMessageKind.SUCCESS)
    TandemActionButton(
        stringResource(Res.string.watch_link_done),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        onClick = onDone,
    )
}

@Composable
private fun TooManyStep(onStartAgain: () -> Unit) {
    InlineMessage(stringResource(Res.string.watch_link_too_many), InlineMessageKind.ERROR)
    TandemActionButton(
        stringResource(Res.string.watch_link_start_again),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        icon = Lucide.RefreshCw,
        onClick = onStartAgain,
    )
}

/** [typed] as the code it can be: letters and digits only, in capitals, in groups of [WATCH_LINK_CODE_GROUP]. */
internal fun groupedWatchCode(typed: String): String =
    typed
        .filter { it.isLetterOrDigit() }
        .uppercase()
        .take(WATCH_LINK_CODE_LENGTH)
        .chunked(WATCH_LINK_CODE_GROUP)
        .joinToString(" ")

internal fun linkNoticeText(notice: LinkNotice): StringResource =
    when (notice) {
        LinkNotice.WRONG_CODE -> Res.string.watch_link_notice_wrong_code
        LinkNotice.NOT_GENUINE -> Res.string.watch_link_notice_not_genuine
        LinkNotice.LOST -> Res.string.watch_link_notice_lost
        LinkNotice.UPDATE -> Res.string.watch_link_notice_update
        LinkNotice.NOT_SAVED -> Res.string.watch_link_notice_not_saved
        LinkNotice.WATCH_SHOWS_CODE -> Res.string.watch_link_notice_shows_code
        LinkNotice.WATCH_SHOWS_QR -> Res.string.watch_link_notice_shows_qr
        LinkNotice.NOT_A_LINK_QR -> Res.string.watch_link_notice_not_link_qr
        LinkNotice.INCOMPLETE_CODE -> Res.string.watch_link_notice_incomplete
        LinkNotice.CODE_KEPT -> Res.string.watch_link_notice_code_kept
        LinkNotice.EXPIRED -> Res.string.watch_link_notice_expired
    }

internal fun linkNoticeKind(notice: LinkNotice): InlineMessageKind =
    when (notice) {
        LinkNotice.WATCH_SHOWS_CODE, LinkNotice.WATCH_SHOWS_QR, LinkNotice.CODE_KEPT -> InlineMessageKind.INFO
        else -> InlineMessageKind.WARNING
    }
