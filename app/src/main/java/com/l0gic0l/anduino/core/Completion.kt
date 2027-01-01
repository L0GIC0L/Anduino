package com.l0gic0l.anduino.core

/** What can stand at the cursor: [items] in place of the last [typed] characters. */
class Completion(val items: List<Symbol>, val typed: Int, val isMember: Boolean)

/**
 * Completes at the end of [before], the text up to the cursor. After a dot, an arrow or "::" these are the public members of
 * the object in front of it, elsewhere everything the [headers] and the sketch ([own]) declare.
 */
fun complete(before: String, own: List<HeaderFacts>, headers: List<HeaderFacts>, limit: Int = 200): Completion {
    val prefix = before.takeLastWhile { it.isLetterOrDigit() || it == '_' }
    val none = Completion(emptyList(), prefix.length, false)
    if (inComment(before) || prefix.firstOrNull()?.isDigit() == true) return none
    val rest = before.dropLast(prefix.length).trimEnd()
    val access = listOf("->", "::", ".").firstOrNull(rest::endsWith)
    val known = own + headers
    fun fits(s: Symbol) = s.name.startsWith(prefix, ignoreCase = true) && s.name != prefix
    fun pick(found: Sequence<Symbol>) =
        found.filter(::fits).distinctBy { listOf(it.name, it.arguments) }.sortedWith(compareBy({ !it.name.startsWith(prefix) }, { it.name.lowercase() })).take(limit).toList()
    if (access == null) {
        // One letter fits nearly everything.
        if (prefix.length < 2) return none
        return Completion(pick(known.asSequence().flatMap { it.symbols }.filter { it.owner.isEmpty() }), prefix.length, false)
    }
    val receiver = rest.removeSuffix(access)
    // The dot of a number is none of an object.
    if (access == "." && receiver.takeLastWhile { it.isLetterOrDigit() || it == '_' }.let { it.isNotEmpty() && it[0].isDigit() }) return none
    val types = if (access == "::") listOfNotNull(lastName(receiver)) else typesOf(receiver, before, known)
    val family = LinkedHashSet<String>()
    fun add(type: String) {
        if (family.add(type)) known.forEach { it.types[type]?.forEach(::add) }
    }
    types.forEach(::add)
    return Completion(pick(known.asSequence().flatMap { it.symbols }.filter { it.owner.isNotEmpty() && it.owner in family }), prefix.length, true)
}

/** The header that is being typed in an #include at the end of [before], or null where there is none. */
fun includeTyped(before: String): String? = Regex("""^\s*#\s*include\s*[<"]([\w./-]*)$""").find(before.substringAfterLast('\n'))?.groupValues?.get(1)

/** The types that the object at the end of [receiver] may have. */
private fun typesOf(receiver: String, before: String, known: List<HeaderFacts>): List<String> {
    val called = receiver.trimEnd().endsWith(')')
    var name = lastName(receiver) ?: return emptyList()
    if (called) return known.asSequence().flatMap { it.symbols }.filter { it.name == name && it.arguments != null }.mapNotNull { typeName(it.type) }.distinct().toList()
    // A variable of the sketch: the last one of that name before the cursor.
    val types = known.flatMap { it.types.keys }.toSet()
    val declared = Regex("""\b(\w+)(?:\s*<[^<>;]*>)?(?:\s*[*&]+\s*|\s+)${Regex.escape(name)}\s*[;=({,\[)]""").findAll(blankOut(before))
        .map { it.groupValues[1] }.lastOrNull { it in types }
    if (declared != null) return listOf(declared)
    // "Serial" may be a macro for "Serial0", more than one deep.
    val names = linkedSetOf(name)
    repeat(4) {
        known.mapNotNull { it.aliases[name] }.forEach(names::add)
        name = names.last()
    }
    return known.asSequence().flatMap { it.symbols }.filter { it.kind == Symbol.Kind.VARIABLE && it.name in names }.mapNotNull { typeName(it.type) }.distinct().toList()
}

/** "bar" of "foo.bar", "foo.bar(1, 2)" and "bar[3]". */
private fun lastName(receiver: String): String? {
    var end = receiver.trimEnd().length
    while (end > 0 && receiver[end - 1] in ")]") {
        var depth = 0
        var i = end - 1
        while (i >= 0) {
            if (receiver[i] in ")]") depth++
            if (receiver[i] in "([" && --depth == 0) break
            i--
        }
        if (i < 0) return null
        end = receiver.substring(0, i).trimEnd().length
    }
    return receiver.substring(0, end).takeLastWhile { it.isLetterOrDigit() || it == '_' }.ifEmpty { null }
}

/** Whether the end of [before] is within a comment or a string. */
private fun inComment(before: String): Boolean {
    // A letter there stays a letter only in code.
    val probe = blankOut(before + "x")
    return probe.last() != 'x'
}
