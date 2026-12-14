package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.URL
import java.util.concurrent.TimeUnit

/** Kotlin с fun main() → один переносной EXE и установщик Windows, JAR запускается обычной Java. */
class KotlinWindowsTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "app/src/main/assets/toolchain/android.jar").isFile }

    private fun stdlib(): File {
        val f = File(root, "app/src/main/assets/libs/kotlin/kotlin-stdlib-2.4.0.jar")
        if (!f.isFile) {
            f.parentFile.mkdirs()
            URL("https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.4.0/kotlin-stdlib-2.4.0.jar").openStream().use { inp ->
                f.outputStream().use { inp.copyTo(it) }
            }
        }
        return f
    }

    @Test fun kotlinMainBecomesExeSetupAndRunsOnJava() {
        assumeTrue("нужен kotlin-stdlib", stdlib().length() > 10_000)
        val assets = BuildCoordinator.fromProject(root)
        assumeTrue(assets.kotlinStdlib != null && assets.jarLaunch.size > 64 && assets.setupStub.size > 64)
        val src = "fun main() {\n    println(\"HELLO_KT\")\n}\n"
        val work = File(root, "app/build/test-kt-win").apply { deleteRecursively(); mkdirs() }
        val exe = OneFileBuild.buildExe(src, "main.kt", "ПриветKT", work, assets, File(work, "ПриветKT.exe"))
        val buf = exe.readBytes()
        assertEquals('M'.code.toByte(), buf[0])
        assertEquals("STRJAR01", String(buf, buf.size - 16, 8, Charsets.US_ASCII))
        val off = PeImage.checksumOffset(buf)!!
        assertEquals(PeImage.stored(buf), PeImage.checksum(buf, off))

        val setup = OneFileBuild.buildSetup(src, "main.kt", "ПриветKT", File(work, "s"), assets, File(work, "ПриветKT-Setup.exe"), options = SetupOptions("ПриветKT", "1.0"))
        val inner = SetupPacker.inspect(setup.readBytes())!!.second
        assertTrue(inner.keys.toString(), inner.keys.any { it.endsWith("/app.jar") || it == "app/app.jar" })
        assertTrue(inner.keys.toString(), inner.keys.any { it.endsWith("kotlin-stdlib-2.4.0.jar") })
        assertTrue(inner.keys.toString(), inner.containsKey("app/meta.txt") || inner.keys.any { it.endsWith("meta.txt") })
        val setupBytes = setup.readBytes()
        val soff = PeImage.checksumOffset(setupBytes)!!
        assertEquals(PeImage.stored(setupBytes), PeImage.checksum(setupBytes, soff))

        val runDir = File(work, "run").apply { mkdirs() }
        for ((path, bytes) in inner) {
            if (path.endsWith(".jar")) File(runDir, File(path).name).writeBytes(bytes)
        }
        val p = ProcessBuilder("java", "-jar", File(runDir, "app.jar").absolutePath).directory(runDir).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertTrue(p.waitFor(60, TimeUnit.SECONDS))
        assertEquals(out, 0, p.exitValue())
        assertTrue(out, out.contains("HELLO_KT"))

        val wine = listOf("wine64", "wine").firstOrNull { n ->
            System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, n).canExecute() }
        }
        if (wine != null) {
            val pb = ProcessBuilder(wine, exe.absolutePath, "--stroka-batch").directory(work).redirectErrorStream(true)
            pb.environment()["WINEDEBUG"] = "-all"
            val w = pb.start()
            val wout = w.inputStream.bufferedReader().readText()
            assertTrue(w.waitFor(40, TimeUnit.SECONDS))
            // 2 — запускалка нашла JAR и не нашла Windows-Java. 0 — если Java в wine всё же есть и программа напечатала текст.
            assertTrue(wout + " code=" + w.exitValue(), w.exitValue() == 2 || (w.exitValue() == 0 && wout.contains("HELLO_KT")))
        }
    }
}
