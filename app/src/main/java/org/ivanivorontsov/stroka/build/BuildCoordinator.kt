package org.ivanivorontsov.stroka.build

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.nio.charset.StandardCharsets

class PonLiveAssets(
    val yadroText: String,
    val stdText: String,
    val runtime: Map<String, ByteArray>
)

object BuildCoordinator {
    @Volatile private var cachedPonLive: PonLiveAssets? = null

    /** Лёгкие ассеты только для живого предпросмотра «Понятного» (<1 МБ, кэшируются в памяти без android.jar и .exe-шаблонов). */
    fun preparePonLive(ctx: Context): PonLiveAssets {
        cachedPonLive?.let { return it }
        val runtime = linkedMapOf(
            "index.html" to assetBytes(ctx, "runtime/index.html"),
            "runtime.js" to assetBytes(ctx, "runtime/runtime.js"),
            "shell.js" to assetBytes(ctx, "runtime/shell.js"),
            "grafika.js" to assetBytes(ctx, "runtime/grafika.js"),
            "grafika3d.js" to assetBytes(ctx, "runtime/grafika3d.js"),
            "i18n.js" to assetBytes(ctx, "runtime/i18n.js")
        )
        val built = PonLiveAssets(
            yadroText = yadroJs(ctx),
            stdText = try { assetText(ctx, "ponyatny/std.js") } catch (_: Exception) { "" },
            runtime = runtime
        )
        cachedPonLive = built
        return built
    }

    fun assetText(ctx: Context, path: String): String =
        ctx.assets.open(path).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }

    fun assetBytes(ctx: Context, path: String): ByteArray =
        ctx.assets.open(path).use { it.readBytes() }

    fun yadroJs(ctx: Context): String = assetText(ctx, "ponyatny/yadro.js")

    fun runScript(source: String, yadro: String, env: CompileEnv = CompileEnv()): String {
        val prepared = LibResolver.preparePonyatny(source, env)
        val quoted = JsonTxt.quote(source)
        val stdJson = JsonTxt.objectOf(prepared.std)
        val filesJson = JsonTxt.objectOf(prepared.projectFiles)
        return yadro + "\n" + PonyatnyJs.resolverJs() + "\n" +
            "var STROKA_STD = " + stdJson + ";\n" +
            "var STROKA_FILES = " + filesJson + ";\n" +
            "(function(){\n" +
            "  var src = " + quoted + ";\n" +
            "  var js = PonyatnyYadro.compile(src, { file: " + PonyatnyJs.json(prepared.fileName) + ", resolve: function(p, from){ return strokaResolve(p, from, STROKA_STD, STROKA_FILES); }, guard: true });\n" +
            "  var __R = window.__R = PonyatnyYadro.makeRuntime({\n" +
            "    write: function(s){ console.log(String(s)); },\n" +
            "    writeErr: function(s){ console.error(String(s)); },\n" +
            "    feature: function(s){ console.log('\u2714 ' + String(s)); },\n" +
            "    ask: function(q){ var v = window.prompt(q || '\u0412\u0432\u043e\u0434', ''); return v == null ? null : v; },\n" +
            "    maxSteps: 5000000,\n" +
            "    args: [],\n" +
            "    system: window.StrokaSystem || null\n" +
            "  });\n" +
            "  try { (0, eval)(js); } catch (e) {\n" +
            "    if (e && e.isExit) { if (e.code) throw { message: '\u041a\u043e\u0434 \u0432\u044b\u0445\u043e\u0434\u0430 ' + e.code }; return; }\n" +
            "    if (__R.featureCatch && __R.featureCatch(e)) return;\n" +
            "    throw { message: '\u041e\u0448\u0438\u0431\u043a\u0430. ' + (__R.L ? '\u0421\u0442\u0440\u043e\u043a\u0430 ' + __R.L + ': ' : '') + (e && e.isPon ? e.message : __R.explain(e)) };\n" +
            "  }\n" +
            "})();\n"
    }

    fun prepare(ctx: Context): BuildAssets {
        val store = File(ctx.filesDir, "toolchain")
        store.mkdirs()
        val jar = File(store, "android.jar")
        val sums = try { assetText(ctx, "toolchain/SHA256SUMS.txt") } catch (_: Exception) { "" }
        val expected = sums.lineSequence()
            .map { it.trim().split(Regex("\\s+"), 2) }
            .firstOrNull { it.size == 2 && it[1].endsWith("android.jar") }
            ?.get(0)
        val needCopy = !jar.isFile || (expected != null && Toolchain.sha256(jar) != expected)
        if (needCopy) {
            ctx.assets.open("toolchain/android.jar").use { inp ->
                jar.outputStream().use { out -> inp.copyTo(out) }
            }
        }
        val lambdaStubs = File(store, "core-lambda-stubs.jar")
        if (!lambdaStubs.isFile) {
            ctx.assets.open("toolchain/core-lambda-stubs.jar").use { inp ->
                lambdaStubs.outputStream().use { out -> inp.copyTo(out) }
            }
        }
        val native = File(ctx.applicationInfo.nativeLibraryDir)
        val tc = Toolchain.fromNativeAndJar(native, jar)
            ?: throw BuildException(
                "Не найдены встроенные aapt2/zipalign в ${native.absolutePath}. " +
                    "Переустановите Строку. На этом устройстве нужны библиотеки под архитектуру телефона (arm64-v8a или x86_64)."
            )
        val err = tc.check()
        if (err != null) throw BuildException(err)
        val runtime = linkedMapOf(
            "index.html" to assetBytes(ctx, "runtime/index.html"),
            "runtime.js" to assetBytes(ctx, "runtime/runtime.js"),
            "shell.js" to assetBytes(ctx, "runtime/shell.js"),
            "grafika.js" to assetBytes(ctx, "runtime/grafika.js"),
            "grafika3d.js" to assetBytes(ctx, "runtime/grafika3d.js"),
            "i18n.js" to assetBytes(ctx, "runtime/i18n.js")
        )
        val libDir = extractLibs(ctx, File(ctx.filesDir, "libs"))
        return BuildAssets(
            yadroText = yadroJs(ctx),
            runtime = runtime,
            mainJava = assetText(ctx, "toolchain/Main.java"),
            userKey = DeviceSigningKey.getOrCreate(ctx),
            exeStub = assetBytes(ctx, "templates/stroka-qjs-stub.exe"),
            toolchain = tc,
            stdText = try { assetText(ctx, "ponyatny/std.js") } catch (_: Exception) { "" },
            nativText = try { assetText(ctx, "ponyatny/nativ.js") } catch (_: Exception) { "" },
            libDir = libDir,
            cacheDir = File(ctx.filesDir, "lib-cache"),
            kotlinStdlib = File(libDir, "kotlin/kotlin-stdlib-2.4.0.jar").takeIf { it.isFile },
            setupStub = try { assetBytes(ctx, "templates/stroka-setup-stub.exe") } catch (_: Exception) { ByteArray(0) },
            qjsLinuxAmd64 = try { assetBytes(ctx, "templates/qjs-linux-x86_64") } catch (_: Exception) { ByteArray(0) },
            sdl2 = try { assetBytes(ctx, "templates/windows-sdl/SDL2.dll") } catch (_: Exception) { ByteArray(0) },
            sdl2Image = try { assetBytes(ctx, "templates/windows-sdl/SDL2_image.dll") } catch (_: Exception) { ByteArray(0) },
            sdlLicense = try { assetBytes(ctx, "templates/windows-sdl/LICENSE-SDL2.txt") } catch (_: Exception) { ByteArray(0) },
            jarLaunch = try { assetBytes(ctx, "templates/jar-launch.exe") } catch (_: Exception) { ByteArray(0) },
            pyLaunch = try { assetBytes(ctx, "templates/py-launch.exe") } catch (_: Exception) { ByteArray(0) }
        )
    }

    /** Для тестов на компьютере: временный ключ, создаётся один раз за запуск. */
    val testKey: UserKey by lazy { UserKey.generate("Stroka test") }

    fun fromProject(root: File): BuildAssets {
        val tc = Toolchain.fromProject(root)
            ?: throw BuildException("Не найден набор сборки (aapt2, zipalign, android.jar).")
        val err = tc.check()
        if (err != null) throw BuildException(err)
        val yadro = File(root, "app/src/main/assets/ponyatny/yadro.js")
        val runtimeDir = File(root, "app/src/main/assets/runtime")
        val key = testKey
        val stub = File(root, "app/src/main/assets/templates/stroka-qjs-stub.exe")
        return BuildAssets(
            yadroText = yadro.readText(Charsets.UTF_8),
            runtime = mapOf(
                "index.html" to File(runtimeDir, "index.html").readBytes(),
                "runtime.js" to File(runtimeDir, "runtime.js").readBytes(),
                "shell.js" to File(runtimeDir, "shell.js").readBytes(),
                "grafika.js" to File(runtimeDir, "grafika.js").readBytes(),
                "grafika3d.js" to File(runtimeDir, "grafika3d.js").readBytes(),
                "i18n.js" to File(runtimeDir, "i18n.js").readBytes()
            ),
            mainJava = File(root, "app/src/main/assets/toolchain/Main.java").readText(Charsets.UTF_8),
            userKey = key,
            exeStub = stub.readBytes(),
            toolchain = tc,
            stdText = File(root, "app/src/main/assets/ponyatny/std.js").readText(Charsets.UTF_8),
            nativText = File(root, "app/src/main/assets/ponyatny/nativ.js").let { if (it.isFile) it.readText(Charsets.UTF_8) else "" },
            libDir = File(root, "app/src/main/assets/libs"),
            cacheDir = File(root, "app/build/lib-cache"),
            kotlinStdlib = File(root, "app/src/main/assets/libs/kotlin/kotlin-stdlib-2.4.0.jar").takeIf { it.isFile },
            setupStub = File(root, "app/src/main/assets/templates/stroka-setup-stub.exe").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            qjsLinuxAmd64 = File(root, "app/src/main/assets/templates/qjs-linux-x86_64").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            sdl2 = File(root, "app/src/main/assets/templates/windows-sdl/SDL2.dll").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            sdl2Image = File(root, "app/src/main/assets/templates/windows-sdl/SDL2_image.dll").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            sdlLicense = File(root, "app/src/main/assets/templates/windows-sdl/LICENSE-SDL2.txt").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            jarLaunch = File(root, "app/src/main/assets/templates/jar-launch.exe").let { if (it.isFile) it.readBytes() else ByteArray(0) },
            pyLaunch = File(root, "app/src/main/assets/templates/py-launch.exe").let { if (it.isFile) it.readBytes() else ByteArray(0) }
        )
    }

    fun extractLibs(ctx: Context, dest: File): File {
        dest.mkdirs()
        fun copyDir(prefix: String) {
            val names = ctx.assets.list(prefix)
            if (names == null || names.isEmpty()) {
                try {
                    val rel = if (prefix.startsWith("libs/")) prefix.substring(5) else prefix
                    val target = File(dest, rel)
                    target.parentFile?.mkdirs()
                    ctx.assets.open(prefix).use { inp -> target.outputStream().use { out -> inp.copyTo(out) } }
                } catch (_: Exception) {
                }
                return
            }
            for (n in names) copyDir("$prefix/$n")
        }
        try { copyDir("libs") } catch (_: Exception) {}
        return dest
    }

    fun writeToTree(ctx: Context, tree: Uri, name: String, data: ByteArray): Uri {
        val dir = DocumentFile.fromTreeUri(ctx, tree) ?: throw BuildException("Не удалось открыть выбранную папку.")
        val existing = dir.findFile(name)
        existing?.delete()
        val mime = when {
            name.endsWith(".apk", true) -> "application/vnd.android.package-archive"
            name.endsWith(".deb", true) -> "application/vnd.debian.binary-package"
            else -> "application/octet-stream"
        }
        val created = dir.createFile(mime, name) ?: throw BuildException("Не удалось создать файл «$name» в выбранной папке. Проверьте доступ к папке.")
        val uri = created.uri
        ctx.contentResolver.openOutputStream(uri, "w")?.use { stream ->
            stream.write(data)
            stream.flush()
        } ?: throw BuildException("Не удалось записать «$name» в выбранную папку.")
        val written = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (written == null || written.size != data.size) {
            throw BuildException("Файл «$name» записался не целиком (${written?.size ?: 0} из ${data.size} байт). Выберите папку на телефоне, а не облачный диск.")
        }
        return uri
    }

    /** Файлы ресурсов рядом с программой: подпапки создаются, существующие файлы заменяются. */
    fun writeFilesToTree(ctx: Context, tree: Uri, files: Map<String, ByteArray>) {
        if (files.isEmpty()) return
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return
        for ((path, data) in files) {
            val parts = path.split('/').filter { it.isNotEmpty() && it != ".." && it != "." }
            if (parts.isEmpty()) continue
            var dir = root
            for (p in parts.dropLast(1)) dir = dir.findFile(p)?.takeIf { it.isDirectory } ?: dir.createDirectory(p) ?: break
            dir.findFile(parts.last())?.delete()
            val f = dir.createFile("application/octet-stream", parts.last()) ?: continue
            ctx.contentResolver.openOutputStream(f.uri, "w")?.use { it.write(data) }
        }
    }

    fun mimeOpen(ctx: Context, uri: Uri) {
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, ctx.contentResolver.getType(uri) ?: "*/*")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Открыть"))
    }
}
