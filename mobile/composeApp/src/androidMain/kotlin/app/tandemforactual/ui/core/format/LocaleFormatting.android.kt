package app.tandemforactual.ui.core.format

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.text.Format
import java.text.SimpleDateFormat
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

private const val NOON_HOUR = 12

internal data class FormatKey(
    val kind: String,
    val locale: Locale,
    val zone: String? = null,
    val detail: String? = null,
    val digits: Int = 0,
)

private val cachedFormats =
    object : ThreadLocal<MutableMap<FormatKey, Format>>() {
        override fun initialValue(): MutableMap<FormatKey, Format> = mutableMapOf()
    }

@Suppress("UNCHECKED_CAST")
internal fun <T : Format> cachedFormat(
    key: FormatKey,
    create: () -> T,
): T = requireNotNull(cachedFormats.get()).getOrPut(key, create) as T

internal fun defaultZone(): String = TimeZone.getDefault().id

@Composable
@Suppress("DEPRECATION")
internal actual fun platformAppVersionName(): String {
    val context = LocalContext.current
    val packageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
    return packageInfo.versionName.orEmpty()
}

internal fun patternFormat(
    pattern: String,
    locale: Locale,
    gregorian: Boolean = false,
): SimpleDateFormat =
    cachedFormat(FormatKey("pattern", locale, defaultZone(), pattern, if (gregorian) 1 else 0)) {
        SimpleDateFormat(pattern, locale).apply { if (gregorian) calendar = GregorianCalendar(locale) }
    }

internal fun calendarDate(
    year: Int,
    month: Int,
    day: Int,
): Date =
    GregorianCalendar(Locale.getDefault())
        .apply {
            clear()
            set(year, month - 1, day, NOON_HOUR, 0, 0)
        }.time
