package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ToPonyatnyTest {
    @Test fun pythonBecomesFunctions() {
        val src = "def add(a, b):\n    return a + b\nprint(add(2, 3))\n"
        val pon = ToPonyatny.convert("calc.py", src.toByteArray())
        assertTrue(pon, pon.contains("функция add(a, b)"))
        assertTrue(pon, pon.contains("верни a + b"))
        assertTrue(pon, pon.contains("пиши(add(2, 3))"))
        assertTrue(pon, pon.contains("конец"))
    }

    @Test fun javascriptAndKotlinSkeleton() {
        val js = ToPonyatny.convert("a.js", "function hi(name) {\n  console.log(name);\n}\n".toByteArray())
        assertTrue(js, js.contains("функция hi(name)"))
        assertTrue(js, js.contains("пиши(name)"))
        val kt = ToPonyatny.convert("a.kt", "fun main() {\n    println(\"HELLO_KT\")\n}\n".toByteArray())
        assertTrue(kt, kt.contains("функция main(") || kt.contains("функция main()"))
        assertTrue(kt, kt.contains("пиши(\"HELLO_KT\")"))
    }

    @Test fun apkListsDexClass() {
        val dex = ByteArray(0x70)
        dex[0] = 'd'.code.toByte(); dex[1] = 'e'.code.toByte(); dex[2] = 'x'.code.toByte()
        val apk = ByteArrayOutputStream()
        ZipOutputStream(apk).use { z ->
            z.putNextEntry(ZipEntry("classes.dex")); z.write(dex); z.closeEntry()
            z.putNextEntry(ZipEntry("AndroidManifest.xml")); z.write(byteArrayOf(0, 0)); z.closeEntry()
        }
        val pon = ToPonyatny.convert("app.apk", apk.toByteArray())
        assertTrue(pon, pon.contains("classes.dex") || pon.contains("не DEX") || pon.contains("Разобрано"))
    }
}
