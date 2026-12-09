package org.ivanivorontsov.stroka

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ivanivorontsov.stroka.ui.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Регресс 1.13.0: MainActivity падала при запуске (NPE в инициализаторе поля до attach()). */
@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {
    private fun launchAndCheck() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val a = inst.startActivitySync(i)
        inst.waitForIdleSync()
        Thread.sleep(3000)
        assertFalse("MainActivity закрылась сразу после запуска", a.isFinishing || a.isDestroyed)
        inst.runOnMainSync { a.finish() }
        inst.waitForIdleSync()
    }

    @Test fun launches() = launchAndCheck()

    @Test fun launchesAfterUpdateFromSharedKeyVersion() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val legacy = File(ctx.filesDir, "toolchain/user-apps.p12")
        legacy.parentFile?.mkdirs(); legacy.writeBytes(byteArrayOf(1, 2, 3))
        ctx.getSharedPreferences("stroka_signing", 0).edit().clear().commit()
        launchAndCheck()
    }
}
