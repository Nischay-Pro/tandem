package app.tandemforactual.ui.core.state

/** Saved settings lock editing: the user's "Lock editing", or an Actual server Tandem no longer supports. */
internal fun editingLocked(preferences: Map<String, String?>): Boolean =
    preferences["readOnlyMode"] == "true" || actualUnsupportedSaved(preferences)

/** The saved settings say Tandem no longer supports the server's Actual release. */
internal fun actualUnsupportedSaved(preferences: Map<String, String?>): Boolean = preferences["actualUnsupported"] == "true"
