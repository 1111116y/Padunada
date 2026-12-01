package com.padunada.app.ui.components.venue3d

import android.content.Context
import com.padunada.app.model.VenueFamily
import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.math.sqrt

/**
 * Bagian tetap venue yang dimodelkan di Blender (kota, kavling, arsitektur, struktur tribun, pohon,
 * mobil) dengan ambient occlusion terpanggang. Dibuat oleh `tools/blender/venue_builder.py` ke
 * `assets/venues/<FAMILY>.pvm`. Kursi, zona, panggung, dan penonton tetap dibuat aplikasi dari data.
 */
object VenueAsset {
    private const val MAGIC = 0x314D5650 // "PVM1" little endian
    private val cache = HashMap<VenueFamily, FloatArray>()

    fun path(family: VenueFamily) = "venues/${family.name}.pvm"

    /** Muat aset keluarga venue (null bila tidak ada/rusak; pemanggil memakai geometri prosedural). */
    fun load(context: Context, family: VenueFamily): FloatArray? = synchronized(cache) {
        cache[family] ?: runCatching { context.assets.open(path(family)).use { decode(it) } }.getOrNull()
            ?.also { cache[family] = it }
    }

    /**
     * Urai format PVM1 (gzip): vertex terkuantisasi 16-bit + warna sRGB x AO + material/emissive,
     * lalu potongan segitiga berindeks uint16. Hasil: segitiga lepas berformat [MeshBuilder.STRIDE]
     * dengan normal datar per segitiga (gaya low-poly).
     */
    fun decode(input: InputStream): FloatArray {
        val bytes = DataInputStream(GZIPInputStream(input.buffered())).readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int == MAGIC) { "Bukan file PVM1" }
        require(buf.int == 1) { "Versi PVM tidak didukung" }
        val vertexCount = buf.int
        val min = FloatArray(3) { buf.float }
        val scale = FloatArray(3) { buf.float }
        val pos = FloatArray(vertexCount * 3)
        val col = FloatArray(vertexCount * 3)
        val mat = FloatArray(vertexCount)
        val emi = FloatArray(vertexCount)
        for (i in 0 until vertexCount) {
            for (k in 0 until 3) pos[i * 3 + k] = min[k] + (buf.short.toInt() and 0xFFFF) / 65535f * scale[k]
            for (k in 0 until 3) col[i * 3 + k] = (buf.get().toInt() and 0xFF) / 255f
            val flags = buf.get().toInt() and 0xFF
            mat[i] = (flags and 7).toFloat()
            emi[i] = (flags ushr 3) / 31f
        }
        val chunkCount = buf.int
        // Hitung total segitiga dulu agar array dialokasikan sekali.
        val chunkStart = buf.position()
        var totalTris = 0
        repeat(chunkCount) {
            buf.int
            val n = buf.int
            totalTris += n
            buf.position(buf.position() + n * 3 * 2)
        }
        buf.position(chunkStart)
        val out = FloatArray(totalTris * 3 * MeshBuilder.STRIDE)
        var o = 0
        val idx = IntArray(3)
        repeat(chunkCount) {
            val base = buf.int
            val n = buf.int
            repeat(n) {
                for (k in 0 until 3) idx[k] = base + (buf.short.toInt() and 0xFFFF)
                val a = idx[0] * 3
                val b = idx[1] * 3
                val c = idx[2] * 3
                val ux = pos[b] - pos[a]; val uy = pos[b + 1] - pos[a + 1]; val uz = pos[b + 2] - pos[a + 2]
                val vx = pos[c] - pos[a]; val vy = pos[c + 1] - pos[a + 1]; val vz = pos[c + 2] - pos[a + 2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-9f) { nx /= len; ny /= len; nz /= len } else { nx = 0f; ny = 1f; nz = 0f }
                for (k in 0 until 3) {
                    val v = idx[k]
                    out[o++] = pos[v * 3]; out[o++] = pos[v * 3 + 1]; out[o++] = pos[v * 3 + 2]
                    out[o++] = nx; out[o++] = ny; out[o++] = nz
                    out[o++] = col[v * 3]; out[o++] = col[v * 3 + 1]; out[o++] = col[v * 3 + 2]
                    out[o++] = emi[v]
                    out[o++] = mat[v]
                }
            }
        }
        return out
    }
}
