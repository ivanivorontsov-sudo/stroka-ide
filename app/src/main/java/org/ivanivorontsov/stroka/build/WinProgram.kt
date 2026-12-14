package org.ivanivorontsov.stroka.build

import java.io.File
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipInputStream

/**
 * Содержимое Windows-программы без JavaScript: машинный код, JAR + запускалка, встроенный Python или готовый .exe.
 * Упаковывается в установщик тем же стабом (tools/setup-stub, Win32, лицензия MIT).
 */
object WinProgram {
    class Built(val files: LinkedHashMap<String, ByteArray>, val mainExe: String)

    private val gfx = Regex(
        """(?<![\\p{L}_])(окно|каждый_кадр|кнопка|поле_ввода|при_клике|при_клавише|залей|рисуй_текст|картинка|г3_окно)\s*\(|подключи\s+"стд/(игра|3д)" """,
        RegexOption.IGNORE_CASE
    )

    fun needsSdl(pon: String): Boolean = gfx.containsMatchIn(pon)

    fun safeName(label: String) = label.map {
        if (it == '/' || it == '\\' || it == ':' || it == '*' || it == '?' || it == '"' || it == '<' || it == '>' || it == '|') '_' else it
    }.joinToString("").trim().take(60).ifBlank { "Программа" }

    fun build(
        source: String,
        fileName: String,
        label: String,
        work: File,
        assets: BuildAssets,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv(),
        sourceFile: File? = null
    ): Built {
        work.mkdirs()
        val lower = fileName.lowercase()
        val name = safeName(label)
        return when {
            lower.endsWith(".exe") -> fromExe(sourceFile, fileName, log)
            lower.endsWith(".pon") -> fromPonyatny(source, name, work, assets, log, env)
            lower.endsWith(".c") || lower.endsWith(".h") -> fromC(source, fileName, name, work, assets, log, cpp = false)
            lower.endsWith(".cpp") || lower.endsWith(".cc") || lower.endsWith(".cxx") || lower.endsWith(".c++") ->
                fromC(source, fileName, name, work, assets, log, cpp = true)
            lower.endsWith(".go") -> fromGo(source, fileName, name, work, assets, log)
            lower.endsWith(".java") || lower.endsWith(".kt") -> fromJvm(source, fileName, name, work, assets, log)
            lower.endsWith(".py") || lower.endsWith(".pyw") -> fromPython(source, fileName, name, work, assets, log)
            else -> throw BuildException(
                "Из «$fileName» нельзя собрать Windows-установщик без JS.\n" +
                    "Поддерживаются: «Понятный» (.pon, машинный код), C/C++, Go, Java/Kotlin (JAR + запускалка, нужна Java на компьютере), " +
                    "Python (официальный встраиваемый Python для Windows), готовый .exe или папка с программой."
            )
        }
    }

    private fun fromPonyatny(source: String, name: String, work: File, assets: BuildAssets, log: (String) -> Unit, env: CompileEnv): Built {
        val exe = File(work, "$name.exe")
        OneFileBuild.buildNative(source, "windows", assets, exe, log, env)
        val files = linkedMapOf(exe.name to exe.readBytes())
        if (needsSdl(source)) {
            if (assets.sdl2.isEmpty()) throw BuildException("Для окон «Понятного» нужна SDL2.dll, но её нет в этой сборке Строки.")
            files["SDL2.dll"] = assets.sdl2
            if (assets.sdl2Image.isNotEmpty()) files["SDL2_image.dll"] = assets.sdl2Image
            if (assets.sdlLicense.isNotEmpty()) files["LICENSE-SDL2.txt"] = assets.sdlLicense
            log("Добавляю SDL2.dll и SDL2_image.dll (лицензия zlib) — без них окна и картинки на Windows не запустятся")
        }
        return Built(files, exe.name)
    }

    private fun fromC(source: String, fileName: String, name: String, work: File, assets: BuildAssets, log: (String) -> Unit, cpp: Boolean): Built {
        val cc = WinTools.ensureWindowsCc(assets.cacheDir, allowDownload = true, log)
        val src = File(work, if (cpp) "main.cpp" else "main.c").apply { writeText(source) }
        val out = File(work, "$name.exe")
        val cmd = ArrayList<String>()
        cmd += cc.exe.absolutePath
        cmd += cc.prefix
        if (cpp && cc.prefix.isEmpty() && cc.exe.name.contains("gcc") && !cc.exe.name.contains("g++")) {
            val gxx = File(cc.exe.parentFile, cc.exe.name.replace("gcc", "g++"))
            if (gxx.isFile) { cmd[0] = gxx.absolutePath }
        }
        cmd += listOf("-Os", "-s", "-o", out.absolutePath, src.absolutePath)
        if (cpp) cmd += "-static-libstdc++"
        log("Компилирую ${if (cpp) "C++" else "C"} → Windows x86-64 (${cc.label})")
        log(WinTools.run(cmd, work))
        if (!out.isFile) throw BuildException("Компилятор не создал $name.exe")
        return Built(linkedMapOf(out.name to out.readBytes()), out.name)
    }

    private fun fromGo(source: String, fileName: String, name: String, work: File, assets: BuildAssets, log: (String) -> Unit): Built {
        val go = WinTools.ensureGo(assets.cacheDir, allowDownload = true, log)
        val src = File(work, fileName.ifBlank { "main.go" }).apply { writeText(source) }
        val out = File(work, "$name.exe")
        log("Компилирую Go → Windows x86-64 (GOOS=windows GOARCH=amd64)")
        log(WinTools.run(listOf(go.absolutePath, "build", "-ldflags=-s -w", "-o", out.absolutePath, src.absolutePath), work, mapOf("GOOS" to "windows", "GOARCH" to "amd64", "CGO_ENABLED" to "0")))
        if (!out.isFile) throw BuildException("Компилятор Go не создал $name.exe")
        return Built(linkedMapOf(out.name to out.readBytes()), out.name)
    }

    private fun fromJvm(source: String, fileName: String, name: String, work: File, assets: BuildAssets, log: (String) -> Unit): Built {
        if (assets.jarLaunch.isEmpty()) throw BuildException("Нет запускалки JAR (jar-launch.exe) в этой сборке Строки.")
        if (JvmProgram.kind(fileName, source) == JvmProgram.Kind.ANDROID_ACTIVITY) {
            throw BuildException("Этот файл — экран Android (Activity). Для телефона соберите APK. Для установщика Windows нужна консольная программа с main.")
        }
        if (JvmProgram.kind(fileName, source) == JvmProgram.Kind.NONE) {
            throw BuildException("Чтобы собрать установщик, в файле нужна функция main (Kotlin: fun main(), Java: public static void main).")
        }
        val compiled = JvmProgram.compile(source, fileName, work, assets, log)
        val jar = File(work, "app.jar")
        val extra = ArrayList<File>()
        if (fileName.endsWith(".kt", true) && assets.kotlinStdlib != null) extra += assets.kotlinStdlib
        packJar(compiled.classesDir, compiled.mainClass, extra, jar)
        val launchName = "$name.exe"
        val window = Regex("""\b(javax\.swing|javafx\.|JFrame|JDialog|JWindow)\b""").containsMatchIn(source)
        val files = linkedMapOf(
            launchName to assets.jarLaunch,
            "app.jar" to jar.readBytes(),
            "meta.txt" to "mode=${if (window) "window" else "console"}\n".toByteArray(Charsets.UTF_8)
        )
        if (fileName.endsWith(".kt", true) && assets.kotlinStdlib != null) files[assets.kotlinStdlib.name] = assets.kotlinStdlib.readBytes()
        log(if (window) "Оконная программа: на компьютере нужна Java 17+, консоль не открывается."
            else "Консольная программа: на компьютере нужна Java 17+. Окно консоли останется открытым, пока не нажмёте Enter.")
        return Built(files, launchName)
    }

    private fun packJar(classes: File, mainClass: String, extraJars: List<File>, out: File) {
        val mf = Manifest()
        mf.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
        mf.mainAttributes[Attributes.Name.MAIN_CLASS] = mainClass
        if (extraJars.isNotEmpty()) mf.mainAttributes[Attributes.Name.CLASS_PATH] = extraJars.joinToString(" ") { it.name }
        JarOutputStream(out.outputStream(), mf).use { z ->
            classes.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.forEach { f ->
                val rel = f.relativeTo(classes).path.replace('\\', '/')
                z.putNextEntry(JarEntry(rel)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    private fun fromPython(source: String, fileName: String, name: String, work: File, assets: BuildAssets, log: (String) -> Unit): Built {
        if (assets.pyLaunch.isEmpty()) throw BuildException("Нет запускалки Python (py-launch.exe) в этой сборке Строки.")
        val py = WinTools.ensurePythonEmbed(assets.cacheDir, allowDownload = true, log)
        val files = LinkedHashMap<String, ByteArray>()
        py.walkTopDown().filter { it.isFile }.forEach { f ->
            files["python/" + f.relativeTo(py).path.replace('\\', '/')] = f.readBytes()
        }
        files["app.py"] = source.toByteArray(Charsets.UTF_8)
        files["$name.exe"] = assets.pyLaunch
        log("Встроенный Python 3.12 для Windows + ваш скрипт. Интерпретатор на компьютере не нужен.")
        return Built(files, "$name.exe")
    }

    private fun fromExe(sourceFile: File?, fileName: String, log: (String) -> Unit): Built {
        val f = sourceFile ?: throw BuildException("Откройте файл .exe с диска, чтобы упаковать его в установщик.")
        if (!f.isFile) throw BuildException("Файл «${f.absolutePath}» не найден.")
        val bytes = f.readBytes()
        if (bytes.size < 64 || bytes[0] != 'M'.code.toByte() || bytes[1] != 'Z'.code.toByte()) {
            throw BuildException("«${f.name}» не похож на программу Windows (нет заголовка PE).")
        }
        val files = LinkedHashMap<String, ByteArray>()
        files[f.name] = bytes
        f.parentFile?.listFiles()?.orEmpty()?.forEach { n ->
            if (!n.isFile || n == f) return@forEach
            val e = n.name.lowercase()
            if (e.endsWith(".dll") || e.endsWith(".exe") || e.endsWith(".txt") || e.endsWith(".xml") || e.endsWith(".json") || e.endsWith(".ico") || e.endsWith(".png") || e.endsWith(".bmp")) {
                if (n.length() < 80L * 1024 * 1024) files[n.name] = n.readBytes()
            }
        }
        log("Упаковываю готовый ${f.name} и соседние файлы (${files.size} шт.)")
        return Built(files, f.name)
    }
}
