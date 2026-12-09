package org.ivanivorontsov.stroka.build.gradle

import org.ivanivorontsov.stroka.build.BuildException
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Распаковка проекта Gradle из архива и поиск корня. Без Android API — проверяется unit-тестами. */
object ProjectImport {
    /** Каталоги, которые не нужны для сборки и бывают огромными. */
    val skipDirs = setOf("build", ".gradle", ".git", ".idea", ".kotlin", ".cxx", "captures", ".externalNativeBuild")

    fun unzip(input: InputStream, dest: File, maxBytes: Long = 512L * 1024 * 1024, maxEntries: Int = 50_000): File {
        dest.deleteRecursively(); dest.mkdirs()
        val base = dest.canonicalFile
        var total = 0L
        var count = 0
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (++count > maxEntries) throw BuildException("В архиве слишком много файлов (больше $maxEntries).")
                val name = e.name.replace('\\', '/')
                if (name.split('/').any { it in skipDirs }) continue
                val out = File(base, name).canonicalFile
                if (!out.path.startsWith(base.path + File.separator) && out != base)
                    throw BuildException("Архив содержит небезопасный путь «$name» — распаковка остановлена.")
                if (e.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = z.read(buf); if (n < 0) break
                        total += n
                        if (total > maxBytes) throw BuildException("Архив больше ${maxBytes / 1024 / 1024} МБ после распаковки.")
                        o.write(buf, 0, n)
                    }
                }
            }
        }
        return locateRoot(dest) ?: throw BuildException("В архиве не найден settings.gradle(.kts) или build.gradle(.kts) — это не проект Gradle.")
    }

    /** Ищет корень проекта вниз по дереву (архивы часто содержат одну папку верхнего уровня). */
    fun locateRoot(dir: File, depth: Int = 3): File? {
        if (GradleProject.settingsFile(dir) != null) return dir
        if (depth == 0) return null
        val subs = dir.listFiles { f -> f.isDirectory && f.name !in skipDirs }?.sortedBy { it.name } ?: emptyList()
        for (s in subs) locateRoot(s, depth - 1)?.let { return it }
        return if (GradleProject.buildFile(dir) != null) dir else null
    }
}
