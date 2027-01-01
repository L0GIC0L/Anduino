package com.l0gic0l.anduino.core

/** Where [query] stands in a file. [line] and [column] count from 1; [text] is the line, [start] the place in it. */
data class SearchHit(val path: String, val line: Int, val column: Int, val text: String, val start: Int) {
    val fileName: String get() = path.substringAfterLast('/')
}

/** Something that a file defines: a function, or a class or struct that holds some. [line] counts from 1. */
data class Definition(val path: String, val line: Int, val name: String, val arguments: String, val isType: Boolean)

/** Finds [query] in [texts] (path to text), capitals or not, file by file; at most [limit] places. */
fun searchSketch(texts: List<Pair<String, String>>, query: String, limit: Int = 500): List<SearchHit> {
    if (query.isEmpty()) return emptyList()
    val out = mutableListOf<SearchHit>()
    for ((path, text) in texts) {
        text.lineSequence().forEachIndexed { i, line ->
            var at = line.indexOf(query, ignoreCase = true)
            while (at >= 0) {
                val indent = line.length - line.trimStart().length
                // Spaces that were searched for stay.
                val cut = minOf(indent, at)
                out += SearchHit(path, i + 1, at + 1, line.substring(cut).trimEnd('\r'), at - cut)
                if (out.size >= limit) return out
                at = line.indexOf(query, at + query.length, ignoreCase = true)
            }
        }
    }
    return out
}

/**
 * The functions and types that [text] defines, in their order. It reads C++ only as far as that needs: what stands before
 * a brace outside of any function says what the brace opens.
 */
fun definitionsIn(path: String, text: String): List<Definition> {
    val code = blankOut(text)
    val out = mutableListOf<Definition>()
    var line = 1
    var counted = 0
    fun lineAt(offset: Int): Int {
        while (counted < offset) if (code[counted++] == '\n') line++
        return line
    }
    /** Types around the current place; null for a namespace, which has no part in the names. */
    val scopes = ArrayDeque<String?>()
    var start = 0
    var i = 0
    while (i < code.length) {
        when (code[i]) {
            ';' -> start = i + 1
            // "public:" is no part of what follows; "Foo::bar" and "Foo() : a(1)" are.
            ':' -> if (ACCESS.matches(code.substring(start, i).trim())) start = i + 1
            '}' -> {
                scopes.removeLastOrNull()
                start = i + 1
            }
            '{' -> {
                val head = code.substring(start, i)
                val first = start + (head.length - head.trimStart().length)
                val type = TYPE.find(head)?.takeIf { !ENUM.containsMatchIn(head) }
                val open = parenthesis(head)
                when {
                    SPACE.containsMatchIn(head) && open < 0 -> scopes.addLast(null)
                    type != null && open < 0 -> {
                        val name = type.groupValues[1]
                        out += Definition(path, lineAt(first), scoped(scopes, name), "", isType = true)
                        scopes.addLast(name)
                    }
                    else -> {
                        val name = if (open < 0) null else NAME.find(head.substring(0, open))?.groupValues?.get(1)?.replace(BLANKS, "")
                        // "int x = f() {" is no function, "bool operator==(…) {" is.
                        val value = '=' in head.substring(0, open.coerceAtLeast(0)) && name?.startsWith("operator") != true
                        // Not the "a{1}" of a constructor's list: its body comes after it.
                        val end = closing(code, i)
                        if (name != null && !value && name !in NOT_NAMES) {
                            if (inConstructorList(head, open) && code.getOrNull(skipBlanks(code, end + 1)).let { it == ',' || it == '{' }) {
                                i = end + 1
                                continue
                            }
                            val at = start + head.substring(0, open).trimEnd().let { it.length - name.length }.coerceAtLeast(first - start)
                            val arguments = head.substring(open + 1, closing(head, open).coerceIn(open + 1, head.length)).replace(BLANKS, " ").trim()
                            out += Definition(path, lineAt(at), scoped(scopes, name), arguments, isType = false)
                        }
                        i = end
                        start = end + 1
                    }
                }
                if (i < code.length && code[i] == '{') start = i + 1
            }
        }
        i++
    }
    return out
}

private fun scoped(scopes: List<String?>, name: String) = (scopes.filterNotNull() + name).joinToString("::")

/** The parenthesis of the arguments: the first one outside of template brackets, or -1. */
internal fun parenthesis(head: String): Int {
    var depth = 0
    val operator = head.indexOf("operator")
    for (i in head.indices) when (head[i]) {
        '<' -> if (operator < 0 || i < operator) depth++
        '>' -> if (depth > 0) depth--
        '(' -> if (depth == 0 && !(operator in 0..<i && head.substring(operator + 8, i).isBlank() && head.getOrNull(i + 1) == ')' && '(' in head.substring(i + 2))) return i
    }
    return -1
}

private fun inConstructorList(head: String, open: Int): Boolean =
    head.substring(closing(head, open).coerceAtMost(head.length - 1).coerceAtLeast(0) + 1).trimStart().let { it.startsWith(':') && !it.trimEnd().endsWith(')') }

/** Where the bracket that opens at [open] closes, or the end. */
internal fun closing(code: String, open: Int): Int {
    val opens = code[open]
    val closes = if (opens == '(') ')' else '}'
    var depth = 0
    for (i in open until code.length) {
        if (code[i] == opens) depth++
        else if (code[i] == closes && --depth == 0) return i
    }
    return code.length
}

private fun skipBlanks(code: String, from: Int): Int {
    var i = from
    while (i < code.length && code[i].isWhitespace()) i++
    return i
}

private val ACCESS = Regex("""public|private|protected""")
private val SPACE = Regex("""\bnamespace\b|\bextern\s*$""")
private val ENUM = Regex("""\benum\b""")
private val TYPE = Regex("""\b(?:class|struct|union)\s+(\w+)\s*(?:final\s*)?(?::[^:].*)?$""", RegexOption.DOT_MATCHES_ALL)
internal val NAME = Regex("""((?:\w+\s*::\s*)*(?:~\s*\w+|operator\s*(?:\(\)|[^\s\w(]+|\w+)|\w+))\s*$""")
internal val BLANKS = Regex("""\s+""")
internal val NOT_NAMES = setOf("if", "for", "while", "switch", "return", "do", "else", "sizeof", "decltype")

/**
 * [text] with comments, preprocessor lines and the insides of strings as blanks; line ends and offsets stay. [blanked] gets
 * the place of each.
 */
internal fun blankOut(text: String, blanked: MutableList<IntRange>? = null): String {
    val out = StringBuilder(text)
    fun blank(from: Int, to: Int) {
        blanked?.add(from until minOf(to, text.length))
        for (i in from until minOf(to, text.length)) if (text[i] != '\n') out[i] = ' '
    }
    fun end(of: String, from: Int) = text.indexOf(of, from).let { if (it < 0) text.length else it }
    var i = 0
    var lineStart = true
    while (i < text.length) {
        val ch = text[i]
        val from = i
        when {
            ch == '\n' -> { lineStart = true; i++; continue }
            ch.isWhitespace() -> { i++; continue }
            text.startsWith("//", i) -> { i = end("\n", i); blank(from, i); continue }
            text.startsWith("/*", i) -> { i = minOf(end("*/", i + 2) + 2, text.length); blank(from, i); continue }
            ch == '#' && lineStart -> {
                do { i = end("\n", i + 1) } while (i < text.length && text.substring(from, i).trimEnd('\r').endsWith('\\'))
                blank(from, i)
                continue
            }
            ch == '"' && i > 0 && text[i - 1] == 'R' -> {
                val open = end("(", i)
                i = minOf(end(")" + text.substring(i + 1, open) + "\"", open) + open - i + 1, text.length)
                blank(from, i)
            }
            // Not the ' of 1'000.
            ch == '"' || (ch == '\'' && !(i > 0 && text[i - 1].isDigit())) -> {
                i++
                while (i < text.length && text[i] != ch && text[i] != '\n') i += if (text[i] == '\\') 2 else 1
                i = minOf(i + 1, text.length)
                // An escaped or missing end leaves the line as it was found.
                blank(from, i)
            }
            else -> i++
        }
        lineStart = false
    }
    return out.toString()
}
