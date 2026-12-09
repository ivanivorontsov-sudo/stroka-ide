package org.ivanivorontsov.stroka.res

import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.CompileEnv
import org.ivanivorontsov.stroka.build.OneFileBuild
import org.ivanivorontsov.stroka.build.PngIcon
import org.ivanivorontsov.stroka.build.PonyatnyCalculatorBuildTest
import org.ivanivorontsov.stroka.build.SetupPacker
import org.ivanivorontsov.stroka.build.gradle.GradleApkBuilder
import org.ivanivorontsov.stroka.core.Templates
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** Ресурсы из «Нужных ресурсов» действительно оказываются внутри APK, EXE, установщика и сборки Gradle. */
class ResourcePackagingTest {
    private val root = PonyatnyCalculatorBuildTest.locateRoot()
    private val assets by lazy { BuildCoordinator.fromProject(root) }
    private val png = PngIcon.launcher(32)
    private val model = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n".toByteArray()

    private fun bundleFor(code: String, file: String, files: Map<String, ByteArray>): ResBundle {
        val store = ResourceStore(File(root, "app/build/res-test-store/" + file).apply { deleteRecursively() })
        val refs = ResourceDetector.detect(code, file)
        for (r in refs) files[r.key]?.let {
            val orig = if (r.androidType != null) r.androidName + (if (r.androidType == "raw") ".mp3" else ".png") else r.path.substringAfterLast('/')
            store.put(r.key, it, orig)
        }
        return ResourceResolver.bundle(ResourceResolver.status(refs, store, null))
    }

    private fun entries(apk: File): Map<String, ByteArray> = ZipFile(apk).use { z -> z.entries().toList().associate { it.name to z.getInputStream(it).readBytes() } }

    private fun evidence(f: File) { val d = File(root, "app/build/resources-evidence").apply { mkdirs() }; f.copyTo(File(d, f.name), overwrite = true) }

    @Test fun ponyatnyWebApkGetsAssetsWww() {
        val code = "окно(200, 200)\nкартинка(\"img/кот.png\", 0, 0)\nпусть м = \"models/tri.obj\"\n"
        val b = bundleFor(code, "игра.pon", mapOf("img/кот.png" to png, "models/tri.obj" to model))
        val work = File(root, "app/build/res-pack-pon").apply { deleteRecursively() }
        val apk = OneFileBuild.buildApk(code, "игра.pon", "Игра", work, assets, File(work, "game.apk"), env = CompileEnv(resources = b))
        val e = entries(apk)
        assertArrayEquals(png, e["assets/www/img/кот.png"])
        assertArrayEquals(model, e["assets/www/models/tri.obj"])
        evidence(apk)
    }

    @Test fun javaApkGetsDrawableAndAssets() {
        val code = """
            package com.example.res;
            import android.app.Activity;
            import android.os.Bundle;
            import android.widget.ImageView;
            public class Main extends Activity {
                @Override protected void onCreate(Bundle b) {
                    super.onCreate(b);
                    ImageView v = new ImageView(this);
                    v.setImageResource(R.drawable.cat);
                    try { getAssets().open("img/bg.png").close(); } catch (Exception e) { }
                    setContentView(v);
                }
            }
        """.trimIndent()
        val b = bundleFor(code, "Main.java", mapOf("@drawable/cat" to png, "img/bg.png" to png))
        assertTrue(b.androidRes.keys.toString(), "drawable/cat.png" in b.androidRes)
        val work = File(root, "app/build/res-pack-java").apply { deleteRecursively() }
        val apk = OneFileBuild.buildApk(code, "Main.java", "Ресурсы", work, assets, File(work, "res-java.apk"), env = CompileEnv(resources = b))
        val e = entries(apk)
        assertTrue(e.keys.filter { it.startsWith("res/") }.toString(), e.keys.any { it.startsWith("res/drawable") && it.endsWith("cat.png") })
        assertArrayEquals(png, e["assets/img/bg.png"])
        evidence(apk)
    }

    @Test fun kotlinApkGetsRawSound() {
        val code = """
            package com.example.snd
            import android.app.Activity
            import android.os.Bundle
            class MainActivity : Activity() {
                override fun onCreate(b: Bundle?) { super.onCreate(b); val id = R.raw.ding; title = "звук " + id }
            }
        """.trimIndent()
        val snd = ByteArray(64) { it.toByte() }
        val b = bundleFor(code, "MainActivity.kt", mapOf("@raw/ding" to snd))
        val work = File(root, "app/build/res-pack-kt").apply { deleteRecursively() }
        val apk = OneFileBuild.buildApk(code, "MainActivity.kt", "Звук", work, assets, File(work, "res-kt.apk"), env = CompileEnv(resources = b))
        val e = entries(apk)
        assertArrayEquals(snd, e.entries.first { it.key.startsWith("res/raw") && it.key.endsWith("ding.mp3") || it.key == "res/raw/ding.mp3" }.value)
    }

    private fun contains(hay: ByteArray, needle: ByteArray): Boolean {
        outer@ for (i in 0..hay.size - needle.size) { for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer; return true }
        return false
    }

    @Test fun portableExeEmbedsResources() {
        assumeTrue(assets.exeStub.size > 64)
        val t = Templates.all.first { it.id == "ponyatny-calc" }
        val b = ResBundle(files = mapOf("img/кот.png" to png))
        val work = File(root, "app/build/res-pack-exe").apply { deleteRecursively() }
        val exe = OneFileBuild.buildExe(t.files.getValue(t.main), t.main, "Калькулятор", work, assets, File(work, "calc-res.exe"), env = CompileEnv(resources = b))
        val buf = exe.readBytes()
        assertTrue(contains(buf, "files/img/кот.png".toByteArray()))
        assertTrue(contains(buf, png))
    }

    @Test fun windowsSetupInstallsResourcesNextToProgram() {
        assumeTrue(assets.setupStub.size > 64)
        val t = Templates.all.first { it.id == "ponyatny-calc" }
        val b = ResBundle(files = mapOf("img/кот.png" to png, "models/tri.obj" to model))
        val work = File(root, "app/build/res-pack-setup").apply { deleteRecursively() }
        val setup = OneFileBuild.buildSetup(t.files.getValue(t.main), t.main, "Калькулятор", work, assets, File(work, "calc-res-Setup.exe"), env = CompileEnv(resources = b))
        val inner = SetupPacker.inspect(setup.readBytes())!!.second
        val png2 = inner.entries.firstOrNull { it.key.endsWith("img/кот.png") }?.value
        assertTrue(inner.keys.toString(), png2 != null)
        assertArrayEquals(png, png2)
        assertTrue(inner.keys.any { it.endsWith("models/tri.obj") })
    }

    @Test fun linuxDebContainsResources() {
        assumeTrue(assets.qjsLinuxAmd64.size > 64)
        val dpkg = listOf("/usr/bin/dpkg-deb", "/bin/dpkg-deb").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("нужен dpkg-deb", dpkg != null)
        val work = File(root, "app/build/res-pack-deb").apply { deleteRecursively() }
        val deb = OneFileBuild.buildDeb("печать(\"привет\")\n", "p.pon", "Привет", work, assets, File(work, "hello.deb"), env = CompileEnv(resources = ResBundle(files = mapOf("img/a.png" to png))))
        val p = ProcessBuilder(dpkg!!.path, "-c", deb.path).redirectErrorStream(true).start()
        val out = p.inputStream.readBytes().toString(Charsets.UTF_8); p.waitFor()
        assertTrue(out, out.contains("img/a.png"))
    }

    @Test fun gradleExtraResources() {
        val work = File(root, "app/build/res-pack-gradle").apply { deleteRecursively() }
        val b = ResBundle(files = mapOf("models/tri.obj" to model), androidRes = mapOf("drawable/extra_pic.png" to png))
        val opts = GradleApkBuilder.Options(key = BuildCoordinator.testKey, cacheDir = File(root, "app/build/gradle-cache"), extraResources = b.forGradle())
        val res = GradleApkBuilder.build(File(root, "app/src/main/assets/gradle-samples/hello-java"), File(work, "w"), assets.toolchain, opts, File(work, "hello-res.apk"))
        val e = entries(res.apk)
        assertArrayEquals(model, e["assets/models/tri.obj"])
        assertTrue(e.keys.toString(), e.keys.any { it.startsWith("res/drawable") && it.endsWith("extra_pic.png") })
    }
}
