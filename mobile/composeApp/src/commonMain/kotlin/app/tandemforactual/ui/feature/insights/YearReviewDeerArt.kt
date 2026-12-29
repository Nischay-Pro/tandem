package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.sceneryShade

/** One reindeer around [at] at [stride]: far legs, body, near legs, head. Everything is in dp, facing right. */
internal fun DrawScope.drawReindeer(
    at: Float,
    stride: Float,
    dark: Boolean,
    lead: Boolean,
    alpha: Float,
) {
    translate(at, yearReviewBob(stride)) {
        rotate(yearReviewPitch(stride), Offset.Zero) {
            val coat = TandemIllustrationColors.kraftShade
            val far = (stride - FAR_LAG).mod(1f)
            drawLeg(HIND_HIP + FAR_SHIFT, far, front = false, farCoat, alpha)
            drawLeg(FRONT_HIP + FAR_SHIFT, far, front = true, farCoat, alpha)
            drawPath(deerTail, TandemIllustrationColors.cream, alpha)
            drawPath(deerBody, coat, alpha)
            drawLeg(HIND_HIP, stride, front = false, coat, alpha)
            drawLeg(FRONT_HIP, stride, front = true, coat, alpha)
            rotate(yearReviewNod(stride), NECK_ROOT) { drawHead(dark, lead, alpha) }
        }
    }
}

private fun DrawScope.drawLeg(
    hip: Offset,
    stride: Float,
    front: Boolean,
    color: Color,
    alpha: Float,
) {
    val knee = hip + yearReviewKnee(stride, front)
    val thigh = yearReviewThigh(stride, front)
    val bend = yearReviewBend(stride, front)
    translate(hip.x, hip.y) { rotate(-thigh, Offset.Zero) { drawPath(deerThigh, color, alpha) } }
    translate(knee.x, knee.y) {
        rotate(-(thigh + if (front) -bend else bend), Offset.Zero) {
            drawPath(deerShin, color, alpha)
            drawPath(deerHoof, hoofColor, alpha)
        }
    }
}

private fun DrawScope.drawHead(
    dark: Boolean,
    lead: Boolean,
    alpha: Float,
) {
    val coat = TandemIllustrationColors.kraftShade
    val antler = if (dark) TandemIllustrationColors.kraftLight else TandemIllustrationColors.wood
    roundLine(Offset(x = 14f, y = -14f), Offset(x = 12f, y = -18.5f), antler, ANTLER, alpha)
    roundLine(Offset(x = 12f, y = -18.5f), Offset(x = 12.5f, y = -22.5f), antler, ANTLER, alpha)
    roundLine(Offset(x = 12f, y = -18.5f), Offset(x = 8.5f, y = -21f), antler, ANTLER, alpha)
    roundLine(Offset(x = 15.5f, y = -14f), Offset(x = 17f, y = -18f), antler, ANTLER, alpha)
    roundLine(Offset(x = 17f, y = -18f), Offset(x = 20f, y = -20f), antler, ANTLER, alpha)
    roundLine(Offset(x = 17f, y = -18f), Offset(x = 16.5f, y = -21.5f), antler, ANTLER, alpha)
    drawPath(deerNeck, coat, alpha)
    drawPath(deerEar, TandemIllustrationColors.wood, alpha)
    drawPath(deerHead, coat, alpha)
    drawCircle(hoofColor, radius = 0.8f, center = Offset(x = 16.8f, y = -11.8f), alpha = alpha)
    if (lead) {
        drawCircle(TandemIllustrationColors.red, radius = 1.7f, center = Offset(x = 22.2f, y = -10f), alpha = alpha)
    } else {
        drawCircle(hoofColor, radius = 1f, center = Offset(x = 22f, y = -10f), alpha = alpha)
    }
}

internal fun DrawScope.roundLine(
    from: Offset,
    to: Offset,
    color: Color,
    width: Float,
    alpha: Float,
) = drawLine(color, from, to, width, StrokeCap.Round, alpha = alpha)

/** A shape from [data] in SVG path notation, in dp around the middle of the deer's body. */
private fun outline(data: String): Path = PathParser().parsePathString(data).toPath()

private val deerBody by lazy {
    outline(
        "M-11,-2.5 C-10.5,-6 -6,-5.8 -3,-4.2 C0,-3.2 4,-4.8 7.5,-4.6 C11,-4.4 12,-1 11,1.5 " +
            "C9.8,4.8 5.5,5.6 2.5,4.2 C-0.5,2.6 -3.5,2.4 -6,3.4 C-9.5,4.6 -12,1 -11,-2.5 Z",
    )
}
private val deerNeck by lazy {
    outline(
        "M5,-3.5 C8,-6 10.5,-9 12.5,-12.5 C13.5,-13.5 15,-13 15.8,-11.5 C14,-8 13,-4 11,0 C9,0 6,-1 5,-3.5 Z",
    )
}
private val deerHead by lazy {
    outline(
        "M12,-11.5 C12,-15 16,-15 18,-13 C20,-12 22.5,-11.2 22.5,-9.8 C22.5,-8.4 20.5,-8.2 18.5,-8.8 " +
            "C15,-8.6 12,-9 12,-11.5 Z",
    )
}
private val deerTail by lazy {
    outline(
        "M-10,-3.5 C-11,-6.5 -13,-7.5 -14.5,-6.8 C-14,-4.5 -12.5,-3 -10.5,-1.8 C-10.4,-2.4 -10.2,-3 -10,-3.5 Z",
    )
}
private val deerEar by lazy {
    outline(
        "M13,-13.5 C11,-14 10,-15.5 9.8,-16.5 C11.8,-16.8 13.5,-15.8 14.2,-14.2 C13.8,-14 13.4,-13.7 13,-13.5 Z",
    )
}
private val deerThigh by lazy {
    outline(
        "M-2.1,0 C-2,3 -1,6 -0.9,8 C-0.9,9 0.9,9 0.9,8 C1.1,6 2.1,3 2.1,0 C2.1,-2.6 -2.1,-2.6 -2.1,0 Z",
    )
}
private val deerShin by lazy {
    outline(
        "M-0.95,0 C-0.8,3 -0.6,6 -0.6,7 C-0.6,7.4 0.6,7.4 0.6,7 C0.6,5 0.9,2 0.95,0 " +
            "C0.95,-1.2 -0.95,-1.2 -0.95,0 Z",
    )
}
private val deerHoof by lazy {
    outline(
        "M-0.8,6.8 C-0.8,6.8 0.8,6.8 0.8,6.8 C1,7.6 1.4,8.3 1.5,8.8 C0.5,9 -0.5,9 -1.1,8.8 " +
            "C-1,8 -0.9,7.4 -0.8,6.8 Z",
    )
}

private val farCoat = lerp(TandemIllustrationColors.wood, sceneryShade, FAR_SHADE)
private val hoofColor = lerp(TandemIllustrationColors.wood, sceneryShade, HOOF_SHADE)
private val FRONT_HIP = Offset(6.5f, 1.5f)
private val HIND_HIP = Offset(-7.5f, 0.5f)
private val FAR_SHIFT = Offset(-2f, -0.8f)
private val NECK_ROOT = Offset(8f, -3f)

private const val FAR_LAG = 0.17f
private const val FAR_SHADE = 0.28f
private const val HOOF_SHADE = 0.55f
private const val ANTLER = 1.2f
