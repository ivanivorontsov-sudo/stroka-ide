package org.ivanivorontsov.stroka.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ProgramStoreTest {
    @Test fun memoryStaysAndCacheExpires() {
        val dir = Files.createTempDirectory("stroka-store").toFile()
        val store = ProgramStore(dir)
        store.memoryPut("имя", "\"Мир\"")
        assertEquals("\"Мир\"", store.memoryGet("имя"))
        assertTrue(store.memoryKeys().contains("имя"))
        store.memoryRemove("имя")
        assertEquals("", store.memoryGet("имя"))
        store.cachePut("n", "7", 0.0)
        assertEquals("7", store.cacheGet("n"))
        store.cachePut("old", "1", 0.001)
        Thread.sleep(30)
        assertEquals("", store.cacheGet("old"))
        store.cacheClear()
        assertEquals("", store.cacheGet("n"))
        dir.deleteRecursively()
    }
}
