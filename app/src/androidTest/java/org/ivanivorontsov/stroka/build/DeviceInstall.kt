package org.ivanivorontsov.stroka.build

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Установка APK из теста. UiAutomation.executeShellCommand не понимает кавычки, а пользователь shell
 * не читает файлы приложения в Android/data, поэтому APK передаётся в «pm install -S» через stdin.
 */
object DeviceInstall {
    fun install(apk: File): String {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val fds = ui.executeShellCommandRw("pm install -r -t -S ${apk.length()}")
        val out = fds[0]; val inp = fds[1]
        ParcelFileDescriptor.AutoCloseOutputStream(inp).use { o -> apk.inputStream().use { it.copyTo(o) } }
        return ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
