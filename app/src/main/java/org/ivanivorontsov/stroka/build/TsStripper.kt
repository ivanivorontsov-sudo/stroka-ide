package org.ivanivorontsov.stroka.build

/**
 * Лёгкое удаление аннотаций типов TypeScript для живого запуска в WebView.
 * Сохраняет строки, шаблонные строки и комментарии; удаляет interface/type,
 * модификаторы доступа, аннотации параметров/переменных/возврата и «as Type».
 */
object TsStripper {
    fun strip(source: String): String {
        val masked = maskStringsAndComments(source)
        var s = masked.code

        // Удалить declare-объявления
        s = s.replace(Regex("""(?m)^\s*declare\s+[^;\n]+;?\s*$"""), "")

        // Удалить interface Foo { ... }
        s = removeBlockDecls(s, "interface")

        // Удалить type Foo = ...;
        s = s.replace(Regex("""(?m)^\s*(?:export\s+)?type\s+[A-Za-z_$][\w$]*(?:<[^>\n]+>)?\s*=\s*[^;\n]+;?\s*$"""), "")

        // Удалить import type ...
        s = s.replace(Regex("""(?m)^\s*import\s+type\s+[^\n]+$"""), "")

        // Удалить export перед объявлениями (для eval в WebView)
        s = s.replace(Regex("""(?m)^\s*export\s+(?:default\s+)?"""), "")

        // Модификаторы видимости и readonly в классах
        s = s.replace(Regex("""\b(?:public|private|protected|readonly|abstract|override)\s+"""), "")

        // Обобщённые параметры функций: function foo<T, U>(...) -> function foo(...)
        s = s.replace(Regex("""(\bfunction\s+[A-Za-z_$][\w$]*)\s*<[^>()\n]+>\s*\("""), "$1(")

        // Возвращаемый тип функции: ): Type {  или  ): Type =>
        s = s.replace(Regex("""\)\s*:\s*[A-Za-z_$][\w$.<>|\s\[\]?&]*(?=\s*(?:\{|=>))"""), ")")

        // Типы параметров внутри (...)
        s = stripParamTypes(s)

        // Типы переменных: const/let/var name: Type = ...
        s = s.replace(Regex("""(\b(?:const|let|var)\s+[A-Za-z_$][\w$]*)\??\s*:\s*[A-Za-z_$][\w$.<>|\[\]?&]*(?:\s*[|&]\s*[A-Za-z_$][\w$.<>|\[\]?&]*)*(?=\s*[=;,\n])"""), "$1")

        // Приведение типов «as Type»
        s = s.replace(Regex("""\s+\bas\s+(?:const\b|[A-Za-z_$][\w$.<>|\[\]?]*)"""), "")

        return unmask(s, masked.tokens)
    }

    private class Masked(val code: String, val tokens: List<String>)

    private fun maskStringsAndComments(src: String): Masked {
        val tokens = ArrayList<String>()
        val out = StringBuilder(src.length)
        var i = 0
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '/' && i + 1 < n && src[i + 1] == '/') {
                val end = src.indexOf('\n', i).let { if (it < 0) n else it }
                tokens.add(src.substring(i, end))
                out.append("__TS_TOK_").append(tokens.size - 1).append("__")
                i = end
            } else if (c == '/' && i + 1 < n && src[i + 1] == '*') {
                val end = src.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                tokens.add(src.substring(i, end))
                out.append("__TS_TOK_").append(tokens.size - 1).append("__")
                i = end
            } else if (c == '"' || c == '\'' || c == '`') {
                val quote = c
                var j = i + 1
                while (j < n) {
                    val ch = src[j]
                    if (ch == '\\') { j += 2; continue }
                    if (ch == quote) { j++; break }
                    j++
                }
                tokens.add(src.substring(i, j.coerceAtMost(n)))
                out.append("__TS_TOK_").append(tokens.size - 1).append("__")
                i = j.coerceAtMost(n)
            } else {
                out.append(c)
                i++
            }
        }
        return Masked(out.toString(), tokens)
    }

    private fun unmask(src: String, tokens: List<String>): String {
        if (tokens.isEmpty()) return src
        return Regex("__TS_TOK_(\\d+)__").replace(src) { m ->
            val idx = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            tokens.getOrElse(idx) { m.value }
        }
    }

    private fun removeBlockDecls(src: String, keyword: String): String {
        val re = Regex("(?m)^\\s*(?:export\\s+)?" + keyword + "\\s+[A-Za-z_$][\\w$]*(?:<[^>\\n]+>)?(?:\\s+extends\\s+[^{\\n]+)?\\s*\\{")
        var cur = src
        while (true) {
            val m = re.find(cur) ?: break
            var depth = 1
            var i = m.range.last + 1
            while (i < cur.length && depth > 0) {
                when (cur[i]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                i++
            }
            cur = cur.substring(0, m.range.first) + cur.substring(i.coerceAtMost(cur.length))
        }
        return cur
    }

    private fun stripParamTypes(src: String): String {
        val fnRe = Regex("""(\bfunction\s*[A-Za-z_$]?[\w$]*\s*\(|\(\s*)([^()\n]+)(\)\s*(?:\{|=>))""")
        return fnRe.replace(src) { m ->
            val prefix = m.groupValues[1]
            val params = m.groupValues[2]
            val suffix = m.groupValues[3]
            if (!params.contains(':')) return@replace m.value
            val cleaned = params.split(',').joinToString(", ") { raw ->
                val p = raw.trim()
                val eq = p.indexOf('=')
                val left = if (eq >= 0) p.substring(0, eq) else p
                val right = if (eq >= 0) p.substring(eq) else ""
                val colon = left.indexOf(':')
                if (colon > 0) {
                    left.substring(0, colon).trimEnd().removeSuffix("?") + (if (right.isNotEmpty()) " " + right.trim() else "")
                } else p
            }
            prefix + cleaned + suffix
        }
    }
}
