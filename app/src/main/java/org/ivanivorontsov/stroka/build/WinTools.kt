package org.ivanivorontsov.stroka.build

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Поиск и (по запросу) скачивание кросс-компиляторов для Windows-установщика.
 * Тяжёлые инструменты в APK не входят: zig и Go качаются в кэш при первой сборке C или Go.
 */
object WinTools {
    data class Cc(val exe: File, val prefix: List<String>, val label: String)

    private const val ZIG_VER = "0.17.1"
    private val ZIG = mapOf(
        "amd64" to Pair(
            "https://ziglang.org/download/0.17.1/zig-x86_64-linux-0.17.1.tar.xz",
            "3581863e3cbcfd0fce0efc682ce7e9e93da96668a977791d356a26d2a7e9b17a"
        ),
        "aarch64" to Pair(
            "https://ziglang.org/download/0.17.1/zig-aarch64-linux-0.17.1.tar.xz",
            "a1546d5646eb184437918d6635ca6b762a0e889eac09cef720ee7a1ed3fe7795"
        )
    )
    private const val GO_VER = "1.27.4"
    private val GO = mapOf(
        "amd64" to Pair(
            "https://go.dev/dl/go1.27.4.linux-amd64.tar.gz",
            "7226736c2339719cda28fbf3a54d71aa63bcefe376e98cef00034268dab24840"
        ),
        "aarch64" to Pair(
            "https://go.dev/dl/go1.27.4.linux-arm64.tar.gz",
            "3392582988a273a87ab5043ee1b2c9c17a2c3c00580bf9326c47a2e0aaaeac92"
        )
    )
    /** Официальный встраиваемый Python 3.12.8 для Windows x64 (PSF). SHA-256 — из SPDX на python.org. */
    const val PY_URL = "https://www.python.org/ftp/python/3.12.8/python-3.12.8-embed-amd64.zip"
    const val PY_SHA256 = "8d3f33be9eb810f23c102f08475af2854e50484b8e4e06275e937be61ce3d2fb"

    fun hostArch(): String {
        val a = (System.getProperty("os.arch") ?: "").lowercase()
        return when {
            a == "amd64" || a == "x86_64" || a.contains("x64") -> "amd64"
            a.contains("aarch64") || a == "arm64" -> "aarch64"
            else -> a
        }
    }

    fun which(name: String): File? {
        val ext = if (File.separatorChar == '\\') listOf("", ".exe", ".bat") else listOf("")
        val path = System.getenv("PATH") ?: return null
        for (dir in path.split(File.pathSeparator)) {
            for (e in ext) {
                val f = File(dir, name + e)
                if (f.isFile && f.canExecute()) return f
            }
        }
        return null
    }

    fun findWindowsCc(cache: File?, log: (String) -> Unit = {}): Cc? {
        System.getenv("STROKA_MINGW")?.let { File(it) }?.takeIf { it.isFile }?.let { return Cc(it, emptyList(), it.name) }
        System.getenv("STROKA_ZIG")?.let { File(it) }?.takeIf { it.isFile }?.let {
            return Cc(it, listOf("cc", "-target", "x86_64-windows-gnu"), "zig cc")
        }
        which("x86_64-w64-mingw32-gcc")?.let { return Cc(it, emptyList(), "mingw-w64") }
        which("zig")?.let { return Cc(it, listOf("cc", "-target", "x86_64-windows-gnu"), "zig cc") }
        if (cache != null) {
            val zig = File(cache, "zig/zig").takeIf { it.isFile } ?: File(cache, "zig/zig.exe").takeIf { it.isFile }
            if (zig != null) return Cc(zig, listOf("cc", "-target", "x86_64-windows-gnu"), "zig cc (кэш)")
            cache.walkTopDown().maxDepth(5).firstOrNull { it.isFile && it.name == "x86_64-w64-mingw32-gcc" }?.let {
                return Cc(it, emptyList(), "llvm-mingw (кэш)")
            }
        }
        return null
    }

    fun ensureWindowsCc(cache: File?, allowDownload: Boolean, log: (String) -> Unit): Cc {
        findWindowsCc(cache, log)?.let { return it }
        if (!allowDownload || cache == null) {
            throw BuildException(
                "Нет кросс-компилятора C/C++ для Windows (x86-64).\n" +
                    "На компьютере установите mingw-w64 (пакет gcc-mingw-w64).\n" +
                    "На телефоне Строка может сама скачать zig $ZIG_VER (лицензия MIT, около 55 МБ) при сборке; " +
                    "разрешите сеть. Либо распакуйте zig или llvm-mingw в папку инструментов Строки.\n" +
                    "Переменные: STROKA_MINGW, STROKA_ZIG."
            )
        }
        val spec = ZIG[hostArch()] ?: throw BuildException("Нет готовой сборки zig для архитектуры «${hostArch()}». Скачайте zig с https://ziglang.org/download/ и укажите STROKA_ZIG.")
        log("Скачиваю zig $ZIG_VER (${spec.first.substringAfterLast('/')}), лицензия MIT, только для этой сборки")
        val dir = File(cache, "zig")
        downloadUnpack(spec.first, spec.second, dir, xz = true, log)
        val zig = dir.walkTopDown().firstOrNull { it.isFile && (it.name == "zig" || it.name == "zig.exe") && it.canExecute() }
            ?: throw BuildException("В архиве zig нет исполняемого файла zig.")
        log("zig готов: ${zig.absolutePath}")
        return Cc(zig, listOf("cc", "-target", "x86_64-windows-gnu"), "zig cc")
    }

    fun findGo(cache: File?): File? {
        System.getenv("STROKA_GO")?.let { File(it).takeIf { f -> f.isFile } }?.let { return it }
        which("go")?.let { return it }
        if (cache != null) {
            File(cache, "go/bin/go").takeIf { it.isFile }?.let { return it }
        }
        return null
    }

    fun ensureGo(cache: File?, allowDownload: Boolean, log: (String) -> Unit): File {
        findGo(cache)?.let { return it }
        if (!allowDownload || cache == null) {
            throw BuildException(
                "Нет компилятора Go. На компьютере установите Go (https://go.dev).\n" +
                    "На телефоне Строка может скачать Go $GO_VER (лицензия BSD) при сборке; разрешите сеть. Либо укажите STROKA_GO."
            )
        }
        val spec = GO[hostArch()] ?: throw BuildException("Нет готовой сборки Go для архитектуры «${hostArch()}».")
        log("Скачиваю Go $GO_VER, лицензия BSD")
        val dir = File(cache, "go-root")
        downloadUnpack(spec.first, spec.second, dir, xz = false, log)
        val go = File(dir, "go/bin/go").takeIf { it.isFile } ?: dir.walkTopDown().firstOrNull { it.isFile && it.name == "go" }
            ?: throw BuildException("В архиве Go нет файла bin/go.")
        val dest = File(cache, "go")
        if (go.absolutePath.startsWith(dir.absolutePath)) {
            // leave as go-root/go
            log("Go готов: ${go.absolutePath}")
            return go
        }
        log("Go готов: ${go.absolutePath}")
        return go
    }

    fun ensurePythonEmbed(cache: File?, allowDownload: Boolean, log: (String) -> Unit): File {
        if (cache == null) throw BuildException("Нет папки кэша для встроенного Python.")
        val dir = File(cache, "python-embed-3.12.8-amd64")
        val exe = File(dir, "python.exe")
        if (exe.isFile) return dir
        if (!allowDownload) throw BuildException("Нет встроенного Python для Windows. Разрешите сети: Строка скачает официальный python-3.12.8-embed-amd64.zip (PSF).")
        log("Скачиваю официальный встраиваемый Python 3.12.8 для Windows x64 (лицензия PSF)")
        val zip = download(PY_URL, PY_SHA256, log)
        TarPack.unzip(zip, dir)
        if (!exe.isFile) throw BuildException("В архиве Python нет python.exe.")
        // разрешаем импорт из папки программы
        dir.listFiles { f -> f.name.endsWith("._pth") }?.firstOrNull()?.let { pth ->
            val t = pth.readText()
            if (!t.contains("import site")) pth.writeText(t.trimEnd() + "\nimport site\n")
        }
        log("Python готов, ${zip.size / 1024} КБ")
        return dir
    }

    fun run(cmd: List<String>, cwd: File, env: Map<String, String> = emptyMap(), timeoutSec: Long = 180): String {
        val pb = ProcessBuilder(cmd).directory(cwd).redirectErrorStream(true)
        if (env.isNotEmpty()) pb.environment().putAll(env)
        val p = try { pb.start() } catch (e: java.io.IOException) {
            val m = e.message.orEmpty()
            if (m.contains("error=13") || m.contains("Permission denied", true))
                throw BuildException("Android не разрешает запускать скачанную программу «${File(cmd.first()).name}» из памяти приложения (защита W^X с Android 10). " +
                    "На телефоне эту сборку сделать нельзя — используйте GitHub Actions (шаблон в «Шаблоны → GitHub Actions») или компьютер.")
            throw BuildException("Не удалось запустить «${File(cmd.first()).name}»: $m")
        }
        val out = StringBuilder()
        val t = Thread { p.inputStream.bufferedReader().forEachLine { out.append(it).append('\n') } }
        t.start()
        val ok = p.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!ok) { p.destroyForcibly(); throw BuildException("Команда не завершилась за $timeoutSec с:\n${cmd.joinToString(" ")}\n$out") }
        t.join(2000)
        if (p.exitValue() != 0) throw BuildException("Ошибка компиляции (код ${p.exitValue()}):\n$out")
        return out.toString()
    }

    private fun downloadUnpack(url: String, sha: String, dest: File, xz: Boolean, log: (String) -> Unit) {
        dest.deleteRecursively()
        dest.mkdirs()
        val data = download(url, sha, log)
        log("Распаковываю…")
        if (xz) TarPack.untarXz(data, dest) else TarPack.untarGz(data, dest)
    }

    fun download(url: String, sha256: String?, log: (String) -> Unit): ByteArray {
        log("Загрузка $url")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20000
        conn.readTimeout = 300000
        conn.setRequestProperty("User-Agent", "Stroka/1.12")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw BuildException("Не удалось скачать «$url»: код $code.")
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { inp ->
                val buf = ByteArray(32 * 1024)
                var total = 0
                val limit = 200 * 1024 * 1024
                while (true) {
                    val n = inp.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > limit) throw BuildException("Файл с «$url» слишком большой.")
                    out.write(buf, 0, n)
                }
            }
            val data = out.toByteArray()
            if (sha256 != null && LibFetch.sha256(data) != sha256.lowercase()) throw BuildException("Контрольная сумма файла с «$url» не совпала.")
            return data
        } catch (e: BuildException) {
            throw e
        } catch (e: Exception) {
            throw BuildException("Нет сети или не удалось скачать «$url»: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }
}
