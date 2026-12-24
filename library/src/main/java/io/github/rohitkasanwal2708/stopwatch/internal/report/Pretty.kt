package io.github.rohitkasanwal2708.stopwatch.internal.report

/**
 * JSON with one value per line. It only moves white space, so every value stays exactly as it was
 * sent, and a body that was cut short is laid out as far as it goes. Text that is not JSON comes
 * back unchanged.
 */
internal fun prettyJson(text: String): String {
    val first = text.firstOrNull { !it.isWhitespace() }
    if (first != '{' && first != '[') return text
    val out = StringBuilder(text.length + text.length / 4)
    var depth = 0
    var inString = false
    var escaped = false
    var index = 0
    while (index < text.length) {
        val char = text[index++]
        if (inString) {
            out.append(char)
            when {
                escaped -> escaped = false
                char == '\\' -> escaped = true
                char == '"' -> inString = false
            }
            continue
        }
        when (char) {
            '"' -> {
                inString = true
                out.append(char)
            }
            '{', '[' -> {
                out.append(char)
                val close = text.nextSolid(index)
                // {} and [] stay on one line.
                if (close != -1 && (text[close] == '}' || text[close] == ']')) {
                    out.append(text[close])
                    index = close + 1
                } else {
                    out.newLine(++depth)
                }
            }
            '}', ']' -> {
                depth = (depth - 1).coerceAtLeast(0)
                out.newLine(depth)
                out.append(char)
            }
            ',' -> {
                out.append(char)
                out.newLine(depth)
            }
            ':' -> out.append(": ")
            else -> if (!char.isWhitespace()) out.append(char)
        }
    }
    return out.toString()
}

/** The lines a body is shown in. A line without an end, as in packed HTML, is cut into pieces. */
internal fun linesOf(text: String): List<String> =
    prettyJson(text).lineSequence().flatMap { line -> if (line.length <= MAX_LINE) sequenceOf(line) else line.chunkedSequence(MAX_LINE) }.toList()

/** 1,536 bytes is "1.5 KB". */
internal fun bytesText(bytes: Long): String =
    when {
        bytes < KILO -> "$bytes B"
        bytes < KILO * KILO -> String.format(java.util.Locale.US, "%.1f KB", bytes / KILO.toDouble())
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (KILO * KILO).toDouble())
    }

private fun String.nextSolid(from: Int): Int {
    var index = from
    while (index < length && this[index].isWhitespace()) index++
    return if (index < length) index else -1
}

private fun StringBuilder.newLine(depth: Int) {
    append('\n')
    repeat(depth) { append("  ") }
}

private const val MAX_LINE = 1_000
private const val KILO = 1024L
