package org.ivanivorontsov.stroka.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ProjectSearchTest {
    @Test fun findsLineAndSkipsGit() {
        val root = Files.createTempDirectory("stroka-search").toFile()
        File(root, "src").mkdirs()
        File(root, "src/main.kt").writeText("fun main() {\n    println(\"HELLO_SEARCH\")\n}\n")
        File(root, ".git").mkdirs()
        File(root, ".git/config").writeText("HELLO_SEARCH\n")
        val hits = ProjectSearch.search(root, "HELLO_SEARCH")
        assertEquals(1, hits.size)
        assertEquals(2, hits[0].line)
        assertTrue(hits[0].file.name == "main.kt")
        root.deleteRecursively()
    }
}
