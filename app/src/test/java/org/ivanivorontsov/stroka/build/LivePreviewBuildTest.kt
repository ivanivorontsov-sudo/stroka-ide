package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class LivePreviewBuildTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        while (dir.parentFile != null && !File(dir, "app/src/main/assets/toolchain/android.jar").isFile) {
            dir = dir.parentFile
        }
        return dir
    }

    @Test
    fun tsStripperStripsTypesAndKeepsStrings() {
        val ts = """
            interface User {
                name: string;
                age: number;
            }
            type Role = "admin" | "user";
            function greet(name: string, count: number = 2): string {
                const msg: string = "Привет: мир (a: number)";
                return msg + " " + name + " " + (count as number);
            }
            console.log(greet("Иван"));
        """.trimIndent()
        val js = TsStripper.strip(ts)
        assertFalse("interface should be removed: $js", js.contains("interface User"))
        assertFalse("type alias should be removed: $js", js.contains("type Role"))
        assertFalse("as number should be removed: $js", js.contains("as number"))
        assertTrue("string literal with colons must be preserved: $js", js.contains("\"Привет: мир (a: number)\""))
        assertTrue("function signature should be valid JS: $js", js.contains("function greet(name, count = 2)"))
        assertTrue("const declaration should be valid JS: $js", js.contains("const msg = \"Привет: мир (a: number)\""))
    }

    @Test
    fun detectsResourceReferences() {
        assertTrue(JvmProgram.usesResourceR("setContentView(R.layout.activity_main)"))
        assertTrue(JvmProgram.usesResourceR("findViewById(R.id.btn)"))
        assertFalse(JvmProgram.usesResourceR("val root = LinearLayout(this); setContentView(root)"))
    }

    @Test
    fun compilesKotlinActivityForLivePreviewAndDex() {
        val root = projectRoot()
        val assets = BuildCoordinator.fromProject(root)
        val kotlinSrc = """
            package com.example.livekt
            import android.app.Activity
            import android.os.Bundle
            import android.widget.Button
            import android.widget.LinearLayout
            import android.widget.TextView

            class MainActivity : Activity() {
                private var count = 0
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    val label = TextView(this).apply { text = "0" }
                    val btn = Button(this).apply {
                        text = "+1"
                        setOnClickListener { count++; label.text = count.toString() }
                    }
                    val box = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(label)
                        addView(btn)
                    }
                    setContentView(box)
                }
            }
        """.trimIndent()
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-live-kt-" + System.nanoTime())
        try {
            val compiled = JvmProgram.compileLiveActivity(kotlinSrc, "MainActivity.kt", work, assets)
            assertEquals("com.example.livekt.MainActivity", compiled.mainClass)
            val dexed = JvmProgram.dex(compiled, assets, work)
            assertTrue("program.jar should exist", dexed.dexJar?.isFile == true)
            assertTrue("program.jar should be non-empty", (dexed.dexJar?.length() ?: 0L) > 100L)
        } finally {
            work.deleteRecursively()
        }
    }

    @Test
    fun compilesJavaActivityForLivePreviewAndDex() {
        val root = projectRoot()
        val assets = BuildCoordinator.fromProject(root)
        val javaSrc = """
            package com.example.livejava;
            import android.app.Activity;
            import android.os.Bundle;
            import android.widget.TextView;

            public class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    TextView tv = new TextView(this);
                    tv.setText("Привет из Java");
                    setContentView(tv);
                }
            }
        """.trimIndent()
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-live-java-" + System.nanoTime())
        try {
            val compiled = JvmProgram.compileLiveActivity(javaSrc, "MainActivity.java", work, assets)
            assertEquals("com.example.livejava.MainActivity", compiled.mainClass)
            val dexed = JvmProgram.dex(compiled, assets, work)
            assertTrue("program.jar should exist", dexed.dexJar?.isFile == true)
        } finally {
            work.deleteRecursively()
        }
    }

    @Test
    fun rejectsXmlResourcesInLiveActivityWithClearMessage() {
        val root = projectRoot()
        val assets = BuildCoordinator.fromProject(root)
        val src = "class MainActivity : Activity() { override fun onCreate(b: Bundle?) { setContentView(R.layout.main) } }"
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-live-r-" + System.nanoTime())
        try {
            JvmProgram.compileLiveActivity(src, "MainActivity.kt", work, assets)
            fail("Expected BuildException for R.layout.*")
        } catch (e: BuildException) {
            assertTrue(e.message.orEmpty().contains("XML"))
        } finally {
            work.deleteRecursively()
        }
    }

    @Test
    fun aiChatLayoutDoesNotOverlayWebView() {
        val xml = File(projectRoot(), "app/src/main/res/layout/activity_ai_chat.xml").readText(Charsets.UTF_8)
        assertFalse("aiWebPanel must not use FrameLayout overlay", xml.contains("<FrameLayout\n        android:id=\"@+id/aiWebPanel\""))
        assertFalse("action bar must not have layout_gravity=top overlay", xml.contains("android:layout_gravity=\"top\""))
        val barIdx = xml.indexOf("android:id=\"@+id/aiWebActionBar\"")
        val webIdx = xml.indexOf("android:id=\"@+id/aiWebView\"")
        assertTrue("aiWebActionBar must appear above aiWebView", barIdx in 0 until webIdx)
        assertTrue("explicit chat picker button must exist", xml.contains("android:id=\"@+id/aiChooseThreadBtn\""))
        assertTrue("new chat button must exist", xml.contains("android:id=\"@+id/aiNewThreadBtn\""))
    }
    @Test
    fun ponWwwLiveCompilesAndExportsCalcAcrossSwitches() {
        val root = projectRoot()
        val yadro = File(root, "app/src/main/assets/ponyatny/yadro.js").readText(Charsets.UTF_8)
        val std = File(root, "app/src/main/assets/ponyatny/std.js").readText(Charsets.UTF_8)
        val rtDir = File(root, "app/src/main/assets/runtime")
        val runtime = linkedMapOf(
            "index.html" to File(rtDir, "index.html").readBytes(),
            "runtime.js" to File(rtDir, "runtime.js").readBytes(),
            "shell.js" to File(rtDir, "shell.js").readBytes(),
            "grafika.js" to File(rtDir, "grafika.js").readBytes(),
            "grafika3d.js" to File(rtDir, "grafika3d.js").readBytes(),
            "i18n.js" to File(rtDir, "i18n.js").readBytes()
        )
        val live = PonLiveAssets(yadro, std, runtime)
        val calcCode = """
            функция сложить(а, б)
                верни а + б
            конец
            функция вычесть(а, б)
                верни а - б
            конец
            функция умножить(а, б)
                верни а * б
            конец
            функция разделить(а, б)
                верни а / б
            конец
        """.trimIndent()
        val www1 = OneFileBuild.ponWwwLive(calcCode, "калькулятор", live, CompileEnv(), "калькулятор.pon")
        val prog1 = String(www1["program.js"]!!, Charsets.UTF_8)
        assertTrue(prog1.contains("mode:\"calc\""))
        assertTrue(prog1.contains("PonyatnyYadro.compile("))

        // Переключение на другой файл на «Понятном» подряд
        val secondCode = "печать(\"второй файл\")"
        val www2 = OneFileBuild.ponWwwLive(secondCode, "второй", live, CompileEnv(), "второй.pon")
        val prog2 = String(www2["program.js"]!!, Charsets.UTF_8)
        assertTrue(prog2.contains("mode:\"auto\""))
        assertTrue(prog2.contains("второй файл"))
        assertFalse(prog2.contains("сложить"))

        // Проверка реального исполнения program.js + yadro.js в Node.js
        val work = File(System.getProperty("java.io.tmpdir"), "stroka-pon-live-test-" + System.nanoTime()).apply { mkdirs() }
        try {
            File(work, "yadro.js").writeText(yadro, Charsets.UTF_8)
            File(work, "program.js").writeText(prog1, Charsets.UTF_8)
            val runner = File(work, "check.cjs")
            val d = "$"
            runner.writeText(
                "globalThis.window = globalThis;\n" +
                "globalThis.PonyatnyYadro = require('./yadro.js');\n" +
                "require('./program.js');\n" +
                "const R = PonyatnyYadro.makeRuntime({ write: () => {}, writeErr: () => {}, feature: () => {}, ask: () => '' });\n" +
                "window.__strokaMain(R);\n" +
                "const sum = window['" + d + "сложить'](7, 5);\n" +
                "const mul = window['" + d + "умножить'](6, 4);\n" +
                "if (sum !== 12 || mul !== 24) { process.exit(2); }\n" +
                "console.log('CALC_OK:' + sum + ':' + mul);\n",
                Charsets.UTF_8
            )
            val p = ProcessBuilder("node", runner.absolutePath).directory(work).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertEquals("Node execution failed: $out", 0, p.waitFor())
            assertTrue("Expected CALC_OK:12:24, got: $out", out.contains("CALC_OK:12:24"))
        } finally {
            work.deleteRecursively()
        }
    }
}
