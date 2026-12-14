package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class LinuxPackageTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "app/src/main/assets/ponyatny/yadro.js").isFile }

    @Test fun pythonDebIsArchitectureAll() {
        val assets = BuildCoordinator.fromProject(root)
        val work = File(root, "app/build/test-deb-py").apply { deleteRecursively(); mkdirs() }
        val deb = OneFileBuild.buildLinuxDeb("print('HELLO_DEB')\n", "hello.py", "Привет", "1.2.0", work, assets, File(work, "hi.deb"))
        assertEquals("!<arch>\n", String(deb.readBytes(), 0, 8, Charsets.US_ASCII))
        val dpkg = listOf("/usr/bin/dpkg-deb", "/bin/dpkg-deb").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("нужен dpkg-deb", dpkg != null)
        val p = ProcessBuilder(dpkg!!.path, "--info", deb.path).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertTrue(p.waitFor(20, TimeUnit.SECONDS))
        assertEquals(out, 0, p.exitValue())
        assertTrue(out, out.contains("Architecture: all"))
        assertTrue(out, out.contains("Depends: python3"))
        assertTrue(out, out.contains("Version: 1.2.0"))
        val x = File(work, "x")
        val ex = ProcessBuilder(dpkg.path, "-x", deb.path, x.path).redirectErrorStream(true).start()
        val exOut = ex.inputStream.bufferedReader().readText()
        assertEquals(exOut, 0, ex.waitFor())
        val script = x.walkTopDown().first { it.name == "app.py" }
        assertEquals("print('HELLO_DEB')\n", script.readText())
    }
}
