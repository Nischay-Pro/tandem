package app.tandemforactual.android

import kotlin.math.ceil

/** Every character is 0.6 em wide and every line 1.2 em tall, scaled like a font size setting. */
internal class FixedWidthMeasure(
    private val fontScale: Float,
) : WidgetTextMeasure {
    override fun widthDp(
        text: String,
        sp: Float,
        bold: Boolean,
    ): Float = text.length * sp * fontScale * 0.6f

    override fun heightDp(
        text: String,
        sp: Float,
        bold: Boolean,
        widthDp: Float,
    ): Float = maxOf(1f, ceil(widthDp(text, sp, bold) / widthDp)) * sp * fontScale * 1.2f
}
