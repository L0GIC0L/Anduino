package com.l0gic0l.anduino.core

import java.io.File

/** Where the headers of a sketch come from: folders of libraries, one for each, and the folders of the board's core. */
class HeaderPlaces(val libraries: List<File>, val cores: List<File>)

/**
 * Finds and reads the headers that a sketch includes, and those that they include in turn. Every file is read once, until it
 * changes. Called from the thread of the completion.
 */
class HeaderIndex(private val places: () -> HeaderPlaces) {
    private class Read(val time: Long, val facts: HeaderFacts)

    private val read = HashMap<File, Read>()

    /** What [includes] and the core declare; [near] is the sketch's own folder, whose files the caller has at hand. */
    @Synchronized
    fun load(includes: Collection<String>, near: File?): List<HeaderFacts> {
        val from = places()
        val roots = from.libraries.flatMap { listOf(File(it, "src"), it) } + from.cores
        val seen = LinkedHashSet<File>()
        val out = ArrayList<HeaderFacts>()
        val todo = ArrayDeque<File>()
        fun find(name: String, beside: File?): File? =
            (listOfNotNull(beside) + roots).firstNotNullOfOrNull { File(it, name).takeIf { f -> f.isFile } }
        // The sketch's libraries come before the core, which is large on some boards.
        for (name in includes + "Arduino.h") {
            if (near != null && File(near, name).isFile) continue
            find(name, null)?.let(todo::addLast)
        }
        while (todo.isNotEmpty() && out.size < MOST) {
            val file = todo.removeFirst().let { runCatching { it.canonicalFile }.getOrDefault(it) }
            if (!seen.add(file) || file.length() > LARGEST) continue
            val time = file.lastModified()
            val facts = read[file]?.takeIf { it.time == time }?.facts
                ?: runCatching { factsIn(file.readText()) }.getOrNull()?.also { read[file] = Read(time, it) }
                ?: continue
            out += facts
            for (name in facts.includes) find(name, file.parentFile)?.let(todo::addLast)
        }
        return out
    }

    /** The headers that a sketch can include: the ones on top of each library. */
    fun headers(): List<String> = places().libraries.flatMap { library ->
        (File(library, "src").takeIf { it.isDirectory } ?: library).listFiles().orEmpty().filter { it.isFile && it.extension in setOf("h", "hpp") }.map { it.name }
    }.distinct().sorted()

    companion object {
        private const val MOST = 200
        private const val LARGEST = 400_000L

        /** The places inside the Linux environment, for the board [fqbn]. */
        fun places(userLibraries: File, packages: File, fqbn: String?): HeaderPlaces {
            fun folders(dir: File) = dir.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name.lowercase() }
            val (vendor, architecture) = fqbn?.split(':')?.takeIf { it.size >= 3 } ?: return HeaderPlaces(folders(userLibraries), emptyList())
            val platform = folders(File(packages, "$vendor/hardware/$architecture")).maxByOrNull { it.lastModified() }
            return HeaderPlaces(
                folders(userLibraries) + (platform?.let { folders(File(it, "libraries")) } ?: emptyList()),
                platform?.let { folders(File(it, "cores")) } ?: emptyList(),
            )
        }
    }
}
