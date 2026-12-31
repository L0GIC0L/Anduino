package com.l0gic0l.anduino.serial

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the monitor and the plotter hold, as files. */
object SerialExport {
    /** One line of text per line; with [timestamps] as the monitor shows them. */
    fun log(lines: List<MonitorLine>, timestamps: Boolean): String {
        val time = SimpleDateFormat(TIME_FORMAT, Locale.US)
        return lines.joinToString("") { stamp(it, timestamps, time) + it.text + "\n" }
    }

    fun stamp(line: MonitorLine, timestamps: Boolean, format: SimpleDateFormat): String =
        if (timestamps) format.format(Date(line.timeMillis)) + (if (line.outgoing) " <- " else " -> ") else ""

    /** A column per series, after the milliseconds since the first row. A value that was not sent is left empty. */
    fun csv(plot: PlotSnapshot): String = buildString {
        append("ms")
        plot.labels.forEach { append(',').append(quoted(it)) }
        append('\n')
        val start = plot.times.firstOrNull() ?: 0L
        plot.rows.forEachIndexed { i, row ->
            append(plot.times[i] - start)
            for (s in plot.labels.indices) {
                append(',')
                row.getOrNull(s)?.takeUnless { it.isNaN() }?.let { append(it) }
            }
            append('\n')
        }
    }

    private fun quoted(label: String) = if (label.any { it == ',' || it == '"' }) "\"" + label.replace("\"", "\"\"") + "\"" else label

    /** [sent] with [text] in front, once, and no longer than a menu can show. */
    fun remember(sent: List<String>, text: String): List<String> =
        if (text.isBlank()) sent else (listOf(text) + (sent - text)).take(MAX_SENT)

    const val TIME_FORMAT = "HH:mm:ss.SSS"
    private const val MAX_SENT = 12
}
