package app.tandemforactual.data.planning

import java.text.Normalizer

internal actual fun String.composedForm(): String = Normalizer.normalize(this, Normalizer.Form.NFC)

internal actual fun String.decomposedForm(): String = Normalizer.normalize(this, Normalizer.Form.NFD)
