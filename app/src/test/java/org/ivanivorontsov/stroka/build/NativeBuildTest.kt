package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Нативная сборка «Понятного» 2.8 из Строки: ELF запускается и печатает то же, что и обычный запуск. */
class NativeBuildTest {
    private fun root(): File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "app/src/main/assets/ponyatny/nativ.js").isFile }

    @Test fun buildsLinuxElfAndWindowsPe() {
        val r = root()
        val yadro = File(r, "app/src/main/assets/ponyatny/yadro.js").readText()
        val nativ = File(r, "app/src/main/assets/ponyatny/nativ.js").readText()
        val src = "пусть имя = \"мир\"\nпокажи \"Привет, {имя}!\"\nпусть с = 0\nдля к от 1 до 10\n    с = с + к\nконец\nпокажи с\n"
        val elf = PonyatnyJs.compileNative(src, yadro, nativ, "linux")
        assertEquals(0x7f, elf[0].toInt() and 0xff); assertEquals('E'.code.toByte(), elf[1])
        val pe = PonyatnyJs.compileNative(src, yadro, nativ, "windows")
        assertEquals('M'.code.toByte(), pe[0]); assertEquals('Z'.code.toByte(), pe[1])
        assumeTrue(System.getProperty("os.name").lowercase().contains("linux") && System.getProperty("os.arch").let { it == "amd64" || it == "x86_64" })
        val f = Files.createTempFile("pon", ".bin").toFile().apply { writeBytes(elf); setExecutable(true) }
        val p = ProcessBuilder(f.absolutePath).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertEquals(0, p.waitFor())
        assertTrue(out, out.contains("Привет, мир!") && out.contains("55"))
        f.delete()
    }
}
