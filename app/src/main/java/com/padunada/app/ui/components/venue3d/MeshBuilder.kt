package com.padunada.app.ui.components.venue3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Warna RGB linear sederhana (0..1) untuk vertex; terpisah dari Compose agar bisa diuji di JVM. */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    operator fun times(k: Float) = Rgb(r * k, g * k, b * k)
    fun mix(o: Rgb, t: Float) = Rgb(r + (o.r - r) * t, g + (o.g - g) * t, b + (o.b - b) * t)

    companion object {
        fun hex(v: Long) = Rgb(((v shr 16) and 0xFF) / 255f, ((v shr 8) and 0xFF) / 255f, (v and 0xFF) / 255f)
        /** Warna putih murni pada template instance berarti "diwarnai oleh warna instance". */
        val TINT = Rgb(1f, 1f, 1f)
    }
}

/** Array float yang bisa tumbuh, tanpa boxing. */
class FloatList(initial: Int = 4096) {
    var data = FloatArray(initial)
        private set
    var size = 0
        private set

    fun add(v: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }

    fun toArray(): FloatArray = data.copyOf(size)
}

/** Kode material untuk shader: tekstur prosedural dan kilap per permukaan. */
object Mat {
    const val MATTE = 0f
    const val ROUGH = 1f    // beton, aspal, karpet: butiran halus
    const val GRASS = 2f    // rumput: variasi warna
    const val GLOSSY = 3f   // lantai kayu, dek panggung, kursi plastik
    const val GLASS = 4f    // jendela: memantulkan langit
    const val WATER = 5f    // laut/kolam
    const val FOLIAGE = 6f  // daun pohon
    const val SCREEN = 7f       // layar LED utama: warna vertex = koordinat gambar (u, v)
    const val SIDE_SCREEN = 8f  // layar LED samping (potret)
    const val CONTACT = 9f      // bayangan sentuh di lantai: emissive = kepekatan, digambar tembus pandang
}

/**
 * Pembangun mesh segitiga dengan format vertex: posisi(3), normal(3), warna(3), emissive(1), material(1).
 * Emissive 1 = tidak terpengaruh cahaya (layar LED, lampu). Material diambil dari [material] saat ini.
 */
class MeshBuilder {
    private val buf = FloatList(1 shl 14)
    val vertexCount get() = buf.size / STRIDE

    /** Material untuk geometri yang ditambahkan berikutnya (lihat [Mat]). */
    var material: Float = Mat.MATTE

    fun toArray(): FloatArray = buf.toArray()

    /** Jalankan [block] dengan material [m], lalu kembalikan material sebelumnya. */
    inline fun with(m: Float, block: MeshBuilder.() -> Unit) {
        val prev = material
        material = m
        block()
        material = prev
    }

    private fun vertex(p: Vec3, n: Vec3, c: Rgb, e: Float) {
        buf.add(p.x); buf.add(p.y); buf.add(p.z)
        buf.add(n.x); buf.add(n.y); buf.add(n.z)
        buf.add(c.r); buf.add(c.g); buf.add(c.b)
        buf.add(e)
        buf.add(material)
    }

    fun triangle(a: Vec3, b: Vec3, c: Vec3, color: Rgb, emissive: Float = 0f, normal: Vec3? = null) {
        val n = normal ?: (b - a).cross(c - a).normalized()
        vertex(a, n, color, emissive)
        vertex(b, n, color, emissive)
        vertex(c, n, color, emissive)
    }

    /** Quad a-b-c-d (berlawanan jarum jam dilihat dari depan). Warna bawah/atas opsional untuk gradasi. */
    fun quad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, color: Rgb, emissive: Float = 0f, colorTop: Rgb? = null) {
        val n = (b - a).cross(c - a).normalized()
        val top = colorTop ?: color
        vertex(a, n, color, emissive); vertex(b, n, color, emissive); vertex(c, n, top, emissive)
        vertex(a, n, color, emissive); vertex(c, n, top, emissive); vertex(d, n, top, emissive)
    }

    /**
     * Kotak sejajar sumbu. Sisi bawah tidak dibuat. [ao] menggelapkan kaki dinding (ambient occlusion palsu)
     * supaya objek terasa menapak.
     */
    fun box(
        x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
        color: Rgb, top: Rgb = color, emissive: Float = 0f, ao: Float = 0.18f, bottom: Boolean = false
    ) {
        val lo = color * (1f - ao)
        // atas
        quad(Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0), top, emissive)
        // depan (+z)
        quad(Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x0, y1, z1), lo, emissive, color)
        // belakang (-z)
        quad(Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(x0, y1, z0), Vec3(x1, y1, z0), lo, emissive, color)
        // kiri (-x)
        quad(Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(x0, y1, z1), Vec3(x0, y1, z0), lo, emissive, color)
        // kanan (+x)
        quad(Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(x1, y1, z0), Vec3(x1, y1, z1), lo, emissive, color)
        if (bottom) quad(Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1), lo, emissive)
    }

    /** Kotak berputar pada sumbu y di sekitar (cx, cz). */
    fun orientedBox(
        cx: Float, cz: Float, yaw: Float, halfW: Float, halfD: Float, y0: Float, y1: Float,
        color: Rgb, top: Rgb = color, emissive: Float = 0f
    ) {
        val c = cos(yaw)
        val s = sin(yaw)
        fun p(lx: Float, y: Float, lz: Float) = Vec3(cx + c * lx + s * lz, y, cz - s * lx + c * lz)
        val lo = color * 0.82f
        quad(p(-halfW, y1, halfD), p(halfW, y1, halfD), p(halfW, y1, -halfD), p(-halfW, y1, -halfD), top, emissive)
        quad(p(-halfW, y0, halfD), p(halfW, y0, halfD), p(halfW, y1, halfD), p(-halfW, y1, halfD), lo, emissive, color)
        quad(p(halfW, y0, -halfD), p(-halfW, y0, -halfD), p(-halfW, y1, -halfD), p(halfW, y1, -halfD), lo, emissive, color)
        quad(p(-halfW, y0, -halfD), p(-halfW, y0, halfD), p(-halfW, y1, halfD), p(-halfW, y1, -halfD), lo, emissive, color)
        quad(p(halfW, y0, halfD), p(halfW, y0, -halfD), p(halfW, y1, -halfD), p(halfW, y1, halfD), lo, emissive, color)
    }

    /** Silinder tegak; [radiusTop] berbeda menghasilkan kerucut terpancung. */
    fun cylinder(
        cx: Float, cz: Float, radius: Float, y0: Float, y1: Float, sides: Int,
        color: Rgb, top: Rgb = color, radiusTop: Float = radius, emissive: Float = 0f, cap: Boolean = true
    ) {
        for (i in 0 until sides) {
            val a0 = (2 * PI * i / sides).toFloat()
            val a1 = (2 * PI * (i + 1) / sides).toFloat()
            val b0 = Vec3(cx + cos(a0) * radius, y0, cz + sin(a0) * radius)
            val b1 = Vec3(cx + cos(a1) * radius, y0, cz + sin(a1) * radius)
            val t0 = Vec3(cx + cos(a0) * radiusTop, y1, cz + sin(a0) * radiusTop)
            val t1 = Vec3(cx + cos(a1) * radiusTop, y1, cz + sin(a1) * radiusTop)
            quad(b1, b0, t0, t1, color * 0.85f, emissive, color)
            if (cap && radiusTop > 0.001f) triangle(Vec3(cx, y1, cz), t1, t0, top, emissive, Vec3.UP)
        }
    }

    /** Kerucut tegak (mahkota pohon, atap tenda). */
    fun cone(cx: Float, cz: Float, radius: Float, y0: Float, y1: Float, sides: Int, color: Rgb, emissive: Float = 0f) {
        val apex = Vec3(cx, y1, cz)
        for (i in 0 until sides) {
            val a0 = (2 * PI * i / sides).toFloat()
            val a1 = (2 * PI * (i + 1) / sides).toFloat()
            val b0 = Vec3(cx + cos(a0) * radius, y0, cz + sin(a0) * radius)
            val b1 = Vec3(cx + cos(a1) * radius, y0, cz + sin(a1) * radius)
            triangle(b1, b0, apex, color, emissive)
        }
    }

    /**
     * Pita elips dari cincin (rx1, rz1, y1) ke (rx2, rz2, y2) antara sudut a0..a1. Dipakai untuk anak
     * tangga tribun, dinding, atap kanopi, dan lintasan.
     */
    fun ellipseBand(
        rx1: Float, rz1: Float, y1: Float, rx2: Float, rz2: Float, y2: Float,
        a0: Float, a1: Float, segments: Int, color: Rgb, color2: Rgb = color, emissive: Float = 0f,
        cx: Float = 0f, cz: Float = 0f
    ) {
        for (i in 0 until segments) {
            val t0 = a0 + (a1 - a0) * i / segments
            val t1 = a0 + (a1 - a0) * (i + 1) / segments
            val p0 = Vec3(cx + rx1 * cos(t0), y1, cz + rz1 * sin(t0))
            val p1 = Vec3(cx + rx1 * cos(t1), y1, cz + rz1 * sin(t1))
            val q0 = Vec3(cx + rx2 * cos(t0), y2, cz + rz2 * sin(t0))
            val q1 = Vec3(cx + rx2 * cos(t1), y2, cz + rz2 * sin(t1))
            // Orientasi dipilih agar normal menghadap ke atas/ke dalam (tribun dilihat dari lapangan).
            val n = (p1 - p0).cross(q0 - p0)
            if (n.y > 0f || (kotlin.math.abs(n.y) < 1e-3f && n.dot(Vec3(-p0.x + cx, 0f, -p0.z + cz)) > 0f)) {
                quad(p0, p1, q1, q0, color, emissive, color2)
            } else {
                quad(p1, p0, q0, q1, color, emissive, color2)
            }
        }
    }

    /** Elips datar terisi (lapangan, kolam). */
    fun ellipseDisk(cx: Float, cz: Float, rx: Float, rz: Float, y: Float, segments: Int, color: Rgb, emissive: Float = 0f) {
        val c = Vec3(cx, y, cz)
        for (i in 0 until segments) {
            val a0 = (2 * PI * i / segments).toFloat()
            val a1 = (2 * PI * (i + 1) / segments).toFloat()
            triangle(
                c, Vec3(cx + rx * cos(a1), y, cz + rz * sin(a1)), Vec3(cx + rx * cos(a0), y, cz + rz * sin(a0)),
                color, emissive, Vec3.UP
            )
        }
    }

    /** Persegi datar sejajar sumbu (jalan, marka, petak lantai). */
    fun flat(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, color: Rgb, emissive: Float = 0f) {
        quad(Vec3(x0, y, z1), Vec3(x1, y, z1), Vec3(x1, y, z0), Vec3(x0, y, z0), color, emissive)
    }

    /**
     * Elipsoid dengan normal halus per vertex (mahkota pohon, kepala, bahu). [vMax] < 1 membuat tudung
     * bagian atas saja (rambut).
     */
    fun sphere(
        cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, stacks: Int, slices: Int,
        color: Rgb, emissive: Float = 0f, vMax: Float = 1f
    ) {
        fun v(i: Int) = PI.toFloat() * vMax * i / stacks
        fun u(j: Int) = 2 * PI.toFloat() * j / slices
        fun p(i: Int, j: Int) = Vec3(cx + rx * sin(v(i)) * cos(u(j)), cy + ry * cos(v(i)), cz + rz * sin(v(i)) * sin(u(j)))
        fun n(i: Int, j: Int) = Vec3(sin(v(i)) * cos(u(j)) / rx, cos(v(i)) / ry, sin(v(i)) * sin(u(j)) / rz).normalized()
        for (i in 0 until stacks) for (j in 0 until slices) {
            val top = color * (0.82f + 0.18f * (1f - i.toFloat() / stacks))
            val low = color * (0.82f + 0.18f * (1f - (i + 1f) / stacks))
            if (i > 0) {
                vertex(p(i, j), n(i, j), top, emissive); vertex(p(i, j + 1), n(i, j + 1), top, emissive)
                vertex(p(i + 1, j + 1), n(i + 1, j + 1), low, emissive)
            }
            if (i < stacks - 1 || vMax < 1f) {
                vertex(p(i, j), n(i, j), top, emissive); vertex(p(i + 1, j + 1), n(i + 1, j + 1), low, emissive)
                vertex(p(i + 1, j), n(i + 1, j), low, emissive)
            }
        }
    }

    /**
     * Tabung berpenampang elips dengan normal halus (kaki, badan, lengan). Jari-jari bawah (rx0, rz0)
     * di y0 dan atas (rx1, rz1) di y1; [colorTop] memberi gradasi.
     */
    fun tube(
        cx: Float, cz: Float, rx0: Float, rz0: Float, y0: Float, rx1: Float, rz1: Float, y1: Float,
        sides: Int, color: Rgb, colorTop: Rgb = color, capTop: Boolean = true, emissive: Float = 0f
    ) {
        val slope = ((rx0 + rz0) - (rx1 + rz1)) * 0.5f / (y1 - y0)
        fun ang(i: Int) = (2 * PI * i / sides).toFloat()
        fun nrm(a: Float): Vec3 {
            val h = Vec3(cos(a) / (rx0 + rx1), 0f, sin(a) / (rz0 + rz1)).normalized()
            return Vec3(h.x, slope, h.z).normalized()
        }
        for (i in 0 until sides) {
            val a0 = ang(i)
            val a1 = ang(i + 1)
            val b0 = Vec3(cx + cos(a0) * rx0, y0, cz + sin(a0) * rz0)
            val b1 = Vec3(cx + cos(a1) * rx0, y0, cz + sin(a1) * rz0)
            val t0 = Vec3(cx + cos(a0) * rx1, y1, cz + sin(a0) * rz1)
            val t1 = Vec3(cx + cos(a1) * rx1, y1, cz + sin(a1) * rz1)
            val n0 = nrm(a0)
            val n1 = nrm(a1)
            vertex(b1, n1, color, emissive); vertex(b0, n0, color, emissive); vertex(t0, n0, colorTop, emissive)
            vertex(b1, n1, color, emissive); vertex(t0, n0, colorTop, emissive); vertex(t1, n1, colorTop, emissive)
            if (capTop) triangle(Vec3(cx, y1, cz), t1, t0, colorTop, emissive, Vec3.UP)
        }
    }

    /** Bayangan lembut di bawah kaki, supaya objek menapak walau peta bayangan venue terlalu kasar. */
    fun contactShadow(rx: Float, rz: Float, strength: Float, sides: Int = 12) = with(Mat.CONTACT) {
        val y = 0.012f
        fun edge(i: Int): Vec3 { val a = (2 * PI * i / sides).toFloat(); return Vec3(cos(a) * rx, y, sin(a) * rz) }
        for (i in 0 until sides) {
            shade(Vec3(0f, y, 0f), strength); shade(edge(i + 1), 0f); shade(edge(i), 0f)
        }
    }

    fun shade(p: Vec3, strength: Float) = vertex(p, Vec3.UP, Rgb(0f, 0f, 0f), strength)

    /** Segitiga dengan normal dan warna per vertex (permukaan halus). */
    fun smooth(a: Vec3, na: Vec3, ca: Rgb, b: Vec3, nb: Vec3, cb: Rgb, c: Vec3, nc: Vec3, cc: Rgb) {
        vertex(a, na, ca, 0f); vertex(b, nb, cb, 0f); vertex(c, nc, cc, 0f)
    }

    /** Panel LED a-b-c-d (kiri bawah berlawanan jarum jam); [uv] = u0, v0, u1, v1 pada gambar layar. */
    fun screenQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, mat: Float, u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f) {
        val n = (b - a).cross(c - a).normalized()
        with(mat) {
            vertex(a, n, Rgb(u0, v0, 0f), 1f); vertex(b, n, Rgb(u1, v0, 0f), 1f); vertex(c, n, Rgb(u1, v1, 0f), 1f)
            vertex(a, n, Rgb(u0, v0, 0f), 1f); vertex(c, n, Rgb(u1, v1, 0f), 1f); vertex(d, n, Rgb(u0, v1, 0f), 1f)
        }
    }

    /**
     * Berkas lampu: kerucut terpancung dengan normal halus. Emissive berisi jarak dari lampu
     * (1 di lampu, 0 di ujung) supaya shader bisa memudarkannya di sepanjang berkas.
     */
    fun lightCone(from: Vec3, to: Vec3, r0: Float, r1: Float, color: Rgb, sides: Int = 14, steps: Int = 4) {
        val dir = (to - from).normalized()
        var side = dir.cross(Vec3.UP)
        side = if (side.length() < 1e-3f) Vec3(1f, 0f, 0f) else side.normalized()
        val up = side.cross(dir).normalized()
        fun radial(i: Int): Vec3 {
            val a = (2 * PI * i / sides).toFloat()
            return side * cos(a) + up * sin(a)
        }
        for (s in 0 until steps) {
            val t0 = s / steps.toFloat()
            val t1 = (s + 1) / steps.toFloat()
            val c0 = from + (to - from) * t0
            val c1 = from + (to - from) * t1
            val q0 = r0 + (r1 - r0) * t0
            val q1 = r0 + (r1 - r0) * t1
            for (i in 0 until sides) {
                val n0 = radial(i)
                val n1 = radial(i + 1)
                vertex(c0 + n0 * q0, n0, color, 1f - t0); vertex(c0 + n1 * q0, n1, color, 1f - t0); vertex(c1 + n1 * q1, n1, color, 1f - t1)
                vertex(c0 + n0 * q0, n0, color, 1f - t0); vertex(c1 + n1 * q1, n1, color, 1f - t1); vertex(c1 + n0 * q1, n0, color, 1f - t1)
            }
        }
    }

    companion object {
        const val STRIDE = 11
    }
}

/**
 * Kumpulan instance dari satu mesh template (kursi, penonton, pohon, mobil). Data per instance:
 * x, y, z, yaw, r, g, b, skala. Bagian template berwarna putih murni diwarnai oleh warna instance.
 */
class InstanceBatch(val template: FloatArray) {
    private val buf = FloatList(1 shl 12)
    val count get() = buf.size / STRIDE
    fun toArray(): FloatArray = buf.toArray()

    fun add(p: Vec3, yaw: Float, color: Rgb, scale: Float = 1f) {
        buf.add(p.x); buf.add(p.y); buf.add(p.z); buf.add(yaw)
        buf.add(color.r); buf.add(color.g); buf.add(color.b); buf.add(scale)
    }

    /**
     * Tingkat rincian menurut jarak dari [eye]: di bawah [radius] meter memakai model rinci [near] (dibagi
     * bergiliran), di atas [farRadius] memakai model sederhana [simple], di antaranya template batch ini.
     * Menjaga jumlah segitiga tetap wajar untuk belasan ribu kursi.
     */
    fun split(
        eye: Vec3, radius: Float, near: List<FloatArray>, farRadius: Float = Float.MAX_VALUE, simple: FloatArray = template
    ): List<InstanceBatch> {
        val middle = InstanceBatch(template)
        val far = InstanceBatch(simple)
        val close = near.map { InstanceBatch(it) }
        val data = toArray()
        for (i in 0 until count) {
            val o = i * STRIDE
            val p = Vec3(data[o], data[o + 1], data[o + 2])
            val distance = (p - eye).length()
            val target = when {
                distance < radius && close.isNotEmpty() -> close[(i * 7 + i / 3) % close.size]
                distance > farRadius -> far
                else -> middle
            }
            target.add(p, data[o + 3], Rgb(data[o + 4], data[o + 5], data[o + 6]), data[o + 7])
        }
        return (listOf(middle, far) + close).filter { it.count > 0 }
    }

    /**
     * Ganti tiap instance dengan orang nyata dari [people]: rinci di bawah [near] meter dari [eye], sedang
     * sampai [mid] meter, dan ringan di luar itu.
     */
    fun asPeople(people: List<PeopleAsset.Person>, eye: Vec3, near: Float, mid: Float): List<InstanceBatch> {
        val batches = HashMap<FloatArray, InstanceBatch>()          // kunci identitas: satu batch per mesh
        val data = toArray()
        for (i in 0 until count) {
            val o = i * STRIDE
            val p = Vec3(data[o], data[o + 1], data[o + 2])
            val who = if (data[o + 7] == PERFORMER_SCALE) PeopleAsset.performer(people, i) else PeopleAsset.pick(people, i)
            val distance = (p - eye).length()
            val mesh = if (distance < near) who.near else if (distance < mid) who.mid else who.far
            batches.getOrPut(mesh) { InstanceBatch(mesh) }.add(p, data[o + 3], Rgb(data[o + 4], data[o + 5], data[o + 6]), data[o + 7])
        }
        return batches.values.toList()
    }

    companion object {
        const val STRIDE = 8
        /** Skala khusus penanda musisi di panggung (penonton memakai 0,9-1,1 acak). */
        const val PERFORMER_SCALE = 1.0625f
    }
}
