@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.wear.CODE_LETTER_SPACING
import app.tandemforactual.wear.LINKED_SHOWN_MS
import app.tandemforactual.wear.LINK_BOTTOM_GAP
import app.tandemforactual.wear.OUTCOME_ICON
import app.tandemforactual.wear.PROGRESS_SIZE
import app.tandemforactual.wear.QR_SCREEN_FRACTION
import app.tandemforactual.wear.R
import app.tandemforactual.wear.STEP_FADE_MS
import app.tandemforactual.wear.STEP_SCALE
import app.tandemforactual.wear.data.LinkText
import app.tandemforactual.wear.data.shortTime
import app.tandemforactual.wear.link.PairingStep
import app.tandemforactual.wear.link.pairUntilDone
import kotlinx.coroutines.delay

/** Pairs with the phone by [method], showing a QR code to scan or a code to type, and says plainly how it went. */
@Composable
fun PairingScreen(
    method: PairingMethod,
    onPair: suspend (PairingMethod, (String) -> Unit) -> Unit,
    onSwitch: () -> Unit,
    onDone: () -> Unit,
) {
    val permission = rememberNearbyPermission()
    var step by remember { mutableStateOf<PairingStep>(PairingStep.Looking) }
    var attempt by remember { mutableIntStateOf(0) }
    if (permission.granted) {
        LaunchedEffect(attempt) { pairUntilDone({ show -> onPair(method, show) }) { step = it } }
    }
    LaunchedEffect(step) {
        if (step == PairingStep.Linked) {
            delay(LINKED_SHOWN_MS)
            onDone()
        }
    }
    KeepScreenOn(step is PairingStep.Showing)
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            linkHeader(R.string.watch_link_title, spec)
            item {
                AnimatedContent(
                    targetState = if (permission.granted) step else null,
                    transitionSpec = {
                        (fadeIn(tween(STEP_FADE_MS)) + scaleIn(tween(STEP_FADE_MS), STEP_SCALE)) togetherWith
                            fadeOut(tween(STEP_FADE_MS))
                    },
                    contentKey = { it?.let { shown -> shown::class } },
                    label = "pairing",
                ) { shown ->
                    when (shown) {
                        null -> PermissionNeeded(permission)
                        PairingStep.Looking -> Looking()
                        is PairingStep.Showing -> Shown(method, shown.text)
                        PairingStep.Linked -> Outcome(true, stringResource(R.string.watch_link_linked_detail))
                        is PairingStep.Failed -> Outcome(false, LinkText.problem(LocalResources.current, shown.problem))
                    }
                }
            }
            pairingActions(step, permission.granted, method, spec, onSwitch) {
                step = PairingStep.Looking
                attempt++
            }
            item { Spacer(Modifier.height(LINK_BOTTOM_GAP.dp)) }
        }
    }
}

/** Keeps the screen on and this app in front while [on], so a code on show isn't lost to the watch face. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

private fun TransformingLazyColumnScope.pairingActions(
    step: PairingStep,
    granted: Boolean,
    method: PairingMethod,
    spec: TransformationSpec,
    onSwitch: () -> Unit,
    onTryAgain: () -> Unit,
) {
    if (granted && step is PairingStep.Failed) {
        item {
            LinkButton(
                stringResource(R.string.watch_try_again),
                Modifier.transformedHeight(this, spec),
                SurfaceTransformation(spec),
                onClick = onTryAgain,
            )
        }
    }
    if (granted && step != PairingStep.Linked) {
        item {
            OutlinedButton(
                onClick = onSwitch,
                modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                transformation = SurfaceTransformation(spec),
                label = {
                    Text(
                        stringResource(if (method == PairingMethod.QR_CODE) R.string.watch_link_show_code else R.string.watch_link_show_qr),
                        maxLines = Int.MAX_VALUE,
                    )
                },
            )
        }
    }
}

/** Says the phone is linked and when it last answered, with a way to unlink after a second tap to confirm. */
@Composable
fun LinkedScreen(
    lastContactAt: Long?,
    onUnlink: suspend () -> Boolean,
    onDone: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    var unlinking by remember { mutableStateOf(false) }
    var notTold by remember { mutableStateOf(false) }
    LaunchedEffect(unlinking) {
        if (unlinking) {
            if (onUnlink()) {
                onDone()
            } else {
                notTold = true
                confirming = false
            }
        }
    }
    val actions =
        when {
            notTold -> {
                listOf(LinkedAction(R.string.watch_done, onClick = onDone))
            }

            confirming -> {
                listOf(
                    LinkedAction(R.string.watch_unlink, enabled = !unlinking) { unlinking = true },
                    LinkedAction(R.string.watch_cancel) { confirming = false },
                )
            }

            else -> {
                listOf(LinkedAction(R.string.watch_unlink) { confirming = true })
            }
        }
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            linkHeader(if (confirming) R.string.watch_unlink_confirm else R.string.watch_phone_link, spec)
            item { Hint(stringResource(linkedText(notTold, confirming))) }
            if (!confirming && lastContactAt != null) {
                item { Hint(stringResource(R.string.watch_last_reached, shortTime(lastContactAt))) }
            }
            actions.forEach { action ->
                item {
                    LinkButton(
                        stringResource(action.label),
                        Modifier.transformedHeight(this, spec),
                        SurfaceTransformation(spec),
                        action.enabled,
                        action.onClick,
                    )
                }
            }
        }
    }
}

/** A button on the linked screen: its label, whether it can be tapped, and what it does. */
private class LinkedAction(
    val label: Int,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

private fun linkedText(
    notTold: Boolean,
    confirming: Boolean,
): Int =
    when {
        notTold -> R.string.watch_unlinked_not_told
        confirming -> R.string.watch_unlink_detail
        else -> R.string.watch_linked_status
    }

@Composable
private fun LinkButton(
    label: String,
    modifier: Modifier,
    transformation: SurfaceTransformation,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        transformation = transformation,
        label = { Text(label, maxLines = Int.MAX_VALUE) },
    )
}

private fun TransformingLazyColumnScope.linkHeader(
    title: Int,
    spec: TransformationSpec,
) {
    item {
        ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
            Text(stringResource(title), maxLines = Int.MAX_VALUE, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PermissionNeeded(permission: NearbyPermission) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Hint(stringResource(if (permission.refused) R.string.watch_link_permission_denied else R.string.watch_link_permission))
        FilledTonalButton(
            onClick = permission.request,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.watch_allow), maxLines = Int.MAX_VALUE) },
        )
    }
}

@Composable
private fun Looking() {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CircularProgressIndicator(Modifier.size(PROGRESS_SIZE.dp))
        Hint(stringResource(R.string.watch_link_open_phone))
    }
}

@Composable
private fun Shown(
    method: PairingMethod,
    text: String,
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (method == PairingMethod.QR_CODE) {
            PairingQrCode(text, stringResource(R.string.watch_link_qr_image), Modifier.fillMaxWidth(QR_SCREEN_FRACTION))
            Hint(stringResource(R.string.watch_link_scan))
        } else {
            FitAmountText(
                LinkText.groupedCode(text),
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = CODE_LETTER_SPACING.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
            )
            Hint(stringResource(R.string.watch_link_type))
        }
    }
}

@Composable
private fun Outcome(
    linked: Boolean,
    detail: String,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (linked) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(OUTCOME_ICON.dp),
                tint = WearColors.accent,
            )
        }
        Text(
            stringResource(if (linked) R.string.watch_link_linked else R.string.watch_link_failed),
            style = MaterialTheme.typography.titleMedium,
            color = if (linked) MaterialTheme.colorScheme.onSurface else WearColors.over,
            textAlign = TextAlign.Center,
        )
        Hint(detail)
    }
}
