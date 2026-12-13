package app.tandemforactual.ui.core.security

import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.security_lock_after_15_minutes
import app.tandemforactual.ui.generated.resources.security_lock_after_1_minute
import app.tandemforactual.ui.generated.resources.security_lock_after_5_minutes
import app.tandemforactual.ui.generated.resources.security_lock_after_immediately
import org.jetbrains.compose.resources.StringResource

/** How long Tandem may stay in the background before the device lock covers it again. */
enum class AppLockDelay(
    val millis: Long,
    internal val label: StringResource,
) {
    IMMEDIATELY(0L, Res.string.security_lock_after_immediately),
    ONE_MINUTE(millis = MILLIS_PER_MINUTE, label = Res.string.security_lock_after_1_minute),
    FIVE_MINUTES(millis = 300_000L, label = Res.string.security_lock_after_5_minutes),
    FIFTEEN_MINUTES(millis = 900_000L, label = Res.string.security_lock_after_15_minutes),
    ;

    companion object {
        fun restore(name: String?): AppLockDelay? = entries.firstOrNull { it.name == name }
    }
}
