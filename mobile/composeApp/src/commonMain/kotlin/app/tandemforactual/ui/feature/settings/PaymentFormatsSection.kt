@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.uuid.Uuid

/** The user's own patterns for payment messages shared into Tandem, tried before the built-in formats. */
@Composable
internal fun PaymentFormatsSection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val formats = mobileSession.planning.paymentFormats
    var editing by remember(state.selectedBudgetId) { mutableStateOf<CustomPaymentFormat?>(null) }
    SectionCard(
        "Payment message formats",
        detail =
            "Teach Tandem your bank’s payment messages by marking the amount, payee and other parts of one example. " +
                "Tried before the built-in formats.",
    ) {
        formats.forEach { format ->
            ListRow(
                format.name.ifBlank { "Untitled format" },
                subtitle = format.sample.take(SAMPLE_PREVIEW),
                onClick = { editing = format },
            )
            DividerLine()
        }
        SectionCardBody {
            TandemActionButton(
                "Add a format",
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Plus,
                enabled = !state.readOnlyMode,
            ) {
                editing = CustomPaymentFormat(Uuid.random().toString(), "", "", "")
            }
        }
    }
    editing?.let { format ->
        val existing = formats.any { it.id == format.id }
        PaymentFormatSheet(format, existing, state, mobileSession) { editing = null }
    }
}

private const val SAMPLE_PREVIEW = 60
