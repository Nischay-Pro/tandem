@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.receipt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.backProgress
import app.tandemforactual.ui.design.theme.rememberBackProgress
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.transactions_receipt_finding
import app.tandemforactual.ui.generated.resources.transactions_receipt_reading
import app.tandemforactual.ui.generated.resources.transactions_receipt_reading_progress
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import org.jetbrains.compose.resources.stringResource

/** Covers the form while a receipt is read: the photo with a light sweeping down it, like a scanner bar, and a way to stop. */
@Composable
internal fun ReceiptScanOverlay(
    visible: Boolean,
    preview: ImageBitmap?,
    onCancel: () -> Unit,
) {
    var shown by remember { mutableStateOf(preview) }
    if (preview != null) shown = preview
    val reduceMotion = tandemReduceMotion
    val back = rememberBackProgress(visible)
    TandemBackHandler(enabled = visible, onBack = onCancel, onBackProgress = back::update)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)),
        exit = fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS)),
    ) {
        val palette = tandemPalette
        val reading = stringResource(Res.string.transactions_receipt_reading)
        val readingProgress = stringResource(Res.string.transactions_receipt_reading_progress)
        val finding = stringResource(Res.string.transactions_receipt_finding)
        Box(
            Modifier
                .fillMaxSize()
                .backProgress(back)
                .background(palette.background.copy(alpha = 0.94f))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = reading
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.padding(TandemSpacing.extraLarge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.large),
            ) {
                ReceiptScanPreview(shown, reduceMotion)
                Text(readingProgress, color = palette.text, fontSize = TandemTypography.cardTitle, fontWeight = FontWeight.SemiBold)
                Text(finding, color = palette.muted, fontSize = TandemTypography.compactBody)
                TandemActionButton(stringResource(Res.string.setup_cancel), TandemActionButtonTone.NEUTRAL, onClick = onCancel)
            }
        }
    }
}

/** The receipt photo, or a receipt icon until it arrives, with the scanner bar sweeping over it. */
@Composable
private fun ReceiptScanPreview(
    image: ImageBitmap?,
    reduceMotion: Boolean,
) {
    val palette = tandemPalette
    val sweep = rememberInfiniteTransition(label = "receipt-sweep")
    val progress by sweep.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(1_600, easing = LinearEasing), RepeatMode.Reverse),
        label = "receipt-sweep-progress",
    )
    val shape = RoundedCornerShape(TandemShapes.large)
    androidx.compose.animation.AnimatedVisibility(
        visible = true,
        enter = scaleIn(tandemMotionSpec(reduceMotion, TandemMotion.ROUTE_MILLIS), initialScale = 0.92f),
    ) {
        Box(
            Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .aspectRatio(receiptAspectRatio(image))
                .clip(shape)
                .background(palette.surface)
                .border(1.dp, palette.border, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Lucide.ReceiptText, null, Modifier.fillMaxHeight(PLACEHOLDER_ICON_HEIGHT).aspectRatio(1f), tint = palette.muted)
            }
            if (!reduceMotion) ScanLine(palette.accent, progress)
        }
    }
}

private fun receiptAspectRatio(image: ImageBitmap?): Float =
    image
        ?.takeIf { it.width > 0 && it.height > 0 }
        ?.let { it.width.toFloat() / it.height }
        ?.coerceIn(MIN_RECEIPT_ASPECT, MAX_RECEIPT_ASPECT)
        ?: DEFAULT_RECEIPT_ASPECT

/** The sweeping line and glow over the receipt while it's read. */
@Composable
private fun ScanLine(
    accent: Color,
    progress: Float,
) {
    Canvas(Modifier.fillMaxSize()) {
        val y = size.height * progress
        val glow = size.height * 0.18f
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.28f)), startY = y - glow, endY = y),
            topLeft = Offset(0f, (y - glow).coerceAtLeast(0f)),
            size =
                androidx.compose.ui.geometry
                    .Size(size.width, glow.coerceAtMost(y)),
        )
        drawLine(accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx())
    }
}

private const val PLACEHOLDER_ICON_HEIGHT = 0.3f
private const val MIN_RECEIPT_ASPECT = 0.4f
private const val MAX_RECEIPT_ASPECT = 1.2f
private const val DEFAULT_RECEIPT_ASPECT = 0.62f
