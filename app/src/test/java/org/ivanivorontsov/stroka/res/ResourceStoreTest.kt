package org.ivanivorontsov.stroka.res

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ResourceStoreTest {
    @Test fun attachReplaceRemoveAndBundle() {
        val tmp = Files.createTempDirectory("rs").toFile()
        val proj = File(tmp, "proj").apply { mkdirs() }
        File(proj, "img").mkdirs(); File(proj, "img/local.png").writeBytes(byteArrayOf(9))
        val store = ResourceStore.forKey(File(tmp, "store"), "file:/x/main.pon")
        val code = "картинка(\"img/local.png\",0,0)\nкартинка(\"img/кот.png\",0,0)\nзвук = \"бум.mp3\""
        val refs = ResourceDetector.detect(code, "main.pon")
        var st = ResourceResolver.status(refs, store, proj)
        assertEquals(listOf(true, false, false), st.map { it.found })
        assertEquals("есть в папке проекта", st[0].source)

        store.put("img/кот.png", byteArrayOf(1, 2, 3), "cat.png")
        store.put("img/кот.png", byteArrayOf(4, 5), "cat2.png")
        store.put("@drawable/logo", byteArrayOf(7), "logo.webp", manual = true)
        assertEquals(1, File(store.dir, ".").listFiles()!!.count { it.name.endsWith(".png") })
        st = ResourceResolver.status(refs, store, proj)
        assertEquals(listOf(true, true, false, true), st.map { it.found })
        assertEquals("R.drawable.logo", st.last().ref.display)
        val b = ResourceResolver.bundle(st)
        assertArrayEquals(byteArrayOf(4, 5), b.files["img/кот.png"])
        assertArrayEquals(byteArrayOf(9), b.files["img/local.png"])
        assertArrayEquals(byteArrayOf(7), b.androidRes["drawable/logo.webp"])
        assertEquals(setOf("res/drawable/logo.webp", "assets/img/кот.png", "assets/img/local.png"), b.forGradle().keys)

        store.remove("img/кот.png")
        st = ResourceResolver.status(refs, store, proj)
        assertFalse(st[1].found)
        assertTrue(File(proj, "img/local.png").isFile)
    }

    @Test fun androidResourceRules() {
        val tmp = Files.createTempDirectory("rs").toFile()
        val store = ResourceStore(File(tmp, "s"))
        store.put("@drawable/icon_svg", byteArrayOf(1), "a.svg")
        store.put("@raw/ding", byteArrayOf(2), "ding.mp3")
        val refs = ResourceDetector.detect("R.drawable.icon_svg; R.raw.ding", "A.java")
        val b = ResourceResolver.bundle(ResourceResolver.status(refs, store, null))
        assertEquals(setOf("raw/ding.mp3"), b.androidRes.keys)
        assertTrue(b.warnings.single().contains("SVG"))
    }
}
