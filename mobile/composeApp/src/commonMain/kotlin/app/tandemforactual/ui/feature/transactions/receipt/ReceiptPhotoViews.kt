@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalResourceApi::class)

package app.tandemforactual.ui.feature.transactions.receipt

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.HeaderMenuAction
import app.tandemforactual.ui.app.TandemHeaderMenu
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_icon_choose_photo
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_hidden
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_view
import app.tandemforactual.ui.generated.resources.transactions_take_photo
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** [jpeg] decoded off the main thread, or null while it decodes or when it can't be read. */
@Composable
internal fun rememberReceiptPhotoImage(jpeg: ByteArray?): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, jpeg) {
        value = jpeg?.let { withContext(Dispatchers.Default) { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
    }
    return image
}

/** Opens the camera or photo library for a receipt, or goes straight to the library on devices without a camera. */
internal class ReceiptPhotoSource(
    private val scanner: ReceiptScanner,
) {
    var showMenu by mutableStateOf(false)

    fun start() {
        if (scanner.canTakePhoto) showMenu = true else scanner.choosePhoto()
    }

    @Composable
    fun Menu() {
        TandemHeaderMenu(expanded = showMenu, onDismiss = { showMenu = false }) {
            HeaderMenuAction(Lucide.Camera, stringResource(Res.string.transactions_take_photo)) {
                showMenu = false
                scanner.takePhoto()
            }
            HeaderMenuAction(Lucide.Image, stringResource(Res.string.account_icon_choose_photo)) {
                showMenu = false
                scanner.choosePhoto()
            }
        }
    }
}

/**
 * A receipt photo as a tile that opens it full screen. While amounts are hidden the photo is covered until tapped, since
 * a receipt shows what was spent.
 */
@Composable
internal fun ReceiptPhotoTile(
    photo: ImageBitmap?,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    onOpen: (ImageBitmap) -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    var revealed by remember(hidden) { mutableStateOf(!hidden) }
    Box(
        modifier
            .clip(shape)
            .background(palette.raised)
            .border(1.dp, palette.border, shape)
            .clickable(enabled = photo != null, onClickLabel = stringResource(Res.string.transactions_receipt_photo_view)) {
                if (!revealed) revealed = true else photo?.let(onOpen)
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(photo to revealed, animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS)) { (image, shown) ->
            when {
                image == null -> {
                    Icon(Lucide.ReceiptText, null, Modifier.size(TandemIconSize.large), tint = palette.muted)
                }

                !shown -> {
                    Column(
                        Modifier.padding(TandemSpacing.large),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    ) {
                        Icon(Lucide.EyeOff, null, Modifier.size(TandemIconSize.large), tint = palette.muted)
                        Text(
                            stringResource(Res.string.transactions_receipt_photo_hidden),
                            color = palette.muted,
                            fontSize = TandemTypography.compactBody,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    Image(
                        image,
                        contentDescription = stringResource(Res.string.transactions_receipt_photo_view),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

/** The receipt over the whole screen: pinch to zoom, drag to look around, double tap to zoom in or back out. */
@Composable
internal fun ReceiptPhotoViewer(
    photo: ImageBitmap?,
    onDismiss: () -> Unit,
) {
    var shown by remember { mutableStateOf(photo) }
    if (photo != null) shown = photo
    TandemTaskSheet(visible = photo != null, onDismissRequest = onDismiss, onDismissed = {}, fullScreen = true, floatsWithRoom = false) {
        Column(
            Modifier.fillMaxSize().padding(TandemSpacing.large),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            shown?.let { ZoomableReceipt(it, Modifier.weight(1f).fillMaxWidth()) }
            TandemActionButton(stringResource(Res.string.common_close), TandemActionButtonTone.NEUTRAL, onClick = onDismiss)
        }
    }
}

@Composable
private fun ZoomableReceipt(
    photo: ImageBitmap,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = tandemReduceMotion
    val scale = remember(photo) { Animatable(1f) }
    val offset = remember(photo) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun bounded(
        value: Offset,
        zoom: Float,
    ) = Offset(
        value.x.coerceIn(-size.width * (zoom - 1) / 2, size.width * (zoom - 1) / 2),
        value.y.coerceIn(-size.height * (zoom - 1) / 2, size.height * (zoom - 1) / 2),
    )
    Image(
        photo,
        contentDescription = stringResource(Res.string.transactions_receipt_photo_view),
        contentScale = ContentScale.Fit,
        modifier =
            modifier
                .clip(RoundedCornerShape(TandemShapes.medium))
                .onSizeChanged { size = it }
                .pointerInput(photo) {
                    detectTapGestures(
                        onDoubleTap = {
                            val target = if (scale.value > 1f) 1f else DOUBLE_TAP_ZOOM
                            val spec = tandemMotionSpec<Float>(reduceMotion, TandemMotion.CONTROL_MILLIS)
                            scope.launch { scale.animateTo(target, spec) }
                            scope.launch { offset.animateTo(Offset.Zero, tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) }
                        },
                    )
                }.pointerInput(photo) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale.value * zoom).coerceIn(1f, MAX_ZOOM)
                        scope.launch {
                            scale.snapTo(next)
                            offset.snapTo(bounded(offset.value + pan, next))
                        }
                    }
                }.graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    translationX = offset.value.x
                    translationY = offset.value.y
                },
    )
}
