package io.github.rohitkasanwal2708.stopwatch.internal.data

/** A name the app gave to a moment with `HttpStopwatch.mark("Home opened")`. */
internal data class Mark(
    val atMillis: Long,
    val label: String,
)

/** The last marks. In memory only, so they are gone when the app restarts. */
internal class Marks(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val marks = ArrayDeque<Mark>()

    fun add(label: String) {
        val text = label.trim().take(MAX_LABEL_LENGTH)
        if (text.isEmpty()) return
        synchronized(marks) {
            marks.addLast(Mark(now(), text))
            while (marks.size > MAX_MARKS) marks.removeFirst()
        }
    }

    /** Oldest first. */
    fun all(): List<Mark> = synchronized(marks) { marks.toList() }

    private companion object {
        const val MAX_MARKS = 30
        const val MAX_LABEL_LENGTH = 60
    }
}
