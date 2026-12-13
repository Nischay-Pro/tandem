package app.tandemforactual.ui.app

internal class Handoff<T : Any> {
    private var value: T? = null

    fun put(next: T?) {
        value = next
    }

    fun take(): T? = value.also { value = null }
}
