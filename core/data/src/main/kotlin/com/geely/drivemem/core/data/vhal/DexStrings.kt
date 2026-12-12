package com.geely.drivemem.core.data.vhal

import java.io.File
import java.util.zip.ZipFile

/**
 * Reads the string table of an app's dex code, to see which intent actions and extras an app
 * uses (for example how the car's own launcher opens CarPlay). Read only.
 * Pre-optimised system apps keep no classes.dex in the APK; their dex sits inside the .vdex files under oat/<arch>.
 */
object DexStrings {
    private const val MAX_FILE = 96L * 1024 * 1024

    /** Dex images of an installed app: classes*.dex in its APKs, else dex found inside its vdex/odex files. */
    fun images(sourceDirs: List<String>): List<ByteArray> {
        val fromApk = sourceDirs.flatMap { path ->
            runCatching {
                ZipFile(path).use { zip ->
                    zip.entries().asSequence()
                        .filter { Regex("classes\\d*\\.dex").matches(it.name) && it.size in 1..MAX_FILE }
                        .map { e -> zip.getInputStream(e).use { it.readBytes() } }
                        .toList()
                }
            }.getOrDefault(emptyList())
        }
        if (fromApk.isNotEmpty()) return fromApk
        val oat = sourceDirs.mapNotNull { File(it).parentFile?.let { d -> File(d, "oat") } }.filter { it.isDirectory }
        return oat.flatMap { dir ->
            dir.walkTopDown().maxDepth(2).filter { it.isFile && (it.name.endsWith(".vdex") || it.name.endsWith(".odex")) && it.length() in 1..MAX_FILE }
                .mapNotNull { f -> runCatching { f.readBytes() }.getOrNull() }
                .flatMap { embedded(it) }
                .toList()
        }
    }

    /** Dex files embedded in a bigger file (vdex), found by their "dex\n0" magic. */
    internal fun embedded(bytes: ByteArray): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        var i = 0
        while (i + 0x70 <= bytes.size) {
            if (bytes[i] == 'd'.code.toByte() && bytes[i + 1] == 'e'.code.toByte() && bytes[i + 2] == 'x'.code.toByte() &&
                bytes[i + 3] == '\n'.code.toByte() && bytes[i + 4] == '0'.code.toByte() && bytes[i + 7] == 0.toByte()
            ) {
                val size = u32(bytes, i + 0x20)
                if (size in 0x70..(bytes.size - i)) {
                    out += bytes.copyOfRange(i, i + size)
                    i += size
                    continue
                }
            }
            i++
        }
        return out
    }

    /** Every string of one dex image. */
    fun strings(dex: ByteArray): Sequence<String> = sequence {
        if (dex.size < 0x70) return@sequence
        val count = u32(dex, 0x38)
        val idsOff = u32(dex, 0x3C)
        for (k in 0 until count) {
            val at = idsOff + k * 4
            if (at + 4 > dex.size) break
            var p = u32(dex, at)
            if (p !in 0 until dex.size) continue
            // uleb128 length in UTF-16 units, then MUTF-8 bytes ending with 0.
            while (p < dex.size && dex[p].toInt() and 0x80 != 0) p++
            p++
            var end = p
            while (end < dex.size && dex[end] != 0.toByte()) end++
            if (end > p) yield(String(dex, p, end - p, Charsets.UTF_8))
        }
    }

    private fun u32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)
}
