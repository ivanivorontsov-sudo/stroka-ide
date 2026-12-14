package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class YadroMemoryTest {
    @Test fun rememberAndCacheRunInTheLanguage() {
        val node = listOf("/exec-daemon/node", "/usr/bin/node").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("нужен node", node != null)
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "app/src/main/assets/ponyatny/yadro.js").isFile }
        val yadro = File(root, "app/src/main/assets/ponyatny/yadro.js").absolutePath
        val script = File(root, "app/build/mem-check.cjs")
        script.parentFile.mkdirs()
        script.writeText(
            """
            const Y = require(${org.json.JSONObject.quote(yadro)});
            const lines = [];
            Y.run('запомни("имя", "Мир")\nпиши вспомни("имя")\nв_кэш("n", 7)\nпиши из_кэша("n")\nзабудь("имя")\n', { write: (s) => lines.push(String(s)) });
            const text = lines.join("\n");
            if (!text.includes("Мир") || !text.includes("7")) {
              process.stderr.write(text);
              process.exit(2);
            }
            process.stdout.write(text);
            """.trimIndent()
        )
        val p = ProcessBuilder(node!!.absolutePath, script.absolutePath).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertTrue(p.waitFor(30, TimeUnit.SECONDS))
        assertEquals(out, 0, p.exitValue())
        assertTrue(out, out.contains("Мир") && out.contains("7"))
    }
}
