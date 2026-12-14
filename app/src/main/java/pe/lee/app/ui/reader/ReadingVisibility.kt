package pe.lee.app.ui.reader

/** Count time only when the reader is both foregrounded and showing readable content. */
internal class ReadingVisibility(private val onChange: (Boolean) -> Unit) {
    private var resumed = false
    private var readable = false
    private var active = false

    fun setResumed(value: Boolean) {
        resumed = value
        update()
    }

    fun setReadable(value: Boolean) {
        readable = value
        update()
    }

    private fun update() {
        val next = resumed && readable
        if (next != active) {
            active = next
            onChange(active)
        }
    }
}
