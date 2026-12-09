package org.ivanivorontsov.stroka.res

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

/** Каркас модели для превью: вершины (x,y,z подряд) и рёбра (пары индексов). */
class Wire(val vertices: FloatArray, val edges: IntArray, val triangles: Int) {
    val vertexCount get() = vertices.size / 3
}

/**
 * Простое чтение 3D-моделей для превью: OBJ, STL (текст и двоичный), glTF 2.0 (.gltf со встроенным
 * или внешним буфером, .glb). Материалы и текстуры не читаются — только геометрия.
 */
object Model3D {
    private const val MAX_EDGES = 60_000

    fun load(name: String, data: ByteArray, sibling: (String) -> ByteArray? = { null }): Wire? = when (name.substringAfterLast('.').lowercase()) {
        "obj" -> obj(String(data, Charsets.UTF_8))
        "stl" -> stl(data)
        "glb" -> glb(data)
        "gltf" -> gltf(String(data, Charsets.UTF_8), null, sibling)
        else -> null
    }

    fun obj(text: String): Wire {
        val v = ArrayList<Float>()
        val edges = LinkedHashSet<Long>()
        var tris = 0
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.startsWith("v ")) {
                val p = l.substring(2).trim().split(Regex("\\s+"))
                if (p.size >= 3) { v += p[0].toFloat(); v += p[1].toFloat(); v += p[2].toFloat() }
            } else if (l.startsWith("f ") || l.startsWith("l ")) {
                val n = v.size / 3
                val idx = l.substring(2).trim().split(Regex("\\s+")).mapNotNull { t ->
                    val i = t.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                    if (i < 0) n + i else i - 1
                }.filter { it in 0 until n }
                if (idx.size < 2) continue
                if (l.startsWith("f ")) tris += maxOf(0, idx.size - 2)
                val closed = l.startsWith("f ")
                for (k in idx.indices) {
                    if (!closed && k == idx.size - 1) break
                    if (edges.size < MAX_EDGES) edges += key(idx[k], idx[(k + 1) % idx.size])
                }
            }
        }
        return Wire(v.toFloatArray(), unpack(edges), tris)
    }

    fun stl(data: ByteArray): Wire {
        val head = String(data, 0, minOf(data.size, 256), Charsets.ISO_8859_1)
        val bin = data.size >= 84 && run {
            val n = ByteBuffer.wrap(data, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            84 + n * 50 == data.size.toLong()
        }
        val tris = ArrayList<FloatArray>()
        if (!bin && head.trimStart().startsWith("solid")) {
            val cur = ArrayList<Float>()
            for (l in String(data, Charsets.UTF_8).lineSequence()) {
                val t = l.trim()
                if (t.startsWith("vertex")) { t.split(Regex("\\s+")).drop(1).take(3).forEach { cur += it.toFloat() } }
                if (t.startsWith("endfacet")) { if (cur.size == 9) tris += cur.toFloatArray(); cur.clear() }
            }
        } else {
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val n = b.getInt(80)
            var off = 84
            for (i in 0 until n) {
                if (off + 50 > data.size) break
                tris += FloatArray(9) { k -> b.getFloat(off + 12 + k * 4) }
                off += 50
            }
        }
        // Вершины STL не общие — склеиваем одинаковые, чтобы рёбра не дублировались.
        val map = HashMap<Triple<Float, Float, Float>, Int>()
        val v = ArrayList<Float>()
        val edges = LinkedHashSet<Long>()
        for (t in tris) {
            val ids = IntArray(3) { k -> map.getOrPut(Triple(t[k * 3], t[k * 3 + 1], t[k * 3 + 2])) { v += t[k * 3]; v += t[k * 3 + 1]; v += t[k * 3 + 2]; v.size / 3 - 1 } }
            if (edges.size < MAX_EDGES) { edges += key(ids[0], ids[1]); edges += key(ids[1], ids[2]); edges += key(ids[2], ids[0]) }
        }
        return Wire(v.toFloatArray(), unpack(edges), tris.size)
    }

    fun glb(data: ByteArray): Wire? {
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        if (data.size < 20 || b.getInt(0) != 0x46546C67) return null
        var off = 12
        var json: String? = null
        var bin: ByteArray? = null
        while (off + 8 <= data.size) {
            val len = b.getInt(off); val type = b.getInt(off + 4)
            val start = off + 8
            if (start + len > data.size) break
            if (type == 0x4E4F534A) json = String(data, start, len, Charsets.UTF_8)
            else if (type == 0x004E4942) bin = data.copyOfRange(start, start + len)
            off = start + len
        }
        return json?.let { gltf(it, bin) { null } }
    }

    fun gltf(json: String, glbBin: ByteArray?, sibling: (String) -> ByteArray?): Wire? {
        val root = MiniJson.parse(json) as? Map<*, *> ?: return null
        val buffers = (root["buffers"] as? List<*>).orEmpty().map { b ->
            val uri = (b as? Map<*, *>)?.get("uri") as? String
            when {
                uri == null -> glbBin
                uri.startsWith("data:") -> Base64.getDecoder().decode(uri.substringAfter(","))
                else -> sibling(uri)
            }
        }
        val views = (root["bufferViews"] as? List<*>).orEmpty().map { it as Map<*, *> }
        val accessors = (root["accessors"] as? List<*>).orEmpty().map { it as Map<*, *> }
        fun num(m: Map<*, *>, k: String, d: Int = 0) = (m[k] as? Number)?.toInt() ?: d
        fun read(ai: Int): Pair<FloatArray?, IntArray?> {
            val a = accessors.getOrNull(ai) ?: return null to null
            val view = views.getOrNull(num(a, "bufferView", -1)) ?: return null to null
            val buf = buffers.getOrNull(num(view, "buffer")) ?: return null to null
            val count = num(a, "count")
            val comps = when (a["type"]) { "SCALAR" -> 1; "VEC2" -> 2; "VEC3" -> 3; "VEC4" -> 4; else -> 1 }
            val ct = num(a, "componentType")
            val size = when (ct) { 5126, 5125 -> 4; 5123, 5122 -> 2; else -> 1 }
            val stride = num(view, "byteStride").takeIf { it > 0 } ?: (size * comps)
            val base = num(view, "byteOffset") + num(a, "byteOffset")
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            if (base + (count - 1).coerceAtLeast(0) * stride + size * comps > buf.size) return null to null
            return if (ct == 5126) FloatArray(count * comps) { i -> bb.getFloat(base + (i / comps) * stride + (i % comps) * 4) } to null
            else null to IntArray(count * comps) { i ->
                val p = base + (i / comps) * stride + (i % comps) * size
                when (ct) { 5125 -> bb.getInt(p); 5123 -> bb.getShort(p).toInt() and 0xffff; else -> bb.get(p).toInt() and 0xff }
            }
        }
        val v = ArrayList<Float>()
        val edges = LinkedHashSet<Long>()
        var tris = 0
        for (mesh in (root["meshes"] as? List<*>).orEmpty()) {
            for (prim in ((mesh as Map<*, *>)["primitives"] as? List<*>).orEmpty()) {
                val pm = prim as Map<*, *>
                val attrs = pm["attributes"] as? Map<*, *> ?: continue
                val pos = read((attrs["POSITION"] as? Number)?.toInt() ?: continue).first ?: continue
                val baseIdx = v.size / 3
                pos.forEach { v += it }
                val n = pos.size / 3
                val idx = (pm["indices"] as? Number)?.let { read(it.toInt()).second } ?: IntArray(n) { it }
                val mode = num(pm, "mode", 4)
                if (mode == 4) {
                    var i = 0
                    while (i + 2 < idx.size && edges.size < MAX_EDGES) {
                        val a = baseIdx + idx[i]; val b = baseIdx + idx[i + 1]; val c = baseIdx + idx[i + 2]
                        edges += key(a, b); edges += key(b, c); edges += key(c, a); i += 3; tris++
                    }
                } else for (i in 0 until idx.size - 1) if (edges.size < MAX_EDGES) edges += key(baseIdx + idx[i], baseIdx + idx[i + 1])
            }
        }
        return Wire(v.toFloatArray(), unpack(edges), tris)
    }

    private fun key(a: Int, b: Int): Long { val x = minOf(a, b); val y = maxOf(a, b); return (x.toLong() shl 32) or y.toLong() }
    private fun unpack(s: Set<Long>): IntArray { val o = IntArray(s.size * 2); var i = 0; for (k in s) { o[i++] = (k ushr 32).toInt(); o[i++] = (k and 0xffffffffL).toInt() }; return o }
}

/** Минимальный разбор JSON (для glTF), без зависимостей и без org.json — работает и в unit-тестах. */
object MiniJson {
    fun parse(s: String): Any? = P(s).run { val v = value(); v }

    private class P(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            if (i >= s.length) return null
            return when (val c = s[i]) {
                '{' -> { i++; val m = LinkedHashMap<String, Any?>(); ws(); if (s[i] == '}') { i++; return m }
                    while (true) { ws(); val k = str(); ws(); i++; m[k] = value(); ws(); if (s[i++] == '}') break }; m }
                '[' -> { i++; val l = ArrayList<Any?>(); ws(); if (s[i] == ']') { i++; return l }
                    while (true) { l += value(); ws(); if (s[i++] == ']') break }; l }
                '"' -> str()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> { val st = i; while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++; if (st == i) throw IllegalArgumentException("JSON: символ '$c'"); s.substring(st, i).toDouble() }
            }
        }
        fun str(): String {
            val b = StringBuilder(); i++
            while (s[i] != '"') {
                if (s[i] == '\\') { i++; when (s[i]) { 'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c')
                    'u' -> { b.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }; else -> b.append(s[i]) } }
                else b.append(s[i])
                i++
            }
            i++
            return b.toString()
        }
    }
}
