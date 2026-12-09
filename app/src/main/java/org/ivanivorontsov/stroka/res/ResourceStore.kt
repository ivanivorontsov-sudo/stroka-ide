package org.ivanivorontsov.stroka.res

import java.io.File
import java.security.MessageDigest

/** Что положить в сборку: файлы по путям из кода и ресурсы Android (res/<тип>/<имя>.<расш>). */
class ResBundle(
    val files: Map<String, ByteArray> = emptyMap(),
    val androidRes: Map<String, ByteArray> = emptyMap(),
    val warnings: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = files.isEmpty() && androidRes.isEmpty()
    val count: Int get() = files.size + androidRes.size

    /** Для сборщика Gradle: res/… и assets/…. */
    fun forGradle(): Map<String, ByteArray> =
        androidRes.mapKeys { "res/" + it.key } + files.mapKeys { "assets/" + it.key }

    companion object { val EMPTY = ResBundle() }
}

/**
 * Хранилище выбранных файлов для одного главного файла (или проекта).
 * Файлы копируются внутрь Строки, поэтому сборка не зависит от доступа SAF и папка проекта не обязательна.
 * index.tsv: ключ \t имя файла в хранилище \t исходное имя \t ручной(1/0)
 */
class ResourceStore(val dir: File) {
    class Entry(val key: String, val stored: File, val originalName: String, val manual: Boolean)

    private val index = File(dir, "index.tsv")

    fun entries(): Map<String, Entry> {
        if (!index.isFile) return emptyMap()
        val out = LinkedHashMap<String, Entry>()
        index.readLines(Charsets.UTF_8).forEach { l ->
            val p = l.split('\t')
            if (p.size >= 4) { val f = File(dir, p[1]); if (f.isFile) out[p[0]] = Entry(p[0], f, p[2], p[3] == "1") }
        }
        return out
    }

    private fun save(m: Map<String, Entry>) {
        dir.mkdirs()
        index.writeText(m.values.joinToString("") { "${clean(it.key)}\t${it.stored.name}\t${clean(it.originalName)}\t${if (it.manual) 1 else 0}\n" }, Charsets.UTF_8)
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    /** Положить или заменить файл для ключа ресурса. */
    fun put(key: String, data: ByteArray, originalName: String, manual: Boolean = false): Entry {
        dir.mkdirs()
        val m = entries().toMutableMap()
        m[key]?.stored?.delete()
        val ext = originalName.substringAfterLast('.', "").lowercase().take(8).filter { it.isLetterOrDigit() }
        val name = sha1(key).take(16) + if (ext.isNotEmpty()) ".$ext" else ""
        val f = File(dir, name)
        f.writeBytes(data)
        val e = Entry(key, f, originalName, manual || m[key]?.manual == true)
        m[key] = e
        save(m)
        return e
    }

    fun remove(key: String) {
        val m = entries().toMutableMap()
        m.remove(key)?.stored?.delete()
        save(m)
    }

    fun manualRefs(): List<ResRef> = entries().values.filter { it.manual }.mapNotNull { e ->
        if (e.key.startsWith("@")) {
            val type = e.key.substring(1).substringBefore('/')
            ResRef(e.key.substring(1), ResKind.ofAndroidType(type), 0, type, manual = true)
        } else ResKind.ofPath(e.key)?.let { ResRef(e.key, it, 0, manual = true) }
    }

    companion object {
        fun forKey(base: File, key: String) = ResourceStore(File(base, sha1(key).take(20)))
        fun sha1(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** Состояние одного ресурса для списка «Нужные ресурсы». */
class ResStatus(val ref: ResRef, val stored: File?, val projectFile: File?) {
    val file: File? get() = stored ?: projectFile
    val found: Boolean get() = file != null
    val source: String get() = when {
        stored != null -> "выбран в Строке"
        projectFile != null -> "есть в папке проекта"
        else -> "нет файла"
    }
}

object ResourceResolver {
    /** Сопоставляет обращения из кода с выбранными файлами и с файлами рядом с главным файлом. */
    fun status(refs: List<ResRef>, store: ResourceStore, baseDir: File?): List<ResStatus> {
        val entries = store.entries()
        val all = LinkedHashMap<String, ResRef>()
        refs.forEach { all.putIfAbsent(it.key, it) }
        store.manualRefs().forEach { all.putIfAbsent(it.key, it) }
        return all.values.map { r ->
            val stored = entries[r.key]?.stored
            val proj = if (baseDir == null) null else if (r.androidType != null) findAndroid(baseDir, r) else File(baseDir, r.path).takeIf { it.isFile && insideOf(baseDir, it) }
            ResStatus(r, stored, proj)
        }
    }

    private fun insideOf(base: File, f: File) = f.canonicalPath.startsWith(base.canonicalPath + File.separator)

    private fun findAndroid(base: File, r: ResRef): File? {
        val name = r.androidName ?: return null
        for (d in listOf(File(base, "res"), base)) {
            d.listFiles()?.filter { it.isDirectory && it.name.substringBefore('-') == r.androidType }?.forEach { t ->
                t.listFiles()?.firstOrNull { it.isFile && it.name.substringBefore('.') == name }?.let { return it }
            }
        }
        return null
    }

    /** Готовый набор для сборки. Имена ресурсов Android проверяются: только a-z, 0-9 и _. */
    fun bundle(statuses: List<ResStatus>): ResBundle {
        val files = LinkedHashMap<String, ByteArray>()
        val res = LinkedHashMap<String, ByteArray>()
        val warn = ArrayList<String>()
        for (s in statuses) {
            val f = s.file ?: continue
            if (s.ref.androidType != null) {
                val ext = f.name.substringAfterLast('.', "png").lowercase()
                val name = s.ref.androidName!!
                if (!name.matches(Regex("[a-z][a-z0-9_]*"))) { warn += "Имя ресурса «$name» недопустимо в Android (нужны a-z, 0-9, _)"; continue }
                val dir = s.ref.androidType
                if ((dir == "drawable" || dir == "mipmap") && ext !in setOf("png", "jpg", "jpeg", "webp", "gif", "xml")) {
                    warn += "R.$dir.$name: формат .$ext нельзя положить в res/$dir — нужен PNG, JPG, WebP, GIF или XML (SVG переведите в Vector Drawable)"; continue
                }
                if (dir == "font" && ext !in setOf("ttf", "otf", "xml")) { warn += "R.font.$name: нужен файл TTF или OTF"; continue }
                res["$dir/$name.$ext"] = f.readBytes()
            } else files[s.ref.path] = f.readBytes()
        }
        return ResBundle(files, res, warn)
    }
}
