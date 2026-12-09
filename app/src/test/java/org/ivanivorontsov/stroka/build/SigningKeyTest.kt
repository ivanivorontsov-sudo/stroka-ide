package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SigningKeyTest {
    @Test fun generatedKeysAreUniqueAndRoundTrip() {
        val a = UserKey.generate("A"); val b = UserKey.generate("B")
        assertNotEquals(a.sha256, b.sha256)
        assertEquals("SHA256withRSA", a.cert.sigAlgName)
        a.cert.verify(a.cert.publicKey)
        assertTrue(a.cert.notAfter.time - System.currentTimeMillis() > 25L * 365 * 86_400_000L)
        val pass = UserKey.randomPassword()
        assertEquals(32, pass.size)
        val p12 = a.toPkcs12(pass)
        val back = UserKey.fromPkcs12(p12, pass)
        assertEquals(a.sha256, back.sha256)
        try { UserKey.fromPkcs12(p12, "wrong".toCharArray()); fail("ожидалась ошибка пароля") } catch (e: BuildException) {
            assertTrue(e.message!!.contains("пароль"))
        }
    }

    @Test fun noSharedKeyInAssets() {
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "app/src/main/assets").isDirectory }
        val keys = java.io.File(root, "app/src/main/assets").walkTopDown().filter { it.extension.lowercase() in setOf("p12", "jks", "keystore", "pfx", "bks") }.toList()
        assertTrue("в assets не должно быть ключей: $keys", keys.isEmpty())
    }
}
