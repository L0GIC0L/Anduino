package com.l0gic0l.anduino.core

/**
 * Sets the indentation of C++ [text] anew, [unit] spaces a level, and takes spaces off the ends of lines. It changes nothing
 * else: no line is broken or joined. Preprocessor lines go to the margin, "case" stands one level in from its "switch", and
 * what is within a bracket lines up behind it.
 */
fun indented(text: String, unit: Int = 2): String {
    val blanked = mutableListOf<IntRange>()
    val code = blankOut(text, blanked)
    val open = ArrayDeque<Open>()
    val out = StringBuilder(text.length)
    // The statement that the lines before left unfinished, as "if (x)" or "a = b +" does, and where it starts.
    var statement = ""
    var statementAt = 0
    /** How many of "if (x)", "else" and the like stand before it without a brace. */
    var controls = 0
    /** How far a comment over several lines was moved. */
    var moved = 0
    var offset = 0
    var next = 0
    val lines = text.split('\n')
    lines.forEachIndexed { n, raw ->
        val bare = code.substring(offset, offset + raw.length)
        val words = bare.trim()
        val start = raw.length - raw.trimStart().length
        val body = raw.trim()
        while (next < blanked.size && blanked[next].last < offset) next++
        val inside = blanked.getOrNull(next)?.takeIf { it.first < offset }
        val top = open.lastOrNull()
        val inBlock = top == null || top.bracket == '{'
        var shift = start
        when {
            inside != null -> when {
                // A long string is what it is, up to the spaces at its ends.
                !text.startsWith("/*", inside.first) && text[inside.first] != '#' -> out.append(raw)
                body.isNotEmpty() -> out.append(" ".repeat((start + moved).coerceAtLeast(0))).append(body)
            }
            body.isEmpty() -> Unit
            body.startsWith("#") -> {
                shift = 0
                out.append(body)
            }
            else -> {
                val closes = bare.substring(start).takeWhile { it in ")}]" }.length
                val label = top?.isSwitch == true && CASE.containsMatchIn(words)
                val carriesOn = inBlock && closes == 0 && statement.isNotEmpty() && !words.startsWith("{") && !label
                shift = when {
                    closes > 0 -> open.getOrNull(open.size - closes)?.outer ?: 0
                    top == null -> 0
                    label -> top.inner
                    ACCESS_LABEL.matches(words) -> top.outer
                    else -> top.inner + if (top.inCase) unit else 0
                }
                if (label) top?.inCase = true
                if (carriesOn) shift = when {
                    controls > 0 -> statementAt + unit * if (statement.endsWith(CONTROL_END)) 1 else 2
                    // The name of a function below its type stays at the margin.
                    top == null && '=' !in statement && !words.startsWith(":") && ':' !in statement -> 0
                    else -> statementAt + unit
                }
                if (inBlock && (statement.isEmpty() || carriesOn && statement.endsWith(CONTROL_END))) statementAt = shift
                out.append(" ".repeat(shift)).append(body)
            }
        }
        if (raw.isNotBlank()) moved = if (inside == null) shift - start else moved
        if (n < lines.lastIndex) out.append('\n')
        if (words.isNotEmpty()) {
            val here = open.toList()
            for (i in bare.indices) when (val ch = bare[i]) {
                '{' -> {
                    val head = statement + bare.substring(0, i)
                    // Brackets that one line opens together are one level.
                    val outer = open.lastOrNull()?.takeIf { it !in here }?.outer ?: statementAt
                    val list = open.lastOrNull()?.isList == true || LIST.containsMatchIn(head)
                    open.addLast(Open('{', outer + unit, outer, SWITCH.containsMatchIn(head), list))
                }
                '(', '[' -> {
                    val follows = raw.substring(i + 1).trim().let { it.isNotEmpty() && !it.startsWith("//") }
                    open.addLast(Open(ch, if (follows) shift + i - start + 1 else shift + unit, shift, false, true))
                }
                '}', ')', ']' -> open.removeLastOrNull()
            }
            val now = open.lastOrNull()
            val starts = inBlock && CONTROL.containsMatchIn(words)
            val bracket = now != null && now.bracket != '{'
            val ends = words.last() in ";{}:" || words.last() == ',' && now?.isList == true || !bracket && WHOLE.matches(words)
            when {
                bracket -> {
                    if (starts) controls++
                    statement += "$bare "
                }
                ends -> {
                    statement = ""
                    controls = 0
                }
                else -> {
                    if (starts) controls++
                    // "if (x)" waits for a statement of its own; "if (x) a = b +" for the rest of one.
                    val waits = controls > 0 && (words.endsWith(")") && CONTROL_WHOLE.containsMatchIn(statement + bare) || ELSE.containsMatchIn(words))
                    statement = statement.removeSuffix(CONTROL_END) + bare + if (waits) CONTROL_END else " "
                }
            }
        }
        offset += raw.length + 1
    }
    return out.toString()
}

/** A bracket that is still open: where its contents go, and where the line goes that closes it. */
private class Open(val bracket: Char, val inner: Int, val outer: Int, val isSwitch: Boolean, val isList: Boolean, var inCase: Boolean = false)

private const val CONTROL_END = "\u0000"
private val CASE = Regex("""^(?:case\b.*|default\s*):""")
private val ACCESS_LABEL = Regex("""^(?:public|private|protected)\s*:$""")
private val SWITCH = Regex("""\bswitch\s*\([^{]*$""")
private val LIST = Regex("""\benum\b|=\s*$|\breturn\s*$""")
private val CONTROL = Regex("""^(?:\}\s*)?(?:if|else|for|while|do)\b""")
private val CONTROL_WHOLE = Regex("""\b(?:if|for|while)\b(?:\s+constexpr)?\s*\((?:[^()]|\((?:[^()]|\((?:[^()]|\([^()]*\))*\))*\))*\)\s*$""")
private val ELSE = Regex("""\b(?:else|do)$""")
/** Lines that are whole without a semicolon: "template <class T>" and macros such as "IRAM_ATTR" or "SLOT(x)". */
private val WHOLE = Regex("""^(?:template\s*<.*>|[A-Z][A-Z0-9_]+(?:\(.*\))?)$""")
