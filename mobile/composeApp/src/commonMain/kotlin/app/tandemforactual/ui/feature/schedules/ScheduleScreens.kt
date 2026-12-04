@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal fun <T : Any> scheduleFieldErrorMessage(
    message: T?,
    messageField: String?,
    field: String,
): T? = message?.takeIf { messageField == field }
