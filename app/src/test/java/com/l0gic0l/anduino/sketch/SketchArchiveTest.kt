package com.l0gic0l.anduino.sketch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SketchArchiveTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() } }
    }.toByteArray()

    private fun pack(repo: SketchRepository, leaveOut: Set<File> = emptySet()) =
        ByteArrayOutputStream().also { SketchArchive.write(repo.list().map { s -> s.dir }, it, leaveOut) }.toByteArray()

    private fun unpack(bytes: ByteArray, name: String = "backup") = SketchArchive.read(bytes.inputStream(), tmp.newFolder(), name)

    @Test
    fun aSketchbookComesBackAsItWas() {
        val old = SketchRepository(tmp.newFolder("old"))
        val blink = old.create("Blink")
        File(blink, "src/motor").mkdirs()
        File(blink, "src/motor/motor.cpp").writeText("int speed;")
        File(blink, "build").mkdirs()
        File(blink, "build/Blink.bin").writeText("not this")
        File(blink, ".hidden").writeText("nor this")
        File(blink, "Blink.ino").setLastModified(1_600_000_000_000)
        old.create("Dial")
        File(tmp.root, "old/libraries/Servo").mkdirs()

        val bytes = pack(old)
        assertTrue(SketchArchive.isZip(bytes))
        val new = SketchRepository(tmp.newFolder("new"))
        val restored = new.restore(unpack(bytes))
        assertEquals(listOf("Blink", "Dial"), restored.added.map { it.name })
        assertEquals("int speed;", File(tmp.root, "new/Blink/src/motor/motor.cpp").readText())
        assertFalse(File(tmp.root, "new/Blink/build").exists() || File(tmp.root, "new/Blink/.hidden").exists())
        assertEquals(1_600_000_000_000, File(tmp.root, "new/Blink/Blink.ino").lastModified())
    }

    @Test
    fun aRestoreNeverChangesASketch() {
        val repo = SketchRepository(tmp.newFolder("book"))
        repo.create("Blink")
        val dial = repo.create("Dial")
        val bytes = pack(repo)
        File(dial, "Dial.ino").writeText("// newer")
        val first = repo.restore(unpack(bytes))
        assertEquals(listOf("Dial_2"), first.added.map { it.name })
        assertEquals(1, first.same)
        assertEquals("// newer", File(dial, "Dial.ino").readText())
        assertEquals(SketchRepository.TEMPLATE, File(first.added[0], "Dial_2.ino").readText())
        // Once more brings nothing new.
        assertEquals(SketchRepository.Restored(emptyList(), 2), repo.restore(unpack(bytes)))
    }

    @Test
    fun readsZipsMadeElsewhere() {
        // As a download of a project from GitHub, and files packed without a folder.
        val found = unpack(zip("project-main/README.md" to "", "project-main/firmware/firmware.ino" to "a", "project-main/firmware/pins.h" to "b", "__MACOSX/x.ino" to ""))
        assertEquals(listOf("firmware"), found.map { it.name })
        val flat = unpack(zip("Clock.ino" to "a", "time.h" to "b"), "My clock")
        assertEquals("Clock", SketchRepository(tmp.newFolder("flat")).restore(flat).added.single().name)
        assertTrue(unpack(zip("photo.txt" to "")).isEmpty())
    }

    @Test
    fun aZipCannotWriteOutsideItsFolder() {
        assertThrows(IOException::class.java) { unpack(zip("../../evil.ino" to "")) }
        assertThrows(IOException::class.java) { unpack(zip("..\\evil.ino" to "")) }
    }

    @Test
    fun secretsCanStayBehind() {
        val repo = SketchRepository(tmp.newFolder("book"))
        val dir = repo.create("Wifi")
        repo.addFile(dir, "arduino_secrets.h")
        repo.addFile(dir, "pins.h")
        val secrets = SketchArchive.secrets(dir)
        assertEquals(listOf("arduino_secrets.h"), secrets.map { it.name })
        val back = unpack(pack(repo, secrets.toSet())).single()
        assertEquals(setOf("Wifi.ino", "pins.h"), back.list()!!.toSet())
    }
}
