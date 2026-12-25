package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_value_new_payee
import org.jetbrains.compose.resources.stringResource

/** What to call payee [id] when no name is known for it: never its temporary id. */
@Composable
internal fun unnamedPayee(id: String): String =
    if (id.startsWith(LOCAL_PAYEE_ID_PREFIX)) {
        stringResource(Res.string.sync_value_new_payee)
    } else {
        id
    }
