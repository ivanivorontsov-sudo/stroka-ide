package org.ivanivorontsov.stroka.build

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Личный ключ подписи пользовательских APK этого телефона.
 * Ключ создаётся при первой сборке и лежит в приватной папке приложения (files/keys/user-apps.p12);
 * случайный пароль к нему зашифрован ключом AES из Android Keystore и хранится в SharedPreferences.
 */
object DeviceSigningKey {
    private const val PREFS = "stroka_signing"
    private const val KS_ALIAS = "stroka-signing-password"
    private const val LEGACY_FLAG = "legacy_notice_needed"

    private fun file(ctx: Context) = File(ctx.filesDir, "keys/user-apps.p12")

    @Synchronized
    fun getOrCreate(ctx: Context): UserKey {
        val f = file(ctx)
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val enc = sp.getString("password", null)
        if (f.isFile && enc != null) {
            return UserKey.fromPkcs12(f.readBytes(), decrypt(enc), UserKey.ALIAS)
        }
        val key = UserKey.generate("Stroka user apps (${android.os.Build.MODEL})")
        save(ctx, key)
        return key
    }

    fun exists(ctx: Context): Boolean = file(ctx).isFile

    @Synchronized
    fun save(ctx: Context, key: UserKey) {
        val pass = UserKey.randomPassword()
        val f = file(ctx)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".new")
        tmp.writeBytes(key.toPkcs12(pass))
        if (f.exists()) f.copyTo(File(f.parentFile, f.name + ".backup"), overwrite = true)
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("password", encrypt(pass)).apply()
    }

    fun export(ctx: Context, password: CharArray): ByteArray = getOrCreate(ctx).toPkcs12(password)

    fun import(ctx: Context, data: ByteArray, password: CharArray): UserKey {
        val k = UserKey.fromPkcs12(data, password)
        save(ctx, k)
        return k
    }

    /**
     * До 1.13 Строка подписывала приложения общим ключом из assets (files/toolchain/user-apps.p12).
     * Если такой файл есть — удаляем его и один раз показываем предупреждение.
     */
    fun migrateLegacy(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val legacy = File(ctx.filesDir, "toolchain/user-apps.p12")
        if (legacy.exists()) {
            legacy.delete()
            File(ctx.filesDir, "toolchain/user-apps.p12.backup").delete()
            sp.edit().putBoolean(LEGACY_FLAG, true).apply()
        }
        return sp.getBoolean(LEGACY_FLAG, false)
    }

    fun legacyNoticeShown(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(LEGACY_FLAG, false).apply()
    }

    private fun aes(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KS_ALIAS, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return kg.generateKey()
    }

    private fun encrypt(p: CharArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, aes())
        val ct = c.doFinal(String(p).toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decrypt(s: String): CharArray {
        val (iv, ct) = s.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, aes(), GCMParameterSpec(128, iv))
        return String(c.doFinal(ct), Charsets.UTF_8).toCharArray()
    }
}
