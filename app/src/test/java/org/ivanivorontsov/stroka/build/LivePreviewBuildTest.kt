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
}
