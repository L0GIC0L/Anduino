package com.l0gic0l.anduino.core

import com.l0gic0l.anduino.cli.ArduinoCli
import com.l0gic0l.anduino.cli.CliException
import com.l0gic0l.anduino.env.LinuxEnv
import com.l0gic0l.anduino.serial.Crash
import java.io.File
import java.security.MessageDigest

/** A place in the firmware: a function, and its line where the compiler left that. */
data class Frame(val address: Long, val function: String, val path: String?, val line: Int, val inlined: Boolean = false) {
    val fileName: String? get() = path?.substringAfterLast('/')
}

/** A crash with its addresses looked up. */
data class CrashReport(
    val crash: Crash,
    val calls: List<Frame>,
    val stack: List<Frame>,
    /** False when the board runs something else than the last build, so that the lines can be wrong. */
    val sameBuild: Boolean,
    /** The sketch's folder, to tell its own lines from those of libraries. */
    val sketchDir: String,
) {
    fun isOwn(frame: Frame) = frame.path?.startsWith("$sketchDir/") == true && frame.line > 0

    /** The first line of the sketch itself, which is where to look. */
    val ownLine: Frame? get() = (calls + stack).firstOrNull(::isOwn)

    fun problem(frame: Frame) = Problem(frame.path!!, frame.line, 1, "${crash.reason} in ${frame.function}", true)

    fun text(): String = buildString {
        appendLine(crash.reason)
        for ((title, frames) in listOf("Calls" to calls, "On the stack" to stack)) {
            if (frames.isEmpty()) continue
            appendLine("$title:")
            frames.forEach { f -> appendLine("  0x%08x %s%s".format(f.address, f.function, f.path?.let { " at $it:${f.line}" }.orEmpty())) }
        }
    }
}

/** Turns the addresses of a crash into lines, with the addr2line of the board's toolchain and the last build. */
class CrashDecoder(private val env: LinuxEnv, private val cli: ArduinoCli) {

    suspend fun decode(crash: Crash, sketchDir: File, fqbn: String): CrashReport {
        val sketch = env.guestPath(sketchDir)?.let(env::sharedPath) ?: throw CliException("Sketch is outside the sketchbook")
        val buildPath = cli.buildPathFor(sketchDir.name, fqbn)
        val elf = "$buildPath/${sketchDir.name}.ino.elf"
        val elfFile = env.hostPath(elf)
        if (!elfFile.isFile) throw CliException("Verify the sketch for this board first, so that its lines are known.")
        val tool = addr2line(cli.buildProperties(sketch, fqbn, buildPath)) ?: throw CliException("The board's toolchain has no addr2line.")
        val addresses = crash.calls + crash.stack
        val result = env.capture(listOf(tool, "-pfiaC", "-e", elf) + addresses.map { "0x%08x".format(it) })
        if (!result.ok) throw CliException(result.stderr.trim().ifEmpty { "addr2line failed (exit code ${result.exitCode})" })
        val frames = parse(result.stdout).groupBy { it.address }
        return CrashReport(
            crash,
            calls = crash.calls.flatMap { frames[it].orEmpty() },
            // Data that only looks like an address is not worth a row.
            stack = crash.stack.flatMap { frames[it].orEmpty() }.filter { it.function != UNKNOWN },
            sameBuild = crash.firmware == null || sha256(elfFile).startsWith(crash.firmware),
            sketchDir = sketch,
        )
    }

    /** The build's compiler has the tool next to it, under the same prefix. */
    private fun addr2line(props: Map<String, String>): String? {
        val dir = props["compiler.path"]?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        val prefix = listOf("compiler.cpp.cmd", "compiler.c.cmd", "compiler.c.elf.cmd").firstNotNullOfOrNull { props[it] }?.let(::toolPrefix)
        val names = env.hostPath(dir).list().orEmpty().filter { it.endsWith("addr2line") }
        val name = names.firstOrNull { it == prefix + "addr2line" } ?: names.minByOrNull { it.length } ?: return null
        return "$dir/$name"
    }

    companion object {
        const val UNKNOWN = "Unknown"
        private val FRAME = Regex("""^(?:0x([0-9a-fA-F]+): | \(inlined by\) )(.+) at (.+):(\d+|\?)(?: \(discriminator \d+\))?$""")

        /** "xtensa-esp32-elf-g++" -> "xtensa-esp32-elf-". */
        internal fun toolPrefix(compiler: String): String = compiler.substringAfterLast('/').replace(Regex("""(gcc|g\+\+|cc|c\+\+)$"""), "")

        /** Reads what `addr2line -pfiaC` prints. A function that was inlined comes before the one it is in. */
        internal fun parse(output: String): List<Frame> {
            var address = 0L
            return output.lines().mapNotNull { line ->
                val (at, function, path, number) = FRAME.find(line.replace("?? ??:", "?? at ??:"))?.destructured ?: return@mapNotNull null
                if (at.isNotEmpty()) address = at.toLong(16)
                Frame(
                    address, if (function == "??") UNKNOWN else function,
                    path.takeIf { it != "??" }?.let(::tidy), number.toIntOrNull() ?: 0, inlined = at.isEmpty(),
                )
            }
        }

        /** "/a/b/../c" -> "/a/c". */
        private fun tidy(path: String): String {
            if ("/." !in path) return path
            val parts = ArrayList<String>()
            for (part in path.split('/')) if (part == ".." && parts.size > 1) parts.removeAt(parts.lastIndex) else if (part != ".") parts += part
            return parts.joinToString("/")
        }

        private fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
