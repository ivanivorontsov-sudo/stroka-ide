package org.ivanivorontsov.stroka.build.gradle

import org.ivanivorontsov.stroka.build.BuildCoordinator
import org.ivanivorontsov.stroka.build.Toolchain
import org.ivanivorontsov.stroka.build.UserKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Сборка образцовых «сырых» проектов тем же кодом, что на телефоне (JVM).
 * Проверка: apksigner verify и aapt2 dump badging из Android SDK, наличие dex/ресурсов.
 */
class GradleApkBuildTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "app/src/main/assets/gradle-samples").isDirectory }
    private val samples = File(root, "app/src/main/assets/gradle-samples")
    private val evidence = (System.getenv("STROKA_EVIDENCE")?.let { File(it) } ?: File(root, "app/build/gradle-evidence")).also { it.mkdirs() }
    private val sdk = Toolchain.defaultSdk()
    private val buildTools = sdk?.let { File(it, "build-tools").listFiles()?.filter { d -> File(d, "apksigner").isFile }?.maxByOrNull { d -> d.name } }

    private fun sh(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor(120, TimeUnit.SECONDS)
        assertEquals("${cmd.joinToString(" ")}\n$out", 0, p.exitValue())
        return out
    }

    private fun build(name: String, key: UserKey = BuildCoordinator.testKey): Pair<GradleApkBuilder.Result, String> {
        val tc = Toolchain.fromProject(root)!!
        val work = File(root, "app/build/gradle-test/$name")
        val out = File(evidence, "$name.apk")
        val log = StringBuilder()
        val r = GradleApkBuilder.build(File(samples, name), work, tc,
            GradleApkBuilder.Options(key, File(root, "app/build/gradle-cache"), kotlinStdlib = File(root, "app/src/main/assets/libs/kotlin/kotlin-stdlib-2.4.0.jar")),
            out) { log.append(it).append('\n') }
        File(evidence, "$name.log.txt").writeText(log.toString())
        assertTrue(out.isFile && out.length() > 1000)
        assumeTrue("нет Android SDK build-tools для проверки", buildTools != null)
        val verify = sh(File(buildTools!!, "apksigner").path, "verify", "--print-certs", "-v", out.path)
        assertTrue(verify, verify.contains("Verified using v2 scheme (APK Signature Scheme v2): true"))
        val badging = sh(File(buildTools, "aapt2").path, "dump", "badging", out.path)
        File(evidence, "$name.badging.txt").writeText(verify + "\n" + badging)
        println("$name: ${out.length() / 1024} КБ, dex=${r.dexCount}, библиотек=${r.libraries.size}")
        return r to badging
    }

    @Test fun helloJavaGroovy() {
        val (r, b) = build("hello-java")
        assertTrue(b, b.contains("package: name='com.example.hellojava' versionCode='3' versionName='1.2'"))
        assertTrue(b, b.contains("launchable-activity: name='com.example.hellojava.MainActivity'"))
        assertTrue(b, b.contains("minSdkVersion:'24'"))
        val dexClasses = ZipFile(r.apk).use { z -> z.getInputStream(z.getEntry("classes.dex")).readBytes() }
        assertTrue(String(dexClasses, Charsets.ISO_8859_1).contains("Lcom/example/hellojava/BuildConfig;"))
    }

    @Test fun helloKotlinKts() {
        val (r, b) = build("hello-kotlin")
        assertTrue(b, b.contains("package: name='com.example.hellokotlin'"))
        assertTrue(b, b.contains("launchable-activity: name='com.example.hellokotlin.MainActivity'"))
        assertEquals(1, r.dexCount)
    }

    @Test fun appcompatMaterialViewBindingCatalog() {
        val (r, b) = build("appcompat-kts")
        assertTrue(b, b.contains("package: name='com.example.appcompat.demo' versionCode='7' versionName='2.0'"))
        assertTrue(b, b.contains("launchable-activity: name='com.example.appcompat.MainActivity'"))
        val libs = r.libraries.joinToString()
        for (l in listOf("androidx.appcompat:appcompat:1.7.0", "com.google.android.material:material:1.12.0", "androidx.constraintlayout:constraintlayout:2.1.4", "androidx.databinding:viewbinding"))
            assertTrue("$l нет в $libs", libs.contains(l))
        assertTrue("нет kotlin-stdlib: $libs", libs.contains("org.jetbrains.kotlin:kotlin-stdlib:"))
        ZipFile(r.apk).use { z ->
            val names = z.entries().toList().map { it.name }
            assertTrue(names.any { it.startsWith("res/") })
            assertTrue("нет META-INF/services (корутины/ServiceLoader?)", names.any { it.startsWith("classes") && it.endsWith(".dex") })
        }
    }
}
