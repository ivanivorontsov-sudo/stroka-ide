package org.ivanivorontsov.stroka.build

import org.tukaani.xz.XZInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** Распаковка zip / tar.gz / tar.xz (для компиляторов и встроенного Python). */
object TarPack {
    fun unzip(data: ByteArray, dest: File) {
        dest.mkdirs()
        ZipInputStream(ByteArrayInputStream(data)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val f = safe(dest, e.name) ?: continue
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) } }
            }
        }
    }

    fun untarGz(data: ByteArray, dest: File) = untar(GZIPInputStream(ByteArrayInputStream(data)), dest)
    fun untarXz(data: ByteArray, dest: File) = untar(XZInputStream(ByteArrayInputStream(data)), dest)

    private fun untar(inp: InputStream, dest: File) {
        dest.mkdirs()
        val raw = inp.buffered()
        val hdr = ByteArray(512)
        while (true) {
            var n = 0
            while (n < 512) {
                val r = raw.read(hdr, n, 512 - n)
                if (r < 0) { if (n == 0) return else throw BuildException("Обрыв архива tar.") }
                n += r
            }
            if (hdr.all { it.toInt() == 0 }) return
            val name = cstr(hdr, 0, 100)
            val size = hdr.copyOfRange(124, 136).let { s -> String(s).trim('\u0000', ' ') }.toLong(8)
            val type = hdr[156].toInt().toChar()
            val prefix = cstr(hdr, 345, 155)
            val full = if (prefix.isEmpty()) name else "$prefix/$name"
            val f = safe(dest, full)
            when (type) {
                '5', 'L' -> f?.mkdirs()
                '0', '\u0000' -> if (f != null) {
                    f.parentFile?.mkdirs()
                    f.outputStream().use { out ->
                        var left = size
                        val buf = ByteArray(8192)
                        while (left > 0) {
                            val r = raw.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                            if (r < 0) throw BuildException("Обрыв файла в tar: $full")
                            out.write(buf, 0, r); left -= r
                        }
                    }
                    val mode = String(hdr.copyOfRange(100, 108), Charsets.US_ASCII).trim('\u0000', ' ')
                    if (mode.isNotEmpty()) {
                        val bits = mode.toInt(8)
                        if (bits and 0b001001001 != 0) f.setExecutable(true, false)
                    }
                }
                else -> {
                    var left = size
                    val buf = ByteArray(8192)
                    while (left > 0) {
                        val r = raw.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (r < 0) break
                        left -= r
                    }
                }
            }
            val pad = ((512 - (size % 512)) % 512).toInt()
            if (pad > 0) raw.skip(pad.toLong())
        }
    }

    private fun cstr(b: ByteArray, off: Int, len: Int): String {
        var n = 0
        while (n < len && b[off + n] != 0.toByte()) n++
        return String(b, off, n, Charsets.UTF_8)
    }

    private fun safe(root: File, rel: String): File? {
        if (rel.isEmpty() || rel.startsWith("/") || rel.contains("..")) return null
        val f = File(root, rel)
        val rp = root.canonicalPath
        return if (f.canonicalPath.startsWith(rp + File.separator) || f.canonicalPath == rp) f else null
    }
}
