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
        assertTrue("переключатель предпросмотра кода должен быть в меню журнала", html.contains("id=\"logcode\""))
        for (langId in listOf("ponyatny", "javascript", "python", "java", "kotlin", "c")) {
            assertTrue("в меню должен быть язык $langId", html.contains("value=\"$langId\""))
        }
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
        val www = OneFileBuild.ponWww(src, "Танцор", assets, fileName = "танцор.pon")
        val html = www.getValue("index.html").toString(Charsets.UTF_8)
        val programJs = www.getValue("program.js").toString(Charsets.UTF_8)
        assertTrue(www.containsKey("i18n.js"))
        assertTrue("program.js должен содержать codePreviews", programJs.contains("codePreviews:"))
        for (langId in listOf("ponyatny", "javascript", "python", "java", "kotlin", "c")) {
            assertTrue("в codePreviews должен быть $langId", programJs.contains("\"$langId\":"))
        }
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


    @Test
    fun runtimeShellSwitchesCodePreviewAndHumanLangWithoutLooping() {
        val root = PonyatnyCalculatorBuildTest.locateRoot()
        val node = listOf("/exec-daemon/node", "/usr/bin/node", "/usr/local/bin/node").map { File(it) }.firstOrNull { it.canExecute() }
        assumeTrue("нужен node", node != null)
        val script = """
            const assert = require('assert');
            const fs = require('fs');
            const vm = require('vm');
            let pendingRecords = [];
            let activeObserver = null;
            let observerFires = 0;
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
            class MockClassList {
              constructor() { this.set = new Set(); }
              add(c) { this.set.add(c); }
              remove(c) { this.set.delete(c); }
              toggle(c, on) { if (on) this.set.add(c); else this.set.delete(c); }
              contains(c) { return this.set.has(c); }
            }
            function makeEl(id, tag, text) {
              const attrs = {};
              const el = {
                id, nodeType: 1, tagName: (tag || 'DIV').toUpperCase(),
                childNodes: [], classList: new MockClassList(), hidden: false,
                value: '', scrollTop: 0, scrollHeight: 42,
                _text: text || '',
                get textContent() {
                  if (this.childNodes.length > 0) return this.childNodes.map(c => c.textContent || c.nodeValue || '').join('');
                  return this._text;
                },
                set textContent(v) { this.childNodes = []; this._text = String(v); notifyDomMutation(); },
                appendChild(c) { this.childNodes.push(c); notifyDomMutation(); return c; },
                getAttribute(k) { return attrs[k] !== undefined ? attrs[k] : null; },
                setAttribute(k, v) { attrs[k] = String(v); },
                removeAttribute(k) { delete attrs[k]; },
                contains(t) { return t === this || this.childNodes.includes(t); },
                querySelector(sel) {
                  if (sel === 'option[value=""]') return this._outOpt || null;
                  return null;
                },
                addEventListener() {}
              };
              return el;
            }
            const outOpt = makeEl('', 'OPTION', 'Вывод консоли');
            const els = {
              title: makeEl('title', 'H1', 'Программа'),
              log: Object.assign(makeEl('log', 'DIV', ''), { hidden: true }),
              logbar: makeEl('logbar', 'DIV', ''),
              logtitle: makeEl('logtitle', 'SPAN', 'Консоль'),
              logfull: makeEl('logfull', 'BUTTON', 'На весь экран'),
              logmenu: makeEl('logmenu', 'BUTTON', '⋮'),
              logmenupop: Object.assign(makeEl('logmenupop', 'DIV', ''), { hidden: true }),
              logcodelabel: makeEl('logcodelabel', 'LABEL', 'Предпросмотр кода'),
              logcode: Object.assign(makeEl('logcode', 'SELECT', ''), { _outOpt: outOpt }),
              loglanglabel: makeEl('loglanglabel', 'LABEL', 'Язык предпросмотра'),
              loglang: Object.assign(makeEl('loglang', 'SELECT', ''), { value: 'ru' }),
              calc: Object.assign(makeEl('calc', 'SECTION', ''), { hidden: true }),
              screen: makeEl('screen', 'DIV', '0'),
              promptin: Object.assign(makeEl('promptin', 'INPUT', ''), { placeholder: 'Ввод' }),
              promptok: makeEl('promptok', 'BUTTON', 'ОК')
            };
            const doc = {
              documentElement: { lang: 'ru', nodeType: 1, tagName: 'HTML', childNodes: [] },
              body: { nodeType: 1, tagName: 'BODY', childNodes: Object.values(els) },
              getElementById(id) { return els[id] || null; },
              createElement(tag) { return makeEl('', tag, ''); },
              createTextNode(t) { return { nodeType: 3, nodeValue: String(t), textContent: String(t) }; },
              addEventListener() {}
            };
            const sandbox = {
              console, queueMicrotask, setTimeout,
              MutationObserver: class {
                constructor(cb) { this.cb = cb; this.connected = false; }
                observe() { this.connected = true; activeObserver = this; }
                disconnect() { this.connected = false; }
                takeRecords() { const r = pendingRecords; pendingRecords = []; return r; }
              },
              document: doc,
              __STROKA__: {
                title: 'Тест',
                mode: 'auto',
                codePreviews: {
                  ponyatny: '# Понятный\nпечать("Привет, мир!")',
                  javascript: '// JS\nconsole.log("Привет, мир!");',
                  python: '# Python\nprint("Привет, мир!")',
                  java: '// Java\nSystem.out.println("Привет, мир!");',
                  kotlin: '// Kotlin\nprintln("Привет, мир!")',
                  c: '// C\nprintf("Привет, мир!\\n");'
                }
              },
              StrokaRuntime: {
                makeIo(logFn) { return { log: logFn }; },
                showErr(e) { return String(e); }
              },
              PonyatnyYadro: { makeRuntime(io) { return { io }; } },
              __strokaMain(R) { R.io.log('Привет, мир!'); }
            };
            sandbox.window = sandbox;
            sandbox.self = sandbox;
            sandbox.globalThis = sandbox;
            doc.defaultView = sandbox;
            vm.createContext(sandbox);
            vm.runInContext(fs.readFileSync(${json(File(root, "app/src/main/assets/runtime/i18n.js").absolutePath)}, 'utf8'), sandbox);
            vm.runInContext(fs.readFileSync(${json(File(root, "app/src/main/assets/runtime/shell.js").absolutePath)}, 'utf8'), sandbox);

            assert.strictEqual(els.log.hidden, false);
            assert.strictEqual(els.log.textContent, 'Привет, мир!\n');

            for (const id of ['ponyatny', 'javascript', 'python', 'java', 'kotlin', 'c']) {
              els.logcode.value = id;
              els.logcode.onchange();
              assert.strictEqual(els.log.textContent, sandbox.__STROKA__.codePreviews[id]);
              assert.strictEqual(els.log.getAttribute('data-code-preview'), '1');
              assert.strictEqual(els.logmenupop.hidden, true);
            }

            els.logcode.value = 'python';
            els.logcode.onchange();
            for (const langId of ['en', 'pl', 'es']) {
              els.loglang.value = langId;
              els.loglang.onchange();
              assert.strictEqual(els.log.textContent, sandbox.__STROKA__.codePreviews.python, 'code preview must not be altered by i18n');
            }
            assert.strictEqual(els.logcodelabel.textContent, 'Vista previa del código');
            assert.strictEqual(outOpt.textContent, 'Salida de la consola');

            els.logcode.value = '';
            els.logcode.onchange();
            assert.strictEqual(els.log.getAttribute('data-code-preview'), null);
            assert.strictEqual(els.log.textContent, '¡Hola, mundo!\n');

            els.loglang.value = 'ru';
            els.loglang.onchange();
            assert.strictEqual(els.log.textContent, 'Привет, мир!\n');

            setTimeout(() => {
              assert.strictEqual(observerFires, 0, 'switching languages must not trigger MutationObserver loop');
              console.log('ok');
            }, 20);
        """.trimIndent()
        val proc = ProcessBuilder(node!!.absolutePath, "-e", script).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        assertTrue(proc.waitFor(20, TimeUnit.SECONDS))
        assertTrue(out, proc.exitValue() == 0 && out.contains("ok"))
    }

    private fun json(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
