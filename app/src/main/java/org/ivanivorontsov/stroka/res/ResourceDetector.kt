package org.ivanivorontsov.stroka.res

import java.io.File

/** Вид ресурса: от него зависит значок в списке, фильтр и куда файл попадёт в Android. */
enum class ResKind(val title: String, val exts: Set<String>) {
    IMAGE("Картинка", setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg")),
    ICON("Значок", setOf("ico", "icns")),
    MODEL("3D-модель", setOf("obj", "mtl", "gltf", "glb", "bin", "fbx", "stl", "dae", "3ds", "ply")),
    SOUND("Звук", setOf("mp3", "wav", "ogg", "oga", "m4a", "aac", "flac", "mid", "midi", "opus")),
    FONT("Шрифт", setOf("ttf", "otf", "woff", "woff2")),
    VIDEO("Видео", setOf("mp4", "webm", "3gp", "mkv")),
    DATA("Данные", setOf("json", "csv", "txt", "xml", "atlas", "tmx"));

    companion object {
        val mediaExts: Set<String> = values().filter { it != DATA }.flatMap { it.exts }.toSet()

        fun ofPath(path: String): ResKind? {
            val name = path.substringAfterLast('/').lowercase()
            val ext = name.substringAfterLast('.', "")
            if (ext.isEmpty()) return null
            if (ext in IMAGE.exts && (name.startsWith("icon") || name.startsWith("ic_") || name.startsWith("favicon") || name.contains("logo"))) return ICON
            return values().firstOrNull { ext in it.exts }
        }

        /** Тип ресурса Android → вид. */
        fun ofAndroidType(type: String): ResKind = when (type) {
            "raw" -> SOUND
            "font" -> FONT
            "mipmap" -> ICON
            else -> IMAGE
        }
    }
}

/**
 * Обращение к ресурсу в коде.
 * [path] — путь, как он написан (например «img/кот.png»), либо для Android «drawable/cat».
 * [androidType] не null — это R.drawable.x / @drawable/x: файл ляжет в res/<type>/<name>.<ext>.
 */
data class ResRef(val path: String, val kind: ResKind, val line: Int, val androidType: String? = null, val manual: Boolean = false) {
    val androidName: String? get() = if (androidType != null) path.substringAfter('/') else null
    val key: String get() = if (androidType != null) "@$path" else path
    val display: String get() = if (androidType != null) "R.${androidType}.${androidName}" else path
}

/**
 * Находит в коде обращения к картинкам, моделям, звукам, шрифтам и значкам.
 * Работает по тексту (без компиляции) — для «Понятного», JS/HTML/CSS, Python, Java/Kotlin, C/C++ и XML Android.
 */
object ResourceDetector {
    private val extAlt = ResKind.mediaExts.sortedByDescending { it.length }.joinToString("|")
    private val dataAlt = ResKind.DATA.exts.joinToString("|")
    // Строка в кавычках, оканчивающаяся на расширение ресурса: "img/cat.png", 'звук.mp3', `models/car.glb`.
    private val quoted = Regex("""(["'`])([^"'`\r\n<>|*?]{1,240}?\.(?:$extAlt))\1""", RegexOption.IGNORE_CASE)
    // То же для данных — только если похоже на путь к файлу (есть / или вызывается загрузка).
    private val quotedData = Regex("""(?:open|load|fetch|readFile|loadJSON|getAssets\(\)\.open|файл|прочитай_файл)\s*\(\s*(["'`])([^"'`\r\n]{1,240}?\.(?:$dataAlt))\1""", RegexOption.IGNORE_CASE)
    private val cssUrl = Regex("""url\(\s*([^)'"\s]{1,240}?\.(?:$extAlt))\s*\)""", RegexOption.IGNORE_CASE)
    private val htmlAttr = Regex("""\b(?:src|href|poster|data)\s*=\s*([^\s"'>]{1,240}?\.(?:$extAlt))(?=[\s>])""", RegexOption.IGNORE_CASE)
    private val rRef = Regex("""(?<![\w.])(?:[\w.]+\.)?R\.(drawable|mipmap|raw|font)\.([a-z0-9_]+)""")
    private val xmlRef = Regex("""@(drawable|mipmap|raw|font)/([a-z0-9_]+)""")

    /** Язык определяется по имени файла; для неизвестных — общие правила (строки с расширением). */
    fun detect(code: String, fileName: String): List<ResRef> {
        val lower = fileName.lowercase()
        val ext = lower.substringAfterLast('.', "")
        val out = LinkedHashMap<String, ResRef>()
        val text = code
        fun lineOf(i: Int) = text.substring(0, i.coerceAtMost(text.length)).count { it == '\n' } + 1
        fun add(raw: String, at: Int) {
            val p = normalize(raw) ?: return
            val kind = ResKind.ofPath(p) ?: return
            out.putIfAbsent(p, ResRef(p, kind, lineOf(at)))
        }
        for (m in quoted.findAll(text)) add(m.groupValues[2], m.range.first)
        for (m in quotedData.findAll(text)) add(m.groupValues[2], m.range.first)
        if (ext in setOf("html", "htm", "css", "svg", "vue", "js", "mjs", "jsx", "ts", "tsx", "pon", "md")) {
            for (m in cssUrl.findAll(text)) add(m.groupValues[1], m.range.first)
            for (m in htmlAttr.findAll(text)) add(m.groupValues[1], m.range.first)
        }
        if (ext in setOf("java", "kt", "xml", "gradle", "kts")) {
            for (m in rRef.findAll(text)) {
                if (m.value.startsWith("android.R.")) continue
                val type = m.groupValues[1]; val name = m.groupValues[2]
                if (type == "mipmap" && name.startsWith("ic_launcher")) continue
                out.putIfAbsent("@$type/$name", ResRef("$type/$name", ResKind.ofAndroidType(type), lineOf(m.range.first), type))
            }
            for (m in xmlRef.findAll(text)) {
                val type = m.groupValues[1]; val name = m.groupValues[2]
                if (type == "mipmap" && name.startsWith("ic_launcher") && !ext.endsWith("xml")) continue
                out.putIfAbsent("@$type/$name", ResRef("$type/$name", ResKind.ofAndroidType(type), lineOf(m.range.first), type))
            }
        }
        return out.values.toList()
    }

    /** Нормализует путь из кода: убирает ./ и ведущий /, отбрасывает адреса в сети и data:. */
    fun normalize(raw: String): String? {
        var s = raw.trim().replace('\\', '/')
        if (s.isEmpty()) return null
        val low = s.lowercase()
        if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("data:") || low.startsWith("//") ||
            low.startsWith("blob:") || low.startsWith("content:") || low.startsWith("android.resource:")) return null
        if (low.startsWith("file:///android_asset/")) s = s.substring("file:///android_asset/".length)
        s = s.substringBefore('?').substringBefore('#')
        while (s.startsWith("./")) s = s.substring(2)
        s = s.trimStart('/')
        if (s.contains("\${") || s.contains("{") || s.contains("%s") || s.contains("%d")) return null
        val parts = s.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return parts.lastOrNull()?.takeIf { it != ".." }
        return parts.joinToString("/")
    }

    /**
     * Проект Gradle целиком: Java/Kotlin и XML модулей. Ресурс считается найденным, если файл уже лежит в
     * src/<набор>/res/<тип>[-квалификатор]/<имя>.* (или в assets для путей).
     */
    fun scanGradle(root: File): List<Pair<ResRef, Boolean>> {
        val srcSets = root.walkTopDown().maxDepth(4).filter { it.isDirectory && it.parentFile?.name == "src" }.toList()
        val refs = LinkedHashMap<String, ResRef>()
        for (s in srcSets) s.walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("java", "kt", "xml") }.forEach { f ->
            if (f.path.contains("/res/values")) return@forEach
            detect(f.readText(Charsets.UTF_8), f.name).forEach { r -> refs.putIfAbsent(r.key, r) }
        }
        val resNames = HashSet<String>()
        val assets = HashSet<String>()
        for (s in srcSets) {
            File(s, "res").listFiles()?.forEach { d ->
                val type = d.name.substringBefore('-')
                d.listFiles()?.forEach { f -> resNames += "$type/${f.name.substringBefore('.')}" }
                if (type == "values") d.listFiles()?.forEach { f -> Regex("""<(?:drawable|item)\s+[^>]*name="([a-z0-9_]+)"""").findAll(f.readText()).forEach { m -> resNames += "drawable/${m.groupValues[1]}" } }
            }
            val a = File(s, "assets")
            if (a.isDirectory) a.walkTopDown().filter { it.isFile }.forEach { assets += it.relativeTo(a).invariantSeparatorsPath }
        }
        return refs.values.map { r ->
            r to if (r.androidType != null) r.path in resNames else r.path in assets
        }
    }
}
