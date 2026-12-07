@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.api.client.BankIcon
import app.tandemforactual.api.client.BankIconFetcher
import app.tandemforactual.api.client.BankIcons
import app.tandemforactual.api.client.FileBankIconStore
import app.tandemforactual.ui.design.icons.LogoArtwork
import app.tandemforactual.ui.design.icons.LogoPainter
import app.tandemforactual.ui.design.icons.RecentCache
import app.tandemforactual.ui.design.icons.logoArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Bank icons from each bank's own website, set by the platform when it has somewhere to keep them. */
val LocalBankIcons = staticCompositionLocalOf<BankIcons?> { null }

/** Bank icons kept in [directory], downloaded with the platform's HTTP engine. */
fun bankIcons(
    directory: String,
    now: () -> Long,
): BankIcons = BankIcons(FileBankIconStore(directory), BankIconFetcher.connect(), now)

/**
 * The icon for a linked bank's domain while [download] is on: the saved copy straight away, then a quiet check that
 * downloads it when it's missing or a week old, swapping the picture only when the icon changed. Null when there is no
 * icon, so callers fall back to the icon pack.
 */
@Composable
internal fun rememberBankIcon(
    bankId: String?,
    download: Boolean,
): LogoPainter? {
    val icons = LocalBankIcons.current
    val known = remember(icons, bankId, download) { bankId?.takeIf { icons != null && download }?.let(bankArtworkCache::get) }
    val initial = remember(known) { known?.let { LogoPainter(it.artwork) } }
    val painter by produceState(initial, icons, bankId, download) {
        if (icons == null || bankId == null || !download) {
            value = null
            return@produceState
        }
        val saved = known ?: withContext(Dispatchers.Default) { runCatching { icons.cached(bankId)?.decoded() }.getOrNull() }
        saved?.let { bankArtworkCache.put(bankId, it) }
        value = saved?.let { LogoPainter(it.artwork) }
        val latest = withContext(Dispatchers.Default) { runCatching { icons.icon(bankId) }.getOrNull() }
        if (latest != null && !latest.bytes.contentEquals(saved?.bytes)) {
            withContext(Dispatchers.Default) { runCatching { latest.decoded() }.getOrNull() }?.let {
                bankArtworkCache.put(bankId, it)
                value = LogoPainter(it.artwork)
            }
        }
    }
    return painter
}

/**
 * Deletes the downloaded bank icons whenever downloading them is off. It waits for the saved settings, because until
 * they load [enabled] is only the default, and clearing then would throw away the icons on every launch.
 */
@Composable
internal fun ForgetBankIconsWhenOff(
    enabled: Boolean,
    settingsLoaded: Boolean,
) {
    val icons = LocalBankIcons.current
    LaunchedEffect(icons, enabled, settingsLoaded) {
        if (settingsLoaded && !enabled) {
            bankArtworkCache = RecentCache(BANK_ARTWORK_LIMIT)
            withContext(Dispatchers.Default) { runCatching { icons?.clear() } }
        }
    }
}

private class DecodedBankIcon(
    val bytes: ByteArray,
    val artwork: LogoArtwork,
)

/** The most recently shown bank icons, so scrolling back doesn't read and decode them again. Main thread only. */
private var bankArtworkCache = RecentCache<String, DecodedBankIcon>(BANK_ARTWORK_LIMIT)

private const val BANK_ARTWORK_LIMIT = 64

@OptIn(ExperimentalResourceApi::class)
private fun BankIcon.decoded(): DecodedBankIcon = DecodedBankIcon(bytes, bytes.decodeToImageBitmap().logoArtwork())
