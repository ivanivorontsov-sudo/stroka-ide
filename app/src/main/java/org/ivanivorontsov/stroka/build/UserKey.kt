package org.ivanivorontsov.stroka.build

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Ключ подписи пользовательских приложений. Общего ключа в репозитории больше нет (до 1.13 он лежал
 * в assets с известным паролем): каждый телефон создаёт свой ключ при первой сборке, см. DeviceSigningKey.
 */
class UserKey(val key: PrivateKey, val cert: X509Certificate) {
    val sha256: String get() = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }

    /** PKCS#12 с заданным паролем (для экспорта и хранения на устройстве). */
    fun toPkcs12(password: CharArray, alias: String = ALIAS): ByteArray {
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, password)
        ks.setKeyEntry(alias, key, password, arrayOf(cert))
        return ByteArrayOutputStream().also { ks.store(it, password) }.toByteArray()
    }

    companion object {
        const val ALIAS = "stroka-signing"

        fun fromPkcs12(data: ByteArray, password: CharArray, alias: String? = null): UserKey {
            val errors = ArrayList<String>()
            for (type in listOf("PKCS12", "BKS", "JKS")) {
                val ks = try { KeyStore.getInstance(type) } catch (_: Exception) { continue }
                try { ks.load(ByteArrayInputStream(data), password) } catch (e: Exception) { errors.add("$type: ${e.message}"); continue }
                val name = alias?.takeIf { ks.containsAlias(it) } ?: ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
                    ?: throw BuildException("В хранилище нет закрытого ключа.")
                val k = ks.getKey(name, password) as? PrivateKey ?: throw BuildException("Не удалось прочитать закрытый ключ «$name» (неверный пароль ключа?).")
                val c = ks.getCertificate(name) as? X509Certificate ?: throw BuildException("В хранилище нет сертификата «$name».")
                return UserKey(k, c)
            }
            throw BuildException("Не удалось открыть хранилище ключей: неверный пароль или формат. Поддерживаются PKCS#12 (.p12/.pfx); " +
                "JKS на Android не читается — переведите его: keytool -importkeystore -srckeystore my.jks -destkeystore my.p12 -deststoretype PKCS12.\n" +
                errors.joinToString("\n"))
        }

        /** Новый ключ RSA-2048 и самоподписанный сертификат X.509 v3 на 30 лет (как у отладочного ключа Android SDK). */
        fun generate(commonName: String = "Stroka user apps", random: SecureRandom = SecureRandom()): UserKey {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, random)
            val kp = kpg.generateKeyPair()
            val serial = BigInteger(63, random).add(BigInteger.ONE)
            val now = System.currentTimeMillis()
            val name = Der.seq(Der.set(Der.seq(Der.oid("2.5.4.3"), Der.utf8(commonName))), Der.set(Der.seq(Der.oid("2.5.4.11"), Der.utf8("Stroka"))))
            val sigAlg = Der.seq(Der.oid("1.2.840.113549.1.1.11"), Der.nul())
            val tbs = Der.seq(
                Der.explicit(0, Der.int(BigInteger.valueOf(2))),
                Der.int(serial), sigAlg, name,
                Der.seq(Der.time(Date(now - 86_400_000L)), Der.time(Date(now + 30L * 365 * 86_400_000L))),
                name,
                kp.public.encoded
            )
            val s = Signature.getInstance("SHA256withRSA")
            s.initSign(kp.private)
            s.update(tbs)
            val cert = Der.seq(tbs, sigAlg, Der.bits(s.sign()))
            val x = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(cert)) as X509Certificate
            return UserKey(kp.private, x)
        }

        fun randomPassword(): CharArray {
            val r = SecureRandom()
            val abc = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
            return CharArray(32) { abc[r.nextInt(abc.length)] }
        }
    }
}

/** Минимальный кодировщик DER для самоподписанного сертификата. */
internal object Der {
    private fun tlv(tag: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val n = body.size
        when {
            n < 0x80 -> out.write(n)
            n < 0x100 -> { out.write(0x81); out.write(n) }
            n < 0x10000 -> { out.write(0x82); out.write(n shr 8); out.write(n and 0xff) }
            else -> { out.write(0x83); out.write(n shr 16); out.write((n shr 8) and 0xff); out.write(n and 0xff) }
        }
        out.write(body)
        return out.toByteArray()
    }
    fun seq(vararg parts: ByteArray) = tlv(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun set(vararg parts: ByteArray) = tlv(0x31, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun int(v: BigInteger) = tlv(0x02, v.toByteArray())
    fun nul() = byteArrayOf(0x05, 0x00)
    fun utf8(s: String) = tlv(0x0c, s.toByteArray(Charsets.UTF_8))
    fun bits(b: ByteArray) = tlv(0x03, byteArrayOf(0) + b)
    fun explicit(n: Int, inner: ByteArray) = tlv(0xa0 + n, inner)
    fun time(d: Date): ByteArray {
        val utc = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(d).toInt() < 2050
        val f = SimpleDateFormat(if (utc) "yyMMddHHmmss'Z'" else "yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return tlv(if (utc) 0x17 else 0x18, f.format(d).toByteArray(Charsets.US_ASCII))
    }
    fun oid(s: String): ByteArray {
        val p = s.split('.').map { it.toLong() }
        val out = ByteArrayOutputStream()
        out.write((p[0] * 40 + p[1]).toInt())
        for (v in p.drop(2)) {
            val stack = ArrayList<Int>()
            var x = v
            stack.add((x and 0x7f).toInt()); x = x shr 7
            while (x > 0) { stack.add(((x and 0x7f) or 0x80).toInt()); x = x shr 7 }
            stack.reversed().forEach { out.write(it) }
        }
        return tlv(0x06, out.toByteArray())
    }
}
