package com.padunada.app.ui.components.venue3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Model rinci untuk benda di dekat kamera POV (kursi, penonton) dan meja tamu: tepi membulat dan normal halus.
 * Yang jauh tetap memakai [Templates] yang ringan, lihat [InstanceBatch.split].
 */
object HeroTemplates {
    /** Kursi arena menghadap -z: bantalan membulat, sandaran rebah bercangkang, dan sandaran lengan. */
    val seat: FloatArray by lazy {
        val frame = Rgb.hex(0x1D1F23)
        val shell = Rgb.TINT * 0.80f
        val tilt = 0.17f
        val back = Vec3(0f, cos(tilt), sin(tilt))
        MeshBuilder().apply {
            with(Mat.ROUGH) {
                slab(Vec3(0f, 0.45f, -0.02f), Vec3(1f, 0f, 0f), Vec3(0f, 0.05f, -1f).normalized(), 0.46f, 0.44f, 0.10f, 0.09f, 0.035f, Rgb.TINT)
                slab(Vec3(0f, 0.73f, 0.185f), Vec3(-1f, 0f, 0f), back, 0.47f, 0.56f, 0.075f, 0.13f, 0.03f, Rgb.TINT)
                // Jahitan bantal: panel tengah sedikit menonjol.
                slab(Vec3(0f, 0.72f, 0.148f), Vec3(-1f, 0f, 0f), back, 0.33f, 0.40f, 0.03f, 0.08f, 0.012f, Rgb.TINT * 0.93f)
            }
            with(Mat.GLOSSY) {
                slab(Vec3(0f, 0.71f, 0.235f), Vec3(1f, 0f, 0f), back, 0.485f, 0.60f, 0.03f, 0.135f, 0.012f, shell)
                slab(Vec3(0f, 0.385f, -0.01f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), 0.44f, 0.42f, 0.04f, 0.08f, 0.012f, shell)
            }
            for (x in listOf(-0.27f, 0.27f)) {
                slab(Vec3(x, 0.625f, 0.0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), 0.062f, 0.36f, 0.035f, 0.030f, 0.012f, frame)
                slab(Vec3(x, 0.47f, 0.05f), Vec3(0f, 0f, 1f), Vec3(0f, 1f, 0f), 0.20f, 0.32f, 0.03f, 0.05f, 0.010f, frame)
            }
            tube(0f, 0.04f, 0.045f, 0.045f, 0f, 0.035f, 0.035f, 0.37f, 14, frame)
            tube(0f, 0.04f, 0.11f, 0.09f, 0f, 0.10f, 0.08f, 0.02f, 20, frame)
        }.toArray()
    }

    /** Penonton menghadap -z: 0 = santai, 1 = satu tangan terangkat, 2 = merekam dengan ponsel. */
    val people: List<FloatArray> by lazy { List(3) { person(it) } }

    /** Penonton jarak sedang: model biasa ditambah bayangan sentuh. */
    val crowd: FloatArray by lazy { MeshBuilder().apply { contactShadow(0.36f, 0.32f, 0.80f) }.toArray() + Templates.person }

    /** Penonton jarak jauh, sekitar sepertiga segitiga model biasa. */
    val crowdFar: FloatArray by lazy {
        MeshBuilder().apply {
            loft(listOf(floatArrayOf(0f, 0.135f, 0.095f, 0f), floatArrayOf(0.45f, 0.140f, 0.085f, 0f), floatArrayOf(0.88f, 0.168f, 0.110f, 0f)), 6, Rgb.hex(0x15161B), Rgb.hex(0x1F222A))
            loft(
                listOf(floatArrayOf(0.82f, 0.215f, 0.115f, 0f), floatArrayOf(1.22f, 0.245f, 0.120f, 0f), floatArrayOf(1.39f, 0.215f, 0.100f, 0f), floatArrayOf(1.46f, 0.055f, 0.055f, 0f)),
                8, Rgb.TINT * 0.82f, Rgb.TINT
            )
            sphere(0f, 1.60f, -0.006f, 0.078f, 0.125f, 0.095f, 4, 6, Palette.Skin * 0.9f)
            sphere(0f, 1.625f, 0.018f, 0.090f, 0.120f, 0.100f, 4, 6, Rgb.hex(0x16110F), vMax = 0.55f)
        }.toArray()
    }

    private fun person(pose: Int): FloatArray {
        val pants = Rgb.hex(if (pose == 1) 0x20242E else 0x1A1C22)
        val hair = Rgb.hex(if (pose == 2) 0x2A1C15 else 0x16110F)
        val skin = Palette.Skin * (if (pose == 1) 0.80f else 0.92f)
        val sleeve = Rgb.TINT * 0.94f
        return MeshBuilder().apply {
            contactShadow(0.36f, 0.32f, 0.80f)
            for (sg in listOf(-1f, 1f)) {
                limb(
                    listOf(Vec3(sg * 0.076f, 0.86f, 0f), Vec3(sg * 0.090f, 0.70f, -0.005f), Vec3(sg * 0.10f, 0.49f, -0.012f), Vec3(sg * 0.105f, 0.30f, 0.012f), Vec3(sg * 0.108f, 0.075f, 0.022f)),
                    floatArrayOf(0.084f, 0.080f, 0.062f, 0.058f, 0.047f), pants, 9
                )
                sphere(sg * 0.11f, 0.045f, -0.035f, 0.048f, 0.048f, 0.125f, 5, 9, Rgb.hex(0x17171A))
            }
            // Badan: pinggul, pinggang, dada, bahu, pangkal leher.
            loft(
                listOf(
                    floatArrayOf(0.79f, 0.186f, 0.120f, 0f), floatArrayOf(0.90f, 0.180f, 0.119f, 0f), floatArrayOf(1.03f, 0.158f, 0.104f, 0.002f),
                    floatArrayOf(1.20f, 0.182f, 0.116f, -0.004f), floatArrayOf(1.33f, 0.196f, 0.108f, 0f), floatArrayOf(1.395f, 0.172f, 0.092f, 0.006f),
                    floatArrayOf(1.435f, 0.110f, 0.074f, 0.008f), floatArrayOf(1.45f, 0.066f, 0.060f, 0.008f)
                ), 14, Rgb.TINT * 0.82f, Rgb.TINT
            )
            // Leher, kepala, telinga, dan rambut.
            limb(listOf(Vec3(0f, 1.42f, 0.010f), Vec3(0f, 1.52f, 0f)), floatArrayOf(0.052f, 0.048f), skin * 0.86f, 9)
            sphere(0f, 1.615f, -0.006f, 0.076f, 0.112f, 0.092f, 9, 12, skin)
            sphere(0f, 1.555f, -0.030f, 0.056f, 0.055f, 0.058f, 5, 9, skin * 0.97f)
            for (sg in listOf(-1f, 1f)) sphere(sg * 0.077f, 1.605f, 0.006f, 0.012f, 0.028f, 0.018f, 4, 6, skin * 0.9f)
            for (sg in listOf(-1f, 1f)) {
                sphere(sg * 0.030f, 1.622f, -0.090f, 0.0125f, 0.0075f, 0.007f, 4, 6, Rgb.hex(0x120E0D))
                sphere(sg * 0.031f, 1.643f, -0.088f, 0.017f, 0.0035f, 0.008f, 4, 6, hair)
            }
            sphere(0f, 1.596f, -0.097f, 0.011f, 0.022f, 0.013f, 4, 6, skin * 0.98f)
            sphere(0f, 1.562f, -0.086f, 0.021f, 0.006f, 0.008f, 4, 6, Rgb.hex(0x7E3F38))
            sphere(0f, 1.650f, 0.004f, 0.087f, 0.100f, 0.106f, 7, 12, hair, vMax = 0.45f)
            sphere(0f, 1.610f, 0.036f, 0.083f, 0.108f, 0.078f, 7, 12, hair)
            if (pose == 2) limb(listOf(Vec3(0f, 1.60f, 0.052f), Vec3(0f, 1.50f, 0.066f), Vec3(0f, 1.41f, 0.074f)), floatArrayOf(0.080f, 0.076f, 0.058f), hair, 9)
            for (sg in listOf(-1f, 1f)) {
                val shoulder = Vec3(sg * 0.182f, 1.355f, 0.002f)
                val up = pose == 2 || (pose == 1 && sg > 0f)
                val elbow = when {
                    pose == 2 -> Vec3(sg * 0.215f, 1.24f, -0.225f)
                    up -> Vec3(sg * 0.27f, 1.56f, -0.10f)
                    else -> Vec3(sg * 0.232f, 1.085f, 0.022f)
                }
                val hand = when {
                    pose == 2 -> Vec3(sg * 0.060f, 1.50f, -0.335f)
                    up -> Vec3(sg * 0.235f, 1.83f, -0.13f)
                    else -> Vec3(sg * 0.222f, 0.845f, -0.055f)
                }
                val mid = shoulder + (elbow - shoulder) * 0.72f
                limb(listOf(shoulder, shoulder + (elbow - shoulder) * 0.4f, mid), floatArrayOf(0.066f, 0.060f, 0.057f), sleeve, 9)
                limb(listOf(mid, elbow, elbow + (hand - elbow) * 0.5f, hand), floatArrayOf(0.043f, 0.041f, 0.037f, 0.028f), skin, 8)
                val palm = hand + (hand - elbow).normalized() * 0.045f
                sphere(palm.x, palm.y, palm.z, 0.036f, 0.050f, 0.034f, 5, 8, skin)
            }
            if (pose == 2) {
                // Ponsel mendatar dengan layar menyala redup ke arah pemegangnya.
                box(-0.080f, 1.535f, -0.395f, 0.080f, 1.625f, -0.386f, Rgb.hex(0x101014), ao = 0f, bottom = true)
                quad(Vec3(-0.074f, 1.541f, -0.385f), Vec3(0.074f, 1.541f, -0.385f), Vec3(0.074f, 1.619f, -0.385f), Vec3(-0.074f, 1.619f, -0.385f), Rgb.hex(0x9A86C8), emissive = 0.6f)
            }
        }.toArray()
    }

    /** Meja bundar bertaplak dengan lilin dan empat kursi; bagian putih diwarnai warna instance. */
    val table: FloatArray by lazy {
        val chair = Rgb.hex(0x2A262B)
        MeshBuilder().apply {
            with(Mat.ROUGH) {
                loft(
                    listOf(
                        floatArrayOf(0.02f, 0.70f, 0.70f, 0f), floatArrayOf(0.35f, 0.655f, 0.655f, 0f), floatArrayOf(0.71f, 0.625f, 0.625f, 0f),
                        floatArrayOf(0.755f, 0.610f, 0.610f, 0f), floatArrayOf(0.765f, 0.560f, 0.560f, 0f), floatArrayOf(0.766f, 0.01f, 0.01f, 0f)
                    ), 24, Rgb.TINT * 0.62f, Rgb.TINT
                )
            }
            tube(0f, 0f, 0.045f, 0.045f, 0.766f, 0.040f, 0.040f, 0.86f, 10, Rgb.hex(0xFFB25E), emissive = 0.9f)
            for (k in 0 until 4) {
                val a = (k * PI / 2 + PI / 4).toFloat()
                val out = Vec3(cos(a), 0f, sin(a))
                val side = Vec3(-out.z, 0f, out.x)
                val c = out * 0.98f
                with(Mat.ROUGH) {
                    slab(c + Vec3(0f, 0.45f, 0f), side, out * -1f, 0.42f, 0.42f, 0.07f, 0.08f, 0.025f, chair)
                    slab(c + out * 0.20f + Vec3(0f, 0.74f, 0f), side * -1f, Vec3(out.x * 0.12f, 1f, out.z * 0.12f).normalized(), 0.42f, 0.50f, 0.045f, 0.12f, 0.018f, chair)
                }
                for (u in listOf(-0.17f, 0.17f)) for (w in listOf(-0.17f, 0.17f)) {
                    val p = c + side * u + out * w
                    tube(p.x, p.z, 0.014f, 0.014f, 0f, 0.016f, 0.016f, 0.42f, 5, chair * 0.7f, capTop = false)
                }
            }
        }.toArray()
    }

    // ---------------- Pembentuk permukaan halus ----------------

    private class Ring(val points: List<Vec3>, val normals: List<Vec3>, val color: Rgb)

    private fun MeshBuilder.skin(rings: List<Ring>) {
        for (r in 0 until rings.size - 1) {
            val a = rings[r]
            val b = rings[r + 1]
            val n = a.points.size
            for (i in 0 until n) {
                val j = (i + 1) % n
                smooth(a.points[i], a.normals[i], a.color, a.points[j], a.normals[j], a.color, b.points[j], b.normals[j], b.color)
                smooth(a.points[i], a.normals[i], a.color, b.points[j], b.normals[j], b.color, b.points[i], b.normals[i], b.color)
            }
        }
    }

    /** Penampang elips bertumpuk: tiap baris = y, jari-jari x, jari-jari z, pusat z. */
    private fun MeshBuilder.loft(rows: List<FloatArray>, sides: Int, low: Rgb, high: Rgb) {
        skin(rows.mapIndexed { r, row ->
            val p = rows[(r - 1).coerceAtLeast(0)]
            val q = rows[(r + 1).coerceAtMost(rows.size - 1)]
            val slope = -((q[1] + q[2]) - (p[1] + p[2])) * 0.5f / (q[0] - p[0]).coerceAtLeast(1e-3f)
            val angles = List(sides) { (2 * PI * it / sides).toFloat() }
            Ring(
                angles.map { Vec3(cos(it) * row[1], row[0], row[3] + sin(it) * row[2]) },
                angles.map { val h = Vec3(cos(it) / row[1], 0f, sin(it) / row[2]).normalized(); Vec3(h.x, slope, h.z).normalized() },
                low.mix(high, r / (rows.size - 1f))
            )
        })
    }

    /** Anggota badan: tabung mengikuti [path] dengan jari-jari berubah dan ujung membulat. */
    private fun MeshBuilder.limb(path: List<Vec3>, radii: FloatArray, color: Rgb, sides: Int) {
        val rings = ArrayList<Ring>()
        fun ring(c: Vec3, dir: Vec3, r: Float, lean: Float) {
            val ref = if (abs(dir.y) > 0.9f) Vec3(0f, 0f, 1f) else Vec3.UP
            val s = dir.cross(ref).normalized()
            val u = s.cross(dir)
            val radial = List(sides) { val a = (2 * PI * it / sides).toFloat(); s * cos(a) + u * sin(a) }
            rings += Ring(radial.map { c + it * r }, radial.map { (it + dir * lean).normalized() }, color)
        }
        val first = (path[1] - path[0]).normalized()
        val last = (path[path.size - 1] - path[path.size - 2]).normalized()
        val r0 = radii.first()
        val r1 = radii.last()
        ring(path[0] - first * r0, first, 0.001f, -4f)
        ring(path[0] - first * (r0 * 0.7f), first, r0 * 0.71f, -1f)
        path.forEachIndexed { i, p ->
            val dir = when (i) {
                0 -> first
                path.size - 1 -> last
                else -> ((path[i + 1] - p).normalized() + (p - path[i - 1]).normalized()).normalized()
            }
            ring(p, dir, radii[i], 0f)
        }
        ring(path.last() + last * (r1 * 0.7f), last, r1 * 0.71f, 1f)
        ring(path.last() + last * r1, last, 0.001f, 4f)
        skin(rings)
    }

    /**
     * Papan membulat: persegi [w] x [h] (sumbu [right], [up]) setebal [depth] dengan sudut [corner] dan
     * tepi [bevel]. Sisi depannya searah right x up.
     */
    private fun MeshBuilder.slab(center: Vec3, right: Vec3, up: Vec3, w: Float, h: Float, depth: Float, corner: Float, bevel: Float, color: Rgb) {
        val front = right.cross(up).normalized()
        val perCorner = 4
        fun ring(inset: Float, z: Float, lean: Float): Ring {
            val c = (corner - inset).coerceAtLeast(0.004f)
            val hx = w / 2 - inset - c
            val hy = h / 2 - inset - c
            val pts = ArrayList<Vec3>()
            val nrm = ArrayList<Vec3>()
            for (k in 0 until 4) {
                val cx = if (k == 0 || k == 3) hx else -hx
                val cy = if (k < 2) hy else -hy
                for (i in 0 until perCorner) {
                    val a = ((k + i / (perCorner - 1f)) * PI / 2).toFloat()
                    val d = right * cos(a) + up * sin(a)
                    pts += center + right * cx + up * cy + d * c + front * z
                    nrm += (d * (1f - abs(lean)) + front * lean).normalized()
                }
            }
            return Ring(pts, nrm, color)
        }
        val b = min(bevel, depth * 0.48f)
        val z = depth / 2
        val rings = listOf(
            ring(b, -z, -1f), ring(b * 0.3f, -z + b * 0.3f, -0.5f), ring(0f, -z + b, 0f),
            ring(0f, z - b, 0f), ring(b * 0.3f, z - b * 0.3f, 0.5f), ring(b, z, 1f)
        )
        skin(rings)
        for ((ring, sg) in listOf(rings.first() to -1f, rings.last() to 1f)) {
            val c = center + front * (z * sg)
            for (i in ring.points.indices) {
                val j = (i + 1) % ring.points.size
                smooth(c, front * sg, color, ring.points[i], front * sg, color, ring.points[j], front * sg, color)
            }
        }
    }
}
