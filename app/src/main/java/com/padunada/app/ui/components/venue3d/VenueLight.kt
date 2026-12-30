package com.padunada.app.ui.components.venue3d

import android.content.Context
import com.padunada.app.model.Concert
import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/**
 * Cahaya panggung dan pantulannya di dalam venue, dihitung lebih dulu di Blender (`tools/blender/light_bake.py`)
 * dan disimpan di `assets/venue_light/<concertId>.pvl`. Ruang venue diisi kisi titik; tiap titik menyimpan cahaya
 * dari enam arah. Gedung, kursi, dan penonton membaca kisi yang sama, jadi semuanya diterangi dengan cara yang sama.
 */
class VenueLight(
    val nx: Int,
    val ny: Int,
    val nz: Int,
    val min: Vec3,
    val size: Vec3,
    /** Pasangan half-float (panggung, langit) siap unggah sebagai tekstur 3D: lebar [nx], tinggi [ny] x 6 arah, kedalaman [nz]. */
    val texels: ByteBuffer
) {
    companion object {
        private const val MAGIC = 0x314C5650 // "PVL1" little endian
        const val SIDES = 6
        private const val MAX_SIDE = 256 // batas tekstur 3D yang dijamin OpenGL ES 3

        fun path(concertId: String) = "venue_light/$concertId.pvl"

        /** Muat cahaya satu konser. Null bila belum dipanggang, rusak, atau denahnya sudah berubah sejak dipanggang. */
        fun load(context: Context, concert: Concert): VenueLight? = runCatching {
            context.assets.open(path(concert.id)).use { decode(it, layoutHash(concert)) }
        }.getOrNull()

        /**
         * Sidik denah: jenis venue, panggung, zona, dan kursi. Bila admin mengubah denah setelah cahayanya
         * dipanggang, sidiknya berbeda dan mode 3D kembali memakai rumus cahaya biasa.
         */
        fun layoutHash(concert: Concert): String {
            val sb = StringBuilder()
            sb.append(concert.venueFamily.name).append('|').append(concert.stageConfig.name)
            concert.categories.forEach { c ->
                sb.append('|').append(c.id).append(':').append(c.unitType.name)
                    .append(':').append(fmt(c.zoneNormX)).append(',').append(fmt(c.zoneNormY))
                    .append(',').append(fmt(c.zoneNormW)).append(',').append(fmt(c.zoneNormH))
                    .append(':').append(fmt(c.elevationMeters))
                c.seats.forEach { s -> sb.append(';').append(s.id) }
                c.tableUnits.forEach { u -> sb.append(';').append(u.id) }
            }
            // FNV-1a 64-bit: stabil di JVM dan Android, tanpa dependensi.
            var h = -0x340d631b7bdddcdbL
            for (ch in sb) {
                h = h xor ch.code.toLong()
                h *= 0x100000001b3L
            }
            return java.lang.Long.toHexString(h)
        }

        private fun fmt(f: Float) = String.format(java.util.Locale.ROOT, "%.4f", f)

        fun decode(input: InputStream, layoutHash: String): VenueLight {
            val buf = ByteBuffer.wrap(DataInputStream(GZIPInputStream(input.buffered())).readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            require(buf.int == MAGIC) { "Bukan file PVL1" }
            require(buf.int == 1) { "Versi PVL tidak didukung" }
            val hash = ByteArray(buf.int).also { buf.get(it) }.toString(Charsets.US_ASCII)
            require(hash == layoutHash) { "Denah berubah sejak cahayanya dipanggang" }
            val nx = buf.int
            val ny = buf.int
            val nz = buf.int
            require(nx in 2..MAX_SIDE && ny in 2..MAX_SIDE / SIDES && nz in 2..MAX_SIDE) { "Ukuran kisi tidak didukung" }
            val min = Vec3(buf.float, buf.float, buf.float)
            val size = Vec3(buf.float, buf.float, buf.float)
            // Nilai asli = (byte / 255)^2 x skala; hanya 256 kemungkinan per saluran, jadi cukup satu tabel.
            val half = listOf(buf.float, 1f).map { scale ->
                ShortArray(256) { b -> toHalf(b / 255f * (b / 255f) * scale) }
            }
            val start = buf.position()
            require(buf.remaining() == nx * ny * nz * SIDES * 2) { "Isi file PVL tidak lengkap" }
            val out = ByteBuffer.allocateDirect(nx * ny * nz * SIDES * 4).order(ByteOrder.nativeOrder())
            for (z in 0 until nz) for (side in 0 until SIDES) for (y in 0 until ny) {
                var p = start + ((side * nz + z) * ny + y) * nx * 2
                var stage = 0
                var sky = 0
                repeat(nx) {
                    // Tiap byte adalah selisih dari titik sebelumnya di baris yang sama.
                    stage = stage + buf.get(p++) and 0xFF
                    sky = sky + buf.get(p++) and 0xFF
                    out.putShort(half[0][stage])
                    out.putShort(half[1][sky])
                }
            }
            out.position(0)
            return VenueLight(nx, ny, nz, min, size, out)
        }

        /** Float ke half-float (nilai positif saja); yang terlalu kecil menjadi nol. */
        internal fun toHalf(v: Float): Short {
            if (v < 6.1e-5f) return 0
            val bits = v.coerceAtMost(65504f).toRawBits() + 0x1000 // pembulatan ke terdekat
            return (((bits ushr 23) - 112 shl 10) or ((bits ushr 13) and 0x3FF)).toShort()
        }
    }
}
