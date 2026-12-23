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
        assertTrue("переключатель языков должен быть в меню журнала", html.contains("id=\"logmenu\"") && html.contains("id=\"logmenupop\"") && html.contains("id=\"loglang\""))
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
    fun runtimeI18nTranslatesPreviewLanguagesWithoutLooping() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val node = listOf("/exec-daemon/node", "/usr/bin/node", "/usr/local/bin/node").map { File(it) }.firstOrNull { it.canExecute() }
        assumeTrue("нужен node", node != null)
        val script = """
            const assert = require('assert');
            let pendingRecords = [];
            let activeObserver = null;
            let observerFires = 0;
            global.MutationObserver = class {
              constructor(cb) { this.cb = cb; this.connected = false; }
              observe() { this.connected = true; activeObserver = this; }
              disconnect() { this.connected = false; }
              takeRecords() { const r = pendingRecords; pendingRecords = []; return r; }
            };
            function notifyDomMutation() {
              if (!activeObserver || !activeObserver.connected) return;
              pendingRecords.push({ addedNodes: [{ nodeType: 1 }] });
              queueMicrotask(() => {
                if (!activeObserver || !activeObserver.connected || pendingRecords.length === 0) return;
                const recs = activeObserver.takeRecords();
                observerFires++;
                if (observerFires > 10) throw new Error('Infinite MutationObserver loop detected!');
                activeObserver.cb(recs);
              });
            }
            let relanguageCalls = 0;
            global.StrokaShell = {
              relanguage() {
                relanguageCalls++;
                notifyDomMutation();
              }
            };
            function makeEl(id, text) {
              const el = {
                id, nodeType: 1, tagName: 'DIV', childNodes: [],
                _text: text || '',
                get textContent() { return this._text; },
                set textContent(v) { this._text = v; notifyDomMutation(); },
                getAttribute() { return null; },
                setAttribute() {},
                querySelector() { return null; }
              };
              return el;
            }
            const els = {
              logtitle: makeEl('logtitle', 'Консоль'),
              logfull: makeEl('logfull', 'На весь экран'),
              promptin: Object.assign(makeEl('promptin', ''), { placeholder: 'Ввод' }),
              promptok: makeEl('promptok', 'ОК')
            };
            const doc = {
              documentElement: { lang: 'ru', nodeType: 1, tagName: 'HTML', childNodes: [] },
              body: { nodeType: 1, tagName: 'BODY', childNodes: Object.values(els) },
              defaultView: {},
              getElementById(id) { return els[id] || null; }
            };
            const i18n = require(${json(File(root, "app/src/main/assets/runtime/i18n.js").absolutePath)});
            assert.strictEqual(i18n.translate('Консоль', 'en'), 'Console');
            assert.strictEqual(i18n.translate('Случайный танец', 'pl'), 'Losowy taniec');
            assert.strictEqual(i18n.translate('Случайный танец', 'es'), 'Baile aleatorio');
            assert.strictEqual(i18n.translate('Консоль', 'ru'), 'Консоль');

            i18n.setLang('en', doc);
            i18n.setLang('pl', doc);
            i18n.setLang('es', doc);
            setTimeout(() => {
              assert.strictEqual(els.logtitle.textContent, 'Consola');
              assert.strictEqual(relanguageCalls, 3);
              assert.strictEqual(observerFires, 0, 'apply() must not trigger MutationObserver loop');
              console.log('ok');
            }, 20);
        """.trimIndent()
        val proc = ProcessBuilder(node!!.absolutePath, "-e", script).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        assertTrue(proc.waitFor(20, TimeUnit.SECONDS))
        assertTrue(out, proc.exitValue() == 0 && out.contains("ok"))
    }

    @Test
    fun idePanelHasFullscreenCodePreviewAndMenuHumanLang() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val panel = File(root, "app/src/main/res/layout/bottom_panel.xml").readText()
        assertTrue(panel.contains("@+id/panelFullscreen"))
        assertTrue(panel.contains("@+id/panelLang"))
        val menu = File(root, "app/src/main/res/menu/main.xml").readText()
        assertTrue("выбор человеческого языка должен быть в меню", menu.contains("@+id/action_console_lang"))
        val activity = File(root, "app/src/main/java/org/ivanivorontsov/stroka/ui/MainActivity.kt").readText()
        assertTrue(activity.contains("togglePanelFullscreen"))
        assertTrue(activity.contains("pickConsoleLang"))
        assertTrue(activity.contains("pickCodePreviewLang"))
        assertTrue(activity.contains("applyPreviewLang"))
        assertFalse("панель RU/EN/PL/ES не должна навязываться прямо в консоли предпросмотра", activity.contains("enablePreviewBar"))
    }

    private fun json(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
