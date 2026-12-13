@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.platform.rememberSquarePhotoPicker
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.IconPickerSheet
import app.tandemforactual.ui.core.ui.accountIconFor
import app.tandemforactual.ui.core.ui.accountIconLibrary
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.thesvgIconResourceForChoice
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.accountPhotoKey
import app.tandemforactual.ui.design.rows.encodeAccountPhoto
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_icon_choose_photo
import app.tandemforactual.ui.generated.resources.account_icon_chosen
import app.tandemforactual.ui.generated.resources.account_icon_photo
import app.tandemforactual.ui.generated.resources.account_icon_photo_details
import app.tandemforactual.ui.generated.resources.account_icon_photo_error
import app.tandemforactual.ui.generated.resources.account_icon_remove_photo
import app.tandemforactual.ui.generated.resources.account_icon_title
import app.tandemforactual.ui.generated.resources.icon_picker_automatic
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The account's icon in its options, and a sheet to pick another symbol or go back to the usual one. */
@Composable
internal fun AccountIconPicker(
    account: LiveAccountSummary,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val picked = mobileSession.planning.accountIcons[account.id]
    var choosing by remember(account.id) { mutableStateOf(false) }
    var photoFailed by remember(account.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val photoKey = accountPhotoKey(state.selectedBudgetId, account.id)
    val hasPhoto = photoKey in state.accountPhotos
    val choosePhoto =
        rememberSquarePhotoPicker { jpeg ->
            photoFailed = jpeg == null
            if (jpeg != null) {
                state.accountPhotos += photoKey to encodeAccountPhoto(jpeg)
                choosing = false
            }
        }

    fun choose(icon: String?) {
        choosing = false
        scope.launch { mobileSession.planning.saveAccountIcon(state.selectedBudgetId, account.id, icon) }
    }
    AccountIconRow(account, picked, hasPhoto, onClick = { choosing = true }.takeUnless { state.readOnlyMode })
    IconPickerSheet(
        visible = choosing,
        itemName = account.name,
        choices = accountIconLibrary,
        selectedKey = picked,
        automaticIcon = accountTypeIcon(account.name, account.kind),
        tint = null,
        onPick = ::choose,
        onDismiss = { choosing = false },
    ) {
        if (photoFailed) InlineMessage(stringResource(Res.string.account_icon_photo_error), InlineMessageKind.ERROR)
        if (hasPhoto) Text(stringResource(Res.string.account_icon_photo_details), color = tandemPalette.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            TandemActionButton(
                stringResource(Res.string.account_icon_choose_photo),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f),
                icon = Lucide.Image,
                onClick = choosePhoto,
            )
            if (hasPhoto) {
                TandemActionButton(
                    stringResource(Res.string.account_icon_remove_photo),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f),
                ) {
                    state.accountPhotos -= photoKey
                }
            }
        }
    }
}

@Composable
private fun AccountIconRow(
    account: LiveAccountSummary,
    picked: String?,
    hasPhoto: Boolean,
    onClick: (() -> Unit)?,
) {
    val pickedArtwork = thesvgIconResourceForChoice(picked)
    SurfaceCard {
        ListRow(
            stringResource(Res.string.account_icon_title),
            when {
                hasPhoto -> stringResource(Res.string.account_icon_photo)
                picked == null -> stringResource(Res.string.icon_picker_automatic)
                else -> stringResource(Res.string.account_icon_chosen)
            },
            leading =
                pickedArtwork?.let { RowLeading.Merchant(it, accountTypeIcon(account.name, account.kind)) }
                    ?: RowLeading.Icon(accountIconFor(picked) ?: accountTypeIcon(account.name, account.kind)),
            onClick = onClick,
        )
    }
}
