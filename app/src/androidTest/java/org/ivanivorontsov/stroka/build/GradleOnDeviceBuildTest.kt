package org.ivanivorontsov.stroka.build

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.ivanivorontsov.stroka.build.gradle.GradleApkBuilder
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Проекты Gradle из assets/gradle-samples собираются на самом телефоне, ставятся и запускаются. */
@RunWith(AndroidJUnit4::class)
class GradleOnDeviceBuildTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = inst.targetContext
    private val outDir = File(ctx.getExternalFilesDir(null), "build-out").also { it.mkdirs() }

    private fun copyAsset(path: String, dest: File) {
        val list = ctx.assets.list(path) ?: emptyArray()
        if (list.isEmpty()) { dest.parentFile?.mkdirs(); ctx.assets.open(path).use { i -> dest.outputStream().use { i.copyTo(it) } }; return }
        dest.mkdirs(); for (n in list) copyAsset("$path/$n", File(dest, n))
    }

    private fun build(sample: String): GradleApkBuilder.Result {
        val assets = BuildCoordinator.prepare(ctx)
        val src = File(ctx.cacheDir, "gradle-sample-$sample").apply { deleteRecursively() }
        copyAsset("gradle-samples/$sample", src)
        val log = StringBuilder()
        val t0 = System.nanoTime()
        try {
            val opts = GradleApkBuilder.Options(key = assets.userKey, cacheDir = File(ctx.filesDir, "gradle-cache"), kotlinStdlib = assets.kotlinStdlib)
            val r = GradleApkBuilder.build(src, File(ctx.cacheDir, "gradle-work-$sample"), assets.toolchain, opts, File(outDir, "gradle-$sample.apk")) { log.append(it).append('\n') }
            File(outDir, "gradle-$sample-log.txt").writeText("ms=${(System.nanoTime() - t0) / 1_000_000}\n$log")
            return r
        } catch (e: Throwable) {
            File(outDir, "gradle-$sample-error.txt").writeText(log.toString() + "\n" + android.util.Log.getStackTraceString(e))
            throw AssertionError("Gradle-проект $sample не собрался на устройстве: ${e.message}\n$log", e)
        }
    }

    private fun installAndCheck(r: GradleApkBuilder.Result, text: String, after: String?) {
        val device = UiDevice.getInstance(inst)
        runCatching { device.executeShellCommand("pm uninstall ${r.applicationId}") }
        val install = DeviceInstall.install(r.apk)
        assertTrue("APK ${r.applicationId} не установился: $install", install.contains("Success"))
        device.executeShellCommand("monkey -p ${r.applicationId} -c android.intent.category.LAUNCHER 1")
        assertNotNull("Окно ${r.applicationId} не появилось", device.wait(Until.findObject(By.textContains(text)), 20_000))
        if (after != null) {
            var ok = false
            for (attempt in 1..4) {
                val b = device.wait(Until.findObject(By.text("+1")), 8_000) ?: device.wait(Until.findObject(By.clazz("android.widget.Button")), 2_000)
                b?.click()
                if (device.wait(Until.findObject(By.textContains(after)), 4_000) != null) { ok = true; break }
            }
            if (!ok) {
                val dump = java.io.ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
                File(outDir, "gradle-ui-dump-${r.applicationId}.xml").writeText(dump)
            }
            assertTrue("Кнопка не сработала", ok)
        }
        runCatching { device.executeShellCommand("pm uninstall ${r.applicationId}") }
    }

    @Test fun helloJavaGroovy() = installAndCheck(build("hello-java"), "Привет из Gradle", null)

    @Test fun helloKotlinKts() = installAndCheck(build("hello-kotlin"), "Kotlin из Gradle: 0", "Kotlin из Gradle: 1")

    @Test fun appcompatMaterialFromMaven() {
        val online = runCatching { java.net.InetAddress.getByName("dl.google.com") }.isSuccess
        assumeTrue("нет сети для Google Maven", online)
        installAndCheck(build("appcompat-kts"), "AppCompat: 0", "AppCompat: 1")
    }
}
