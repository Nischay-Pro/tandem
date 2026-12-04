package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_key_bank_permission
import app.tandemforactual.ui.generated.resources.session_api_key_budget_access
import app.tandemforactual.ui.generated.resources.session_api_key_not_allowed
import kotlin.test.Test
import kotlin.test.assertEquals

class ApiKeyFailureMessageTest {
    private fun message(code: String) =
        apiFailureMessage(code, 403, ApiFailureContext.SIGN_IN, "fallback".asUiText(), deviceOffline = false)

    @Test
    fun whatAnApiKeyCantDoIsExplainedRatherThanReadAsAnExpiredSignIn() {
        assertEquals(uiText(Res.string.session_api_key_not_allowed), message("api_key_not_allowed"))
        assertEquals(uiText(Res.string.session_api_key_bank_permission), message("permission_denied"))
        assertEquals(uiText(Res.string.session_api_key_budget_access), message("file_access_denied"))
    }
}
