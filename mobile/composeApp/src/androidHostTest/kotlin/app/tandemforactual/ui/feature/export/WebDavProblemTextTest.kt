package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_webdav_insecure_address
import app.tandemforactual.ui.generated.resources.backup_webdav_sign_in_rejected
import kotlin.test.Test
import kotlin.test.assertEquals

class WebDavProblemTextTest {
    @Test
    fun everyProblemHasItsOwnMessage() {
        assertEquals(uiText(Res.string.backup_webdav_sign_in_rejected), webDavProblemText(WebDavProblem.SIGN_IN_REJECTED))
        assertEquals(uiText(Res.string.backup_webdav_insecure_address), webDavProblemText(WebDavProblem.INSECURE_ADDRESS))
        val messages = WebDavProblem.entries.map(::webDavProblemText)
        assertEquals(WebDavProblem.entries.size, messages.toSet().size)
    }
}
