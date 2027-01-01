package com.l0gic0l.anduino.ui.code

import android.os.Bundle
import com.l0gic0l.anduino.core.Completion
import com.l0gic0l.anduino.core.Symbol
import io.github.rosemoe.sora.lang.completion.CompletionItemKind
import io.github.rosemoe.sora.lang.completion.CompletionPublisher
import io.github.rosemoe.sora.lang.completion.SimpleCompletionItem
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.ContentReference

/** C++ as the grammar colors it, completed with what [suggest] finds for the text up to the cursor. */
class SketchLanguage private constructor(registry: GrammarRegistry, scope: String, private val suggest: (String) -> Completion) :
    TextMateLanguage(registry.findGrammar(scope), registry.findLanguageConfiguration(scope), registry, ThemeRegistry.getInstance(), true) {

    constructor(suggest: (String) -> Completion) : this(GrammarRegistry.getInstance(), "source.cpp", suggest)

    /** Runs on the editor's thread for completion, which a newer request stops. */
    override fun requireAutoComplete(content: ContentReference, position: CharPosition, publisher: CompletionPublisher, extraArguments: Bundle) {
        val before = buildString {
            for (line in 0 until position.line) append(content.getLine(line)).append('\n')
            append(content.getLine(position.line), 0, position.column)
        }
        val found = suggest(before)
        publisher.checkCancelled()
        val items = found.items.groupBy { it.name }.map { (name, same) -> item(name, same, found.typed) }
        // Keywords and the words of this file have no place after a dot or in an #include.
        if (!found.isMember) super.requireAutoComplete(content, position, publisher, extraArguments)
        val there = publisher.items.map { it.label.toString() }.toSet()
        publisher.addItems(items.filterNot { it.label.toString() in there })
        publisher.updateList()
    }

    private fun item(name: String, same: List<Symbol>, typed: Int): SimpleCompletionItem {
        val first = same.first()
        val described = first.type + (first.arguments?.let { " ($it)" } ?: "") + if (same.size > 1) "  +${same.size - 1}" else ""
        return SimpleCompletionItem(name, described.trim(), typed, name).kind(
            when (first.kind) {
                Symbol.Kind.FUNCTION -> if (first.owner.isEmpty()) CompletionItemKind.Function else CompletionItemKind.Method
                Symbol.Kind.TYPE -> CompletionItemKind.Class
                Symbol.Kind.VARIABLE -> if (first.owner.isEmpty()) CompletionItemKind.Variable else CompletionItemKind.Field
                Symbol.Kind.CONSTANT -> CompletionItemKind.Constant
                Symbol.Kind.HEADER -> CompletionItemKind.File
            },
        )
    }
}
