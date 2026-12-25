package app.tandemforactual.wear.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight

/** Says how many entries an unlink cleared before the phone had them, until tapped away. */
internal fun TransformingLazyColumnScope.lostItem(
    link: GlanceLink,
    spec: TransformationSpec,
) {
    val line = link.lost ?: return
    item {
        FilledTonalButton(
            onClick = link.dismissLost,
            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
            transformation = SurfaceTransformation(spec),
            label = { Text(line, maxLines = Int.MAX_VALUE) },
        )
    }
}

/** Says why the phone turned an entry down, until tapped away. */
internal fun TransformingLazyColumnScope.refusedItem(
    link: GlanceLink,
    spec: TransformationSpec,
) {
    val line = link.refused ?: return
    item {
        FilledTonalButton(
            onClick = link.dismissRefused,
            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
            transformation = SurfaceTransformation(spec),
            label = { Text(line, maxLines = Int.MAX_VALUE) },
        )
    }
}
