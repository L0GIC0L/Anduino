package com.l0gic0l.anduino.core

/**
 * Something a header declares. [owner] is the class it belongs to, or empty; [type] is what a function returns or a
 * variable is, as written.
 */
data class Symbol(val name: String, val kind: Kind, val owner: String = "", val type: String = "", val arguments: String? = null) {
    enum class Kind { FUNCTION, TYPE, VARIABLE, CONSTANT, HEADER }
}

/** What one file declares for others: its public names, the classes with those they build on, and what it includes. */
class HeaderFacts(
    val symbols: List<Symbol>,
    /** Every type, with the types it derives from or stands for. */
    val types: Map<String, List<String>>,
    /** "Serial" for "Serial0", where a macro stands for another name. */
    val aliases: Map<String, String>,
    val includes: List<String>,
)

/**
 * Reads the declarations of a C++ header, or of a sketch. As [definitionsIn] it is no compiler: it takes every branch of an
 * #if, and leaves out what it cannot read.
 */
fun factsIn(text: String): HeaderFacts = FactReader(text).read()

private class FactReader(private val text: String) {
    private val code = blankOut(text)
    private val symbols = LinkedHashSet<Symbol>()
    private val types = LinkedHashMap<String, List<String>>()
    private val aliases = HashMap<String, String>()

    private class Scope(val type: String?, var visible: Boolean)

    fun read(): HeaderFacts {
        for (line in text.lineSequence()) {
            val macro = MACRO.find(line) ?: continue
            val (name, arguments, value) = macro.destructured
            // Names with an underscore first are the header's own, and those with nothing behind them mark it as read.
            if (name.startsWith("_") || arguments.isEmpty() && value.isEmpty()) continue
            if (arguments.isEmpty() && NAME_ONLY.matches(value)) aliases[name] = value
            symbols += Symbol(name, Symbol.Kind.CONSTANT, type = if (arguments.isEmpty()) value.take(24) else "", arguments = arguments.takeIf { it.isNotEmpty() }?.trim('(', ')'))
        }
        declarations()
        return HeaderFacts(symbols.toList(), types, aliases, INCLUDE.findAll(text).map { it.groupValues[1] }.distinct().toList())
    }

    private fun declarations() {
        val scopes = ArrayDeque<Scope>()
        var start = 0
        var depth = 0
        var i = 0
        while (i < code.length) {
            when (code[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                ':' -> if (depth == 0) ACCESS.matchEntire(code.substring(start, i).trim())?.let {
                    scopes.lastOrNull()?.visible = it.groupValues[1] == "public"
                    start = i + 1
                }
                ';' -> if (depth == 0) {
                    declare(code.substring(start, i), scopes)
                    start = i + 1
                }
                '}' -> {
                    scopes.removeLastOrNull()
                    start = i + 1
                    depth = 0
                }
                '{' -> if (depth > 0) i = closing(code, i) else {
                    val head = code.substring(start, i)
                    val plain = head.replace(TEMPLATE, " ")
                    val type = TYPE.find(plain)
                    val enum = ENUM.find(plain)
                    when {
                        SPACE.containsMatchIn(head) && '(' !in head -> {
                            scopes.addLast(Scope(null, true))
                            start = i + 1
                        }
                        enum != null && '(' !in head -> {
                            val end = closing(code, i)
                            enum.groupValues[1].takeIf { it.isNotEmpty() }?.let { type(it, emptyList(), scopes) }
                            if (visible(scopes)) {
                                val owner = enum.groupValues[1].takeIf { ENUM_CLASS.containsMatchIn(plain) } ?: owner(scopes)
                                code.substring(i + 1, minOf(end, code.length)).split(',').mapNotNull { WORD.find(it)?.value }
                                    .forEach { symbols += Symbol(it, Symbol.Kind.CONSTANT, owner, enum.groupValues[1]) }
                            }
                            i = end
                            start = end + 1
                        }
                        type != null && '(' !in plain.substring(0, type.range.last + 1) -> {
                            val (kind, name, bases) = type.destructured
                            type(name, bases.split(',').mapNotNull { WORDS.findAll(it).map { w -> w.value }.lastOrNull { w -> w !in ACCESS_WORDS } }, scopes)
                            scopes.addLast(Scope(name, visible(scopes) && kind != "class"))
                            start = i + 1
                        }
                        else -> {
                            declare(head, scopes)
                            i = closing(code, i)
                            start = i + 1
                        }
                    }
                }
            }
            i++
        }
    }

    private fun visible(scopes: List<Scope>) = scopes.all { it.visible }
    private fun owner(scopes: List<Scope>) = scopes.lastOrNull { it.type != null }?.type.orEmpty()

    private fun type(name: String, bases: List<String>, scopes: List<Scope>) {
        // A union without a name.
        if (name in KEYWORDS) return
        types[name] = types[name].orEmpty() + bases
        if (visible(scopes)) symbols += Symbol(name, Symbol.Kind.TYPE, owner(scopes))
    }

    private fun declare(head: String, scopes: List<Scope>) {
        if (!visible(scopes)) return
        val plain = head.replace(TEMPLATE, " ").replace(ATTRIBUTE, " ").replace(BLANKS, " ").trim()
        val first = plain.substringBefore(' ')
        if (first == "friend" || first == "return" || plain.isEmpty() || "operator" in plain) return
        if (first == "using") {
            USING.find(plain)?.destructured?.let { (name, target) -> type(name, listOfNotNull(typeName(target)), scopes) }
            return
        }
        val open = parenthesis(plain)
        val equals = plain.indexOf('=').let { if (it < 0) plain.length else it }
        if (first == "typedef") {
            val name = WORDS.findAll(plain).lastOrNull()?.value ?: return
            if (open < 0) type(name, listOfNotNull(typeName(plain.removePrefix("typedef").removeSuffix(name))), scopes)
            return
        }
        if (open in 0..<equals) {
            val before = plain.substring(0, open)
            val name = NAME.find(before)?.groupValues?.get(1) ?: return
            if ('~' in name || ':' in name || name in NOT_NAMES || plain.getOrNull(open + 1) == '*') return
            val type = before.removeSuffix(name).replace(MODIFIERS, "").trim()
            // Without a type it is a constructor, or a macro.
            if (type.isEmpty() || !WORD.containsMatchIn(type)) return
            val arguments = plain.substring(open + 1, closing(plain, open).coerceIn(open + 1, plain.length)).trim()
            symbols += Symbol(name, Symbol.Kind.FUNCTION, owner(scopes), type, if (arguments == "void") "" else arguments)
            return
        }
        // "int a = 1, b[2]"; only the first may carry the type.
        val declared = VARIABLE.find(plain.substring(0, equals).substringBefore(',')) ?: return
        val type = declared.groupValues[1].replace(MODIFIERS, "").trim()
        if (type.isEmpty() || type.substringBefore(' ') in setOf("class", "struct", "union", "enum", "namespace", "goto")) return
        // Commas within brackets separate no names.
        val names = plain.replace(BRACKETS, "").replace(declared.groupValues[1], "").split(',').mapNotNull { WORD.find(it)?.value }
        for (name in names) symbols += Symbol(name, Symbol.Kind.VARIABLE, owner(scopes), type)
    }

    private companion object {
        val MACRO = Regex("""^\s*#\s*define\s+(\w+)(\([^)]*\))?[ \t]*(.*?)\s*(?://.*|/\*.*)?$""")
        val INCLUDE = Regex("""^\s*#\s*include\s*[<"]([^>"]+)[>"]""", RegexOption.MULTILINE)
        val NAME_ONLY = Regex("""[A-Za-z_]\w*""")
        val WORD = Regex("""[A-Za-z_]\w*""")
        val WORDS = WORD
        val ACCESS = Regex("""(public|private|protected)""")
        val ACCESS_WORDS = setOf("public", "private", "protected", "virtual")
        val SPACE = Regex("""\bnamespace\b|\bextern\s*$""")
        val ENUM = Regex("""\benum\b(?:\s+(?:class|struct)\b)?\s*(\w*)""")
        val KEYWORDS = setOf("class", "struct", "union", "enum")
        val ENUM_CLASS = Regex("""\benum\s+(?:class|struct)\b""")
        val TYPE = Regex("""\b(class|struct|union)\s+(?:\w+\s+)*?(\w+)\s*(?:final\s*)?(?::([^:].*))?$""", RegexOption.DOT_MATCHES_ALL)
        val TEMPLATE = Regex("""\btemplate\s*<[^<>]*(?:<[^<>]*>[^<>]*)*>""")
        val ATTRIBUTE = Regex("""__attribute__\s*\(\(.*?\)\)""")
        val USING = Regex("""^using (\w+) ?= ?(.+)$""")
        val BRACKETS = Regex("""\((?:[^()]|\([^()]*\))*\)|\{[^{}]*\}""")
        val MODIFIERS = Regex("""\b(?:virtual|static|inline|extern|constexpr|explicit|volatile|mutable|IRAM_ATTR|register)\b\s*""")
        val VARIABLE = Regex("""^(.*[\s*&>])(\w+)\s*(?:\[.*\])?\s*(?::\s*\d+)?$""")
    }
}

/** "Foo" of "const Foo<int> &"; null when it is made of keywords only. */
internal fun typeName(type: String): String? {
    var plain = type
    while (true) plain = plain.replace(ARGUMENTS, "").also { if (it == plain) return Regex("""[A-Za-z_]\w*""").findAll(plain).map { w -> w.value }.lastOrNull { w -> w !in setOf("const", "struct", "class", "enum") } }
}

private val ARGUMENTS = Regex("""<[^<>]*>""")
