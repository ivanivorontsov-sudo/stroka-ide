package org.ivanivorontsov.stroka.build

/**
 * Читаемый предпросмотр исходного кода программы на другом языке программирования.
 * Не изменяет исходный файл в редакторе: возвращает текст только для показа в консоли.
 *
 * Поддерживаются: Понятный, JavaScript, Python, Java, Kotlin, C.
 * Входящие файлы на других языках сначала переводятся в «Понятный» через [ToPonyatny],
 * а затем из «Понятного» — в целевой язык.
 */
object CodePreviewTranslator {
    enum class TargetLang(
        val id: String,
        val title: String,
        val shortLabel: String,
        val ext: String
    ) {
        PONYATNY("ponyatny", "Понятный", "Понятный", "pon"),
        JAVASCRIPT("javascript", "JavaScript", "JS", "js"),
        PYTHON("python", "Python", "Python", "py"),
        JAVA("java", "Java", "Java", "java"),
        KOTLIN("kotlin", "Kotlin", "Kotlin", "kt"),
        C("c", "C", "C", "c");

        companion object {
            fun byId(id: String?): TargetLang? = entries.firstOrNull { it.id == id }
        }
    }

    fun detectSourceLang(fileName: String): TargetLang? {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pon") -> TargetLang.PONYATNY
            lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs") -> TargetLang.JAVASCRIPT
            lower.endsWith(".py") || lower.endsWith(".pyw") -> TargetLang.PYTHON
            lower.endsWith(".java") -> TargetLang.JAVA
            lower.endsWith(".kt") || lower.endsWith(".kts") -> TargetLang.KOTLIN
            lower.endsWith(".c") || lower.endsWith(".h") || lower.endsWith(".cpp") || lower.endsWith(".cc") -> TargetLang.C
            else -> null
        }
    }

    fun preview(source: String, fileName: String, target: TargetLang): String {
        val commentPrefix = if (target == TargetLang.PYTHON || target == TargetLang.PONYATNY) "#" else "//"
        val header = "$commentPrefix Предпросмотр на ${target.title} (исходный файл «$fileName» не изменён)\n\n"
        val trimmed = source.trim()
        if (trimmed.isEmpty()) {
            return header + "$commentPrefix Файл пуст.\n"
        }

        val srcLang = detectSourceLang(fileName)
        if (srcLang == target) {
            return header + trimmed + "\n"
        }

        val ponyatny = toPonyatnyCore(source, fileName, srcLang)
        if (target == TargetLang.PONYATNY) {
            return header + ponyatny.trim() + "\n"
        }

        val translated = when (target) {
            TargetLang.JAVASCRIPT -> fromPonyatnyToJs(ponyatny)
            TargetLang.PYTHON -> fromPonyatnyToPython(ponyatny)
            TargetLang.KOTLIN -> fromPonyatnyToKotlin(ponyatny)
            TargetLang.JAVA -> fromPonyatnyToJava(ponyatny)
            TargetLang.C -> fromPonyatnyToC(ponyatny)
            TargetLang.PONYATNY -> ponyatny
        }
        return header + translated.trim() + "\n"
    }

    private fun toPonyatnyCore(source: String, fileName: String, srcLang: TargetLang?): String {
        if (srcLang == TargetLang.PONYATNY) return source
        val converted = ToPonyatny.convert(fileName, source.toByteArray(Charsets.UTF_8))
        return converted
            .lines()
            .dropWhile { it.startsWith("# Разобрано Строкой") || it.startsWith("# Исходный текст переписан") || it.isBlank() }
            .joinToString("\n")
    }

    private enum class BlockKind { FUNC, CLASS, IF, LOOP }

    private data class BlockFrame(val kind: BlockKind, val name: String = "", var hadBody: Boolean = false)

    // ─── JavaScript ──────────────────────────────────────────────────────────

    private fun fromPonyatnyToJs(pon: String): String {
        val out = StringBuilder()
        val stack = ArrayDeque<BlockFrame>()
        for (raw in pon.lines()) {
            val s = raw.trim()
            if (s.isEmpty()) { out.append('\n'); continue }
            if (s.startsWith("#")) {
                out.append(ind(stack.size)).append("// ").append(s.removePrefix("#").trim()).append('\n')
                continue
            }
            if (isEnd(s)) {
                if (stack.isNotEmpty()) stack.removeLast()
                out.append(ind(stack.size)).append("}\n")
                continue
            }
            val elseIf = matchElseIf(s)
            if (elseIf != null) {
                val lvl = (stack.size - 1).coerceAtLeast(0)
                out.append(ind(lvl)).append("} else if (").append(expr(elseIf, TargetLang.JAVASCRIPT)).append(") {\n")
                continue
            }
            if (isElse(s)) {
                val lvl = (stack.size - 1).coerceAtLeast(0)
                out.append(ind(lvl)).append("} else {\n")
                continue
            }
            val fn = matchFunc(s)
            if (fn != null) {
                out.append(ind(stack.size)).append("function ").append(fn.name).append("(").append(fn.params.joinToString(", ")).append(") {\n")
                stack.addLast(BlockFrame(BlockKind.FUNC, fn.name))
                continue
            }
            val cls = matchClass(s)
            if (cls != null) {
                out.append(ind(stack.size)).append("class ").append(cls).append(" {\n")
                stack.addLast(BlockFrame(BlockKind.CLASS, cls))
                continue
            }
            val ifCond = matchIf(s)
            if (ifCond != null) {
                out.append(ind(stack.size)).append("if (").append(expr(ifCond, TargetLang.JAVASCRIPT)).append(") {\n")
                stack.addLast(BlockFrame(BlockKind.IF))
                continue
            }
            val whileCond = matchWhile(s)
            if (whileCond != null) {
                out.append(ind(stack.size)).append("while (").append(expr(whileCond, TargetLang.JAVASCRIPT)).append(") {\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forRange = matchForRange(s)
            if (forRange != null) {
                val step = forRange.step?.let { " += ${expr(it, TargetLang.JAVASCRIPT)}" } ?: "++"
                out.append(ind(stack.size))
                    .append("for (let ${forRange.variable} = ${expr(forRange.from, TargetLang.JAVASCRIPT)}; ${forRange.variable} <= ${expr(forRange.to, TargetLang.JAVASCRIPT)}; ${forRange.variable}$step) {\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forIn = matchForIn(s)
            if (forIn != null) {
                out.append(ind(stack.size))
                    .append("for (const ${forIn.variable} of ${expr(forIn.iterable, TargetLang.JAVASCRIPT)}) {\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val rep = matchRepeat(s)
            if (rep != null) {
                out.append(ind(stack.size))
                    .append("for (let _i = 0; _i < ${expr(rep, TargetLang.JAVASCRIPT)}; _i++) {\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            out.append(ind(stack.size)).append(stmt(s, TargetLang.JAVASCRIPT)).append('\n')
        }
        while (stack.isNotEmpty()) {
            stack.removeLast()
            out.append(ind(stack.size)).append("}\n")
        }
        return out.toString()
    }

    // ─── Python ──────────────────────────────────────────────────────────────

    private fun fromPonyatnyToPython(pon: String): String {
        val out = StringBuilder()
        val stack = ArrayDeque<BlockFrame>()
        for (raw in pon.lines()) {
            val s = raw.trim()
            if (s.isEmpty()) { out.append('\n'); continue }
            if (s.startsWith("#")) {
                out.append(ind(stack.size)).append(s).append('\n')
                continue
            }
            if (isEnd(s)) {
                if (stack.isNotEmpty()) {
                    val top = stack.removeLast()
                    if (!top.hadBody) out.append(ind(stack.size + 1)).append("pass\n")
                }
                continue
            }
            val elseIf = matchElseIf(s)
            if (elseIf != null) {
                if (stack.isNotEmpty() && !stack.last().hadBody) {
                    out.append(ind(stack.size)).append("pass\n")
                }
                val lvl = (stack.size - 1).coerceAtLeast(0)
                if (stack.isNotEmpty()) stack.last().hadBody = false
                out.append(ind(lvl)).append("elif ").append(expr(elseIf, TargetLang.PYTHON)).append(":\n")
                continue
            }
            if (isElse(s)) {
                if (stack.isNotEmpty() && !stack.last().hadBody) {
                    out.append(ind(stack.size)).append("pass\n")
                }
                val lvl = (stack.size - 1).coerceAtLeast(0)
                if (stack.isNotEmpty()) stack.last().hadBody = false
                out.append(ind(lvl)).append("else:\n")
                continue
            }
            if (stack.isNotEmpty()) stack.last().hadBody = true
            val fn = matchFunc(s)
            if (fn != null) {
                out.append(ind(stack.size)).append("def ").append(fn.name).append("(").append(fn.params.joinToString(", ")).append("):\n")
                stack.addLast(BlockFrame(BlockKind.FUNC, fn.name))
                continue
            }
            val cls = matchClass(s)
            if (cls != null) {
                out.append(ind(stack.size)).append("class ").append(cls).append(":\n")
                stack.addLast(BlockFrame(BlockKind.CLASS, cls))
                continue
            }
            val ifCond = matchIf(s)
            if (ifCond != null) {
                out.append(ind(stack.size)).append("if ").append(expr(ifCond, TargetLang.PYTHON)).append(":\n")
                stack.addLast(BlockFrame(BlockKind.IF))
                continue
            }
            val whileCond = matchWhile(s)
            if (whileCond != null) {
                out.append(ind(stack.size)).append("while ").append(expr(whileCond, TargetLang.PYTHON)).append(":\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forRange = matchForRange(s)
            if (forRange != null) {
                val fromE = expr(forRange.from, TargetLang.PYTHON)
                val toE = expr(forRange.to, TargetLang.PYTHON)
                val stepPart = forRange.step?.let { ", ${expr(it, TargetLang.PYTHON)}" } ?: ""
                out.append(ind(stack.size)).append("for ${forRange.variable} in range($fromE, $toE + 1$stepPart):\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forIn = matchForIn(s)
            if (forIn != null) {
                out.append(ind(stack.size)).append("for ${forIn.variable} in ${expr(forIn.iterable, TargetLang.PYTHON)}:\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val rep = matchRepeat(s)
            if (rep != null) {
                out.append(ind(stack.size)).append("for _ in range(${expr(rep, TargetLang.PYTHON)}):\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            out.append(ind(stack.size)).append(stmt(s, TargetLang.PYTHON)).append('\n')
        }
        while (stack.isNotEmpty()) {
            val top = stack.removeLast()
            if (!top.hadBody) out.append(ind(stack.size + 1)).append("pass\n")
        }
        return out.toString()
    }

    // ─── Kotlin / Java / C (top-level functions + main wrapper) ──────────────

    private data class SplitProgram(val defs: List<String>, val mainBody: List<String>, val hasMainFn: Boolean)

    private fun splitTopLevel(pon: String): SplitProgram {
        val defs = ArrayList<String>()
        val mainBody = ArrayList<String>()
        var depth = 0
        var inDef = false
        var hasMain = false
        for (raw in pon.lines()) {
            val s = raw.trim()
            if (depth == 0) {
                val fn = matchFunc(s)
                val cls = matchClass(s)
                if (fn != null || cls != null) {
                    inDef = true
                    if (fn != null && fn.name == "main") hasMain = true
                    defs.add(raw)
                    depth = 1
                    continue
                }
                if (s.isEmpty() || s.startsWith("#")) {
                    mainBody.add(raw)
                    continue
                }
                inDef = false
                mainBody.add(raw)
                if (opensBlock(s)) depth = 1
            } else {
                if (inDef) defs.add(raw) else mainBody.add(raw)
                if (isEnd(s)) {
                    depth = (depth - 1).coerceAtLeast(0)
                    if (depth == 0) inDef = false
                } else if (opensBlock(s)) {
                    depth++
                }
            }
        }
        return SplitProgram(defs, mainBody, hasMain)
    }

    private fun fromPonyatnyToKotlin(pon: String): String {
        val split = splitTopLevel(pon)
        val out = StringBuilder()
        if (split.defs.isNotEmpty()) {
            out.append(emitBraceBlock(split.defs, TargetLang.KOTLIN, baseIndent = 0))
            if (split.mainBody.any { it.isNotBlank() }) out.append('\n')
        }
        if (split.mainBody.any { it.isNotBlank() }) {
            if (split.hasMainFn) {
                out.append(emitBraceBlock(split.mainBody, TargetLang.KOTLIN, baseIndent = 0))
            } else {
                out.append("fun main() {\n")
                out.append(emitBraceBlock(split.mainBody, TargetLang.KOTLIN, baseIndent = 1))
                out.append("}\n")
            }
        }
        return out.toString()
    }

    private fun fromPonyatnyToJava(pon: String): String {
        val split = splitTopLevel(pon)
        val out = StringBuilder()
        out.append("public class Main {\n")
        if (split.defs.isNotEmpty()) {
            out.append(emitBraceBlock(split.defs, TargetLang.JAVA, baseIndent = 1))
            if (split.mainBody.any { it.isNotBlank() }) out.append('\n')
        }
        if (!split.hasMainFn) {
            out.append("    public static void main(String[] args) {\n")
            out.append(emitBraceBlock(split.mainBody, TargetLang.JAVA, baseIndent = 2))
            out.append("    }\n")
        }
        out.append("}\n")
        return out.toString()
    }

    private fun fromPonyatnyToC(pon: String): String {
        val split = splitTopLevel(pon)
        val out = StringBuilder()
        out.append("#include <stdio.h>\n")
        out.append("#include <stdbool.h>\n\n")
        if (split.defs.isNotEmpty()) {
            out.append(emitBraceBlock(split.defs, TargetLang.C, baseIndent = 0))
            out.append('\n')
        }
        if (!split.hasMainFn) {
            out.append("int main(void) {\n")
            out.append(emitBraceBlock(split.mainBody, TargetLang.C, baseIndent = 1))
            out.append("    return 0;\n")
            out.append("}\n")
        }
        return out.toString()
    }

    private fun emitBraceBlock(lines: List<String>, target: TargetLang, baseIndent: Int): String {
        val out = StringBuilder()
        val stack = ArrayDeque<BlockFrame>()
        val fnReturns = scanReturningFunctions(lines)
        for (raw in lines) {
            val s = raw.trim()
            val depth = baseIndent + stack.size
            if (s.isEmpty()) { out.append('\n'); continue }
            if (s.startsWith("#")) {
                out.append(ind(depth)).append("// ").append(s.removePrefix("#").trim()).append('\n')
                continue
            }
            if (isEnd(s)) {
                val frame = if (stack.isNotEmpty()) stack.removeLast() else null
                val closeDepth = baseIndent + stack.size
                if (target == TargetLang.C && frame?.kind == BlockKind.CLASS) {
                    out.append(ind(closeDepth)).append("} ").append(frame.name).append(";\n")
                } else {
                    out.append(ind(closeDepth)).append("}\n")
                }
                continue
            }
            val elseIf = matchElseIf(s)
            if (elseIf != null) {
                val lvl = (depth - 1).coerceAtLeast(baseIndent)
                out.append(ind(lvl)).append("} else if (").append(expr(elseIf, target)).append(") {\n")
                continue
            }
            if (isElse(s)) {
                val lvl = (depth - 1).coerceAtLeast(baseIndent)
                out.append(ind(lvl)).append("} else {\n")
                continue
            }
            val fn = matchFunc(s)
            if (fn != null) {
                val returnsVal = fnReturns.contains(fn.name)
                val sig = when (target) {
                    TargetLang.KOTLIN -> {
                        val ps = fn.params.joinToString(", ") { "$it: Any?" }
                        val ret = if (returnsVal) ": Any?" else ""
                        "fun ${fn.name}($ps)$ret {"
                    }
                    TargetLang.JAVA -> {
                        val ps = fn.params.joinToString(", ") { "Object $it" }
                        val ret = if (returnsVal) "Object" else "void"
                        if (fn.name == "main" && fn.params.isEmpty()) "public static void main(String[] args) {"
                        else "static $ret ${fn.name}($ps) {"
                    }
                    TargetLang.C -> {
                        val ps = if (fn.params.isEmpty()) "void" else fn.params.joinToString(", ") { "double $it" }
                        val ret = if (fn.name == "main") "int" else if (returnsVal) "double" else "void"
                        "$ret ${fn.name}($ps) {"
                    }
                    else -> "function ${fn.name}(${fn.params.joinToString(", ")}) {"
                }
                out.append(ind(depth)).append(sig).append('\n')
                stack.addLast(BlockFrame(BlockKind.FUNC, fn.name))
                continue
            }
            val cls = matchClass(s)
            if (cls != null) {
                val hdr = when (target) {
                    TargetLang.JAVA -> "static class $cls {"
                    TargetLang.C -> "typedef struct $cls {"
                    else -> "class $cls {"
                }
                out.append(ind(depth)).append(hdr).append('\n')
                stack.addLast(BlockFrame(BlockKind.CLASS, cls))
                continue
            }
            val ifCond = matchIf(s)
            if (ifCond != null) {
                out.append(ind(depth)).append("if (").append(expr(ifCond, target)).append(") {\n")
                stack.addLast(BlockFrame(BlockKind.IF))
                continue
            }
            val whileCond = matchWhile(s)
            if (whileCond != null) {
                out.append(ind(depth)).append("while (").append(expr(whileCond, target)).append(") {\n")
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forRange = matchForRange(s)
            if (forRange != null) {
                val fromE = expr(forRange.from, target)
                val toE = expr(forRange.to, target)
                val line = when (target) {
                    TargetLang.KOTLIN -> {
                        val stepPart = forRange.step?.let { " step ${expr(it, target)}" } ?: ""
                        "for (${forRange.variable} in $fromE..$toE$stepPart) {"
                    }
                    else -> {
                        val stepPart = forRange.step?.let { " += ${expr(it, target)}" } ?: "++"
                        "for (int ${forRange.variable} = $fromE; ${forRange.variable} <= $toE; ${forRange.variable}$stepPart) {"
                    }
                }
                out.append(ind(depth)).append(line).append('\n')
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val forIn = matchForIn(s)
            if (forIn != null) {
                val iterE = expr(forIn.iterable, target)
                val line = when (target) {
                    TargetLang.KOTLIN -> "for (${forIn.variable} in $iterE) {"
                    TargetLang.JAVA -> "for (var ${forIn.variable} : $iterE) {"
                    TargetLang.C -> "for (int _i = 0; _i < (int)(sizeof($iterE) / sizeof($iterE[0])); _i++) { /* ${forIn.variable} = $iterE[_i] */"
                    else -> "for (const ${forIn.variable} of $iterE) {"
                }
                out.append(ind(depth)).append(line).append('\n')
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            val rep = matchRepeat(s)
            if (rep != null) {
                val countE = expr(rep, target)
                val line = when (target) {
                    TargetLang.KOTLIN -> "repeat($countE) {"
                    else -> "for (int _i = 0; _i < $countE; _i++) {"
                }
                out.append(ind(depth)).append(line).append('\n')
                stack.addLast(BlockFrame(BlockKind.LOOP))
                continue
            }
            out.append(ind(depth)).append(stmt(s, target)).append('\n')
        }
        while (stack.isNotEmpty()) {
            val frame = stack.removeLast()
            val closeDepth = baseIndent + stack.size
            if (target == TargetLang.C && frame.kind == BlockKind.CLASS) {
                out.append(ind(closeDepth)).append("} ").append(frame.name).append(";\n")
            } else {
                out.append(ind(closeDepth)).append("}\n")
            }
        }
        return out.toString()
    }

    private fun scanReturningFunctions(lines: List<String>): Set<String> {
        val result = HashSet<String>()
        var currentFn: String? = null
        var depth = 0
        for (raw in lines) {
            val s = raw.trim()
            val fn = matchFunc(s)
            if (fn != null && depth == 0) {
                currentFn = fn.name
                depth = 1
                continue
            }
            if (currentFn != null) {
                if (Regex("""^(?:верни|возврат|вернуть)\s+.+""").matches(s)) {
                    result.add(currentFn)
                }
                if (isEnd(s)) {
                    depth--
                    if (depth <= 0) { currentFn = null; depth = 0 }
                } else if (opensBlock(s)) {
                    depth++
                }
            }
        }
        return result
    }

    // ─── Statements & expressions ────────────────────────────────────────────

    private fun stmt(s: String, target: TargetLang): String {
        val semi = if (target == TargetLang.PYTHON || target == TargetLang.KOTLIN) "" else ";"

        Regex("""^(?:верни|возврат|вернуть)(?:\s+(.*))?$""").matchEntire(s)?.let { m ->
            val v = m.groupValues[1].trim()
            return if (v.isEmpty()) "return$semi" else "return ${expr(v, target)}$semi"
        }

        if (s == "прерви" || s == "стоп") return "break$semi"
        if (s == "продолжи") return "continue$semi"

        Regex("""^(?:пиши|печать|вывод|сказать)\s*\((.*)\)\s*$""").matchEntire(s)?.let { m ->
            return emitPrint(m.groupValues[1].trim(), target)
        }
        Regex("""^(?:пиши|печать|вывод|сказать)\s+(.+)$""").matchEntire(s)?.let { m ->
            return emitPrint(m.groupValues[1].trim(), target)
        }

        Regex("""^конст\s+([\p{L}_][\p{L}\p{N}_]*)\s*=\s*(.+)$""").matchEntire(s)?.let { m ->
            val name = m.groupValues[1]
            val value = expr(m.groupValues[2].trim(), target)
            return when (target) {
                TargetLang.JAVASCRIPT -> "const $name = $value;"
                TargetLang.PYTHON -> "$name = $value"
                TargetLang.KOTLIN -> "val $name = $value"
                TargetLang.JAVA -> "final var $name = $value;"
                TargetLang.C -> "const ${inferCType(value)} $name = $value;"
                TargetLang.PONYATNY -> s
            }
        }

        Regex("""^(?:пусть|перем)\s+([\p{L}_][\p{L}\p{N}_]*)\s*=\s*(.+)$""").matchEntire(s)?.let { m ->
            val name = m.groupValues[1]
            val value = expr(m.groupValues[2].trim(), target)
            return when (target) {
                TargetLang.JAVASCRIPT -> "let $name = $value;"
                TargetLang.PYTHON -> "$name = $value"
                TargetLang.KOTLIN -> "var $name = $value"
                TargetLang.JAVA -> "var $name = $value;"
                TargetLang.C -> "${inferCType(value)} $name = $value;"
                TargetLang.PONYATNY -> s
            }
        }

        return expr(s, target) + semi
    }

    private fun emitPrint(rawArgs: String, target: TargetLang): String {
        val args = expr(rawArgs, target)
        return when (target) {
            TargetLang.JAVASCRIPT -> "console.log($args);"
            TargetLang.PYTHON -> "print($args)"
            TargetLang.KOTLIN -> "println($args)"
            TargetLang.JAVA -> "System.out.println($args);"
            TargetLang.C -> {
                val t = args.trim()
                when {
                    t.startsWith("\"") && t.endsWith("\"") && t.length >= 2 ->
                        "printf(\"${t.substring(1, t.length - 1)}\\n\");"
                    else -> "printf(\"%g\\n\", (double)($t));"
                }
            }
            TargetLang.PONYATNY -> "пиши($args)"
        }
    }

    private fun inferCType(value: String): String {
        val v = value.trim()
        return when {
            v.startsWith("\"") && v.endsWith("\"") -> "const char*"
            v == "true" || v == "false" -> "bool"
            Regex("""^-?\d+$""").matches(v) -> "int"
            else -> "double"
        }
    }

    private fun expr(raw: String, target: TargetLang): String {
        val sb = StringBuilder()
        val buf = StringBuilder()
        var inStr: Char? = null
        var escaped = false
        for (ch in raw) {
            if (inStr != null) {
                sb.append(ch)
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == inStr) {
                    inStr = null
                }
            } else if (ch == '"' || ch == '\'') {
                if (buf.isNotEmpty()) {
                    sb.append(rewriteCodeChunk(buf.toString(), target))
                    buf.clear()
                }
                inStr = ch
                sb.append(ch)
            } else {
                buf.append(ch)
            }
        }
        if (buf.isNotEmpty()) sb.append(rewriteCodeChunk(buf.toString(), target))
        return sb.toString().trim()
    }

    private fun rewriteCodeChunk(chunk: String, target: TargetLang): String {
        var r = chunk
        val tTrue = if (target == TargetLang.PYTHON) "True" else "true"
        val tFalse = if (target == TargetLang.PYTHON) "False" else "false"
        val tNull = when (target) {
            TargetLang.PYTHON -> "None"
            TargetLang.C -> "NULL"
            else -> "null"
        }
        val tAnd = if (target == TargetLang.PYTHON) " and " else " && "
        val tOr = if (target == TargetLang.PYTHON) " or " else " || "
        val tNot = if (target == TargetLang.PYTHON) "not " else "!"

        r = r.replace(Regex("""(?<![\p{L}\p{N}_])(?:истина|правда)(?![\p{L}\p{N}_])"""), tTrue)
        r = r.replace(Regex("""(?<![\p{L}\p{N}_])ложь(?![\p{L}\p{N}_])"""), tFalse)
        r = r.replace(Regex("""(?<![\p{L}\p{N}_])(?:ничто|пусто)(?![\p{L}\p{N}_])"""), tNull)
        r = r.replace(Regex("""\s+и\s+"""), tAnd)
        r = r.replace(Regex("""\s+или\s+"""), tOr)
        r = r.replace(Regex("""(?<![\p{L}\p{N}_])не\s+"""), tNot)

        val inputCall = when (target) {
            TargetLang.JAVASCRIPT -> "prompt("
            TargetLang.PYTHON -> "input("
            TargetLang.KOTLIN -> "readln("
            TargetLang.JAVA -> "new java.util.Scanner(System.in).nextLine("
            TargetLang.C -> "/* ввод */ ("
            TargetLang.PONYATNY -> "ввод("
        }
        r = r.replace(Regex("""(?<![\p{L}\p{N}_])(?:ввод|прочитай)\s*\("""), inputCall)
        if (target == TargetLang.PYTHON) {
            r = r.replace(Regex("""(?<![\p{L}\p{N}_])длина\s*\("""), "len(")
        } else if (target == TargetLang.C) {
            r = r.replace(Regex("""(?<![\p{L}\p{N}_])длина\s*\("""), "strlen(")
        } else {
            r = r.replace(Regex("""(?<![\p{L}\p{N}_])длина\s*\(([^()]+)\)"""), "$1.length")
        }
        return r
    }

    // ─── Block matchers ──────────────────────────────────────────────────────

    private data class FuncDef(val name: String, val params: List<String>)
    private data class ForRange(val variable: String, val from: String, val to: String, val step: String?)
    private data class ForIn(val variable: String, val iterable: String)

    private fun isEnd(s: String): Boolean = s == "конец" || s == "}"
    private fun isElse(s: String): Boolean = s == "иначе" || s == "иначе:"

    private fun matchFunc(s: String): FuncDef? {
        val m = Regex("""^функция\s+([\p{L}_][\p{L}\p{N}_]*)\s*\(([^)]*)\)\s*:?$""").matchEntire(s) ?: return null
        val params = m.groupValues[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return FuncDef(m.groupValues[1], params)
    }

    private fun matchClass(s: String): String? =
        Regex("""^класс\s+([\p{L}_][\p{L}\p{N}_]*)\s*:?$""").matchEntire(s)?.groupValues?.get(1)

    private fun matchIf(s: String): String? =
        Regex("""^если\s+(.+?)(?:\s+то)?\s*:?$""").matchEntire(s)?.groupValues?.get(1)?.trim()

    private fun matchElseIf(s: String): String? =
        Regex("""^иначе\s*если\s+(.+?)(?:\s+то)?\s*:?$""").matchEntire(s)?.groupValues?.get(1)?.trim()

    private fun matchWhile(s: String): String? =
        Regex("""^пока\s+(.+?)(?:\s+делай)?\s*:?$""").matchEntire(s)?.groupValues?.get(1)?.trim()

    private fun matchForRange(s: String): ForRange? {
        val m = Regex("""^для\s+([\p{L}_][\p{L}\p{N}_]*)\s+от\s+(.+?)\s+до\s+(.+?)(?:\s+шаг\s+(.+?))?(?:\s+делай)?\s*:?$""")
            .matchEntire(s) ?: return null
        return ForRange(m.groupValues[1], m.groupValues[2].trim(), m.groupValues[3].trim(), m.groupValues[4].trim().ifEmpty { null })
    }

    private fun matchForIn(s: String): ForIn? {
        val m = Regex("""^для\s+([\p{L}_][\p{L}\p{N}_]*)\s+в\s+(.+?)(?:\s+делай)?\s*:?$""")
            .matchEntire(s) ?: return null
        return ForIn(m.groupValues[1], m.groupValues[2].trim())
    }

    private fun matchRepeat(s: String): String? =
        Regex("""^повтори\s+(.+?)\s+раз\s*:?$""").matchEntire(s)?.groupValues?.get(1)?.trim()

    private fun opensBlock(s: String): Boolean =
        matchFunc(s) != null || matchClass(s) != null || matchIf(s) != null ||
            matchWhile(s) != null || matchForRange(s) != null || matchForIn(s) != null || matchRepeat(s) != null

    private fun ind(level: Int): String = "    ".repeat(level.coerceAtLeast(0))
}
