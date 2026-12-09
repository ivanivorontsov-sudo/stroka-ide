package org.ivanivorontsov.stroka.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ResourceDetectorTest {
    private fun paths(code: String, file: String) = ResourceDetector.detect(code, file).map { it.display }

    @Test fun ponyatny() {
        val code = """
            окно(400, 300)
            картинка("кот.png", 10, 20)
            г3_текстура_файл('текстуры/камень.jpg')
            пусть звук = "звуки/бум.mp3"
            печать("это не файл.")
        """.trimIndent()
        val r = ResourceDetector.detect(code, "игра.pon")
        assertEquals(listOf("кот.png", "текстуры/камень.jpg", "звуки/бум.mp3"), r.map { it.path })
        assertEquals(listOf(ResKind.IMAGE, ResKind.IMAGE, ResKind.SOUND), r.map { it.kind })
        assertEquals(2, r[0].line)
    }

    @Test fun javascriptHtmlCss() {
        val html = """
            <link rel="icon" href="favicon.ico">
            <img src="img/logo.png" alt=""><img src=./img/hero.webp>
            <style>body { background: url(bg/space.jpg) } @font-face { src: url('fonts/Roboto.woff2') }</style>
            <script>
              const a = new Audio(`sfx/jump.ogg`);
              loader.load("models/car.glb");
              fetch("data/level1.json");
              const remote = "https://example.com/x.png";
              const inline = "data:image/png;base64,AAAA";
            </script>
        """.trimIndent()
        val p = paths(html, "index.html")
        assertEquals(listOf("favicon.ico", "img/logo.png", "sfx/jump.ogg", "models/car.glb", "data/level1.json", "bg/space.jpg", "fonts/Roboto.woff2", "img/hero.webp").sorted(), p.sorted())
        val kinds = ResourceDetector.detect(html, "index.html").associate { it.path to it.kind }
        assertEquals(ResKind.ICON, kinds["favicon.ico"]); assertEquals(ResKind.ICON, kinds["img/logo.png"])
        assertEquals(ResKind.MODEL, kinds["models/car.glb"]); assertEquals(ResKind.FONT, kinds["fonts/Roboto.woff2"])
        assertEquals(ResKind.DATA, kinds["data/level1.json"])
    }

    @Test fun python() {
        val py = """
            import pygame
            hero = pygame.image.load("assets/hero.png")
            pygame.mixer.Sound('assets/coin.wav')
            font = pygame.font.Font("fonts/pixel.ttf", 16)
            with open("save.json") as f: pass
            print("готово.png — просто текст?")
        """.trimIndent()
        val p = paths(py, "game.py")
        assertTrue(p.containsAll(listOf("assets/hero.png", "assets/coin.wav", "fonts/pixel.ttf", "save.json")))
        assertFalse(p.toString(), p.any { it.startsWith("готово") })
    }

    @Test fun javaKotlinAndroid() {
        val java = """
            iv.setImageResource(R.drawable.cat);
            MediaPlayer.create(this, R.raw.ding).start();
            Typeface t = getResources().getFont(R.font.comic);
            icon = android.R.drawable.ic_menu_add;
            setIcon(R.mipmap.ic_launcher);
            InputStream s = getAssets().open("levels/l1.json");
            Bitmap b = BitmapFactory.decodeStream(getAssets().open("img/bg.png"));
        """.trimIndent()
        val r = ResourceDetector.detect(java, "Main.java")
        val d = r.map { it.display }
        assertTrue(d.toString(), d.containsAll(listOf("R.drawable.cat", "R.raw.ding", "R.font.comic", "levels/l1.json", "img/bg.png")))
        assertFalse("android.R не нужен", d.any { it.contains("ic_menu_add") })
        assertFalse("ic_launcher есть всегда", d.any { it.contains("ic_launcher") })
        assertEquals(ResKind.SOUND, r.first { it.display == "R.raw.ding" }.kind)
        val kt = """val p = MediaPlayer.create(this, com.example.app.R.raw.music); img.setImageResource(R.drawable.star)"""
        assertEquals(listOf("R.raw.music", "R.drawable.star"), paths(kt, "MainActivity.kt"))
        val xml = """<ImageView android:src="@drawable/logo" app:srcCompat="@android:drawable/star_on"/>"""
        assertEquals(listOf("R.drawable.logo"), paths(xml, "activity_main.xml"))
    }

    @Test fun cAndCpp() {
        val c = """
            SDL_Surface *s = IMG_Load("img/player.png");
            Mix_Chunk *m = Mix_LoadWAV("snd/hit.wav");
            FILE *f = fopen("models/level.obj", "r");
            printf("%s.png\n", name);
            #include "sprites.h"
        """.trimIndent()
        assertEquals(listOf("img/player.png", "snd/hit.wav", "models/level.obj"), paths(c, "main.c"))
        assertEquals(listOf("tex/wall.bmp"), paths("auto t = LoadTexture(\"tex/wall.bmp\");", "game.cpp"))
    }

    @Test fun normalizeRejectsUnsafeAndRemote() {
        assertEquals("img/a.png", ResourceDetector.normalize("./img/a.png"))
        assertEquals("img/a.png", ResourceDetector.normalize("/img/a.png?v=2"))
        assertEquals("a.png", ResourceDetector.normalize("../../a.png"))
        assertEquals("www/a.png", ResourceDetector.normalize("file:///android_asset/www/a.png"))
        assertEquals(null, ResourceDetector.normalize("https://x.org/a.png"))
        assertEquals(null, ResourceDetector.normalize("img/\${name}.png"))
    }

    @Test fun gradleProjectScan() {
        val root = Files.createTempDirectory("rg").toFile()
        File(root, "settings.gradle").writeText("include ':app'")
        val main = File(root, "app/src/main").apply { mkdirs() }
        File(main, "java/a").mkdirs()
        File(main, "java/a/Main.java").writeText("class Main { void f(){ v.setImageResource(R.drawable.cat); v.setImageResource(R.drawable.dog); assets.open(\"cfg/x.json\"); } }")
        File(main, "res/layout").mkdirs()
        File(main, "res/layout/a.xml").writeText("<ImageView android:src=\"@drawable/bird\"/>")
        File(main, "res/drawable-hdpi").mkdirs(); File(main, "res/drawable-hdpi/cat.png").writeBytes(byteArrayOf(1))
        File(main, "assets/cfg").mkdirs(); File(main, "assets/cfg/x.json").writeText("{}")
        val st = ResourceDetector.scanGradle(root).associate { it.first.display to it.second }
        assertEquals(mapOf("R.drawable.cat" to true, "R.drawable.dog" to false, "cfg/x.json" to true, "R.drawable.bird" to false), st)
    }
}
