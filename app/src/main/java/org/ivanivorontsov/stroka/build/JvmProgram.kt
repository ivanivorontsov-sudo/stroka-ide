package org.ivanivorontsov.stroka.build

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Один файл Kotlin или Java с функцией main → классы (kotlinc с -no-jdk / ECJ) → DEX (D8).
 * Запускается в Строке без проекта и без APK (см. run/JvmRunner).
 */
object JvmProgram {
    enum class Kind { CONSOLE, ANDROID_ACTIVITY, NONE }

    class Compiled(val classesDir: File, val mainClass: String, val dexJar: File?)

    private val ktMain = Regex("""(?m)^\s*fun\s+main\s*\(""")
    private val javaMain = Regex("""static\s+(public\s+)?void\s+main\s*\(""")
    private val activity = Regex(""":\s*(android\.app\.)?(Activity|AppCompatActivity|ComponentActivity)\s*\(|extends\s+(android\.app\.)?(Activity|AppCompatActivity)\b""")

    fun kind(fileName: String, source: String): Kind {
        val lower = fileName.lowercase()
        val kt = lower.endsWith(".kt")
        val java = lower.endsWith(".java")
        if (!kt && !java) return Kind.NONE
        if (activity.containsMatchIn(source)) return Kind.ANDROID_ACTIVITY
        if (kt && ktMain.containsMatchIn(source)) return Kind.CONSOLE
        if (java && javaMain.containsMatchIn(source)) return Kind.CONSOLE
        return Kind.NONE
    }

    private fun pkg(source: String): String =
        Regex("""(?m)^\s*package\s+([\p{L}_][\p{L}\p{N}_.]*)""").find(source)?.groupValues?.get(1).orEmpty()

    fun compile(source: String, fileName: String, work: File, assets: BuildAssets, log: (String) -> Unit = {}): Compiled {
        work.deleteRecursively()
        val src = File(work, "src").apply { mkdirs() }
        val classes = File(work, "classes").apply { mkdirs() }
        val p = pkg(source)
        val dir = if (p.isEmpty()) src else File(src, p.replace('.', '/')).apply { mkdirs() }
        val pkgLine = if (p.isEmpty()) "" else "package $p\n"
        val main: String
        if (fileName.lowercase().endsWith(".kt")) {
            val body = source.replace(Regex("""\bexitProcess\s*\("""), "__strokaExit(").replace(Regex("""\bSystem\.exit\s*\("""), "__strokaExit(")
            File(dir, "StrokaMain.kt").writeText(body)
            // Своё исключение в пакете программы, чтобы она не зависела от классов Строки
            File(dir, "StrokaExit.kt").writeText(pkgLine + "\nclass StrokaExitException(@JvmField val code: Int) : RuntimeException(\"exit \" + code)\nfun __strokaExit(code: Int): Nothing = throw StrokaExitException(code)\n")
            val stdlib = assets.kotlinStdlib ?: throw BuildException("Для Kotlin не найден kotlin-stdlib.")
            log("Компилирую Kotlin (kotlinc, один файл)")
            KotlinCompile.compile(listOf(File(dir, "StrokaMain.kt"), File(dir, "StrokaExit.kt")), assets.toolchain.androidJar, stdlib, classes)
            main = (if (p.isEmpty()) "" else "$p.") + "StrokaMainKt"
        } else {
            val cls = Regex("""(?:public\s+)?(?:final\s+)?class\s+([\p{L}_$][\p{L}\p{N}_$]*)[^{]*\{""").findAll(source)
                .map { it.groupValues[1] }.firstOrNull { name ->
                    val i = source.indexOf("class $name"); val j = source.indexOf("class ", i + 6).let { if (it < 0) source.length else it }
                    javaMain.containsMatchIn(source.substring(i, j))
                } ?: throw BuildException("Не найден класс с методом public static void main(String[] args).")
            val body = source.replace(Regex("""\bSystem\.exit\s*\("""), "StrokaExit.exit(")
            File(dir, "$cls.java").writeText(body)
            File(dir, "StrokaExit.java").writeText((if (p.isEmpty()) "" else "package $p;\n") +
                "public final class StrokaExit extends RuntimeException {\n  public final int code;\n  private StrokaExit(int c) { super(\"exit \" + c); code = c; }\n  public static void exit(int c) { throw new StrokaExit(c); }\n}\n")
            log("Компилирую Java (ECJ, один файл)")
            JavaCompile.compile(listOf(File(dir, "$cls.java"), File(dir, "StrokaExit.java")), assets.toolchain.androidJar, classes, emptyList(), assets.toolchain.coreLambdaStubs)
            main = (if (p.isEmpty()) "" else "$p.") + cls
        }
        return Compiled(classes, main, null)
    }

    /** DEX для запуска на Android: program.jar с classes.dex. kotlin-stdlib дексуется один раз и кэшируется. */
    fun dex(c: Compiled, assets: BuildAssets, work: File, log: (String) -> Unit = {}): Compiled {
        log("d8: DEX")
        val classFiles = c.classesDir.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.toList()
        val out = File(work, "dex").apply { deleteRecursively(); mkdirs() }
        val dex = Dexer.toDex(classFiles, assets.toolchain.androidJar, out)
        val jar = File(work, "program.jar")
        ZipOutputStream(jar.outputStream()).use { z -> z.putNextEntry(ZipEntry("classes.dex")); dex.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        return Compiled(c.classesDir, c.mainClass, jar)
    }

    fun stdlibDex(assets: BuildAssets, cache: File): File? {
        val std = assets.kotlinStdlib ?: return null
        val jar = File(cache, "kotlin-stdlib-" + std.length() + ".dex.jar")
        if (jar.isFile) return jar
        val out = File(cache, "stdlib-dex").apply { deleteRecursively(); mkdirs() }
        val cmd = com.android.tools.r8.D8Command.builder()
            .addProgramFiles(std.toPath())
            .addLibraryFiles(assets.toolchain.androidJar.toPath())
            .setMinApiLevel(26)
            .setOutput(out.toPath(), com.android.tools.r8.OutputMode.DexIndexed).build()
        com.android.tools.r8.D8.run(cmd)
        val tmp = File(cache, jar.name + ".tmp")
        ZipOutputStream(tmp.outputStream()).use { z ->
            out.listFiles { f -> f.name.endsWith(".dex") }!!.sortedBy { it.name }.forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        tmp.renameTo(jar)
        return jar
    }
}
