package app.tandemforactual.ui.design.buttons

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics

/** Tells screen readers a button is busy while [loading]. */
internal fun Modifier.busySemantics(loading: Boolean): Modifier =
    if (loading) semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate } else this
