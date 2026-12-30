package org.ivanivorontsov.stroka.run

import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.Proc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class ConsoleHangFixTest {

    private fun root(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        while (dir.parentFile != null && !File(dir, "app/src/main/assets/ponyatny/yadro.js").isFile) dir = dir.parentFile
        return dir
    }

    private fun node(): String? = listOf("/usr/local/bin/node", "/usr/bin/node").firstOrNull { File(it).canExecute() }

    private fun q(s: String) = org.json.JSONObject.quote(s)

    private fun runNode(script: String, timeoutSec: Long): Pair<Boolean, String> {
        val f = File.createTempFile("stroka-test", ".cjs")
        f.writeText(script)
        val p = ProcessBuilder(node(), f.absolutePath).redirectErrorStream(true).start()
        val out = StringBuilder()
        val t = Thread { p.inputStream.bufferedReader().forEachLine { out.append(it).append('\n') } }.apply { start() }
        val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!done) p.destroyForcibly()
        t.join(2000)
        f.delete()
        return done to out.toString()
    }

    @Test
    fun ponyatnyConsoleRunEnablesLoopGuard() {
        val script = BuildCoordinator.runScript("пока истина\nконец\n", "/* yadro */")
        assertTrue("консольный запуск «Понятного» должен компилироваться с guard: true", script.contains("guard: true"))
    }

    @Test
    fun ponyatnyInfiniteLoopIsInterruptedByGuard() {
        if (node() == null) return
        val yadro = File(root(), "app/src/main/assets/ponyatny/yadro.js").absolutePath
        val src = "пусть н = 0\nпока истина\n  н = н + 1\nконец\n"
        assertTrue(BuildCoordinator.runScript(src, "").contains("guard: true"))
        val js = "const Y = require(" + q(yadro) + ");\n" +
            "const src = " + q(src) + ";\n" +
            "try {\n" +
            "  const code = Y.compile(src, { guard: true });\n" +
            "  const __R = Y.makeRuntime({ write: () => {}, writeErr: () => {}, maxSteps: 200000 });\n" +
            "  (0, eval)(code);\n" +
            "  console.log('NO_ERROR');\n" +
            "} catch (e) { console.log('ERR ' + (e && e.message)); }\n"
        val (done, out) = runNode(js, 20)
        assertTrue("бесконечный цикл должен прерваться, а не висеть: " + out, done)
        assertTrue(out, out.contains("слишком долго"))
    }

    @Test
    fun ponyatnyNormalLoopStillWorksWithGuard() {
        if (node() == null) return
        val yadro = File(root(), "app/src/main/assets/ponyatny/yadro.js").absolutePath
        val src = "пусть s = 0\nдля i от 1 до 100\n  s = s + i\nконец\nнапиши s\n"
        val js = "const Y = require(" + q(yadro) + ");\n" +
            "const lines = Y.run(" + q(src) + ", { guard: true, write: () => {} });\n" +
            "console.log('LINES ' + JSON.stringify(lines));\n"
        val (done, out) = runNode(js, 20)
        assertTrue(done)
        assertTrue(out, out.contains("5050"))
    }

    @Test
    fun processTimeoutWorksEvenIfProcessKeepsStdoutOpen() {
        val t0 = System.nanoTime()
        val r = Proc.run(listOf("sh", "-c", "sleep 30"), File("."), timeoutSec = 2)
        val sec = (System.nanoTime() - t0) / 1_000_000_000.0
        assertEquals(r.out, 124, r.code)
        assertTrue("таймаут сработал слишком поздно: $sec с", sec < 10)
        assertTrue(r.out.contains("превысила"))
    }

    @Test
    fun clearButtonIsAlwaysVisibleInPanelHeader() {
        val xml = File(root(), "app/src/main/res/layout/bottom_panel.xml").readText()
        val clear = xml.indexOf("@+id/panelClear")
        val scroll = xml.indexOf("@+id/panelActionsScroll")
        val lang = xml.indexOf("@+id/panelLang")
        val full = xml.indexOf("@+id/panelFullscreen")
        assertTrue(clear > 0 && scroll > 0)
        assertTrue(clear < scroll)
        assertTrue(scroll < lang && scroll < full)
        for (id in listOf("panelStop", "panelCopy", "panelClose", "panelCollapse", "tabConsole", "tabPreview", "panelStatus")) {
            assertTrue(id, xml.contains("@+id/$id"))
        }
        assertFalse(xml.substring(scroll).contains("@+id/panelClear"))
    }
}
