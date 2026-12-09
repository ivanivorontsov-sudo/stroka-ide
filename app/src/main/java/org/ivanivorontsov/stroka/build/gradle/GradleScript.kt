package org.ivanivorontsov.stroka.build.gradle

/**
 * Лёгкий разбор build.gradle / build.gradle.kts / settings.gradle(.kts) без запуска Gradle.
 *
 * Скрипт Gradle — это программа, поэтому разбор приблизительный: понимаем блоки, присваивания
 * и вызовы, которые встречаются в обычных Android-проектах (шаблоны Android Studio, AndroidIDE,
 * Sketchware-экспорт). Подход «читать DSL без Gradle» тот же, что у Cosmic IDE и CodeAssist;
 * код написан для Строки (MIT).
 */
class GNode(val head: String, val children: List<GNode>?) {
    val isBlock: Boolean get() = children != null

    /** Имя блока: `android`, `defaultConfig`, `getByName("debug")` → `debug`, `create("x")` → `x`. */
    val blockName: String by lazy { blockNameOf(head) }

    fun blocks(name: String): List<GNode> = children.orEmpty().filter { it.isBlock && it.blockName == name }
    fun block(vararg path: String): GNode? {
        var cur: GNode? = this
        for (p in path) cur = cur?.blocks(p)?.firstOrNull() ?: return null
        return cur
    }
    fun statements(): List<String> = children.orEmpty().filter { !it.isBlock }.map { it.head }

    /** Все узлы поддерева (для поиска на любой глубине). */
    fun walk(): Sequence<GNode> = sequence {
        yield(this@GNode)
        children?.forEach { yieldAll(it.walk()) }
    }

    companion object {
        private val namedCall = Regex("""^(?:getByName|named|create|register|maybeCreate)\s*\(\s*["']([^"']+)["']\s*\)$""")
        fun blockNameOf(head: String): String {
            val h = head.trim()
            namedCall.find(h)?.let { return it.groupValues[1] }
            val m = Regex("""^([A-Za-z_][\w.]*)""").find(h) ?: return h
            return m.groupValues[1]
        }
    }
}

object GradleScript {
    fun parse(text: String): GNode {
        val clean = stripComments(text)
        val p = Parser(clean)
        return GNode("<root>", p.parseBlock(topLevel = true))
    }

    /** Убирает // и /* */ комментарии, не трогая строки. */
    fun stripComments(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (s.startsWith("\"\"\"", i) || s.startsWith("'''", i)) {
                val q = s.substring(i, i + 3)
                val end = s.indexOf(q, i + 3).let { if (it < 0) s.length else it + 3 }
                out.append(s, i, end); i = end; continue
            }
            if (c == '"' || c == '\'') {
                var j = i + 1
                while (j < s.length && s[j] != c && s[j] != '\n') { if (s[j] == '\\') j++; j++ }
                val end = minOf(s.length, j + 1)
                out.append(s, i, end); i = end; continue
            }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '/') {
                while (i < s.length && s[i] != '\n') i++
                continue
            }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '*') {
                val end = s.indexOf("*/", i + 2)
                i = if (end < 0) s.length else end + 2
                out.append(' ')
                continue
            }
            out.append(c); i++
        }
        return out.toString()
    }

    private class Parser(val s: String) {
        var i = 0

        fun parseBlock(topLevel: Boolean): List<GNode> {
            val nodes = ArrayList<GNode>()
            val buf = StringBuilder()
            var paren = 0
            fun flush() {
                val t = buf.toString().trim()
                if (t.isNotEmpty()) nodes.add(GNode(t.replace(Regex("\\s+"), " "), null))
                buf.setLength(0)
            }
            while (i < s.length) {
                val c = s[i]
                when {
                    s.startsWith("\"\"\"", i) || s.startsWith("'''", i) -> {
                        val q = s.substring(i, i + 3)
                        val end = s.indexOf(q, i + 3).let { if (it < 0) s.length else it + 3 }
                        buf.append(s, i, end); i = end
                    }
                    c == '"' || c == '\'' -> {
                        var j = i + 1
                        while (j < s.length && s[j] != c && s[j] != '\n') { if (s[j] == '\\') j++; j++ }
                        val end = minOf(s.length, j + 1)
                        buf.append(s, i, end); i = end
                    }
                    c == '(' || c == '[' -> { paren++; buf.append(c); i++ }
                    c == ')' || c == ']' -> { paren = maxOf(0, paren - 1); buf.append(c); i++ }
                    c == '{' && paren == 0 -> {
                        i++
                        val head = buf.toString().trim().replace(Regex("\\s+"), " ")
                        buf.setLength(0)
                        val kids = parseBlock(topLevel = false)
                        nodes.add(GNode(head, kids))
                    }
                    c == '{' -> {
                        // замыкание внутри скобок: копируем как текст до парной скобки
                        var depth = 0
                        val start = i
                        while (i < s.length) {
                            if (s[i] == '{') depth++
                            if (s[i] == '}') { depth--; if (depth == 0) { i++; break } }
                            i++
                        }
                        buf.append(s, start, i)
                    }
                    c == '}' && paren == 0 -> {
                        i++
                        flush()
                        if (!topLevel) return nodes
                    }
                    (c == '\n' || c == ';') && paren == 0 -> {
                        // продолжение цепочки на следующей строке: `.get()` / `?.` / оператор в конце
                        val rest = s.substring(i + 1).trimStart(' ', '\t', '\r', '\n')
                        val last = buf.toString().trimEnd()
                        if (c == '\n' && (rest.startsWith(".") || rest.startsWith("?.") || last.endsWith("+") || last.endsWith(",") || last.endsWith("="))) {
                            buf.append(' ')
                        } else flush()
                        i++
                    }
                    else -> { buf.append(c); i++ }
                }
            }
            flush()
            return nodes
        }
    }
}

/** Версии/библиотеки/плагины из gradle/libs.versions.toml (подмножество TOML, которого хватает каталогам). */
class VersionCatalog(
    val versions: Map<String, String>,
    val libraries: Map<String, String>,     // ключ-аксессор → "group:name:version" (версия может отсутствовать)
    val bundles: Map<String, List<String>>, // ключ → список ключей библиотек
    val plugins: Map<String, Pair<String, String?>>
) {
    fun library(accessor: String): String? = libraries[norm(accessor)]
    fun bundle(accessor: String): List<String>? = bundles[norm(accessor)]?.mapNotNull { libraries[norm(it)] }
    fun plugin(accessor: String): Pair<String, String?>? = plugins[norm(accessor)]
    fun version(accessor: String): String? = versions[norm(accessor)]

    companion object {
        val EMPTY = VersionCatalog(emptyMap(), emptyMap(), emptyMap(), emptyMap())
        fun norm(k: String): String = k.trim().replace('-', '.').replace('_', '.').lowercase()

        fun parse(text: String): VersionCatalog {
            val versions = LinkedHashMap<String, String>()
            val rawLibs = LinkedHashMap<String, String>()
            val rawBundles = LinkedHashMap<String, String>()
            val rawPlugins = LinkedHashMap<String, String>()
            var section = ""
            for ((k, v) in entries(text)) {
                if (k.startsWith("[")) { section = k.trim('[', ']').trim(); continue }
                val key = norm(k.trim().trim('"'))
                when (section) {
                    "versions" -> versions[key] = versionValue(v, versions) ?: continue
                    "libraries" -> rawLibs[key] = v
                    "bundles" -> rawBundles[key] = v
                    "plugins" -> rawPlugins[key] = v
                }
            }
            val libs = LinkedHashMap<String, String>()
            for ((k, v) in rawLibs) {
                val t = v.trim()
                if (t.startsWith("\"") || t.startsWith("'")) { libs[k] = unq(t); continue }
                val m = inline(t)
                val module = m["module"]?.let { unq(it) }
                    ?: run { val g = m["group"]?.let { unq(it) }; val n = m["name"]?.let { unq(it) }; if (g != null && n != null) "$g:$n" else null }
                    ?: continue
                val ver = refOrVersion(m, versions)
                libs[k] = if (ver != null) "$module:$ver" else module
            }
            val bundles = rawBundles.mapValues { (_, v) ->
                Regex("""["']([^"']+)["']""").findAll(v).map { it.groupValues[1] }.toList()
            }
            val plugins = LinkedHashMap<String, Pair<String, String?>>()
            for ((k, v) in rawPlugins) {
                val t = v.trim()
                if (t.startsWith("\"")) { val p = unq(t).split(':'); plugins[k] = p[0] to p.getOrNull(1); continue }
                val m = inline(t)
                val id = m["id"]?.let { unq(it) } ?: continue
                plugins[k] = id to refOrVersion(m, versions)
            }
            return VersionCatalog(versions, libs, bundles, plugins)
        }

        private fun refOrVersion(m: Map<String, String>, versions: Map<String, String>): String? {
            m["version.ref"]?.let { return versions[norm(unq(it))] }
            m["version"]?.let { v -> return versionValue(v, versions) }
            return null
        }

        private fun versionValue(v: String, versions: Map<String, String>): String? {
            val t = v.trim()
            if (t.startsWith("\"") || t.startsWith("'")) return unq(t)
            if (t.startsWith("{")) {
                val m = inline(t)
                m["ref"]?.let { return versions[norm(unq(it))] }
                for (k in listOf("strictly", "require", "prefer")) m[k]?.let { return unq(it) }
            }
            return null
        }

        fun unq(s: String): String = s.trim().removeSurrounding("\"").removeSurrounding("'")

        /** `{ module = "a:b", version.ref = "x" }` → карта (вложенные `version = { strictly = ".." }` раскрываются). */
        fun inline(s: String): Map<String, String> {
            val body = s.trim().removePrefix("{").removeSuffix("}")
            val out = LinkedHashMap<String, String>()
            for (part in splitTop(body, ',')) {
                val eq = part.indexOf('=')
                if (eq < 0) continue
                val k = part.substring(0, eq).trim().trim('"')
                val v = part.substring(eq + 1).trim()
                out[k] = v
            }
            return out
        }

        fun splitTop(s: String, sep: Char): List<String> {
            val out = ArrayList<String>()
            var depth = 0; var q: Char? = null
            val b = StringBuilder()
            for (c in s) {
                if (q != null) { b.append(c); if (c == q) q = null; continue }
                when (c) {
                    '"', '\'' -> { q = c; b.append(c) }
                    '{', '[', '(' -> { depth++; b.append(c) }
                    '}', ']', ')' -> { depth--; b.append(c) }
                    else -> if (c == sep && depth == 0) { out.add(b.toString()); b.setLength(0) } else b.append(c)
                }
            }
            if (b.isNotBlank()) out.add(b.toString())
            return out
        }

        /** Пары ключ=значение; значения с многострочными [..] и {..} склеиваются. Заголовки секций — ключ "[x]". */
        private fun entries(text: String): List<Pair<String, String>> {
            val out = ArrayList<Pair<String, String>>()
            val lines = text.lines().map { l -> stripTomlComment(l) }
            var i = 0
            while (i < lines.size) {
                val l = lines[i].trim(); i++
                if (l.isEmpty()) continue
                if (l.startsWith("[") && !l.contains("=")) { out.add(l to ""); continue }
                val eq = l.indexOf('=')
                if (eq < 0) continue
                val k = l.substring(0, eq)
                val v = StringBuilder(l.substring(eq + 1))
                fun depth(): Int = v.count { it == '[' || it == '{' } - v.count { it == ']' || it == '}' }
                while (depth() > 0 && i < lines.size) { v.append(' ').append(lines[i].trim()); i++ }
                out.add(k to v.toString())
            }
            return out
        }

        private fun stripTomlComment(l: String): String {
            var q: Char? = null
            for ((idx, c) in l.withIndex()) {
                if (q != null) { if (c == q) q = null; continue }
                if (c == '"' || c == '\'') q = c
                if (c == '#') return l.substring(0, idx)
            }
            return l
        }
    }
}
