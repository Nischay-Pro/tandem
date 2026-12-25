@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration

/** Whether a finger is dragging or a wheel is turning anywhere on screen, so nothing pulls a page back while the person scrolls it. */
@Stable
internal class PersonScroll {
    var scrolling by mutableStateOf(false)
        internal set
}

internal val LocalPersonScroll = staticCompositionLocalOf { PersonScroll() }

/** Watches every pointer in its own window without consuming any, and keeps [LocalPersonScroll] up to date for [content]. */
@Composable
internal fun ProvidePersonScroll(content: @Composable () -> Unit) {
    val person = remember { PersonScroll() }
    val slop = LocalViewConfiguration.current.touchSlop
    CompositionLocalProvider(LocalPersonScroll provides person) {
        Box(
            Modifier.pointerInput(slop) {
                awaitPointerEventScope {
                    var down: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: continue
                        when {
                            event.type == PointerEventType.Scroll -> {
                                person.scrolling = true
                            }

                            !change.pressed -> {
                                down = null
                                person.scrolling = false
                            }

                            down == null -> {
                                down = change.position
                            }

                            (change.position - down).getDistance() > slop -> {
                                person.scrolling = true
                            }
                        }
                    }
                }
            },
            propagateMinConstraints = true,
            content = { content() },
        )
    }
}
