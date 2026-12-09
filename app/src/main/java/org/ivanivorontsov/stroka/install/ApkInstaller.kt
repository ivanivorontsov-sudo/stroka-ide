package org.ivanivorontsov.stroka.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.io.File

/** Установка собранного APK через PackageInstaller (сессия), как делают F-Droid и AndroidIDE. */
object ApkInstaller {
    const val ACTION = "org.ivanivorontsov.stroka.INSTALL_STATUS"

    /** Если разрешения «Установка неизвестных приложений» нет — открывает настройки и возвращает false. */
    fun ensureAllowed(ctx: Context): Boolean {
        if (ctx.packageManager.canRequestPackageInstalls()) return true
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {}
        Toast.makeText(ctx, "Разрешите Строке устанавливать приложения и нажмите «Установить» ещё раз", Toast.LENGTH_LONG).show()
        return false
    }

    fun install(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setSize(apk.length())
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val intent = Intent(ctx, InstallReceiver::class.java).setAction(ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val p = PendingIntent.getBroadcast(ctx, id, intent, flags)
            s.commit(p.intentSender)
        }
    }

    fun message(status: Int, raw: String?): String = when (status) {
        PackageInstaller.STATUS_SUCCESS -> "Приложение установлено"
        PackageInstaller.STATUS_FAILURE_ABORTED -> "Установка отменена"
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Установка заблокирована системой или Play Защитой"
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "Конфликт: уже установлено приложение с тем же ID, но другой подписью. Удалите старое приложение или подпишите тем же ключом."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK несовместим с этим устройством (minSdk или архитектура)"
        PackageInstaller.STATUS_FAILURE_INVALID -> "APK повреждён или неверно подписан"
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Недостаточно места для установки"
        else -> "Установка не удалась" + (raw?.let { ": $it" } ?: "")
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { ctx.startActivity(confirm) } catch (_: Exception) {}
            return
        }
        val msg = ApkInstaller.message(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }
}
