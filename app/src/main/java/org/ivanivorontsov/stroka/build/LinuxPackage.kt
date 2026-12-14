package org.ivanivorontsov.stroka.build

import java.io.File

/**
 * Пакет .deb для Debian, Ubuntu и их родственников.
 * На телефоне без скачанного компилятора собираются «Понятный» (машинный код),
 * JavaScript (QuickJS), Kotlin и Java (JAR, на компьютере нужна Java),
 * Python, HTML и shell. C, C++ и Go — если на этом устройстве их компилятор можно запустить.
 */
object LinuxPackage {
    fun build(
        source: String,
        fileName: String,
        label: String,
        version: String,
        work: File,
        assets: BuildAssets,
        outDeb: File,
        log: (String) -> Unit = {},
        env: CompileEnv = CompileEnv()
    ): File {
        val ver = version.trim().ifBlank { "1.0" }.let {
            if (it.matches(Regex("[0-9][0-9A-Za-z.+~-]{0,31}"))) it else "1.0"
        }
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pon") -> fromPonyatny(source, label, ver, work, assets, outDeb, log, env)
            lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs") ->
                OneFileBuild.buildDeb(source, fileName, label, work, assets, outDeb, log, env)
            lower.endsWith(".java") || lower.endsWith(".kt") ->
                fromJvm(source, fileName, label, ver, work, assets, outDeb, log, env)
            lower.endsWith(".py") || lower.endsWith(".pyw") ->
                fromScript(source, label, ver, "app.py", "python3", "python3", outDeb, log, env, "Скрипт Python 3. На компьютере нужен пакет python3.")
            lower.endsWith(".sh") ->
                fromScript(source, label, ver, "app.sh", "/bin/sh", "", outDeb, log, env, "Скрипт оболочки.")
            lower.endsWith(".html") || lower.endsWith(".htm") ->
                fromHtml(source, label, ver, work, assets, outDeb, log, env)
            lower.endsWith(".c") || lower.endsWith(".h") ->
                fromC(source, label, ver, work, outDeb, log, env, cpp = false)
            lower.endsWith(".cpp") || lower.endsWith(".cc") || lower.endsWith(".cxx") ->
                fromC(source, label, ver, work, outDeb, log, env, cpp = true)
            lower.endsWith(".go") -> fromGo(source, fileName, label, ver, work, assets, outDeb, log, env)
            else -> throw BuildException(
                "Из «$fileName» пакет .deb не собирается.\n" +
                    "Можно: «Понятный», JavaScript, Kotlin, Java, Python, HTML, shell, а при наличии компилятора — C, C++ и Go."
            )
        }
    }

    private fun fromPonyatny(
        source: String, label: String, version: String, work: File, assets: BuildAssets, out: File,
        log: (String) -> Unit, env: CompileEnv
    ): File {
        if (assets.nativText.isBlank()) {
            return OneFileBuild.buildDeb(source, "main.pon", label, work, assets, out, log, env)
        }
        log("«Понятный» → машинный код Linux x86-64")
        val elf = File(work, "program")
        try {
            OneFileBuild.buildNative(source, "linux", assets, elf, log, env)
        } catch (e: BuildException) {
            if (assets.qjsLinuxAmd64.size > 64) {
                log("Нативный код не собрался (${e.message}). Упаковываю QuickJS.")
                return OneFileBuild.buildDeb(source, "main.pon", label, work, assets, out, log, env)
            }
            throw e
        }
        val pkg = DebPacker.debName(label)
        val lib = "usr/lib/stroka-apps/$pkg"
        val files = baseFiles(pkg, label, terminal = true)
        files["$lib/program"] = elf.readBytes()
        putResources(files, lib, env)
        files["usr/bin/$pkg"] = "#!/bin/sh\ncd /$lib || exit 1\nexec ./program \"$@\"\n".toByteArray(Charsets.UTF_8)
        return DebPacker.assemble(
            pkg, version, "amd64", "",
            "$label (собрано в Строке)\n Программа на «Понятном» в машинном коде x86-64. Пакет не подписан.",
            files, setOf("$lib/program", "usr/bin/$pkg"), out, log
        )
    }

    private fun fromJvm(
        source: String, fileName: String, label: String, version: String, work: File, assets: BuildAssets,
        out: File, log: (String) -> Unit, env: CompileEnv
    ): File {
        val built = WinProgram.build(source, fileName, label, File(work, "jvm"), assets, log, env)
        val pkg = DebPacker.debName(label)
        val lib = "usr/lib/stroka-apps/$pkg"
        val window = String(built.files["meta.txt"] ?: ByteArray(0), Charsets.UTF_8).contains("mode=window")
        val files = baseFiles(pkg, label, terminal = !window)
        for ((n, d) in built.files) {
            if (n.endsWith(".exe", true)) continue
            files["$lib/$n"] = d
        }
        putResources(files, lib, env)
        files["usr/bin/$pkg"] = "#!/bin/sh\nexec java -jar /$lib/app.jar \"$@\"\n".toByteArray(Charsets.UTF_8)
        log("В пакете JAR. На компьютере с Linux нужна Java 17 или новее.")
        return DebPacker.assemble(
            pkg, version, "all", "default-jre-headless | java-runtime-headless",
            "$label (собрано в Строке)\n Программа на ${if (fileName.endsWith(".kt", true)) "Kotlin" else "Java"}. Нужна Java 17+.",
            files, setOf("usr/bin/$pkg"), out, log
        )
    }

    private fun fromScript(
        source: String, label: String, version: String, fileName: String, runner: String, depends: String,
        out: File, log: (String) -> Unit, env: CompileEnv, about: String
    ): File {
        val pkg = DebPacker.debName(label)
        val lib = "usr/lib/stroka-apps/$pkg"
        val files = baseFiles(pkg, label, terminal = true)
        files["$lib/$fileName"] = source.toByteArray(Charsets.UTF_8)
        putResources(files, lib, env)
        val exec = if (runner.startsWith("/")) runner else runner
        files["usr/bin/$pkg"] = "#!/bin/sh\ncd /$lib || exit 1\nexec $exec /$lib/$fileName \"$@\"\n".toByteArray(Charsets.UTF_8)
        log(about)
        return DebPacker.assemble(pkg, version, "all", depends, "$label (собрано в Строке)\n $about", files, setOf("usr/bin/$pkg"), out, log)
    }

    private fun fromHtml(
        source: String, label: String, version: String, work: File, assets: BuildAssets, out: File,
        log: (String) -> Unit, env: CompileEnv
    ): File {
        val pkg = DebPacker.debName(label)
        val lib = "usr/lib/stroka-apps/$pkg"
        val files = baseFiles(pkg, label, terminal = false)
        files["$lib/index.html"] = source.toByteArray(Charsets.UTF_8)
        putResources(files, lib, env)
        files["usr/bin/$pkg"] = "#!/bin/sh\nexec xdg-open /$lib/index.html\n".toByteArray(Charsets.UTF_8)
        log("Страница откроется браузером по умолчанию (нужен xdg-utils).")
        return DebPacker.assemble(
            pkg, version, "all", "xdg-utils",
            "$label (собрано в Строке)\n Локальная HTML-страница.",
            files, setOf("usr/bin/$pkg"), out, log
        )
    }

    private fun fromC(
        source: String, label: String, version: String, work: File,
        out: File, log: (String) -> Unit, env: CompileEnv, cpp: Boolean
    ): File {
        val gcc = WinTools.which(if (cpp) "g++" else "gcc") ?: WinTools.which("cc")
        val cmd = ArrayList<String>()
        if (gcc != null) {
            cmd += gcc.absolutePath
        } else {
            val zig = WinTools.which("zig")
                ?: throw BuildException("На этом устройстве нет gcc или zig, поэтому C/C++ в .deb не собрать. Android не даёт запускать скачанный компилятор. Соберите пакет на компьютере или напишите программу на «Понятном», Kotlin или Python.")
            cmd += listOf(zig.absolutePath, "cc", "-target", "x86_64-linux-gnu")
        }
        work.mkdirs()
        val src = File(work, if (cpp) "main.cpp" else "main.c").apply { writeText(source) }
        val bin = File(work, "program")
        cmd += listOf("-Os", "-s", "-o", bin.absolutePath, src.absolutePath)
        log("Компилирую ${if (cpp) "C++" else "C"} → Linux x86-64")
        log(WinTools.run(cmd, work))
        return elfDeb(bin.readBytes(), label, version, out, log, env, "Программа на ${if (cpp) "C++" else "C"}, x86-64.")
    }

    private fun fromGo(
        source: String, fileName: String, label: String, version: String, work: File, assets: BuildAssets,
        out: File, log: (String) -> Unit, env: CompileEnv
    ): File {
        val go = WinTools.findGo(assets.cacheDir)
            ?: throw BuildException("Нет компилятора Go. На телефоне скачанный Go часто нельзя запустить (защита Android). Поставьте Go на компьютер или соберите программу на «Понятном», Kotlin или Python.")
        work.mkdirs()
        val src = File(work, fileName.ifBlank { "main.go" }).apply { writeText(source) }
        val bin = File(work, "program")
        log("Компилирую Go → Linux x86-64")
        log(WinTools.run(listOf(go.absolutePath, "build", "-ldflags=-s -w", "-o", bin.absolutePath, src.absolutePath), work, mapOf("GOOS" to "linux", "GOARCH" to "amd64", "CGO_ENABLED" to "0")))
        return elfDeb(bin.readBytes(), label, version, out, log, env, "Программа на Go, x86-64.")
    }

    private fun elfDeb(bytes: ByteArray, label: String, version: String, out: File, log: (String) -> Unit, env: CompileEnv, about: String): File {
        val pkg = DebPacker.debName(label)
        val lib = "usr/lib/stroka-apps/$pkg"
        val files = baseFiles(pkg, label, terminal = true)
        files["$lib/program"] = bytes
        putResources(files, lib, env)
        files["usr/bin/$pkg"] = "#!/bin/sh\ncd /$lib || exit 1\nexec ./program \"$@\"\n".toByteArray(Charsets.UTF_8)
        return DebPacker.assemble(pkg, version, "amd64", "", "$label (собрано в Строке)\n $about", files, setOf("$lib/program", "usr/bin/$pkg"), out, log)
    }

    private fun baseFiles(pkg: String, label: String, terminal: Boolean): LinkedHashMap<String, ByteArray> {
        val desktop = """
            |[Desktop Entry]
            |Type=Application
            |Name=$label
            |Comment=Программа, собранная в редакторе Строка
            |Exec=/usr/bin/$pkg
            |Icon=$pkg
            |Terminal=${if (terminal) "true" else "false"}
            |Categories=Utility;
            |""".trimMargin() + "\n"
        val files = LinkedHashMap<String, ByteArray>()
        files["usr/share/applications/$pkg.desktop"] = desktop.toByteArray(Charsets.UTF_8)
        files["usr/share/icons/hicolor/48x48/apps/$pkg.png"] = PngIcon.launcher(48)
        return files
    }

    private fun putResources(files: LinkedHashMap<String, ByteArray>, lib: String, env: CompileEnv) {
        for ((p, d) in env.resources.files) {
            val name = p.replace('\\', '/').trimStart('/')
            if (name.isEmpty() || name.contains("..")) continue
            files.putIfAbsent("$lib/$name", d)
        }
    }
}
