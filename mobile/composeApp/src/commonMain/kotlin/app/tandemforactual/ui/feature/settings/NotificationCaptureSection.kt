@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.automation.NotificationAccess
import app.tandemforactual.ui.core.automation.NotificationCapture
import app.tandemforactual.ui.core.automation.NotificationSourceApp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_sample_unavailable
import app.tandemforactual.ui.generated.resources.notification_capture_access_allow
import app.tandemforactual.ui.generated.resources.notification_capture_access_off
import app.tandemforactual.ui.generated.resources.notification_capture_agree
import app.tandemforactual.ui.generated.resources.notification_capture_apps
import app.tandemforactual.ui.generated.resources.notification_capture_apps_count
import app.tandemforactual.ui.generated.resources.notification_capture_apps_empty
import app.tandemforactual.ui.generated.resources.notification_capture_apps_none
import app.tandemforactual.ui.generated.resources.notification_capture_apps_search
import app.tandemforactual.ui.generated.resources.notification_capture_detail
import app.tandemforactual.ui.generated.resources.notification_capture_disclosure_access
import app.tandemforactual.ui.generated.resources.notification_capture_disclosure_approve
import app.tandemforactual.ui.generated.resources.notification_capture_disclosure_device
import app.tandemforactual.ui.generated.resources.notification_capture_disclosure_reads
import app.tandemforactual.ui.generated.resources.notification_capture_disclosure_title
import app.tandemforactual.ui.generated.resources.notification_capture_not_now
import app.tandemforactual.ui.generated.resources.notification_capture_switch
import app.tandemforactual.ui.generated.resources.notification_capture_switch_subtitle
import app.tandemforactual.ui.generated.resources.notification_capture_title
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Smartphone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Reading payment notifications from apps the person picks. Turning it on first explains what is read and why, then
 * opens Android's notification access screen; the section says so whenever that access is off.
 */
@Composable
internal fun NotificationCaptureSection(
    state: AppState,
    access: NotificationAccess,
) {
    val sample = isDemoBudgetId(state.selectedBudgetId)
    val focused = LocalWindowInfo.current.isWindowFocused
    val granted = remember(access, focused, state.notificationCaptureEnabled) { access.granted() }
    var disclosureOpen by rememberSaveable { mutableStateOf(false) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val enabled = state.notificationCaptureEnabled && !sample
    val chosen = NotificationCapture.decodeApps(state.notificationCaptureApps)
    val subtitle = if (sample) Res.string.automation_sample_unavailable else Res.string.notification_capture_switch_subtitle
    LaunchedEffect(access, state.notificationCaptureEnabled) { access.update(state.notificationCaptureEnabled) }
    SectionCard(stringResource(Res.string.notification_capture_title), detail = stringResource(Res.string.notification_capture_detail)) {
        ToggleRow(
            stringResource(Res.string.notification_capture_switch),
            stringResource(subtitle),
            enabled,
            enabled = !sample,
        ) { on ->
            if (on) {
                disclosureOpen = true
            } else {
                state.notificationCaptureEnabled = false
            }
        }
        if (enabled) CaptureAppsAndAccess(chosen.size, granted, access) { pickerOpen = true }
    }
    if (disclosureOpen) {
        NotificationCaptureDisclosure(
            onClose = { disclosureOpen = false },
        ) {
            disclosureOpen = false
            state.notificationCaptureEnabled = true
            access.update(true)
            if (!access.granted()) access.openSettings()
            if (chosen.isEmpty()) pickerOpen = true
        }
    }
    if (pickerOpen) {
        val apps = remember(access) { access.apps() }
        NotificationAppPicker(apps, chosen, onClose = { pickerOpen = false }) { next ->
            state.notificationCaptureApps = NotificationCapture.encodeApps(next)
        }
    }
}

/** The chosen apps, and a warning with a way in when Android's notification access is off. */
@Composable
private fun CaptureAppsAndAccess(
    chosenCount: Int,
    granted: Boolean,
    access: NotificationAccess,
    onPickApps: () -> Unit,
) {
    DividerLine()
    ListRow(
        stringResource(Res.string.notification_capture_apps),
        trailing =
            if (chosenCount == 0) {
                stringResource(Res.string.notification_capture_apps_none)
            } else {
                pluralStringResource(Res.plurals.notification_capture_apps_count, chosenCount, chosenCount)
            },
        leading = RowLeading.Icon(Lucide.Smartphone),
        onClick = onPickApps,
    )
    if (!granted) {
        SectionCardBody {
            InlineMessage(
                stringResource(Res.string.notification_capture_access_off),
                InlineMessageKind.WARNING,
                actionLabel = stringResource(Res.string.notification_capture_access_allow),
                onAction = access::openSettings,
            )
        }
    }
}

/** The disclosure shown before notification access is asked for; only Agree and continue turns capture on. */
@Composable
private fun NotificationCaptureDisclosure(
    onClose: () -> Unit,
    onAgree: () -> Unit,
) {
    TandemTaskSheet(visible = true, onDismissRequest = onClose, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.notification_capture_disclosure_title),
                    onClose = onClose,
                    leadingIcon = Lucide.Bell,
                )
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
                    TandemActionButton(
                        stringResource(Res.string.notification_capture_not_now),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.weight(1f),
                        onClick = onClose,
                    )
                    TandemActionButton(
                        stringResource(Res.string.notification_capture_agree),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.weight(1f),
                        icon = Lucide.Check,
                        onClick = onAgree,
                    )
                }
            },
        ) {
            listOf(
                Res.string.notification_capture_disclosure_reads,
                Res.string.notification_capture_disclosure_device,
                Res.string.notification_capture_disclosure_approve,
                Res.string.notification_capture_disclosure_access,
            ).forEach { BodyText(stringResource(it)) }
        }
    }
}

/** Every app that can be picked, searchable, each with its own switch; [onChange] gets the whole new choice. */
@Composable
private fun NotificationAppPicker(
    apps: List<NotificationSourceApp>,
    chosen: Set<String>,
    onClose: () -> Unit,
    onChange: (Set<String>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val firstChosen = remember { chosen }
    val needle = normalisedText(query.trim())
    val shown =
        apps
            .filter { it.label.containsText(needle) }
            .sortedByDescending { it.packageName in firstChosen }
    TandemTaskSheet(visible = true, onDismissRequest = onClose, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(stringResource(Res.string.notification_capture_apps), onClose = onClose) },
        ) {
            TextFieldCard(
                stringResource(Res.string.notification_capture_apps_search),
                query,
                { query = it },
                TextFieldOptions(leadingIcon = Lucide.Search),
            )
            if (shown.isEmpty()) BodyText(stringResource(Res.string.notification_capture_apps_empty))
            shown.forEach { app ->
                ToggleRow(app.label, app.packageName, app.packageName in chosen) { on ->
                    onChange(if (on) chosen + app.packageName else chosen - app.packageName)
                }
            }
        }
    }
}
