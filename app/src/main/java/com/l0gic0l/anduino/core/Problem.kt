package com.l0gic0l.anduino.core

/** A place in the sketch that the compiler complains about. [line] and [column] count from 1. */
data class Problem(val path: String, val line: Int, val column: Int, val message: String, val isError: Boolean) {
    val fileName: String get() = path.substringAfterLast('/')

    /** The header that was not found, for a look in the Library Manager. */
    val missingHeader: String? get() = MISSING.find(message)?.groupValues?.get(1)

    companion object {
        private val LOCATED = Regex("""^(.+?):(\d+):(?:(\d+):)?\s*(fatal error|error|warning):\s*(.+)$""")
        private val MISSING = Regex("""^(\S+\.h(?:pp)?): No such file or directory""")

        /** Reads a line of gcc's output such as `/x/Blink/Blink.ino:7:3: error: 'foo' was not declared`. */
        fun parse(text: String): Problem? {
            val (path, line, column, kind, message) = LOCATED.find(text.trim())?.destructured ?: return null
            return Problem(path, line.toIntOrNull() ?: return null, column.toIntOrNull() ?: 1, message.trim(), kind != "warning")
        }
    }
}
