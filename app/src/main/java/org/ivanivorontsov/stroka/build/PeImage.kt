package org.ivanivorontsov.stroka.build

/**
 * Контрольная сумма PE (алгоритм CheckSumMappedFile).
 * Ноль в поле значит «не задана», и Windows такой файл запускает.
 * Ненулевая и уже неверная — после дописывания программы в конец EXE —
 * на Windows 11 файл часто не стартует: «это приложение нельзя запустить на вашем ПК»
 * или окно сразу закрывается. Поэтому любой собранный EXE перед записью запечатывается.
 */
object PeImage {
    fun seal(exe: ByteArray): ByteArray {
        val off = checksumOffset(exe) ?: return exe
        val copy = exe.copyOf()
        for (i in 0 until 4) copy[off + i] = 0
        val sum = checksum(copy, off)
        ZipArchive.u32(copy, off, sum)
        return copy
    }

    fun stored(exe: ByteArray): Int? {
        val off = checksumOffset(exe) ?: return null
        return ZipArchive.le32(exe, off)
    }

    fun checksumOffset(exe: ByteArray): Int? {
        if (exe.size < 0x40 || exe[0] != 'M'.code.toByte() || exe[1] != 'Z'.code.toByte()) return null
        val e = ZipArchive.le32(exe, 0x3c)
        if (e < 0 || e + 24 + 68 > exe.size) return null
        if (exe[e] != 'P'.code.toByte() || exe[e + 1] != 'E'.code.toByte()) return null
        val magic = (exe[e + 24].toInt() and 0xff) or ((exe[e + 25].toInt() and 0xff) shl 8)
        if (magic != 0x20b && magic != 0x10b) return null
        return e + 24 + 64
    }

    /** Сумма 16-битных слов, поле checksum пропускается, в конце прибавляется длина файла. */
    fun checksum(data: ByteArray, skipAt: Int): Int {
        var total = 0L
        var i = 0
        val n = data.size
        while (i + 1 < n) {
            if (i == skipAt || i == skipAt + 2) {
                i += 2
                continue
            }
            val word = (data[i].toInt() and 0xff) or ((data[i + 1].toInt() and 0xff) shl 8)
            total = (total + word) and 0xffffffffL
            total = (total and 0xffffL) + (total shr 16)
            i += 2
        }
        if (i < n) {
            total = (total + (data[i].toInt() and 0xff)) and 0xffffffffL
            total = (total and 0xffffL) + (total shr 16)
        }
        total = (total and 0xffffL) + (total shr 16)
        total = (total + n) and 0xffffffffL
        return total.toInt()
    }
}
