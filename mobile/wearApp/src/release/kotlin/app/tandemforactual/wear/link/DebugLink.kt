package app.tandemforactual.wear.link

import android.content.Context
import app.tandemforactual.watch.link.LinkTransport

/** Release builds reach the phone over Bluetooth only. */
internal val debugLinkTransport: ((Context) -> LinkTransport?)? = null
