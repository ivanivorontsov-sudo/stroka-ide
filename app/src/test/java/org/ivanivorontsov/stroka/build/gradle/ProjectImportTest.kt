package org.ivanivorontsov.stroka.build.gradle

import org.ivanivorontsov.stroka.build.BuildException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProjectImportTest {
    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> for ((n, t) in files) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        return bo.toByteArray()
    }

    @Test fun nestedRootAndSkippedBuildDirs() {
        val dir = Files.createTempDirectory("pi").toFile()
        val root = ProjectImport.unzip(ByteArrayInputStream(zip(
            "MyApp-main/settings.gradle.kts" to "include(\":app\")",
            "MyApp-main/app/build.gradle.kts" to "plugins { id(\"com.android.application\") }",
            "MyApp-main/app/build/outputs/x.apk" to "junk",
            "MyApp-main/.gradle/cache" to "junk"
        )), dir)
        assertEquals("MyApp-main", root.name)
        assertTrue(File(root, "app/build.gradle.kts").isFile)
        assertFalse(File(root, "app/build").exists())
        assertFalse(File(root, ".gradle").exists())
    }

    @Test fun zipSlipIsRejected() {
        val dir = Files.createTempDirectory("pi").toFile()
        try {
            ProjectImport.unzip(ByteArrayInputStream(zip("settings.gradle" to "", "../evil.txt" to "x")), File(dir, "out"))
            fail("должно отказать")
        } catch (e: BuildException) { assertTrue(e.message!!.contains("небезопасный")) }
        assertFalse(File(dir, "evil.txt").exists())
    }

    @Test fun notAGradleProject() {
        val dir = Files.createTempDirectory("pi").toFile()
        try { ProjectImport.unzip(ByteArrayInputStream(zip("readme.md" to "hi")), dir); fail() }
        catch (e: BuildException) { assertTrue(e.message!!.contains("не найден")) }
    }
}
