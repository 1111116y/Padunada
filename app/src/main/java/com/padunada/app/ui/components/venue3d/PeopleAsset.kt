package com.padunada.app.ui.components.venue3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.math.floor

/**
 * Penonton nyata untuk mode 3D: tokoh dari `tools/blender/pov_people.py`, diringankan oleh `people_export.py` ke
 * `assets/venues/people.pvp` (bentuk) dan `people.webp` (atlas wajah dan pakaian). Bila salah satunya tidak ada,
 * aplikasi kembali ke [HeroTemplates].
 */
object PeopleAsset {
    private const val MAGIC = 0x32505650 // "PVP2" little endian
    private const val PATH = "venues/people.pvp"
    private const val ATLAS = "venues/people.webp"

    /** Kode bahan di berkas dan di shader: koordinat atlas disimpan di r dan g, terang bayangan sela di b. */
    const val TEXTURED = 10
    private const val GLOWING = 12

    /** Satu orang pada tiga tingkat rincian; formatnya segitiga lepas [MeshBuilder.STRIDE] dengan normal halus. */
    class Person(val near: FloatArray, val mid: FloatArray, val far: FloatArray)

    /** Semua orang dan atlasnya; atlas hanya dipegang selama layar 3D terbuka. */
    class Crowd(val people: List<Person>, val atlas: Bitmap)

    @Volatile private var cache: List<Person>? = null

    /** Baca dan urai aset: panggil di luar thread utama. */
    fun load(context: Context): Crowd? = runCatching {
        // Alfa atlas berisi porsi warna baju, bukan tembus pandang, jadi warnanya jangan dikalikan alfa.
        val raw = BitmapFactory.Options().apply { inPremultiplied = false }
        val atlas = context.assets.open(ATLAS).use { BitmapFactory.decodeStream(it, null, raw) } ?: return@runCatching null
        val people = cache ?: synchronized(this) {
            cache ?: context.assets.open(PATH).use { decode(it) }.also { cache = it }
        }
        Crowd(people, atlas)
    }.getOrNull()

    fun decode(input: InputStream): List<Person> {
        val buf = ByteBuffer.wrap(GZIPInputStream(input.buffered()).readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int == MAGIC) { "Bukan file PVP2" }
        val shadow = MeshBuilder().apply { contactShadow(0.34f, 0.30f, 0.80f) }.toArray()
        return List(buf.int) {
            val near = mesh(buf)
            val mid = mesh(buf)
            Person(shadow + near, shadow + mid, mesh(buf))
        }
    }

    private fun mesh(buf: ByteBuffer): FloatArray {
        val vertices = buf.int
        val triangles = buf.int
        val s = MeshBuilder.STRIDE
        val v = FloatArray(vertices * s)
        for (i in 0 until vertices) {
            val o = i * s
            for (k in 0 until 3) v[o + k] = buf.short / 10000f
            for (k in 3 until 6) v[o + k] = buf.get() / 127f
            for (k in 6 until 9) v[o + k] = (buf.get().toInt() and 0xFF) / 255f
            val material = buf.get().toInt()
            val tu = (buf.short.toInt() and 0xFFFF) / 65535f
            val tv = (buf.short.toInt() and 0xFFFF) / 65535f
            when (material) {
                TEXTURED -> { v[o + 6] = tu; v[o + 7] = tv; v[o + 10] = TEXTURED.toFloat() }
                GLOWING -> v[o + 9] = 1f
                else -> v[o + 10] = material.toFloat()
            }
        }
        val out = FloatArray(triangles * 3 * s)
        for (i in 0 until triangles * 3) {
            val from = (buf.short.toInt() and 0xFFFF) * s
            v.copyInto(out, i * s, from, from + s)
        }
        return out
    }

    /**
     * Undian orang di kerumunan; nomornya sesuai `ORANG` di `people_export.py` (0-12 perempuan, 13-20 laki-laki,
     * 21-22 musisi). Yang mengangkat tangan atau merekam lebih jarang supaya panggung tetap terlihat.
     */
    private val order = intArrayOf(
        0, 16, 4, 18, 1, 20, 7, 17, 11, 14, 5, 16, 8, 18, 3, 20, 0, 17, 10,
        13, 7, 16, 1, 19, 4, 18, 11, 15, 5, 20, 8, 17, 2, 14, 6, 0, 9, 12
    )
    private val performers = intArrayOf(22, 21, 20)

    /**
     * Pilih orang untuk tiap instance di [data] (format [InstanceBatch]). Hasilnya selalu sama untuk data yang sama,
     * dan orang yang sama tidak berdiri dalam jarak [APART] meter selama masih ada pilihan lain.
     */
    fun casting(people: List<Person>, data: FloatArray): IntArray {
        val s = InstanceBatch.STRIDE
        val cells = HashMap<Long, MutableList<Int>>()
        val chosen = IntArray(data.size / s)
        fun cell(x: Int, z: Int) = (x.toLong() shl 32) xor (z.toLong() and 0xFFFFFFFFL)
        for (i in chosen.indices) {
            val o = i * s
            if (data[o + 7] == InstanceBatch.PERFORMER_SCALE) {
                chosen[i] = performers[i % performers.size] % people.size
                continue
            }
            val x = data[o]
            val z = data[o + 2]
            val cx = floor(x / APART).toInt()
            val cz = floor(z / APART).toInt()
            val near = HashSet<Int>()
            for (a in -1..1) for (b in -1..1) cells[cell(cx + a, cz + b)]?.forEach { k ->
                val dx = data[k * s] - x
                val dz = data[k * s + 2] - z
                if (dx * dx + dz * dz < APART * APART) near += chosen[k]
            }
            // Pengacak bilangan bulat (Knuth) supaya urutannya tidak berpola.
            val start = ((i + 1) * -1640531527) ushr 12
            var step = 0
            while (step < order.size && order[(start + step) % order.size] % people.size in near) step++
            chosen[i] = order[(start + step) % order.size] % people.size        // semua terpakai: kembali ke undian pertama
            cells.getOrPut(cell(cx, cz)) { ArrayList(4) } += i
        }
        return chosen
    }

    private const val APART = 2.2f
}
