package app.tandemforactual.ui.core.platform

/** Milliseconds since the device started, asleep or not. Changing the date or time doesn't move it. */
internal expect fun elapsedMillisSinceBoot(): Long
