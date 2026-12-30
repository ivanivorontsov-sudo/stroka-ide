package org.ivanivorontsov.stroka.build

import java.io.File

class BuildAssets(
    val yadroText: String,
    val runtime: Map<String, ByteArray>,
    val mainJava: String,
    val userKey: UserKey,
    val exeStub: ByteArray,
    val toolchain: Toolchain,
    val stdText: String = "",
    val libDir: java.io.File? = null,
    val cacheDir: java.io.File? = null,
    val setupStub: ByteArray = ByteArray(0),
    val qjsLinuxAmd64: ByteArray = ByteArray(0),
    val kotlinStdlib: File? = null,
    /** Нативный компилятор «Понятного» 2.8 (src/nativ, собран в один JS). */
    val nativText: String = "",
    val sdl2: ByteArray = ByteArray(0),
    val sdl2Image: ByteArray = ByteArray(0),
    val sdlLicense: ByteArray = ByteArray(0),
    val jarLaunch: ByteArray = ByteArray(0),
    val pyLaunch: ByteArray = ByteArray(0)
)

object OneFileBuild {
    fun buildApk(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outApk: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv(),
        versionName: String = "1.0",
        versionCode: Int = 1,
        iconPng: ByteArray? = null
    ): File {
        val err = assets.toolchain.check()
        if (err != null) throw BuildException(err)
        work.mkdirs()
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".py") || lower.endsWith(".pyw") ->
                PythonApkBuilder.build(source, fileName, label, work, assets, outApk, log, versionName, versionCode, iconPng, env.resources)
            lower.endsWith(".java") ->
                buildJavaApk(source, fileName, label, work, assets, outApk, log, versionName, versionCode, iconPng, env.resources)
            lower.endsWith(".kt") ->
                buildKotlinApk(source, fileName, label, work, assets, outApk, log, versionName, versionCode, iconPng, env.resources)
            lower.endsWith(".kts") ->
                throw BuildException("Файлы .kts — это Kotlin Script для Gradle/скриптов. Для Android APK используйте .kt с классом Activity.")
            else -> buildWebApk(source, fileName, label, work, assets, outApk, log, env, versionName, versionCode, iconPng)
        }
    }

    fun buildExe(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outExe: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv()
    ): File {
        log("Компилирую программу для Windows")
        val lower = fileName.lowercase()
        if (lower.endsWith(".kt") || lower.endsWith(".java")) {
            return buildJvmExe(source, fileName, label, work, assets, outExe, log)
        }
        val js: String
        val mode: String
        if (lower.endsWith(".js")) {
            js = withJsLibs(source, assets, env, log)
            mode = PonyatnyJs.detectMode(source, source)
        } else {
            js = PonyatnyJs.compile(source, assets.yadroText, env.withStd(assets))
            mode = PonyatnyJs.detectMode(source, js)
        }
        work.mkdirs()
        val files = LinkedHashMap<String, ByteArray>()
        if (!lower.endsWith(".js")) files["yadro.js"] = assets.yadroText.toByteArray(Charsets.UTF_8)
        files["boot.js"] = QjsBoot.windows().toByteArray(Charsets.UTF_8)
        files["program.js"] = js.toByteArray(Charsets.UTF_8)
        files["meta.txt"] = "title=$label\nmode=$mode\n".toByteArray(Charsets.UTF_8)
        for ((p, d) in env.resources.files) files.putIfAbsent("files/$p", d)
        if (env.resources.files.isNotEmpty()) log("Ресурсы встроены в EXE: ${env.resources.files.size}")
        return StrokaExe.pack(assets.exeStub, files, outExe)
    }

    /** Один EXE: запускалка + app.jar (и kotlin-stdlib) внутри. На компьютере нужна Java 17+. */
    fun buildJvmExe(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outExe: File,
        log: (String) -> Unit = {}
    ): File {
        if (assets.jarLaunch.size < 64) throw BuildException("Нет запускалки JAR в этой сборке Строки.")
        val built = WinProgram.build(source, fileName, label, File(work, "jvm"), assets, log)
        val payload = LinkedHashMap<String, ByteArray>()
        for ((n, d) in built.files) if (!n.endsWith(".exe", true)) payload[n] = d
        if (!payload.containsKey("app.jar")) throw BuildException("Сборка JAR не создала app.jar.")
        log("Упаковываю один переносной EXE (${payload.size} файлов внутри). Java на телефоне не нужна, на компьютере — нужна.")
        return StrokaExe.packJar(assets.jarLaunch, payload, outExe)
    }


    /** Установщик Windows без JS: машинный код, JAR, встроенный Python или готовый .exe, плюс Win32-стаб. */
    fun buildSetup(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outSetup: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv(),
        options: SetupOptions = SetupOptions(label),
        sourceFile: File? = null
    ): File {
        if (assets.setupStub.size < 64) throw BuildException("Нет шаблона установщика Windows в этой сборке Строки.")
        log("Собираю программу для Windows (без JavaScript)")
        val built = WinProgram.build(source, fileName, label, File(work, "win"), assets, log, env, sourceFile)
        for ((p, d) in env.resources.files) if (!built.files.containsKey(p)) built.files[p] = d
        if (env.resources.files.isNotEmpty()) log("Ресурсы рядом с программой: ${env.resources.files.size}")
        val icon = options.icon
        if (icon != null) {
            val exe = built.files[built.mainExe]
            if (exe != null && exe.size > 64 && exe[0] == 'M'.code.toByte() && exe[1] == 'Z'.code.toByte()) {
                val copy = exe.copyOf()
                val n = WinIcon.patchExe(copy, icon)
                if (n > 0) { built.files[built.mainExe] = copy; log("Значок программы заменён ($n размеров)") }
                else log("В файле программы нет места для значка — значок будет только у ярлыков")
            }
        }
        log("Упаковываю установщик: ${options.title} ${options.version}")
        return SetupPacker.build(assets.setupStub, built.files, built.mainExe, options.copy(title = options.title.ifBlank { label }), outSetup)
    }

    /** Старый путь: программа на QuickJS (Понятный/JS) внутри установщика. */
    fun buildSetupJs(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outSetup: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv(),
        options: SetupOptions = SetupOptions(label)
    ): File {
        if (assets.setupStub.size < 64) throw BuildException("Нет шаблона установщика Windows в этой сборке Строки.")
        val safe = WinProgram.safeName(label)
        val exe = File(work, "$safe.exe")
        buildExe(source, fileName, label, File(work, "exe"), assets, exe, log, env)
        return SetupPacker.build(assets.setupStub, linkedMapOf(exe.name to exe.readBytes()), exe.name, options.copy(title = options.title.ifBlank { label }), outSetup)
    }

    fun buildDeb(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outDeb: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv()
    ): File {
        if (assets.qjsLinuxAmd64.size < 64) {
            throw BuildException("Нет встроенного QuickJS для Linux x86_64. Пакет .deb для ARM в этой версии не собирается.")
        }
        val lower = fileName.lowercase()
        val js: String
        if (lower.endsWith(".js")) js = withJsLibs(source, assets, env, log)
        else js = PonyatnyJs.compile(source, assets.yadroText, env.withStd(assets))
        work.mkdirs()
        val mode = PonyatnyJs.detectMode(source, js)
        val files = linkedMapOf(
            "yadro.js" to assets.yadroText.toByteArray(Charsets.UTF_8),
            "program.js" to js.toByteArray(Charsets.UTF_8),
            "main.js" to QjsBoot.linuxMain(mode).toByteArray(Charsets.UTF_8)
        )
        for ((p, d) in env.resources.files) files.putIfAbsent(p, d)
        val icon = PngIcon.launcher(48)
        return DebPacker.build(label, "1.0", assets.qjsLinuxAmd64, files, icon, outDeb, log)
    }

    /** Пакет .deb: «Понятный», JS, Kotlin, Java, Python, HTML, shell, а если есть компилятор — C/C++/Go. */
    fun buildLinuxDeb(
        source: String,
        fileName: String,
        label: String,
        version: String,
        work: File,
        assets: BuildAssets,
        outDeb: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv()
    ): File = LinuxPackage.build(source, fileName, label, version, work, assets, outDeb, log, env)

    fun buildWebApk(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outApk: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv(),
        versionName: String = "1.0",
        versionCode: Int = 1,
        iconPng: ByteArray? = null
    ): File {
        log("Компилирую «Понятный»")
        val lower = fileName.lowercase()
        val js = when {
            lower.endsWith(".js") -> withJsLibs(source, assets, env, log)
            lower.endsWith(".html") || lower.endsWith(".htm") -> null
            else -> PonyatnyJs.compile(source, assets.yadroText, env.withStd(assets))
        }
        val www = HashMap<String, ByteArray>()
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            www["index.html"] = source.toByteArray(Charsets.UTF_8)
        } else {
            www.putAll(wwwFor(source, js ?: throw BuildException("Нет JavaScript для оболочки."), label, assets, fileName))
        }
        for ((p, d) in env.resources.files) www.putIfAbsent(p, d)
        if (!lower.endsWith(".html") && !lower.endsWith(".htm")) www["stroka-res.js"] = resourcesJs(env.resources.files)
        if (env.resources.files.isNotEmpty()) log("Ресурсы в assets/www: ${env.resources.files.size}")
        val pkg = ApkPacker.packageName(label)
        val java = assets.mainJava.ifBlank { throw BuildException("Нет шаблона Main.java") }
        return RealApkBuilder.build(
            work = File(work, "apk"),
            label = label,
            pkg = pkg,
            versionName = versionName,
            versionCode = versionCode,
            www = www,
            mainJava = java,
            toolchain = assets.toolchain,
            key = assets.userKey,
            outApk = outApk,
            log = log,
            iconPng = iconPng,
            resFiles = env.resources.androidRes
        )
    }

    fun buildJavaApk(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outApk: File,
        log: (String) -> Unit = {},
        versionName: String = "1.0",
        versionCode: Int = 1,
        iconPng: ByteArray? = null,
        resources: org.ivanivorontsov.stroka.res.ResBundle = org.ivanivorontsov.stroka.res.ResBundle.EMPTY
    ): File {
        log("Собираю Java-приложение")
        val pkg = packageOf(source) ?: ApkPacker.packageName(label)
        val className = classOf(source) ?: "Main"
        if (!source.contains("extends Activity") && !source.contains("extends android.app.Activity")) {
            throw BuildException("Для APK из Java нужен класс, который наследует android.app.Activity (например public class Main extends Activity).")
        }
        val java = if (source.contains("package ")) source else "package $pkg;\n\n$source"
        val jars = LibResolver.javaJars(LibResolver.javaImports(java), assets.libDir, assets.cacheDir, true, log)
        return RealApkBuilder.build(
            work = File(work, "apk"),
            label = label,
            pkg = pkg,
            versionName = versionName,
            versionCode = versionCode,
            www = emptyMap(),
            mainJava = java.replaceFirst(Regex("public\\s+class\\s+" + Regex.escape(className)), "public class Main"),
            toolchain = assets.toolchain,
            key = assets.userKey,
            outApk = outApk,
            log = log,
            extraJars = jars,
            iconPng = iconPng,
            assetFiles = resources.files,
            resFiles = resources.androidRes
        )
    }

    private fun wwwFor(
        source: String,
        compiled: String,
        label: String,
        assets: BuildAssets,
        fileName: String = "main.pon"
    ): Map<String, ByteArray> {
        val mode = PonyatnyJs.detectMode(source, compiled)
        val previews = buildCodePreviews(source, fileName)
        val www = HashMap<String, ByteArray>(assets.runtime)
        www["yadro.js"] = assets.yadroText.toByteArray(Charsets.UTF_8)
        www["program.js"] = PonyatnyJs.wrap(compiled, label, mode, previews).toByteArray(Charsets.UTF_8)
        return www
    }

    private fun buildCodePreviews(source: String, fileName: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (target in CodePreviewTranslator.TargetLang.entries) {
            out[target.id] = try {
                CodePreviewTranslator.preview(source, fileName, target)
            } catch (_: Throwable) {
                source
            }
        }
        return out
    }

    /**
     * stroka-res.js: текстовые ресурсы игры (модели .obj/.gltf/.mtl, данные) для прочитай_файл()
     * и загрузи_obj()/загрузи_gltf(). Встроенное содержимое читается без запросов к файлам,
     * поэтому работает и в предпросмотре, и в APK (file:///android_asset).
     */
    fun resourcesJs(files: Map<String, ByteArray>): ByteArray {
        val textExt = setOf("obj", "mtl", "gltf", "json", "txt", "csv", "xml", "svg", "pon", "atlas", "tmx", "md")
        val sb = StringBuilder("window.__STROKA_RES__={")
        var first = true
        for ((p, d) in files) {
            val ext = p.substringAfterLast('.', "").lowercase()
            if (ext !in textExt || d.size > 8 * 1024 * 1024) continue
            val text = String(d, Charsets.UTF_8)
            if (!first) sb.append(',')
            first = false
            sb.append(JsonTxt.quote(p)).append(':').append(JsonTxt.quote(text))
        }
        sb.append("};\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /** Файлы оболочки (index.html, графика, ядро, программа) — те же, что в APK; для живого запуска в Строке. */
    fun ponWww(
        source: String,
        label: String,
        assets: BuildAssets,
        env: CompileEnv = CompileEnv(),
        fileName: String = "main.pon"
    ): Map<String, ByteArray> {
        val www = HashMap(wwwFor(source, PonyatnyJs.compile(source, assets.yadroText, env.withStd(assets)), label, assets, fileName))
        for ((p, d) in env.resources.files) www.putIfAbsent(p, d)
        www["stroka-res.js"] = resourcesJs(env.resources.files)
        return www
    }

    /** Мгновенная сборка оболочки «Понятного» для живого предпросмотра (компиляция в самом preview WebView). */
    fun ponWwwLive(
        source: String,
        label: String,
        live: PonLiveAssets,
        env: CompileEnv = CompileEnv(),
        fileName: String = "main.pon"
    ): Map<String, ByteArray> {
        val withStd = if (live.stdText.isBlank()) env else CompileEnv(env.fileName, StdLibs.parse(live.stdText) + env.std, env.projectFiles, env.projectRoot, env.cacheDir, env.allowDownload, env.log, env.resources)
        val prepared = LibResolver.preparePonyatny(source, withStd)
        val mode = PonyatnyJs.detectMode(source, "")
        val previews = buildCodePreviews(source, fileName)
        val www = HashMap<String, ByteArray>(live.runtime)
        www["yadro.js"] = live.yadroText.toByteArray(Charsets.UTF_8)
        www["program.js"] = PonyatnyJs.wrapLive(source, label, mode, prepared, previews).toByteArray(Charsets.UTF_8)
        for ((p, d) in env.resources.files) www.putIfAbsent(p, d)
        www["stroka-res.js"] = resourcesJs(env.resources.files)
        return www
    }

    /** «Понятный» → машинный код x86-64: .exe для Windows или исполняемый файл Linux, без Node.js и QuickJS. */
    fun buildNative(source: String, target: String, assets: BuildAssets, out: File, log: (String) -> Unit = {}, env: CompileEnv = CompileEnv()): File {
        if (assets.nativText.isBlank()) throw BuildException("В этой сборке Строки нет нативного компилятора «Понятного».")
        log("Нативная сборка «Понятного» → " + (if (target == "windows") "Windows .exe" else "Linux"))
        val bin = PonyatnyJs.compileNative(source, assets.yadroText, assets.nativText, target, env.withStd(assets))
        out.parentFile?.mkdirs()
        out.writeBytes(bin)
        out.setExecutable(true, false)
        log("Готово: ${out.name}, ${bin.size / 1024} КБ, машинный код x86-64")
        return out
    }

    fun buildKotlinApk(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        outApk: File,
        log: (String) -> Unit = {},
        versionName: String = "1.0",
        versionCode: Int = 1,
        iconPng: ByteArray? = null,
        resources: org.ivanivorontsov.stroka.res.ResBundle = org.ivanivorontsov.stroka.res.ResBundle.EMPTY
    ): File {
        log("Собираю Kotlin/JVM Android-приложение")
        val stdlib = assets.kotlinStdlib
            ?: throw BuildException("Kotlin runtime не встроен в эту сборку. Обновите Строку и повторите.")
        val pkg = Regex("""^\s*package\s+([A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)""", RegexOption.MULTILINE)
            .find(source)?.groupValues?.get(1) ?: ApkPacker.packageName(label)
        val classMatch = Regex("""\bclass\s+([A-Za-z_]\w*)\s*(?:\([^)]*\))?\s*:\s*(?:android\.app\.)?Activity\b""")
            .find(source)
            ?: throw BuildException("Для APK Kotlin-файл должен содержать класс Activity, например: class MainActivity : Activity().")
        val activityClass = classMatch.groupValues[1]
        val kotlinSource = if (Regex("""^\s*package\s+""", RegexOption.MULTILINE).containsMatchIn(source))
            source else "package $pkg\n\n$source"
        val srcDir = File(work, "kotlin-src/" + pkg.replace('.', '/'))
        srcDir.mkdirs()
        val kt = File(srcDir, "$activityClass.kt")
        kt.writeText(kotlinSource, Charsets.UTF_8)
        val jars = LibResolver.javaJars(LibResolver.javaImports(source), assets.libDir, assets.cacheDir, true, log)
        return RealApkBuilder.build(
            work = File(work, "apk"),
            label = label,
            pkg = pkg,
            versionName = versionName,
            versionCode = versionCode,
            www = emptyMap(),
            mainJava = "",
            toolchain = assets.toolchain,
            key = assets.userKey,
            outApk = outApk,
            log = log,
            extraJars = jars,
            kotlinSources = listOf(kt),
            kotlinStdlib = stdlib,
            activityClass = activityClass,
            iconPng = iconPng,
            assetFiles = resources.files,
            resFiles = resources.androidRes
        )
    }

    fun looksLikeAndroidJava(source: String): Boolean =
        source.contains("android.app.Activity") || (source.contains("extends Activity") && source.contains("import android."))

    fun packageOf(source: String): String? =
        Regex("""^\s*package\s+([A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)\s*;""", RegexOption.MULTILINE)
            .find(source)?.groupValues?.get(1)

    fun classOf(source: String): String? =
        Regex("""\bclass\s+([A-Za-z_]\w*)""").find(source)?.groupValues?.get(1)

    fun buildApk(
        source: String,
        fileName: String,
        label: String,
        work: File,
        yadroJs: File,
        runtimeDir: File,
        mainJava: String,
        toolchain: Toolchain,
        key: UserKey,
        outApk: File,
        node: File = File("/usr/local/bin/node"),
        log: (String) -> Unit = {}
    ): File {
        val assets = BuildAssets(
            yadroText = yadroJs.readText(Charsets.UTF_8),
            runtime = WwwBundle.fromRuntime(runtimeDir, yadroJs, " ").filterKeys { it != "program.js" && it != "yadro.js" },
            mainJava = mainJava,
            userKey = key,
            exeStub = ByteArray(0),
            toolchain = toolchain
        )
        return buildApk(source, fileName, label, work, assets, outApk, log)
    }

    fun withJsLibs(source: String, assets: BuildAssets, env: CompileEnv, log: (String) -> Unit): String {
        val libs = LibResolver.jsFiles(LibResolver.jsRequires(source), assets.libDir, assets.cacheDir, true, log)
        if (libs.isEmpty()) return source
        val b = StringBuilder()
        for ((_, data) in libs) {
            b.append(data.toString(Charsets.UTF_8)).append("\n")
        }
        b.append(source)
        return b.toString()
    }
}
