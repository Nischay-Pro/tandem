@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.platform.LocalAppOnScreen
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowAction
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.session_sentence_pair
import app.tandemforactual.ui.generated.resources.watch_link_a_watch
import app.tandemforactual.ui.generated.resources.watch_link_cancel
import app.tandemforactual.ui.generated.resources.watch_link_forget
import app.tandemforactual.ui.generated.resources.watch_link_forget_message
import app.tandemforactual.ui.generated.resources.watch_link_forget_named
import app.tandemforactual.ui.generated.resources.watch_link_forget_title
import app.tandemforactual.ui.generated.resources.watch_link_last_connected
import app.tandemforactual.ui.generated.resources.watch_link_linked_on
import app.tandemforactual.ui.generated.resources.watch_link_list_failed
import app.tandemforactual.ui.generated.resources.watch_link_never_connected
import app.tandemforactual.ui.generated.resources.watch_link_none
import app.tandemforactual.ui.generated.resources.watch_link_note
import app.tandemforactual.ui.generated.resources.watch_link_try_again
import app.tandemforactual.ui.generated.resources.watch_link_unlink
import app.tandemforactual.ui.generated.resources.watch_link_unlink_failed
import app.tandemforactual.ui.generated.resources.watch_link_unlink_message
import app.tandemforactual.ui.generated.resources.watch_link_unlink_named
import app.tandemforactual.ui.generated.resources.watch_link_unlink_title
import app.tandemforactual.ui.generated.resources.watch_link_unlinking
import app.tandemforactual.ui.generated.resources.watch_linked_watches
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Unlink
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.X
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The watches linked to this device over Bluetooth, with Unlink on each and Link a watch below. A watch unlinked here
 * stays listed until it hears it, with Forget now to stop waiting.
 */
@Composable
internal fun LinkedWatchesSection(
    linking: WatchLinking,
    nowEpochMs: Long,
) {
    val watches = remember(linking) { LinkedWatches(linking) }
    val scope = rememberCoroutineScope()
    var linkingOpen by rememberSaveable { mutableStateOf(false) }
    var unlinking by remember { mutableStateOf<WatchListing?>(null) }
    val onScreen = LocalAppOnScreen.current
    LaunchedEffect(watches) { watches.load() }
    LaunchedEffect(watches, onScreen, linkingOpen) { if (onScreen && !linkingOpen) watches.refreshWhileWaiting() }
    SectionCard(stringResource(Res.string.watch_linked_watches)) {
        LinkedWatchRows(watches.state, nowEpochMs, onUnlink = { unlinking = it }) { scope.launch { watches.load() } }
        SectionCardBody {
            AnimatedReveal(watches.unlinkFailed) {
                InlineMessage(stringResource(Res.string.watch_link_unlink_failed), InlineMessageKind.ERROR)
            }
            val note = stringResource(Res.string.watch_link_note)
            val noWatches = (watches.state as? LinkedWatchesState.Loaded)?.watches?.isEmpty() == true
            InlineMessage(
                if (noWatches) stringResource(Res.string.session_sentence_pair, stringResource(Res.string.watch_link_none), note) else note,
                InlineMessageKind.INFO,
            )
            TandemActionButton(
                stringResource(Res.string.watch_link_a_watch),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.Link,
            ) { linkingOpen = true }
        }
    }
    WatchLinkSheet(
        visible = linkingOpen,
        linking = linking,
        onLinked = { scope.launch { watches.load() } },
        onDismiss = { linkingOpen = false },
    )
    unlinking?.let { watch ->
        val forget = watch.unlinking
        DestructiveConfirmationDialog(
            title = stringResource(if (forget) Res.string.watch_link_forget_title else Res.string.watch_link_unlink_title, watch.name),
            message = stringResource(if (forget) Res.string.watch_link_forget_message else Res.string.watch_link_unlink_message),
            confirmLabel = stringResource(if (forget) Res.string.watch_link_forget else Res.string.watch_link_unlink),
            dismissLabel = stringResource(Res.string.watch_link_cancel),
            onDismissRequest = { unlinking = null },
        ) {
            unlinking = null
            scope.launch { if (forget) watches.forget(watch.id) else watches.unlink(watch.id) }
        }
    }
}

@Composable
private fun LinkedWatchRows(
    state: LinkedWatchesState,
    nowEpochMs: Long,
    onUnlink: (WatchListing) -> Unit,
    onReload: () -> Unit,
) {
    if (state is LinkedWatchesState.Failed) {
        SectionCardBody {
            InlineMessage(
                stringResource(Res.string.watch_link_list_failed),
                InlineMessageKind.ERROR,
                actionLabel = stringResource(Res.string.watch_link_try_again),
                onAction = onReload,
            )
        }
    }
    if (state is LinkedWatchesState.Loaded) {
        state.watches.forEachIndexed { index, watch ->
            if (index > 0) DividerLine()
            LinkedWatchRow(watch, nowEpochMs) { onUnlink(watch) }
        }
    }
}

@Composable
private fun LinkedWatchRow(
    watch: WatchListing,
    nowEpochMs: Long,
    onUnlink: () -> Unit,
) {
    val templates = syncMomentFormatTemplates()
    val linked = stringResource(Res.string.watch_link_linked_on, formatDateAtEpochMilliseconds(watch.linkedAtEpochMs))
    val connected =
        watch.lastConnectedAtEpochMs?.let {
            stringResource(Res.string.watch_link_last_connected, formatMomentAtEpochMilliseconds(it, nowEpochMs, templates))
        } ?: stringResource(Res.string.watch_link_never_connected)
    val action =
        if (watch.unlinking) {
            ListRowAction(Lucide.X, stringResource(Res.string.watch_link_forget_named, watch.name), onClick = onUnlink)
        } else {
            ListRowAction(Lucide.Unlink, stringResource(Res.string.watch_link_unlink_named, watch.name), onClick = onUnlink)
        }
    val detail =
        if (watch.unlinking) {
            stringResource(Res.string.watch_link_unlinking)
        } else {
            stringResource(Res.string.session_dot_pair, linked, connected)
        }
    ListRow(
        watch.name,
        detail,
        leading = RowLeading.Icon(Lucide.Watch),
        options = ListRowOptions(showChevron = false, trailingAction = action),
    )
}
