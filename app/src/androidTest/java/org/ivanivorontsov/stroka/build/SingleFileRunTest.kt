package org.ivanivorontsov.stroka.build

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dalvik.system.DexClassLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.lang.reflect.InvocationTargetException

/** Один файл .kt / .java с main компилируется на устройстве и выполняется без APK (как кнопка «Запустить»). */
@RunWith(AndroidJUnit4::class)
class SingleFileRunTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun run(src: String, name: String, stdin: String): Pair<String, Int> {
        val assets = BuildCoordinator.prepare(ctx)
        val work = File(ctx.cacheDir, "single-" + name)
        val c = JvmProgram.dex(JvmProgram.compile(src, name, work, assets), assets, work)
        val paths = listOfNotNull(c.dexJar, if (name.endsWith(".kt")) JvmProgram.stdlibDex(assets, ctx.cacheDir) else null)
        paths.forEach { it.setReadOnly() }
        val loader = DexClassLoader(paths.joinToString(":") { it.path }, File(ctx.codeCacheDir, "single").apply { mkdirs() }.path, null, ClassLoader.getSystemClassLoader().parent)
        val m = loader.loadClass(c.mainClass).let { k -> runCatching { k.getMethod("main", Array<String>::class.java) }.getOrElse { k.getMethod("main") } }
        val buf = ByteArrayOutputStream()
        val oldOut = System.out; val oldIn = System.`in`
        var code = 0
        System.setOut(PrintStream(buf, true, "UTF-8")); System.setIn(ByteArrayInputStream(stdin.toByteArray()))
        try {
            if (m.parameterCount == 1) m.invoke(null, arrayOf<String>()) else m.invoke(null)
        } catch (e: InvocationTargetException) {
            code = e.targetException.javaClass.getField("code").getInt(e.targetException)
        } finally { System.out.flush(); System.setOut(oldOut); System.setIn(oldIn) }
        return buf.toString("UTF-8") to code
    }

    @Test fun kotlinFileWithMain() {
        val src = """
            import kotlin.system.exitProcess
            fun квадрат(x: Int) = x * x
            fun main() {
                val имя = readln()
                println("Привет, ${'$'}имя! " + (1..4).map(::квадрат).joinToString())
                exitProcess(3)
            }
        """.trimIndent()
        assertEquals(JvmProgram.Kind.CONSOLE, JvmProgram.kind("hello.kt", src))
        val (out, code) = run(src, "hello.kt", "Иван\n")
        assertTrue(out, out.contains("Привет, Иван! 1, 4, 9, 16"))
        assertEquals(3, code)
    }

    @Test fun javaFileWithMain() {
        val src = """
            import java.util.Scanner;
            public class Сумма {
                public static void main(String[] args) {
                    Scanner in = new Scanner(System.in);
                    int a = in.nextInt(), b = in.nextInt();
                    System.out.println("Сумма: " + (a + b));
                    System.exit(0);
                }
            }
        """.trimIndent()
        val (out, code) = run(src, "Сумма.java", "2 40\n")
        assertTrue(out, out.contains("Сумма: 42"))
        assertEquals(0, code)
    }

    @Test fun ponyatnyNativeBuildInWebView() {
        val a = BuildCoordinator.prepare(ctx)
        val src = "пусть с = 0\nдля к от 1 до 10\n    с = с + к\nконец\nпокажи с\n"
        val elf = PonyatnyJs.compileNative(src, a.yadroText, a.nativText, "linux")
        assertEquals(0x7f, elf[0].toInt() and 0xff)
        val pe = PonyatnyJs.compileNative(src, a.yadroText, a.nativText, "windows")
        assertEquals('M'.code.toByte(), pe[0])
        assertTrue(pe.size > 10_000)
    }
}
