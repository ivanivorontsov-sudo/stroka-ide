package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PeImageTest {
    @Test fun sealMatchesCheckSumMappedFile() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "app/src/main/assets/templates/stroka-qjs-stub.exe").isFile }
        val stub = File(root, "app/src/main/assets/templates/stroka-qjs-stub.exe").readBytes()
        val off = PeImage.checksumOffset(stub)!!
        assertEquals(PeImage.stored(stub), PeImage.checksum(stub, off))
        val packed = stub + "payload-not-part-of-the-image".toByteArray()
        assertNotEquals(PeImage.stored(packed), PeImage.checksum(packed, off))
        val sealed = PeImage.seal(packed)
        val sealedOff = PeImage.checksumOffset(sealed)!!
        assertEquals(PeImage.stored(sealed), PeImage.checksum(sealed, sealedOff))
        assertTrue(PeImage.seal(sealed).contentEquals(sealed))
    }

    @Test fun jarOverlayKeepsMagicAndValidChecksum() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "app/src/main/assets/templates/jar-launch.exe").isFile }
        val stub = File(root, "app/src/main/assets/templates/jar-launch.exe").readBytes()
        val out = File(root, "app/build/pe-jar-pack.exe")
        StrokaExe.packJar(stub, linkedMapOf("app.jar" to byteArrayOf(1, 2, 3, 4), "meta.txt" to "mode=console\n".toByteArray()), out)
        val buf = out.readBytes()
        assertEquals("STRJAR01", String(buf, buf.size - 16, 8, Charsets.US_ASCII))
        val off = PeImage.checksumOffset(buf)!!
        assertEquals(PeImage.stored(buf), PeImage.checksum(buf, off))
        assertTrue(String(buf, Charsets.ISO_8859_1).contains("app.jar"))
    }
}
