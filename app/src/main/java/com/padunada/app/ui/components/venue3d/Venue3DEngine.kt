package com.padunada.app.ui.components.venue3d

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Matematika bersama untuk denah 3D: vektor, pose kamera, jalur terbang kamera, proyeksi CPU
 * (untuk label dan ketukan) yang identik dengan matriks GPU di [CameraMatrices], serta uji sinar.
 * Satuan dunia: meter; x ke kanan, y ke atas, z menjauhi panggung.
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun length() = sqrt(dot(this))
    fun normalized(): Vec3 {
        val l = length()
        return if (l < 1e-6f) this else this * (1f / l)
    }

    companion object {
        val UP = Vec3(0f, 1f, 0f)
        val ZERO = Vec3(0f, 0f, 0f)
    }
}

fun lerp(a: Vec3, b: Vec3, t: Float) = a + (b - a) * t
fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
fun smoothstep(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

data class CameraPose(val eye: Vec3, val target: Vec3, val fovDeg: Float = 50f) {
    /** Putar kamera mengelilingi target (mode orbit). */
    fun orbit(yawRad: Float, pitchRad: Float): CameraPose {
        val rotated = rotate(eye - target, yawRad, pitchRad, minPitch = 0.10f, maxPitch = 1.45f)
        return copy(eye = target + rotated)
    }

    /** Putar arah pandang dari posisi mata tetap (mode POV). */
    fun look(yawRad: Float, pitchRad: Float): CameraPose {
        val rotated = rotate(target - eye, yawRad, pitchRad, minPitch = -0.9f, maxPitch = 0.9f)
        return copy(target = eye + rotated)
    }

    fun zoom(factor: Float, minDistance: Float, maxDistance: Float): CameraPose {
        val offset = eye - target
        val d = offset.length().coerceAtLeast(0.001f)
        val newD = (d * factor).coerceIn(minDistance, maxDistance)
        return copy(eye = target + offset * (newD / d))
    }

    private fun rotate(v: Vec3, yaw: Float, pitchDelta: Float, minPitch: Float, maxPitch: Float): Vec3 {
        val len = v.length()
        val horiz = sqrt(v.x * v.x + v.z * v.z)
        val p = (atan2(v.y, horiz) + pitchDelta).coerceIn(minPitch, maxPitch)
        val y = atan2(v.x, v.z) + yaw
        return Vec3(sin(y) * cos(p) * len, sin(p) * len, cos(y) * cos(p) * len)
    }

    companion object {
        /** Kamera di sekitar [target] dari arah horizontal [yawRad] (0 = dari +z) dengan sudut [pitchRad]. */
        fun around(target: Vec3, yawRad: Float, pitchRad: Float, distance: Float, fovDeg: Float = 50f) =
            CameraPose(
                eye = target + Vec3(
                    sin(yawRad) * cos(pitchRad) * distance,
                    sin(pitchRad) * distance,
                    cos(yawRad) * cos(pitchRad) * distance
                ),
                target = target,
                fovDeg = fovDeg
            )

        /** Sudut horizontal dari [to] menuju [from] (konvensi [around]). */
        fun yawFrom(from: Vec3, to: Vec3): Float = atan2(from.x - to.x, from.z - to.z)
    }
}

/**
 * Jalur terbang kamera: kurva Catmull-Rom dari posisi awal, naik tinggi di tengah, turun ke belakang
 * tujuan, lalu masuk ke posisi akhir. Titik pandang berpindah halus (smoothstep), FOV ikut berubah.
 */
class CameraFlight(private val from: CameraPose, private val to: CameraPose, lift: Float, approach: Float) {
    private val points: List<Vec3>

    init {
        val p0 = from.eye
        val p3 = to.eye
        val mid = lerp(p0, p3, 0.35f)
        val p1 = Vec3(mid.x, max(p0.y, p3.y) + lift, mid.z)
        // Titik "di belakang" tujuan: mundur dari arah pandang akhir agar kamera masuk dengan lurus.
        val backDir = (to.eye - to.target).normalized()
        val p2 = to.eye + backDir * approach + Vec3(0f, approach * 0.4f, 0f)
        points = listOf(p0, p0, p1, p2, p3, p3)
    }

    fun at(t: Float): CameraPose {
        val tt = t.coerceIn(0f, 1f)
        val segs = points.size - 3
        val f = tt * segs
        val i = min(f.toInt(), segs - 1)
        val u = f - i
        val eye = catmullRom(points[i], points[i + 1], points[i + 2], points[i + 3], u)
        val look = lerp(from.target, to.target, smoothstep(0.1f, 0.85f, tt))
        val fov = lerpF(from.fovDeg, to.fovDeg, smoothstep(0.3f, 1f, tt))
        return CameraPose(eye, look, fov)
    }

    private fun catmullRom(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: Float): Vec3 {
        val t2 = t * t
        val t3 = t2 * t
        fun c(a: Float, b: Float, c: Float, d: Float) =
            0.5f * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3)
        return Vec3(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y), c(p0.z, p1.z, p2.z, p3.z))
    }
}

/** Proyeksi CPU yang sama persis dengan matriks GPU; FOV berlaku di sisi layar terpendek. */
class Projector(val pose: CameraPose, val width: Float, val height: Float) {
    val forward = (pose.target - pose.eye).normalized()
    val right: Vec3
    val up: Vec3
    val focal: Float = (min(width, height) / 2f) / tan((pose.fovDeg * PI / 360.0).toFloat())

    init {
        var r = forward.cross(Vec3.UP)
        if (r.length() < 1e-4f) r = Vec3(1f, 0f, 0f)
        right = r.normalized()
        up = right.cross(forward)
    }

    fun toCamera(p: Vec3): Vec3 {
        val v = p - pose.eye
        return Vec3(v.dot(right), v.dot(up), v.dot(forward))
    }

    /** Titik layar, atau null bila di belakang kamera. */
    fun project(p: Vec3): Offset? {
        val c = toCamera(p)
        if (c.z < NEAR_PLANE) return null
        return Offset(width / 2f + c.x * focal / c.z, height / 2f - c.y * focal / c.z)
    }

    /** Arah sinar dunia yang melewati titik layar. */
    fun ray(screen: Offset): Vec3 =
        (forward + right * ((screen.x - width / 2f) / focal) + up * (-(screen.y - height / 2f) / focal)).normalized()

    companion object {
        const val NEAR_PLANE = 0.25f
        const val FAR_PLANE = 3000f
    }
}

/** Matriks view-proyeksi GPU (column-major) yang konsisten dengan [Projector]. */
object CameraMatrices {
    fun viewProjection(pose: CameraPose, width: Float, height: Float, out: FloatArray = FloatArray(16)): FloatArray {
        val p = Projector(pose, width, height)
        val sx = p.focal / (width / 2f)
        val sy = p.focal / (height / 2f)
        // Bidang dekat mengikuti jarak kamera: presisi depth cukup untuk lantai berlapis tipis di kejauhan,
        // tetapi tetap dekat saat POV di kursi.
        val n = ((pose.target - pose.eye).length() * 0.01f).coerceIn(Projector.NEAR_PLANE, 2.5f)
        val f = Projector.FAR_PLANE
        // View: baris = right, up, -forward (kamera melihat ke -z di ruang kamera GL).
        val r = p.right
        val u = p.up
        val fw = p.forward
        val e = pose.eye
        val view = floatArrayOf(
            r.x, u.x, -fw.x, 0f,
            r.y, u.y, -fw.y, 0f,
            r.z, u.z, -fw.z, 0f,
            -r.dot(e), -u.dot(e), fw.dot(e), 1f
        )
        val proj = floatArrayOf(
            sx, 0f, 0f, 0f,
            0f, sy, 0f, 0f,
            0f, 0f, (f + n) / (n - f), -1f,
            0f, 0f, 2f * f * n / (n - f), 0f
        )
        multiply(proj, view, out)
        return out
    }

    private fun multiply(a: FloatArray, b: FloatArray, out: FloatArray) {
        for (col in 0 until 4) for (row in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + row] * b[col * 4 + k]
            out[col * 4 + row] = s
        }
    }
}

data class Aabb(val min: Vec3, val max: Vec3) {
    /** Jarak sinar ke kotak, atau null bila meleset. */
    fun intersect(origin: Vec3, dir: Vec3): Float? {
        var tMin = 0f
        var tMax = Float.MAX_VALUE
        val o = floatArrayOf(origin.x, origin.y, origin.z)
        val d = floatArrayOf(dir.x, dir.y, dir.z)
        val lo = floatArrayOf(min.x, min.y, min.z)
        val hi = floatArrayOf(max.x, max.y, max.z)
        for (i in 0 until 3) {
            if (kotlin.math.abs(d[i]) < 1e-8f) {
                if (o[i] < lo[i] || o[i] > hi[i]) return null
            } else {
                var t1 = (lo[i] - o[i]) / d[i]
                var t2 = (hi[i] - o[i]) / d[i]
                if (t1 > t2) t1 = t2.also { t2 = t1 }
                tMin = max(tMin, t1)
                tMax = min(tMax, t2)
                if (tMin > tMax) return null
            }
        }
        return tMin
    }
}

/** Jarak sinar ke bola, atau null bila meleset. */
fun raySphere(origin: Vec3, dir: Vec3, center: Vec3, radius: Float): Float? {
    val oc = origin - center
    val b = oc.dot(dir)
    val c = oc.dot(oc) - radius * radius
    val disc = b * b - c
    if (disc < 0f) return null
    val t = -b - sqrt(disc)
    return if (t >= 0f) t else null
}
