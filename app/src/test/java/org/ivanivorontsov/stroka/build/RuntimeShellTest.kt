package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class RuntimeShellTest {
    @Test
    fun builtAppShellHidesEmptyLogAndKeepsUserOutputArea() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val html = File(root, "app/src/main/assets/runtime/index.html").readText()
        val shell = File(root, "app/src/main/assets/runtime/shell.js").readText()
        assertTrue(html.contains("id=\"log\""))
        assertTrue("пустой журнал должен быть скрыт", html.contains("#log{display:none") || html.contains("#log {display:none") || html.contains("#log{display:none;"))
        assertFalse("старое пустое поле с min-height больше не должно быть", html.contains("min-height:120px"))
        assertTrue(html.contains("id=\"logfull\""))
        assertTrue(html.contains("id=\"loglang\""))
        assertTrue(html.contains("i18n.js"))
        assertTrue(shell.contains("has-output"))
        assertTrue(shell.contains("setFullscreen"))
        assertTrue("поле ввода программы остаётся в оболочке", html.contains("id=\"promptin\""))
    }

    @Test
    fun ponyatnyGuiProgramPacksHiddenLogRuntime() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val assets = BuildCoordinator.fromProject(root)
        val src = """
            окно("Танцор", 240, 240)
            кнопка("Случайный танец", функция() => залей("чёрный"))
            залей("чёрный")
        """.trimIndent()
        val www = OneFileBuild.ponWww(src, "Танцор", assets)
        val html = www.getValue("index.html").toString(Charsets.UTF_8)
        assertTrue(www.containsKey("i18n.js"))
        assertTrue(html.contains("#log{display:none") || html.contains("#log{display:none;"))
        assertFalse(html.contains("min-height:120px"))
        val work = File(root, "app/build/test-dancer-shell")
        work.deleteRecursively()
        val apk = OneFileBuild.buildApk(src, "танцор.pon", "Танцор", work, assets, File(work, "Танцор.apk"))
        assertTrue(apk.isFile && apk.length() > 1000)
        java.util.zip.ZipFile(apk).use { zip ->
            val packed = zip.getEntry("assets/www/index.html") ?: zip.getEntry("assets/index.html")
            assertTrue("в APK должна быть оболочка", packed != null || zip.entries().toList().any { it.name.endsWith("index.html") })
            val i18n = zip.entries().toList().any { it.name.endsWith("i18n.js") }
            assertTrue("в APK должен быть i18n.js", i18n)
        }
    }

    @Test
    fun runtimeI18nTranslatesPreviewLanguages() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val node = listOf("/exec-daemon/node", "/usr/bin/node", "/usr/local/bin/node").map { File(it) }.firstOrNull { it.canExecute() }
        assumeTrue("нужен node", node != null)
        val script = """
            const i18n = require(${json(File(root, "app/src/main/assets/runtime/i18n.js").absolutePath)});
            const assert = require('assert');
            assert.strictEqual(i18n.translate('Консоль', 'en'), 'Console');
            assert.strictEqual(i18n.translate('Случайный танец', 'pl'), 'Losowy taniec');
            assert.strictEqual(i18n.translate('Случайный танец', 'es'), 'Baile aleatorio');
            assert.strictEqual(i18n.translate('Консоль', 'ru'), 'Консоль');
            console.log('ok');
        """.trimIndent()
        val proc = ProcessBuilder(node!!.absolutePath, "-e", script).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        assertTrue(proc.waitFor(20, TimeUnit.SECONDS))
        assertTrue(out, proc.exitValue() == 0 && out.contains("ok"))
    }

    @Test
    fun idePanelHasFullscreenAndLanguageControls() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val panel = File(root, "app/src/main/res/layout/bottom_panel.xml").readText()
        assertTrue(panel.contains("@+id/panelFullscreen"))
        assertTrue(panel.contains("@+id/panelLang"))
        val activity = File(root, "app/src/main/java/org/ivanivorontsov/stroka/ui/MainActivity.kt").readText()
        assertTrue(activity.contains("togglePanelFullscreen"))
        assertTrue(activity.contains("pickConsoleLang"))
        assertTrue(activity.contains("applyPreviewLang"))
    }

    private fun json(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
