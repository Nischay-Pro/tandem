@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_beta_notice
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RetirementBetaNotice() {
    InlineMessage(stringResource(Res.string.retirement_beta_notice), InlineMessageKind.WARNING)
}
