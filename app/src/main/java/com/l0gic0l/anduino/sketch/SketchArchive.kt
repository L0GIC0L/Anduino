package com.l0gic0l.anduino.sketch

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Sketches as a ZIP file: one to share, or the whole sketchbook to keep. Each sketch is a folder in it. */
object SketchArchive {
    private const val MAX_BYTES = 500L * 1024 * 1024
    private const val MAX_FILES = 20_000

    /** Files that by custom hold passwords and keys, such as secrets.h and arduino_secrets.h. */
    fun secrets(sketch: File): List<File> = contents(sketch).filter { SECRETS.matches(it.name) }

    fun write(sketches: List<File>, out: OutputStream, leaveOut: Set<File> = emptySet()) {
        ZipOutputStream(out).use { zip ->
            for (sketch in sketches) for (file in contents(sketch)) {
                if (file in leaveOut) continue
                zip.putNextEntry(ZipEntry(sketch.name + "/" + file.relativeTo(sketch).invariantSeparatorsPath).apply { time = file.lastModified() })
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** The files of a sketch, without hidden ones and what a build left behind. */
    fun contents(sketch: File): List<File> =
        sketch.walkTopDown().onEnter { it == sketch || (!it.name.startsWith(".") && it != File(sketch, "build")) }
            .filter { it.isFile && !it.name.startsWith(".") }
            .sortedBy { it.path }.toList()

    fun isZip(start: ByteArray): Boolean = start.size >= 4 && start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte() && start[2] == 3.toByte()

    /** Unpacks a ZIP into the empty folder [into]. A ZIP of one sketch without a folder of its own gets [name]. */
    fun read(input: InputStream, into: File, name: String): List<File> {
        val root = File(into, SketchRepository.sanitize(name)).apply { mkdirs() }
        val inside = root.canonicalPath + File.separator
        var bytes = 0L
        var files = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name.replace('\\', '/')
                val parts = path.split('/')
                if (entry.isDirectory || parts.any { it.startsWith(".") && it != ".." } || parts.first() == "__MACOSX") continue
                val target = File(root, path)
                if (!target.canonicalPath.startsWith(inside)) throw IOException("That ZIP file wants to write outside its folder, so it was not opened")
                if (++files > MAX_FILES) throw IOException("That ZIP file has too many files for a sketchbook")
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        bytes += n
                        if (bytes > MAX_BYTES) throw IOException("That ZIP file holds more than 500 MB")
                        out.write(buffer, 0, n)
                    }
                }
                if (entry.time > 0) target.setLastModified(entry.time)
            }
        }
        // A folder with an .ino in it is a sketch, and what is in it belongs to it.
        val sketches = mutableListOf<File>()
        fun look(dir: File) {
            val children = dir.listFiles().orEmpty().sortedBy { it.name.lowercase() }
            if (children.any { it.isFile && it.extension.equals("ino", ignoreCase = true) }) sketches += dir else children.filter { it.isDirectory }.forEach(::look)
        }
        look(root)
        return sketches
    }

    private val SECRETS = Regex("(?i).*(secret|credential|password).*\\.(h|hpp|ino|c|cpp|txt|json)")
}
