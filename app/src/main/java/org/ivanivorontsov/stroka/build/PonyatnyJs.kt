package org.ivanivorontsov.stroka.build

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object PonyatnyJs {
    @Volatile
    var appContext: android.content.Context? = null

    fun wrap(js: String, title: String, mode: String, codePreviews: Map<String, String> = emptyMap()): String {
        val t = json(title)
        val m = json(mode)
        val previewsJson = if (codePreviews.isEmpty()) "{}" else codePreviews.entries.joinToString(",", "{", "}") { (k, v) ->
            "${json(k)}:${json(v)}"
        }
        val exports = Regex("""(?m)^(?:__R\.L = \d+; )?function ([$][\p{L}_$][\p{L}\p{N}_$]*)\s*\(""")
            .findAll(js)
            .map { it.groupValues[1] }
            .distinct()
            .joinToString("") { "try{if(typeof " + it + "===\"function\")window[" + json(it) + "]=" + it + ";}catch(__e){}\n" }
        return "window.__STROKA__={title:$t,mode:$m,codePreviews:$previewsJson};\nwindow.__strokaMain=function(__R){\ntry{\n$js\n}finally{\n$exports}\n};\n"
    }

    /**
     * Обёртка program.js для мгновенного живого предпросмотра: компиляция «Понятного»
     * выполняется прямо внутри preview WebView (yadro.js уже загружен в index.html),
     * без создания отдельного фонового WebView и без блокировки io-потока.
     */
    fun wrapLive(
        source: String,
        title: String,
        mode: String,
        env: CompileEnv = CompileEnv(),
        codePreviews: Map<String, String> = emptyMap()
    ): String {
        val t = json(title)
        val m = json(mode)
        val previewsJson = if (codePreviews.isEmpty()) "{}" else codePreviews.entries.joinToString(",", "{", "}") { (k, v) ->
            "${json(k)}:${json(v)}"
        }
        val stdJson = JsonTxt.objectOf(env.std)
        val filesJson = JsonTxt.objectOf(env.projectFiles)
        val srcJson = JsonTxt.quote(source)
        val fileJson = json(env.fileName)
        return "window.__STROKA__={title:$t,mode:$m,codePreviews:$previewsJson};\n" +
            "var STROKA_STD=$stdJson;\n" +
            "var STROKA_FILES=$filesJson;\n" +
            resolverJs() + "\n" +
            "window.__strokaMain=function(__R){\n" +
            "  var __js=PonyatnyYadro.compile($srcJson,{file:$fileJson,resolve:function(p,from){return strokaResolve(p,from,STROKA_STD,STROKA_FILES);},guard:true});\n" +
            "  var __re=/^(?:__R\\.L = \\d+; )?function ([$][\\w\\u0400-\\u04FF_$]*)\\s*\\(/gm,__m,__ex=[];\n" +
            "  while((__m=__re.exec(__js))!==null){if(__ex.indexOf(__m[1])<0)__ex.push(__m[1]);}\n" +
            """  var __exp=__ex.map(function(n){return 'try{if(typeof '+n+'==="function")window['+JSON.stringify(n)+']='+n+';}catch(__e){}';}).join('\n');""" + "\n" +
            "  var __fn=new Function('__R','try{\\n'+__js+'\\n}finally{\\n'+__exp+'\\n}');\n" +
            "  __fn(__R);\n" +
            "};\n"
    }

    fun compile(source: String, yadroSource: String, env: CompileEnv = CompileEnv()): String {
        if (yadroSource.isBlank()) throw BuildException("Не найден компилятор «Понятный».")
        val prepared = LibResolver.preparePonyatny(source, env)
        val ctx = appContext
        if (ctx != null) return compileWithWebView(ctx, source, yadroSource, prepared)
        return compileWithNodeProcess(source, yadroSource, prepared)
    }

    fun compileFile(source: String, yadroJs: File, env: CompileEnv = CompileEnv()): String {
        if (!yadroJs.isFile) throw BuildException("Не найден компилятор «Понятный»: ${yadroJs.absolutePath}")
        return compile(source, yadroJs.readText(Charsets.UTF_8), env)
    }

    fun compileWithNode(source: String, yadroJs: File, node: File, work: File): String = compileFile(source, yadroJs)

    fun resolverJs(): String = """
function strokaResolve(p, from, std, files) {
  var s = String(p || "");
  var stdName = null;
  var m = s.match(/^(?:стд|std)\/([^\/\\]+?)(?:\.pon)?$/i);
  if (m) stdName = m[1].toLowerCase();
  else if (s.indexOf("/") < 0 && s.indexOf("\\\\") < 0) {
    var bare = s.replace(/\.pon$/i, "");
    if (std[bare]) stdName = bare;
  }
  if (stdName && std[stdName]) return { id: "стд:" + stdName, name: "стд/" + stdName + ".pon", source: std[stdName] };
  if (stdName && !std[stdName]) return null;
  var rel = s.replace(/\\\\/g, "/");
  if (!/\.pon$/i.test(rel)) rel += ".pon";
  var base = String(from || "").replace(/\\\\/g, "/");
  var dir = base.indexOf("/") >= 0 ? base.slice(0, base.lastIndexOf("/")) : "";
  var parts = dir ? dir.split("/").filter(function(x){ return x.length; }) : [];
  var bits = rel.split("/");
  for (var i = 0; i < bits.length; i++) {
    var b = bits[i];
    if (!b || b === ".") continue;
    if (b === "..") { if (!parts.length) return null; parts.pop(); }
    else parts.push(b);
  }
  var joined = parts.join("/");
  if (files[joined]) return { id: joined, name: joined, source: files[joined] };
  return null;
}
""".trimIndent()

    private fun compileWithNodeProcess(source: String, yadroSource: String, env: CompileEnv): String {
        val node = findNode() ?: throw BuildException("Нет движка JavaScript для компилятора «Понятный».")
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-pon-" + System.nanoTime())
        work.mkdirs()
        try {
            val yadro = File(work, "yadro.js")
            yadro.writeText(yadroSource, Charsets.UTF_8)
            val src = File(work, "in.pon")
            val out = File(work, "out.js")
            val script = File(work, "compile.cjs")
            src.writeText(source, Charsets.UTF_8)
            val stdJson = JsonTxt.objectOf(env.std)
            val filesJson = JsonTxt.objectOf(env.projectFiles)
            File(work, "std.json").writeText(stdJson, Charsets.UTF_8)
            File(work, "files.json").writeText(filesJson, Charsets.UTF_8)
            script.writeText(
                """const fs = require("fs");
const Y = require(${json(yadro.absolutePath)});
const src = fs.readFileSync(process.argv[2], "utf8");
const std = JSON.parse(fs.readFileSync(require("path").join(__dirname, "std.json"), "utf8"));
const files = JSON.parse(fs.readFileSync(require("path").join(__dirname, "files.json"), "utf8"));
${resolverJs()}
try {
  const js = Y.compile(src, { file: ${json(env.fileName)}, resolve: function(p, from) { return strokaResolve(p, from, std, files); }, guard: true });
  fs.writeFileSync(process.argv[3], js);
} catch (e) {
  const m = e && e.message ? e.message : String(e);
  process.stderr.write("Ошибка. " + m + "\n");
  process.exit(1);
}
""",
                Charsets.UTF_8
            )
            Proc.require(
                listOf(node, script.absolutePath, src.absolutePath, out.absolutePath),
                work,
                err = "Компилятор «Понятный» не смог обработать программу."
            )
            if (!out.isFile) throw BuildException("Компилятор «Понятный» не создал JavaScript.")
            return out.readText(Charsets.UTF_8)
        } finally {
            work.deleteRecursively()
        }
    }

    private fun findNode(): String? {
        for (c in listOf(System.getenv("STROKA_NODE"), "/usr/local/bin/node", "/usr/bin/node", "node")) {
            if (c.isNullOrBlank()) continue
            val f = File(c)
            if (f.isFile && f.canExecute()) return f.absolutePath
            if (c == "node") return c
        }
        return null
    }

    private fun compileWithWebView(ctx: android.content.Context, source: String, yadroSource: String, env: CompileEnv): String =
        evalInWebView(ctx, yadroSource, "", env, "{ok:true,js:PonyatnyYadro.compile(" + JSONObject.quote(source) + ",{file:" + json(env.fileName) + ",resolve:function(p,from){return strokaResolve(p,from,STROKA_STD,STROKA_FILES);},guard:true}})}", "js")

    /** Нативная сборка (Понятный 2.8): frontend → PonyatnyNativ.buildNative → байты (base64 через JSON). */
    fun compileNative(source: String, yadroSource: String, nativSource: String, target: String, env: CompileEnv = CompileEnv()): ByteArray {
        if (yadroSource.isBlank()) throw BuildException("Не найден компилятор «Понятный».")
        val prepared = LibResolver.preparePonyatny(source, env)
        val expr = "(function(){var p=PonyatnyYadro.frontend(" + JSONObject.quote(source) + ",{file:" + json(prepared.fileName) +
            ",resolve:function(p,from){return strokaResolve(p,from,STROKA_STD,STROKA_FILES);}});var b=PonyatnyNativ.buildNative(p,{target:" + json(target) +
            "});var s='';for(var i=0;i<b.length;i+=8192)s+=String.fromCharCode.apply(null,Array.prototype.slice.call(b,i,i+8192));return {ok:true,bin:btoa(s)};})()"
        val ctx = appContext
        val b64 = if (ctx != null) evalInWebView(ctx, yadroSource, nativSource, prepared, expr, "bin")
            else nativeWithNode(yadroSource, nativSource, prepared, expr)
        return java.util.Base64.getDecoder().decode(b64.trim())
    }

    private fun nativeWithNode(yadroSource: String, nativSource: String, env: CompileEnv, expr: String): String {
        val node = findNode() ?: throw BuildException("Нет движка JavaScript для компилятора «Понятный».")
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-nat-" + System.nanoTime()).apply { mkdirs() }
        try {
            File(work, "yadro.js").writeText(yadroSource, Charsets.UTF_8)
            File(work, "nativ.js").writeText(nativSource, Charsets.UTF_8)
            val script = File(work, "n.cjs")
            script.writeText("const fs=require('fs');globalThis.PonyatnyYadro=require('./yadro.js');globalThis.btoa=(s)=>Buffer.from(s,'latin1').toString('base64');" +
                "require('./nativ.js');var STROKA_STD=" + JsonTxt.objectOf(env.std) + ";var STROKA_FILES=" + JsonTxt.objectOf(env.projectFiles) + ";\n" + resolverJs() +
                "\ntry{const r=" + expr + ";fs.writeFileSync(process.argv[2],r.bin);}catch(e){process.stderr.write(String(e&&e.message?e.message:e));process.exit(1);}\n", Charsets.UTF_8)
            val out = File(work, "out.b64")
            val p = ProcessBuilder(node, script.absolutePath, out.absolutePath).directory(work).redirectErrorStream(true).start()
            val msg = p.inputStream.bufferedReader().readText()
            if (p.waitFor() != 0) throw BuildException("Нативная сборка «Понятного» не удалась.\n" + msg.trim())
            return out.readText()
        } finally { work.deleteRecursively() }
    }

    private fun evalInWebView(ctx: android.content.Context, yadroSource: String, extraJs: String, env: CompileEnv, okExpr: String, key: String): String {
        val latch = CountDownLatch(1)
        val box = AtomicReference<Any>()
        val app = ctx.applicationContext
        val stdJson = JsonTxt.objectOf(env.std)
        val filesJson = JsonTxt.objectOf(env.projectFiles)
        val run = Runnable {
            try {
                val web = WebView(app)
                web.settings.javaScriptEnabled = true
                val ran = java.util.concurrent.atomic.AtomicBoolean(false)
                web.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!ran.compareAndSet(false, true)) return
                        val expr = "(function(){try{return " + okExpr + ";}catch(e){return {ok:false,err:String(e&&e.message?e.message:e)};}})()"
                        web.evaluateJavascript(expr) { raw ->
                            try {
                                val json = unwrapJs(raw)
                                val obj = JSONObject(json)
                                if (obj.optBoolean("ok")) box.set(obj.getString(key))
                                else box.set(BuildException("Компилятор «Понятный» не смог обработать программу.\n" + obj.optString("err")))
                            } catch (e: Exception) {
                                box.set(BuildException("Не удалось разобрать ответ компилятора «Понятный»: ${e.message}"))
                            } finally {
                                latch.countDown()
                                web.destroy()
                            }
                        }
                    }
                }
                val html = "<!doctype html><meta charset=utf-8><script>\n" + yadroSource + "\n" + extraJs + "\n" +
                    "var STROKA_STD = " + stdJson + ";\n" +
                    "var STROKA_FILES = " + filesJson + ";\n" +
                    resolverJs() + "\n</script>"
                web.loadDataWithBaseURL("https://stroka.local/", html, "text/html", "utf-8", null)
            } catch (e: Exception) {
                box.set(BuildException("Не удалось запустить движок JavaScript: ${e.message}"))
                latch.countDown()
            }
        }
        val main = Looper.getMainLooper()
        if (main != null && Looper.myLooper() == main) {
            throw BuildException("Компилятор «Понятный» нельзя вызывать с главного потока.")
        }
        Handler(main).post(run)
        if (!latch.await(120, TimeUnit.SECONDS)) throw BuildException("Компилятор «Понятный» не ответил за 120 с.")
        val v = box.get()
        if (v is BuildException) throw v
        if (v is String && v.isNotBlank()) return v
        throw BuildException("Компилятор «Понятный» не создал JavaScript.")
    }

    private fun unwrapJs(raw: String?): String {
        if (raw == null || raw == "null") throw BuildException("Пустой ответ движка JavaScript.")
        return if (raw.startsWith("\"") && raw.endsWith("\"")) JSONObject.quote("x").let { JSONObject("{\"s\":$raw}").getString("s") } else raw
    }

    fun detectMode(source: String, js: String): String {
        val has = listOf("сложить", "вычесть", "умножить", "разделить").all { js.contains("$$it") || source.contains("функция $it") }
        return if (has) "calc" else "auto"
    }

    fun json(s: String): String {
        val b = StringBuilder()
        b.append('"')
        for (c in s) when (c) {
            '\\' -> b.append("\\\\")
            '"' -> b.append("\\\"")
            '\n' -> b.append("\\n")
            '\r' -> b.append("\\r")
            '\t' -> b.append("\\t")
            '<' -> b.append("\\u003c")
            '\u2028' -> b.append("\\u2028")
            '\u2029' -> b.append("\\u2029")
            else -> if (c.code < 0x20) b.append(String.format("\\u%04x", c.code)) else b.append(c)
        }
        b.append('"')
        return b.toString()
    }
}
