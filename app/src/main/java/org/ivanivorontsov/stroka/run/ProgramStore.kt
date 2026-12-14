package org.ivanivorontsov.stroka.run

import org.json.JSONObject
import java.io.File

/**
 * Память и кэш программ на «Понятном».
 * Память хранится, пока её не сотрут. Кэш — отдельно и умеет устаревать.
 * Файлы лежат в папке приложения «Строка» или собранной программы.
 */
class ProgramStore(private val dir: File) {
    private val memoryFile = File(dir, "memory.json")
    private val cacheFile = File(dir, "cache.json")

    @Synchronized
    fun memoryPut(key: String, json: String) {
        val o = read(memoryFile)
        o.put(clean(key), json)
        write(memoryFile, o)
    }

    @Synchronized
    fun memoryGet(key: String): String = if (read(memoryFile).has(clean(key))) read(memoryFile).getString(clean(key)) else ""

    @Synchronized
    fun memoryRemove(key: String): Boolean {
        val o = read(memoryFile)
        val had = o.remove(clean(key)) != null
        if (had) write(memoryFile, o)
        return had
    }

    @Synchronized
    fun memoryKeys(): String {
        val o = read(memoryFile)
        val arr = org.json.JSONArray()
        val keys = o.keys()
        while (keys.hasNext()) arr.put(keys.next())
        return arr.toString()
    }

    /** ttlSec <= 0 — кэш живёт, пока его не очистят. */
    @Synchronized
    fun cachePut(key: String, json: String, ttlSec: Double) {
        val o = read(cacheFile)
        val exp = if (ttlSec > 0) System.currentTimeMillis() + (ttlSec * 1000).toLong() else 0L
        o.put(clean(key), JSONObject().put("v", json).put("exp", exp))
        write(cacheFile, o)
    }

    @Synchronized
    fun cacheGet(key: String): String {
        val o = read(cacheFile)
        val k = clean(key)
        val item = o.optJSONObject(k) ?: return ""
        val exp = item.optLong("exp")
        if (exp > 0 && System.currentTimeMillis() > exp) {
            o.remove(k)
            write(cacheFile, o)
            return ""
        }
        return item.optString("v")
    }

    @Synchronized
    fun cacheClear(): Boolean {
        write(cacheFile, JSONObject())
        return true
    }

    private fun clean(key: String) = key.trim().take(200).ifBlank { "_" }

    private fun read(file: File): JSONObject {
        if (!file.isFile) return JSONObject()
        return try { JSONObject(file.readText(Charsets.UTF_8)) } catch (_: Exception) { JSONObject() }
    }

    private fun write(file: File, obj: JSONObject) {
        dir.mkdirs()
        file.writeText(obj.toString(), Charsets.UTF_8)
    }
}
