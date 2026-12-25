package app.tandemforactual.ui.app

import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.ui.core.link

/** The screen a tap on an alert of this kind opens. */
val AlertKind.target: QuickAction
    get() = checkNotNull(QuickAction.fromLink(link)) { "No screen for $name" }
