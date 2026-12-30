package org.ivanivorontsov.stroka.run

import org.ivanivorontsov.stroka.build.OneFileBuild
import org.ivanivorontsov.stroka.build.PonyatnyJs
import org.ivanivorontsov.stroka.core.Templates
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Понятный 3.0.0 в Строке: версия, 3D-игры из одного файла, защита предпросмотра от бесконечных циклов. */
class Ponyatny3dTest {
    private fun root(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        while (dir.parentFile != null && !File(dir, "app/src/main/assets/ponyatny/yadro.js").isFile) dir = dir.parentFile
        return dir
    }
    private fun asset(p: String) = File(root(), "app/src/main/assets/" + p).readText()
    private fun node(): String? = listOf("/usr/local/bin/node", "/usr/bin/node").firstOrNull { File(it).canExecute() }
    private fun q(s: String) = org.json.JSONObject.quote(s)

    private fun runNode(script: String, timeoutSec: Long): Pair<Boolean, String> {
        val f = File.createTempFile("stroka-3d", ".cjs")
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
    fun embeddedPonyatnyIs300() {
        assertTrue(asset("ponyatny/yadro.js").contains("VERSION: \"3.0.0\""))
        assertTrue(asset("ponyatny/VERSION.txt").contains("3.0.0"))
        assertTrue(asset("ponyatny/std.js").contains("МенеджерСцен"))
        assertTrue(asset("runtime/grafika3d.js").contains("г3_джойстик"))
    }

    @Test
    fun strokaMemoryBuiltinsKept() {
        val y = asset("ponyatny/yadro.js")
        assertTrue(y.contains("R.b[\"запомни\"]"))
        assertTrue(y.contains("canon === \"напиши\""))
    }

    @Test
    fun template3dExists() {
        val t = Templates.all.firstOrNull { it.id == "ponyatny-3d" }
        assertTrue("нет шаблона 3D-игры", t != null)
        assertTrue(t!!.files[t.main]!!.contains("стд/3д"))
    }

    @Test
    fun livePreviewCompilesWithGuard() {
        val js = PonyatnyJs.wrapLive("пока истина\nконец\n", "t", "auto")
        assertTrue(js.contains("guard:true"))
        assertTrue(asset("runtime/shell.js").contains("R.callback = function"))
    }

    @Test
    fun resourcesJsEmbedsModels() {
        val js = String(OneFileBuild.resourcesJs(mapOf("модели/куб.obj" to "v 0 0 0\n".toByteArray(), "a.png" to byteArrayOf(1, 2))), Charsets.UTF_8)
        assertTrue(js, js.contains("модели/куб.obj"))
        assertTrue(js, !js.contains("a.png"))
    }

    @Test
    fun previewRunsInSeparateProcess() {
        val m = File(root(), "app/src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains(".run.PreviewEngineService"))
        assertTrue(m.contains("android:process=\":preview\""))
    }

    @Test
    fun game3dCompilesAndGuardStopsLoop() {
        if (node() == null) return
        val yadro = File(root(), "app/src/main/assets/ponyatny/yadro.js").absolutePath
        val std = File(root(), "app/src/main/assets/ponyatny/std.js").absolutePath
        val game = File(root(), "tools/templates/15-ponyatny-3d/игра3д.pon").absolutePath
        val js = """
const Y = require(${q(yadro)});
const fs = require('fs');
const stdRaw = fs.readFileSync(${q(std)}, 'utf8');
const std = JSON.parse(stdRaw.slice(stdRaw.indexOf('{'), stdRaw.lastIndexOf('}') + 1));
const resolve = (p) => { const k = String(p).split('/').pop().replace(/[.]pon$/i, ''); return std[k] ? { id: k, name: p, source: std[k] } : null; };
const game = fs.readFileSync(${q(game)}, "utf8");
const code = Y.compile(game, { guard: true, resolve });
console.log('GAME_OK ' + code.length + ' ' + (code.indexOf('г3_джойстик') >= 0));
try { Y.run('пока истина\nконец\n', { guard: true, maxSteps: 100000, write: () => {} }); console.log('NO_ERROR'); } catch (e) { console.log('LOOP ' + e.message); }
try { Y.run('печать(\"п\")\nзапомни(\"к\", 7)\nпиши вспомни(\"к\")', { write: (s) => console.log('OUT ' + s) }); } catch (e) { console.log('ERR ' + e.message); }
"""
        val (done, out) = runNode(js, 30)
        assertTrue(out, done)
        assertTrue(out, out.contains("GAME_OK"))
        assertTrue(out, out.contains("LOOP") && out.contains("слишком долго"))
        assertTrue(out, out.contains("OUT п"))
        assertTrue(out, out.contains("OUT 7"))
    }
}
