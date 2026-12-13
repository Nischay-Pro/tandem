package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.BUDGET_PASSWORD_ATTEMPTS_EXCEEDED
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.BUDGET_PASSWORD_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_URL_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_queue_restore_failed
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val BUDGET_QUEUE_RESTORE_ERROR = uiText(Res.string.session_budget_queue_restore_failed)

internal fun budgetCacheOwner(
    serverUrl: String,
    principalId: String,
): String =
    buildJsonObject {
        put(SERVER_URL_KEY, serverUrl.trim().trimEnd('/'))
        put("principalId", principalId)
    }.toString()

internal val BUDGET_PASSWORD_ERROR_CODES =
    setOf(BUDGET_PASSWORD_REQUIRED_ERROR_CODE, BUDGET_PASSWORD_INCORRECT_ERROR_CODE, BUDGET_PASSWORD_ATTEMPTS_EXCEEDED)
