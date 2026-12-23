package org.ivanivorontsov.stroka.build

import org.ivanivorontsov.stroka.build.CodePreviewTranslator.TargetLang
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodePreviewTranslatorTest {
    private val samplePonyatny = """
        # Сумма чисел
        функция сложить(a, b)
            верни a + b
        конец

        пусть x = 3
        если x > 0 и истина то
            пиши("Привет, мир!")
            пиши(сложить(x, 4))
        иначе
            пиши("Ноль")
        конец

        для i от 1 до 3
            пиши(i)
        конец
    """.trimIndent()

    @Test
    fun translatesPonyatnyToAllTargetLanguages() {
        val js = CodePreviewTranslator.preview(samplePonyatny, "main.pon", TargetLang.JAVASCRIPT)
        assertTrue(js, js.contains("function сложить(a, b)"))
        assertTrue(js, js.contains("return a + b;"))
        assertTrue(js, js.contains("let x = 3;"))
        assertTrue(js, js.contains("if (x > 0 && true)"))
        assertTrue(js, js.contains("console.log(\"Привет, мир!\");"))
        assertTrue(js, js.contains("for (let i = 1; i <= 3; i++)"))

        val py = CodePreviewTranslator.preview(samplePonyatny, "main.pon", TargetLang.PYTHON)
        assertTrue(py, py.contains("def сложить(a, b):"))
        assertTrue(py, py.contains("return a + b"))
        assertTrue(py, py.contains("x = 3"))
        assertTrue(py, py.contains("if x > 0 and True:"))
        assertTrue(py, py.contains("print(\"Привет, мир!\")"))
        assertTrue(py, py.contains("for i in range(1, 3 + 1):"))

        val kt = CodePreviewTranslator.preview(samplePonyatny, "main.pon", TargetLang.KOTLIN)
        assertTrue(kt, kt.contains("fun сложить(a: Any?, b: Any?): Any?"))
        assertTrue(kt, kt.contains("fun main()"))
        assertTrue(kt, kt.contains("var x = 3"))
        assertTrue(kt, kt.contains("println(\"Привет, мир!\")"))
        assertTrue(kt, kt.contains("for (i in 1..3)"))

        val java = CodePreviewTranslator.preview(samplePonyatny, "main.pon", TargetLang.JAVA)
        assertTrue(java, java.contains("public class Main"))
        assertTrue(java, java.contains("static Object сложить(Object a, Object b)"))
        assertTrue(java, java.contains("public static void main(String[] args)"))
        assertTrue(java, java.contains("System.out.println(\"Привет, мир!\");"))

        val c = CodePreviewTranslator.preview(samplePonyatny, "main.pon", TargetLang.C)
        assertTrue(c, c.contains("#include <stdio.h>"))
        assertTrue(c, c.contains("double сложить(double a, double b)"))
        assertTrue(c, c.contains("int main(void)"))
        assertTrue(c, c.contains("int x = 3;"))
        assertTrue(c, c.contains("printf(\"Привет, мир!\\n\");"))
    }

    @Test
    fun translatesPythonToPonyatnyAndJavaScript() {
        val pySrc = """
            def greet(name):
                print("Hi")
                return name
        """.trimIndent()
        val pon = CodePreviewTranslator.preview(pySrc, "app.py", TargetLang.PONYATNY)
        assertTrue(pon, pon.contains("функция greet(name)"))
        assertTrue(pon, pon.contains("верни name"))

        val js = CodePreviewTranslator.preview(pySrc, "app.py", TargetLang.JAVASCRIPT)
        assertTrue(js, js.contains("function greet(name)"))
        assertTrue(js, js.contains("console.log(\"Hi\");"))
        assertTrue(js, js.contains("return name;"))
    }

    @Test
    fun preservesStringLiteralsAndHandlesSameLangAndEmpty() {
        val src = "пиши(\"истина и ложь не меняются в строке\")\n"
        val py = CodePreviewTranslator.preview(src, "s.pon", TargetLang.PYTHON)
        assertTrue(py, py.contains("\"истина и ложь не меняются в строке\""))
        assertFalse(py, py.contains("True and False"))

        val same = CodePreviewTranslator.preview("console.log(1);", "a.js", TargetLang.JAVASCRIPT)
        assertTrue(same, same.contains("console.log(1);"))

        val empty = CodePreviewTranslator.preview("   ", "empty.pon", TargetLang.PYTHON)
        assertTrue(empty, empty.contains("Файл пуст"))
    }
}
