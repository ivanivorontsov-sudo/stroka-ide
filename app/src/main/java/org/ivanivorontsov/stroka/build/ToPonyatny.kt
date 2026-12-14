package org.ivanivorontsov.stroka.build

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Перевод чужой программы в читаемый «Понятный».
 * Исходники (Python, JavaScript, Java, Kotlin, C) переписываются по конструкциям.
 * APK, JAR и машинный код разбираются по именам классов, методам и строкам:
 * байткод целиком в «Понятный» не восстанавливается, и файл об этом говорит прямо.
 */
object ToPonyatny {
    fun convert(name: String, bytes: ByteArray): String {
        val lower = name.lowercase()
        val body = when {
            lower.endsWith(".pon") -> bytes.toString(Charsets.UTF_8)
            lower.endsWith(".py") || lower.endsWith(".pyw") -> python(bytes.toString(Charsets.UTF_8))
            lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs") -> script(bytes.toString(Charsets.UTF_8))
            lower.endsWith(".java") || lower.endsWith(".kt") || lower.endsWith(".kts") -> jvm(bytes.toString(Charsets.UTF_8))
            lower.endsWith(".c") || lower.endsWith(".h") || lower.endsWith(".cpp") || lower.endsWith(".cc") || lower.endsWith(".go") ->
                cLike(bytes.toString(Charsets.UTF_8))
            lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar") || lower.endsWith(".aar") -> archive(name, bytes)
            lower.endsWith(".dex") -> dex(bytes)
            lower.endsWith(".class") -> classes(listOf(bytes))
            lower.endsWith(".exe") || lower.endsWith(".dll") || lower.endsWith(".so") -> binary(name, bytes)
            lower.endsWith(".html") || lower.endsWith(".htm") -> html(bytes.toString(Charsets.UTF_8))
            else -> if (looksText(bytes)) script(bytes.toString(Charsets.UTF_8)) else binary(name, bytes)
        }
        return "# Разобрано Строкой из «$name».\n" +
            "# Исходный текст переписан конструкциями «Понятного». Байткод и машинный код дают имена, методы и строки, а не исходник один в один.\n\n" +
            body.trim() + "\n"
    }

    fun python(text: String): String = indentLang(text, py = true)
    fun script(text: String): String = braceLang(text, js = true)
    fun jvm(text: String): String = braceLang(text, js = false)

    private fun cLike(text: String): String = braceLang(
        text.replace(Regex("""#\s*include\s*[<"][^>"]+[>"]"""), "")
            .replace(Regex("""\bprintf\s*\(\s*"([^"]*)"[^)]*\)\s*;"""), "пиши \"$1\"")
            .replace(Regex("""\bint\s+main\s*\([^)]*\)"""), "функция main()"),
        js = false
    )

    private fun html(text: String): String {
        val title = Regex("""<title>(.*?)</title>""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1).orEmpty()
        val textBits = Regex(""">([^<]{2,80})<""").findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotBlank() && !it.startsWith("{") }.take(12)
        return buildString {
            append("функция страница()\n")
            if (title.isNotBlank()) append("    пиши ").append(quote(title)).append('\n')
            textBits.forEach { append("    пиши ").append(quote(it)).append('\n') }
            append("конец\n")
        }
    }

    private fun archive(name: String, bytes: ByteArray): String = buildString {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && e.size < 8_000_000) entries[e.name] = z.readBytes()
            }
        }
        if (entries.isEmpty()) {
            append(binary(name, bytes))
            return@buildString
        }
        append("# файлы внутри: ").append(entries.keys.take(30).joinToString(", ")).append('\n')
        val manifest = entries["AndroidManifest.xml"]
        if (manifest != null) {
            val strings = axmlStrings(manifest).filter { it.length in 2..80 }
            val pkg = strings.firstOrNull { it.matches(Regex("""[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+""")) }
            if (pkg != null) append("# пакет ").append(pkg).append('\n')
            val activities = strings.filter { it.contains("Activity") || it.startsWith(".") }
            if (activities.isNotEmpty()) append("# экраны: ").append(activities.distinct().take(12).joinToString(", ")).append('\n')
        }
        val dexes = entries.filter { it.key.endsWith(".dex") }.values
        if (dexes.isNotEmpty()) append(dexes.joinToString("\n") { dex(it) })
        val classes = entries.filter { it.key.endsWith(".class") }.values
        if (classes.isNotEmpty()) append(classes(classes.toList()))
        entries.filter { it.key.endsWith(".java") || it.key.endsWith(".kt") || it.key.endsWith(".py") || it.key.endsWith(".js") }
            .entries.take(8).forEach { (n, b) ->
                append("\n# --- ").append(n).append(" ---\n")
                append(convert(n, b).substringAfter("\n\n"))
            }
        if (!dexes.any() && classes.isEmpty() && !entries.keys.any { it.endsWith(".java") || it.endsWith(".kt") || it.endsWith(".py") || it.endsWith(".js") }) {
            append("функция содержимое()\n")
            entries.keys.take(40).forEach { append("    пиши ").append(quote(it)).append('\n') }
            append("конец\n")
        }
    }

    fun dex(bytes: ByteArray): String {
        if (bytes.size < 0x70 || !bytes.copyOfRange(0, 3).contentEquals("dex".toByteArray())) return "# это не DEX\n"
        val stringIds = u32(bytes, 0x38)
        val stringOff = u32(bytes, 0x3c)
        val typeIds = u32(bytes, 0x40)
        val typeOff = u32(bytes, 0x44)
        val methodIds = u32(bytes, 0x58)
        val methodOff = u32(bytes, 0x5c)
        val strings = ArrayList<String>(stringIds.coerceAtMost(20000))
        for (i in 0 until stringIds.coerceAtMost(20000)) {
            val at = u32(bytes, stringOff + i * 4)
            strings += readMutf(bytes, at)
        }
        fun str(i: Int) = strings.getOrElse(i) { "" }
        fun typeName(idx: Int): String {
            if (idx < 0 || typeOff + idx * 4 + 4 > bytes.size) return "?"
            val desc = str(u32(bytes, typeOff + idx * 4))
            return desc.removePrefix("L").removeSuffix(";").replace('/', '.').ifBlank { desc }
        }
        val byClass = LinkedHashMap<String, MutableList<String>>()
        val limit = methodIds.coerceAtMost(4000)
        for (i in 0 until limit) {
            val p = methodOff + i * 8
            if (p + 8 > bytes.size) break
            val cls = typeName(u16(bytes, p))
            val name = str(u32(bytes, p + 4))
            if (name.isBlank() || name == "<clinit>") continue
            byClass.getOrPut(cls) { ArrayList() }.add(if (name == "<init>") "создать" else name)
        }
        return buildString {
            val own = byClass.keys.filter { !it.startsWith("android.") && !it.startsWith("java.") && !it.startsWith("kotlin.") && !it.startsWith("androidx.") }
            val show = (if (own.isNotEmpty()) own else byClass.keys.toList()).take(40)
            for (cls in show) {
                val short = cls.substringAfterLast('.')
                val id = ident(short)
                append("функция ").append(id).append("()\n")
                append("    # ").append(cls).append('\n')
                byClass[cls].orEmpty().distinct().take(24).forEach { append("    # ").append(it).append('\n') }
                val msgs = strings.filter { it.length in 2..60 && !it.startsWith("L") && !it.contains("/") && it.any { c -> c == ' ' || c.isLetter() } }.take(3)
                if (cls == show.first() && msgs.isNotEmpty()) msgs.forEach { append("    пиши ").append(quote(it)).append('\n') }
                append("конец\n\n")
            }
            if (show.isNotEmpty()) {
                append("функция main()\n")
                append("    ").append(ident(show.first().substringAfterLast('.'))).append("()\n")
                append("конец\n")
            }
        }
    }

    private fun classes(files: List<ByteArray>): String = buildString {
        val names = ArrayList<String>()
        val texts = ArrayList<String>()
        for (b in files) {
            if (b.size < 10 || b[0] != 0xCA.toByte()) continue
            val utf = classStrings(b)
            names += utf.firstOrNull { it.contains('/') && !it.startsWith("java/") }.orEmpty()
            texts.addAll(utf.filter { it.length in 2..80 && !it.startsWith("(") && !it.contains("/") && it.any(Char::isLetter) })
        }
        append("функция программа()\n")
        names.filter { it.isNotBlank() }.distinct().take(20).forEach { append("    # класс ").append(it.replace('/', '.')).append('\n') }
        texts.distinct().take(12).forEach { append("    пиши ").append(quote(it)).append('\n') }
        append("конец\n")
    }

    private fun classStrings(b: ByteArray): List<String> {
        val out = ArrayList<String>()
        var i = 8
        if (i + 2 > b.size) return out
        val count = u16(b, i); i += 2
        var n = 1
        while (n < count && i < b.size) {
            val tag = b[i].toInt() and 0xff; i++
            when (tag) {
                1 -> {
                    if (i + 2 > b.size) return out
                    val len = u16(b, i); i += 2
                    if (i + len > b.size) return out
                    out += String(b, i, len, Charsets.UTF_8)
                    i += len
                }
                7, 8, 16, 19, 20 -> i += 2
                15 -> i += 3
                3, 4, 9, 10, 11, 12, 17, 18 -> i += 4
                5, 6 -> i += 8
                else -> return out
            }
            n++
        }
        return out
    }

    private fun binary(name: String, bytes: ByteArray): String {
        if (indexOfAscii(bytes, "STRJAR01") >= 0) {
            val jars = embedded(bytes, "STRJAR01").filterKeys { it.endsWith(".jar") || it.endsWith(".class") || it.endsWith(".kt") || it.endsWith(".java") }
            if (jars.isNotEmpty()) {
                return jars.entries.joinToString("\n") { (n, b) -> "# из $n\n" + convert(n, b).substringAfter("\n\n") }
            }
        }
        val strings = printable(bytes).filter { it.length in 6..80 }.distinct().take(20)
        return buildString {
            append("# «$name» — машинный код, исходника внутри нет. Ниже строки, которые удалось прочитать.\n")
            append("функция строки_программы()\n")
            if (strings.isEmpty()) append("    пиши \"строк не нашлось\"\n")
            else strings.forEach { append("    пиши ").append(quote(it)).append('\n') }
            append("конец\n")
        }
    }

    private fun embedded(buf: ByteArray, magic: String): Map<String, ByteArray> {
        val mag = magic.toByteArray()
        if (buf.size < 16) return emptyMap()
        val off = buf.size - 16
        if (!buf.copyOfRange(off, off + 8).contentEquals(mag)) return emptyMap()
        var p = u32(buf, off + 8)
        if (p < 0 || p + 4 > off) return emptyMap()
        val count = u32(buf, p); p += 4
        val files = LinkedHashMap<String, ByteArray>()
        repeat(count.coerceAtMost(64)) {
            if (p + 2 > off) return files
            val nlen = u16(buf, p); p += 2
            if (p + nlen + 4 > off) return files
            val name = String(buf, p, nlen, Charsets.UTF_8); p += nlen
            val dlen = u32(buf, p); p += 4
            if (p + dlen > off) return files
            files[name] = buf.copyOfRange(p, p + dlen)
            p += dlen
        }
        return files
    }

    private fun indentLang(text: String, py: Boolean): String {
        val out = StringBuilder()
        var depth = 0
        for (raw in text.replace("\t", "    ").lines()) {
            val line = raw.trimEnd()
            if (line.isBlank()) { out.append('\n'); continue }
            val indent = line.takeWhile { it == ' ' }.length / 4
            while (depth > indent) { depth--; out.append("    ".repeat(depth)).append("конец\n") }
            val t = line.trim()
            val mapped = mapLine(t, py)
            if (mapped.opens) depth++
            out.append("    ".repeat(if (mapped.opens) depth - 1 else depth)).append(mapped.text).append('\n')
        }
        while (depth > 0) { depth--; out.append("    ".repeat(depth)).append("конец\n") }
        return out.toString()
    }

    private fun braceLang(text: String, js: Boolean): String {
        val src = text.replace(Regex("""/\*[\s\S]*?\*/"""), "").replace(Regex("""//.*"""), "")
        val out = StringBuilder()
        var depth = 0
        val lines = src.lines()
        for (raw in lines) {
            var t = raw.trim()
            if (t.isEmpty()) continue
            val opens = t.endsWith("{")
            val closes = t == "}" || t.startsWith("}")
            if (closes) {
                val extra = t.trim('{', '}', ' ')
                if (depth > 0) { depth--; out.append("    ".repeat(depth)).append("конец\n") }
                t = extra
                if (t.isEmpty()) continue
            }
            t = t.removeSuffix("{").trim()
            if (t.isEmpty()) { if (opens) depth++; continue }
            val mapped = mapLine(t, py = false, js = js)
            out.append("    ".repeat(depth)).append(mapped.text).append('\n')
            if (opens || mapped.opens) depth++
        }
        while (depth > 0) { depth--; out.append("    ".repeat(depth)).append("конец\n") }
        return out.toString()
    }

    private data class Mapped(val text: String, val opens: Boolean)

    private fun mapLine(t: String, py: Boolean, js: Boolean = false): Mapped {
        val s = t.removeSuffix(":").removeSuffix(";").trim()
        fun open(body: String) = Mapped(body, true)
        val def = Regex("""^(?:def|function|fun)\s+([A-Za-z_\u0400-\u04FF][\w\u0400-\u04FF]*)\s*\(([^)]*)\)""").find(s)
        if (def != null) return open("функция ${def.groupValues[1]}(${stripTypes(def.groupValues[2])})")
        if (s.startsWith("if ") || s.startsWith("if(") || s.startsWith("elif ") || s.startsWith("else if")) {
            val cond = s.removePrefix("else if").removePrefix("elif").removePrefix("if").trim().removeSurrounding("(", ")").removeSuffix(":")
            val word = if (s.startsWith("elif") || s.startsWith("else if")) "иначе если" else "если"
            return open("$word $cond то")
        }
        if (s == "else" || s == "else:") return open("иначе")
        if (s.startsWith("while ") || s.startsWith("while(")) return open("пока " + s.removePrefix("while").trim().removeSurrounding("(", ")"))
        if (s.startsWith("for ") && s.contains(" in ")) {
            val head = s.removePrefix("for ").substringBefore(":")
            return open("для каждого " + head.replace(" in ", " в "))
        }
        var body = s
        body = body.replace(Regex("""^(?:var|let|const|val|int|long|double|float|boolean|String)\s+"""), "пусть ")
        body = body.replace(Regex("""\bSystem\.out\.println\s*\("""), "пиши(")
        body = body.replace(Regex("""\bconsole\.log\s*\("""), "пиши(")
        body = body.replace(Regex("""\bprint\s*\("""), "пиши(")
        body = body.replace(Regex("""\bprintln\s*\("""), "пиши(")
        body = body.replace(Regex("""^return\b"""), "верни")
        if (py && s.startsWith("#")) body = s
        if (!py && s.startsWith("//")) body = "#" + s.removePrefix("//")
        if (js && s.startsWith("function")) return open(body)
        return Mapped(body, false)
    }

    private fun stripTypes(args: String) = args.split(",").map { part ->
        part.trim().substringBefore(":").substringBefore(" ").trim().removePrefix("final")
    }.filter { it.isNotBlank() && it != "String[]" && it != "args" || true }.joinToString(", ").let { raw ->
        raw.split(",").joinToString(", ") { it.trim().substringAfterLast(' ').substringBefore(":") }.trim(',', ' ')
    }.let { cleaned ->
        cleaned.split(",").map { it.trim() }.filter { it.isNotBlank() && !it.contains("[") }.joinToString(", ")
    }

    private fun axmlStrings(buf: ByteArray): List<String> {
        if (buf.size < 16 || ZipArchive.le16(buf, 0) != 3) return emptyList()
        return try {
            val sp = 8
            val cnt = ZipArchive.le32(buf, sp + 8)
            val flags = ZipArchive.le32(buf, sp + 16)
            val sStart = ZipArchive.le32(buf, sp + 20)
            val hs = ZipArchive.le16(buf, sp + 2)
            val u8 = (flags and 0x100) != 0
            val out = ArrayList<String>()
            for (i in 0 until cnt.coerceAtMost(5000)) {
                var p = sp + sStart + ZipArchive.le32(buf, sp + hs + i * 4)
                if (p < 0 || p >= buf.size) break
                if (u8) {
                    p++
                    var bl = buf[p].toInt() and 0xff; p++
                    if ((bl and 0x80) != 0) { bl = ((bl and 0x7f) shl 8) or (buf[p].toInt() and 0xff); p++ }
                    if (p + bl > buf.size) break
                    out += String(buf, p, bl, Charsets.UTF_8)
                } else {
                    val n = ZipArchive.le16(buf, p); p += 2
                    if (p + n * 2 > buf.size) break
                    out += String(buf, p, n * 2, Charsets.UTF_16LE)
                }
            }
            out
        } catch (_: Exception) { emptyList() }
    }

    private fun printable(buf: ByteArray): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (b in buf) {
            val c = b.toInt() and 0xff
            if (c in 32..126 || c == 0xD0 || c == 0xD1) {
                cur.append(c.toChar())
            } else if (cur.length >= 6) {
                out += cur.toString()
                cur.clear()
            } else cur.clear()
        }
        if (cur.length >= 6) out += cur.toString()
        return out
    }

    private fun looksText(b: ByteArray) = b.take(800).none { (it.toInt() and 0xff) == 0 }
    private fun ident(s: String) = s.replace(Regex("""[^\p{L}\p{N}_]"""), "_").trim('_').ifBlank { "программа" }
    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun indexOfAscii(buf: ByteArray, needle: String): Int {
        val n = needle.toByteArray(Charsets.US_ASCII)
        if (buf.size < n.size) return -1
        for (i in 0..buf.size - n.size) {
            var ok = true
            for (j in n.indices) if (buf[i + j] != n[j]) { ok = false; break }
            if (ok) return i
        }
        return -1
    }

    private fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
    private fun u32(b: ByteArray, o: Int) = u16(b, o) or (u16(b, o + 2) shl 16)

    private fun readMutf(b: ByteArray, at: Int): String {
        if (at < 0 || at >= b.size) return ""
        var p = at
        var size = b[p].toInt() and 0xff; p++
        if ((size and 0x80) != 0) {
            size = ((size and 0x7f) shl 8) or (b.getOrElse(p) { 0 }.toInt() and 0xff); p++
        }
        val start = p
        while (p < b.size && b[p] != 0.toByte() && p - start < 400) p++
        return try { String(b, start, p - start, Charsets.UTF_8) } catch (_: Exception) { "" }
    }
}
