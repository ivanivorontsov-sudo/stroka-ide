package org.ivanivorontsov.stroka.core

import java.io.File

/** Поиск по текстовым файлам проекта. Бинарные, зависимости и каталоги сборки пропускаются. */
object ProjectSearch {
    data class Hit(val file: File, val line: Int, val preview: String)

    private val skipDirs = setOf(".git", "build", ".gradle", "node_modules", "dist", ".idea", "out")

    fun search(root: File, query: String, limit: Int = 200): List<Hit> {
        val needle = query.trim()
        if (needle.isEmpty() || !root.isDirectory) return emptyList()
        val hits = ArrayList<Hit>()
        walk(root, needle, hits, limit)
        return hits
    }

    private fun walk(dir: File, needle: String, hits: ArrayList<Hit>, limit: Int) {
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (hits.size >= limit) return
            if (f.isDirectory) {
                if (f.name !in skipDirs && !f.name.startsWith(".")) walk(f, needle, hits, limit)
            } else if (f.isFile && f.length() in 1..512_000) {
                val text = try { f.readText(Charsets.UTF_8) } catch (_: Exception) { continue }
                if (text.indexOf('\u0000') >= 0) continue
                var lineNo = 1
                var start = 0
                while (start <= text.length && hits.size < limit) {
                    val nl = text.indexOf('\n', start).let { if (it < 0) text.length else it }
                    val line = text.substring(start, nl).trimEnd('\r')
                    val at = line.indexOf(needle, ignoreCase = true)
                    if (at >= 0) {
                        val from = (at - 24).coerceAtLeast(0)
                        val preview = line.substring(from, (at + needle.length + 40).coerceAtMost(line.length)).replace('\t', ' ')
                        hits += Hit(f, lineNo, preview)
                    }
                    if (nl >= text.length) break
                    start = nl + 1
                    lineNo++
                }
            }
        }
    }
}
