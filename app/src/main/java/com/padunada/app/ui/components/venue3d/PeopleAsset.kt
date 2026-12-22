package com.padunada.app.ui.components.venue3d

import android.content.Context
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/**
 * Penonton nyata untuk mode 3D: tubuh, pakaian, dan rambut dari `tools/blender/pov_people.py`, diringankan oleh
 * `people_export.py` ke `assets/venues/people.pvp`. Bila aset tidak ada, aplikasi kembali ke [HeroTemplates].
 */
object PeopleAsset {
    private const val MAGIC = 0x31505650 // "PVP1" little endian
    private const val PATH = "venues/people.pvp"

    /** Satu orang pada tiga tingkat rincian; formatnya segitiga lepas [MeshBuilder.STRIDE] dengan normal halus. */
    class Person(val near: FloatArray, val mid: FloatArray, val far: FloatArray)

    @Volatile private var cache: List<Person>? = null

    /** Baca dan urai aset: panggil di luar thread utama. */
    fun load(context: Context): List<Person>? = cache ?: synchronized(this) {
        cache ?: runCatching { context.assets.open(PATH).use { decode(it) } }.getOrNull()?.also { cache = it }
    }

    fun decode(input: InputStream): List<Person> {
        val buf = ByteBuffer.wrap(GZIPInputStream(input.buffered()).readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int == MAGIC) { "Bukan file PVP1" }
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
            v[o + 10] = buf.get().toFloat()
        }
        val out = FloatArray(triangles * 3 * s)
        for (i in 0 until triangles * 3) {
            val from = (buf.short.toInt() and 0xFFFF) * s
            v.copyInto(out, i * s, from, from + s)
        }
        return out
    }

    /**
     * Urutan pemilihan orang di kerumunan (nomor sesuai urutan di aset: p1-p6 lalu w1-w7). Yang mengangkat
     * tangan atau merekam lebih jarang supaya panggung tetap terlihat.
     */
    private val order = intArrayOf(0, 11, 8, 3, 5, 7, 2, 0, 12, 10, 3, 8, 5, 11, 1, 0, 7, 9, 3, 12, 5, 4, 8, 11, 6, 2)

    /** Orang ke-[index] di kerumunan (tetap sama di semua tingkat rincian). */
    fun pick(people: List<Person>, index: Int): Person {
        // Pengacak bilangan bulat (Knuth) supaya orang yang sama tidak berdiri berdekatan.
        val mixed = ((index + 1) * -1640531527) ushr 12
        return people[order[mixed % order.size] % people.size]
    }

    /** Musisi di panggung ke-[index]. */
    fun performer(people: List<Person>, index: Int): Person = people[intArrayOf(5, 1, 2)[index % 3] % people.size]
}
