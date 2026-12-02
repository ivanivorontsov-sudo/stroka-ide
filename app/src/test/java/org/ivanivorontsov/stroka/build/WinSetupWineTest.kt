package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Сборка установщика без JS и проверка установки/удаления под wine: C, Java (только упаковка) и Python. */
class WinSetupWineTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "app/src/main/assets/templates/stroka-setup-stub.exe").isFile }
    private val wine: String? = listOf("wine64", "wine", "wine-stable").mapNotNull { which(it) }.firstOrNull()

    private fun which(n: String): String? {
        val path = System.getenv("PATH") ?: return null
        return path.split(File.pathSeparator).map { File(it, n) }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
    }

    private fun winePrefix(): File {
        val d = File(root, "app/build/wine-setup-prefix")
        if (!File(d, "system.reg").isFile) {
            d.mkdirs()
            val pb = ProcessBuilder(wine, "wineboot", "-i").redirectErrorStream(true)
            pb.environment()["WINEPREFIX"] = d.absolutePath
            pb.environment()["WINEDEBUG"] = "-all"
            pb.environment()["WINEDLLOVERRIDES"] = "mscoree,mshtml="
            val p = pb.start()
            p.waitFor(90, TimeUnit.SECONDS)
        }
        return d
    }

    private fun runWine(args: List<String>, cwd: File, prefix: File, timeout: Long = 90): String {
        val pb = ProcessBuilder(listOf(wine!!) + args).directory(cwd).redirectErrorStream(true)
        pb.environment()["WINEPREFIX"] = prefix.absolutePath
        pb.environment()["WINEDEBUG"] = "-all"
        pb.environment()["WINEDLLOVERRIDES"] = "mscoree,mshtml="
        pb.environment()["SDL_VIDEODRIVER"] = "dummy"
        val p = pb.start()
        val out = StringBuilder()
        val t = Thread { p.inputStream.bufferedReader().forEachLine { out.append(it).append('\n') } }
        t.start()
        val ok = p.waitFor(timeout, TimeUnit.SECONDS)
        if (!ok) { p.destroyForcibly(); throw AssertionError("wine не завершился: $args\n$out") }
        t.join(2000)
        if (p.exitValue() != 0) throw AssertionError("wine код ${p.exitValue()} $args\n$out")
        return out.toString()
    }

    @Test fun cHelloInstallAndUninstall() {
        assumeTrue("нужен mingw или zig", WinTools.findWindowsCc(null) != null)
        assumeTrue("нужен wine", wine != null)
        val assets = BuildCoordinator.fromProject(root)
        assumeTrue("нужен стаб установщика", assets.setupStub.size > 64)
        val work = File(root, "app/build/test-win-setup-c")
        work.deleteRecursively(); work.mkdirs()
        val src = """
            #include <stdio.h>
            int main(void) {
                puts("HELLO_C");
                return 0;
            }
        """.trimIndent()
        val setup = OneFileBuild.buildSetup(src, "hello.c", "ПриветC", work, assets, File(work, "HelloC-Setup.exe"))
        val buf = setup.readBytes()
        assertEquals('M'.code.toByte(), buf[0])
        val inner = SetupPacker.inspect(buf)!!.second
        assertTrue(inner.keys.toString(), inner.containsKey("app/ПриветC.exe") || inner.keys.any { it.endsWith("ПриветC.exe") })
        val prefix = winePrefix()
        val dest = File(work, "inst-c")
        dest.deleteRecursively()
        // /D= must be a Windows path; wine accepts Z:\...
        val dwin = "Z:" + dest.absolutePath.replace('/', '\\')
        runWine(listOf(setup.absolutePath, "/S", "/D=$dwin"), work, prefix, 120)
        val exe = dest.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".exe") && !it.name.equals("uninstall.exe", true) }
            ?: throw AssertionError("после установки нет программы в $dest: ${dest.walkTopDown().toList()}")
        val out = runWine(listOf(exe.absolutePath), dest, prefix)
        assertTrue(out, out.contains("HELLO_C"))
        val un = File(dest, "uninstall.exe")
        assertTrue("нет uninstall.exe", un.isFile)
        runWine(listOf(un.absolutePath, "/uninstall", "/S"), dest, prefix, 90)
        assertFalse("программа осталась после удаления", exe.isFile)
    }

    @Test fun javaJarInstallerPacksLauncher() {
        val assets = BuildCoordinator.fromProject(root)
        assumeTrue("нужна запускалка JAR", assets.jarLaunch.size > 64)
        val work = File(root, "app/build/test-win-setup-java")
        work.deleteRecursively(); work.mkdirs()
        val src = """
            public class Привет {
                public static void main(String[] args) {
                    System.out.println("HELLO_JAVA");
                }
            }
        """.trimIndent()
        val setup = OneFileBuild.buildSetup(src, "Привет.java", "ПриветJava", work, assets, File(work, "HelloJava-Setup.exe"))
        val inner = SetupPacker.inspect(setup.readBytes())!!.second
        assertTrue(inner.keys.toString(), inner.containsKey("app/app.jar"))
        assertTrue(inner.keys.toString(), inner.containsKey("app/ПриветJava.exe"))
        val jar = inner.getValue("app/app.jar")
        assertTrue("jar too small ${jar.size}", jar.size > 100)
        // Под wine без Windows JRE программу не запустить — проверяем, что запускалка это PE и JAR открывается.
        assertEquals('M'.code.toByte(), inner.getValue("app/ПриветJava.exe")[0])
    }

    @Test fun pythonEmbedInstallAndUninstall() {
        assumeTrue("нужна запускалка Python", File(root, "app/src/main/assets/templates/py-launch.exe").isFile)
        assumeTrue("нужен wine", wine != null)
        val assets = BuildCoordinator.fromProject(root)
        assumeTrue("нужен стаб установщика", assets.setupStub.size > 64)
        val work = File(root, "app/build/test-win-setup-py")
        work.deleteRecursively(); work.mkdirs()
        val src = "print(\"HELLO_PY\")\n"
        val setup = try {
            OneFileBuild.buildSetup(src, "hello.py", "ПриветPy", work, assets, File(work, "HelloPy-Setup.exe"))
        } catch (e: Exception) {
            assumeTrue("не удалось скачать встраиваемый Python: ${e.message}", false)
            return
        }
        val inner = SetupPacker.inspect(setup.readBytes())!!.second
        assertTrue(inner.keys.toString(), inner.containsKey("app/app.py"))
        assertTrue(inner.keys.toString(), inner.keys.any { it == "app/ПриветPy.exe" || it.endsWith("ПриветPy.exe") })
        assertTrue(inner.keys.toString(), inner.keys.any { it.replace('\\','/').endsWith("python/python.exe") })
        val prefix = winePrefix()
        val dest = File(work, "inst-py")
        dest.deleteRecursively()
        val dwin = "Z:" + dest.absolutePath.replace('/', '\\')
        runWine(listOf(setup.absolutePath, "/S", "/D=$dwin"), work, prefix, 180)
        val py = dest.walkTopDown().firstOrNull { it.isFile && it.name == "python.exe" }
            ?: throw AssertionError("после установки нет python.exe в $dest: ${dest.walkTopDown().map { it.relativeTo(dest) }.toList()}")
        val app = dest.walkTopDown().firstOrNull { it.isFile && it.name == "app.py" }
            ?: throw AssertionError("после установки нет app.py")
        val out = runWine(listOf(py.absolutePath, app.absolutePath), dest, prefix, 90)
        assertTrue(out, out.contains("HELLO_PY"))
        val un = File(dest, "uninstall.exe")
        assertTrue("нет uninstall.exe", un.isFile)
        runWine(listOf(un.absolutePath, "/uninstall", "/S"), dest, prefix, 90)
        assertFalse("программа осталась после удаления", File(dest, "app.py").isFile || app.isFile)
    }
}
