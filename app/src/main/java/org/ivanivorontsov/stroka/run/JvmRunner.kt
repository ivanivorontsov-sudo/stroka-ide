package org.ivanivorontsov.stroka.run

import android.content.Context
import android.os.Handler
import android.os.Looper
import dalvik.system.DexClassLoader
import org.ivanivorontsov.stroka.build.BuildAssets
import org.ivanivorontsov.stroka.build.JvmProgram
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException

/**
 * Запускает один файл Kotlin/Java с main внутри Строки: компиляция → DEX → DexClassLoader.
 * Вывод System.out/err идёт в консоль, ввод (readln, Scanner) — из строки ввода консоли.
 */
class JvmRunner(private val ctx: Context) {
    interface Sink {
        fun onOutput(text: String, error: Boolean)
        fun onFinished(code: Int, millis: Long)
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var thread: Thread? = null
    @Volatile private var input: PipedOutputStream? = null
    val isRunning: Boolean get() = thread?.isAlive == true

    fun provideInput(line: String) {
        try { input?.apply { write((line + "\n").toByteArray(Charsets.UTF_8)); flush() } } catch (_: Exception) {}
    }

    fun stop() {
        try { input?.close() } catch (_: Exception) {}
        thread?.interrupt()
    }

    fun run(source: String, fileName: String, assets: () -> BuildAssets, sink: Sink) {
        val t = Thread(null, {
            val t0 = System.nanoTime()
            val out = { s: String, err: Boolean -> main.post { sink.onOutput(s, err) } }
            var code = 0
            val oldOut = System.out; val oldErr = System.err; val oldIn = System.`in`
            try {
                val a = assets()
                val work = File(ctx.cacheDir, "jvm-run")
                val c0 = JvmProgram.compile(source, fileName, work, a) { out("$it\n", false) }
                val c = JvmProgram.dex(c0, a, work) { out("$it\n", false) }
                val paths = listOfNotNull(c.dexJar, if (fileName.endsWith(".kt", true)) JvmProgram.stdlibDex(a, ctx.cacheDir) else null)
                paths.forEach { it.setReadOnly() }
                val loader = DexClassLoader(paths.joinToString(File.pathSeparator) { it.absolutePath }, File(ctx.codeCacheDir, "jvm-run").apply { mkdirs() }.absolutePath, null, ClassLoader.getSystemClassLoader().parent)
                val cls = loader.loadClass(c.mainClass)
                val m = try { cls.getMethod("main", Array<String>::class.java) } catch (_: NoSuchMethodException) { cls.getMethod("main") }
                val pin = PipedInputStream(1 shl 16)
                input = PipedOutputStream(pin)
                System.setOut(PrintStream(Forward { out(it, false) }, true, "UTF-8"))
                System.setErr(PrintStream(Forward { out(it, true) }, true, "UTF-8"))
                System.setIn(pin)
                out("▶ запуск\n", false)
                try {
                    if (m.parameterCount == 1) m.invoke(null, arrayOf<String>()) else m.invoke(null)
                } catch (e: InvocationTargetException) {
                    val cause = e.targetException
                    if (cause.javaClass.simpleName == "StrokaExitException" || cause.javaClass.simpleName == "StrokaExit") {
                        code = cause.javaClass.getField("code").getInt(cause)
                    } else {
                        System.err.flush()
                        out("Исключение: ${cause}\n" + cause.stackTrace.take(8).joinToString("\n") { "    at $it" } + "\n", true)
                        code = 1
                    }
                }
            } catch (e: Throwable) {
                out((e.message ?: e.toString()) + "\n", true)
                code = 1
            } finally {
                System.out.flush(); System.err.flush()
                System.setOut(oldOut); System.setErr(oldErr); System.setIn(oldIn)
                try { input?.close() } catch (_: Exception) {}
                input = null
                val ms = (System.nanoTime() - t0) / 1_000_000L
                main.post { sink.onFinished(code, ms) }
            }
        }, "stroka-jvm", 64L shl 20)
        thread = t
        t.start()
    }

    /** Поток байтов UTF-8 → строки в консоль (буферизация по переводу строки). */
    private class Forward(private val emit: (String) -> Unit) : OutputStream() {
        private val buf = java.io.ByteArrayOutputStream()
        override fun write(b: Int) { buf.write(b); if (b == '\n'.code) flush() }
        override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len); if (b.sliceArray(off until off + len).contains('\n'.code.toByte())) flush() }
        override fun flush() { if (buf.size() > 0) { emit(buf.toString("UTF-8")); buf.reset() } }
    }
}
