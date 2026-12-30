package com.padunada.app.ui.components.venue3d

import com.padunada.app.model.StageConfig
import com.padunada.app.model.VenueFamily
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Palet siang bergaya peta isometrik; aksen mengikuti warna merek Padunada. */
object Palette {
    val Sand = Rgb.hex(0xE9DFCB)
    val Pave = Rgb.hex(0xCFC8B9)
    val Grass = Rgb.hex(0x8FBC66)
    val GrassDark = Rgb.hex(0x7FAF58)
    val Road = Rgb.hex(0x8E8C88)
    val RoadLine = Rgb.hex(0xF6F2E6)
    val Water = Rgb.hex(0x6FA7AE)
    val WaterDeep = Rgb.hex(0x4F8E98)
    val Trunk = Rgb.hex(0x7A5A3A)
    val Wall = Rgb.hex(0xF1EBE0)
    val Roof = Rgb.hex(0x0B3D3B)
    val RoofLight = Rgb.hex(0x7FB3B8)
    val Concrete = Rgb.hex(0xC8CDCB)
    val ConcreteDark = Rgb.hex(0xA3ABA9)
    val Facade = Rgb.hex(0xF4F1EA)
    val Steel = Rgb.hex(0x9AA3A2)
    val Charcoal = Rgb.hex(0x1F1D2B)
    val StageTop = Rgb.hex(0x2E2D35)
    val Orange = Rgb.hex(0xFF7A00)
    val Teal = Rgb.hex(0x0B3D3B)
    val TealLight = Rgb.hex(0x7FB3B8)
    val Cream = Rgb.hex(0xFFF8EF)
    val Maroon = Rgb.hex(0x6B2E33)
    val Carpet = Rgb.hex(0x8A3A3F)
    val Wood = Rgb.hex(0xC79A63)
    val Gold = Rgb.hex(0xC9A45C)
    val Skin = Rgb.hex(0xC68B59)

    // Status kursi/zona (selaras dengan legenda 2D).
    val SeatAvailable = Rgb.hex(0x4FA3AB)
    val ZoneAvailable = Rgb.hex(0x7FB3B8)
    val Selected = Rgb.hex(0xFF7A00)
    val Sold = Rgb.hex(0x2B2A33)
    val Wheelchair = Rgb.hex(0x1D4ED8)
    val Restricted = Rgb.hex(0xD99A3A)
    val OutsideBlock = Rgb.hex(0x93A2A1)
    val HouseSeat = Rgb.hex(0x465467)
    val Closed = Rgb.hex(0x50565C)
}

/** Template mesh untuk instance. Bagian putih murni diwarnai warna instance. */
object Templates {
    val seat: FloatArray by lazy {
        // Kursi menghadap -z. Abu-abu netral > 0.5 ikut diwarnai status (lebih gelap = cangkang belakang).
        val frame = Rgb.hex(0x33383B)
        val shell = Rgb.TINT * 0.58f
        MeshBuilder().apply {
            tube(0f, 0.02f, 0.05f, 0.05f, 0f, 0.04f, 0.04f, 0.36f, 6, frame)
            box(-0.2f, 0.33f, -0.2f, 0.2f, 0.37f, 0.18f, frame, ao = 0f)
            with(Mat.ROUGH) {
                // Dudukan berbantal: dasar + bantal sedikit menjorok dengan bibir depan membulat.
                box(-0.22f, 0.37f, -0.21f, 0.22f, 0.43f, 0.18f, Rgb.TINT * 0.86f, ao = 0f)
                box(-0.205f, 0.43f, -0.2f, 0.205f, 0.47f, 0.16f, Rgb.TINT, ao = 0f)
                tube(0f, -0.2f, 0.205f, 0.03f, 0.37f, 0.205f, 0.035f, 0.465f, 8, Rgb.TINT * 0.9f)
                // Sandaran sedikit rebah (dua tingkat) dengan bantal punggung.
                box(-0.215f, 0.46f, 0.15f, 0.215f, 0.72f, 0.21f, Rgb.TINT, ao = 0f)
                box(-0.21f, 0.7f, 0.18f, 0.21f, 0.92f, 0.24f, Rgb.TINT, ao = 0f)
                tube(0f, 0.21f, 0.21f, 0.035f, 0.9f, 0.18f, 0.03f, 0.95f, 8, Rgb.TINT)
            }
            with(Mat.GLOSSY) {
                // Cangkang plastik belakang (terlihat dari baris di belakangnya).
                box(-0.225f, 0.42f, 0.21f, 0.225f, 0.9f, 0.255f, shell, ao = 0f)
            }
            // Sandaran lengan dengan topi kayu gelap.
            for (x in listOf(-0.25f, 0.25f)) {
                box(x - 0.018f, 0.33f, -0.1f, x + 0.018f, 0.6f, 0.16f, frame, ao = 0f)
                box(x - 0.032f, 0.6f, -0.2f, x + 0.032f, 0.635f, 0.18f, Rgb.hex(0x4A3A2E), ao = 0f)
            }
        }.toArray()
    }
    /** Kursi sederhana untuk jarak jauh (belasan ribu kursi stadion). */
    val seatFar: FloatArray by lazy {
        MeshBuilder().apply {
            with(Mat.ROUGH) {
                box(-0.225f, 0.33f, -0.21f, 0.225f, 0.47f, 0.18f, Rgb.TINT * 0.9f, ao = 0.2f)
                // Sandaran: sisi depan berkain, sisi lain segelap cangkang [seat] supaya peralihannya tidak terlihat.
                val x = 0.225f
                val (y0, y1) = 0.42f to 0.94f
                val (z0, z1) = 0.16f to 0.25f
                quad(Vec3(x, y0, z0), Vec3(-x, y0, z0), Vec3(-x, y1, z0), Vec3(x, y1, z0), Rgb.TINT * 0.76f, 0f, Rgb.TINT * 0.95f)
                quad(Vec3(-x, y1, z1), Vec3(x, y1, z1), Vec3(x, y1, z0), Vec3(-x, y1, z0), Rgb.TINT * 0.72f)
                quad(Vec3(-x, y0, z1), Vec3(x, y0, z1), Vec3(x, y1, z1), Vec3(-x, y1, z1), Rgb.TINT * 0.56f)
                quad(Vec3(-x, y0, z0), Vec3(-x, y0, z1), Vec3(-x, y1, z1), Vec3(-x, y1, z0), Rgb.TINT * 0.66f)
                quad(Vec3(x, y0, z1), Vec3(x, y0, z0), Vec3(x, y1, z0), Vec3(x, y1, z1), Rgb.TINT * 0.66f)
            }
        }.toArray()
    }
    val person: FloatArray by lazy {
        // Menghadap -z. Bagian putih (baju) diwarnai warna instance.
        val pants = Rgb.hex(0x2C3440)
        val shoe = Rgb.hex(0x1C1C20)
        val hair = Rgb.hex(0x231B18)
        MeshBuilder().apply {
            for (x in listOf(-0.095f, 0.095f)) {
                box(x - 0.055f, 0f, -0.12f, x + 0.055f, 0.07f, 0.08f, shoe, ao = 0f)
                tube(x, 0f, 0.062f, 0.068f, 0.06f, 0.082f, 0.088f, 0.88f, 7, pants * 0.8f, pants, capTop = false)
            }
            sphere(0f, 0.86f, 0f, 0.185f, 0.09f, 0.12f, 3, 9, pants)
            with(Mat.MATTE) {
                tube(0f, 0f, 0.175f, 0.115f, 0.82f, 0.205f, 0.125f, 1.36f, 10, Rgb.TINT * 0.88f, Rgb.TINT, capTop = false)
                sphere(0f, 1.35f, 0f, 0.225f, 0.075f, 0.13f, 3, 10, Rgb.TINT)
                for (x in listOf(-0.235f, 0.235f)) {
                    tube(x, 0.01f, 0.052f, 0.052f, 1.02f, 0.062f, 0.066f, 1.37f, 6, Rgb.TINT * 0.9f, Rgb.TINT, capTop = false)
                    tube(x, 0f, 0.04f, 0.042f, 0.8f, 0.046f, 0.048f, 1.03f, 6, Palette.Skin * 0.85f, Palette.Skin, capTop = false)
                    sphere(x, 0.79f, -0.005f, 0.042f, 0.05f, 0.042f, 3, 6, Palette.Skin)
                }
            }
            tube(0f, 0f, 0.048f, 0.05f, 1.38f, 0.045f, 0.047f, 1.48f, 7, Palette.Skin * 0.85f, Palette.Skin, capTop = false)
            sphere(0f, 1.575f, -0.005f, 0.098f, 0.118f, 0.11f, 6, 10, Palette.Skin)
            sphere(0f, 1.6f, 0.008f, 0.106f, 0.11f, 0.116f, 4, 10, hair, vMax = 0.55f)
            sphere(0f, 1.56f, 0.045f, 0.095f, 0.1f, 0.08f, 4, 8, hair)
        }.toArray()
    }
    val tree: FloatArray by lazy {
        MeshBuilder().apply {
            cylinder(0f, 0f, 0.18f, 0f, 2f, 6, Palette.Trunk)
            with(Mat.FOLIAGE) {
                cone(0f, 0f, 1.7f, 1.4f, 4.3f, 9, Rgb.TINT)
                cone(0f, 0f, 1.25f, 3.0f, 5.6f, 9, Rgb.TINT)
            }
        }.toArray()
    }
    val roundTree: FloatArray by lazy {
        MeshBuilder().apply {
            cylinder(0f, 0f, 0.2f, 0f, 2.4f, 6, Palette.Trunk, radiusTop = 0.14f)
            with(Mat.FOLIAGE) {
                sphere(0f, 3.6f, 0f, 2.1f, 1.8f, 2.1f, 5, 8, Rgb.TINT)
                sphere(0.9f, 3.0f, 0.4f, 1.3f, 1.1f, 1.3f, 4, 7, Rgb.TINT)
                sphere(-0.8f, 3.1f, -0.5f, 1.2f, 1.0f, 1.2f, 4, 7, Rgb.TINT)
            }
        }.toArray()
    }
    val palm: FloatArray by lazy {
        MeshBuilder().apply {
            cylinder(0f, 0f, 0.17f, 0f, 6.2f, 6, Palette.Trunk, radiusTop = 0.11f)
            with(Mat.FOLIAGE) {
                for (k in 0 until 7) {
                    val a = (2 * PI * k / 7).toFloat()
                    val tip = Vec3(cos(a) * 2.6f, 5.4f, sin(a) * 2.6f)
                    val side = Vec3(-sin(a) * 0.45f, 0f, cos(a) * 0.45f)
                    quad(Vec3(0f, 6.3f, 0f) - side, Vec3(0f, 6.3f, 0f) + side, tip + side * 0.3f, tip - side * 0.3f, Rgb.TINT)
                }
            }
        }.toArray()
    }
    val car: FloatArray by lazy {
        MeshBuilder().apply {
            with(Mat.GLOSSY) { box(-0.9f, 0.3f, -2.1f, 0.9f, 0.95f, 2.1f, Rgb.TINT, ao = 0.25f) }
            with(Mat.GLASS) { box(-0.8f, 0.95f, -1.1f, 0.8f, 1.42f, 0.9f, Rgb.hex(0x33424A), ao = 0f) }
            for (z in listOf(-1.4f, 1.4f)) for (x in listOf(-0.92f, 0.78f)) {
                box(x, 0f, z - 0.32f, x + 0.14f, 0.6f, z + 0.32f, Rgb.hex(0x1E1E22), ao = 0f)
            }
        }.toArray()
    }
    val table: FloatArray by lazy {
        MeshBuilder().apply {
            cylinder(0f, 0f, 0.08f, 0f, 0.72f, 6, Palette.Steel)
            cylinder(0f, 0f, 0.62f, 0.72f, 0.77f, 12, Rgb.TINT)
            for (k in 0 until 4) {
                val a = (k * PI / 2).toFloat()
                val cx = cos(a) * 0.95f
                val cz = sin(a) * 0.95f
                box(cx - 0.2f, 0f, cz - 0.2f, cx + 0.2f, 0.46f, cz + 0.2f, Palette.Charcoal, ao = 0f)
            }
        }.toArray()
    }
    val tent: FloatArray by lazy {
        MeshBuilder().apply {
            box(-2.6f, 0f, -2.6f, -2.45f, 2.5f, -2.45f, Palette.Steel, ao = 0f)
            box(2.45f, 0f, 2.45f, 2.6f, 2.5f, 2.6f, Palette.Steel, ao = 0f)
            box(-2.6f, 0f, 2.45f, -2.45f, 2.5f, 2.6f, Palette.Steel, ao = 0f)
            box(2.45f, 0f, -2.6f, 2.6f, 2.5f, -2.45f, Palette.Steel, ao = 0f)
            cone(0f, 0f, 3.7f, 2.5f, 4.6f, 4, Rgb.TINT)
        }.toArray()
    }
}

/** Penerima instance pohon (memilih jenis pohon secara acak). */
interface TreeSink {
    fun add(p: Vec3, yaw: Float, color: Rgb, scale: Float = 1f)
}

/** Penjaga jarak antarorang: [claim] menolak titik yang lebih dekat dari [gap] meter ke titik sebelumnya. */
private class Spacing(private val gap: Float) {
    private val cells = HashMap<Pair<Int, Int>, ArrayList<Vec3>>()

    fun claim(p: Vec3): Boolean {
        val cx = kotlin.math.floor(p.x / gap).toInt()
        val cz = kotlin.math.floor(p.z / gap).toInt()
        for (i in -1..1) for (j in -1..1) cells[cx + i to cz + j]?.forEach { q ->
            if ((p.x - q.x) * (p.x - q.x) + (p.z - q.z) * (p.z - q.z) < gap * gap) return false
        }
        cells.getOrPut(cx to cz) { ArrayList() }.add(p)
        return true
    }
}

enum class BatchKind { SEATS, CROWD, TREES, ROUND_TREES, PALMS, CARS, TABLES, TENTS }

/**
 * Seluruh geometri venue. Bagian statis dibangun sekali per konser; warna kursi, lantai zona, dan
 * penonton dibangun ulang (murah) saat pilihan berubah.
 */
class VenueModel(
    val layout: VenueLayout,
    /** Mesh bagian tetap venue dari Blender ([VenueAsset]); null = semua dibuat prosedural. */
    asset: FloatArray? = null,
    /**
     * Rig konser untuk renderer 3D: layar LED bergambar, layar samping, dan berkas lampu mengipas.
     * false = geometri dasar yang diekspor ke Blender (`SceneExportTool`).
     */
    private val liveShow: Boolean = false
) {
    val staticMesh: FloatArray
    val beamMesh: FloatArray
    val staticBatches: Map<BatchKind, InstanceBatch>
    private val rnd = Random(layout.concert.id.hashCode().toLong())

    /** Batas lingkungan untuk kabut dan kamera. */
    val worldSpan: Float = max(layout.footprint.width, layout.footprint.depth)

    /** Ruang tertutup venue; saat kamera di dalamnya langit diganti langit-langit gelap. Null = terbuka. */
    val interior: Interior? = run {
        val w = layout.planW
        val d = layout.planD
        val room = FloorRect(-w / 2f - 1.5f, -d / 2f - 8f, w / 2f + 1.5f, d / 2f + 1.5f)
        when (layout.family) {
            VenueFamily.THEATER_AUDITORIUM -> Interior(room, 13f)
            VenueFamily.HALL_CONVENTION -> Interior(room, 14f)
            VenueFamily.BALLROOM_HOTEL -> Interior(room, 8f)
            VenueFamily.CLUB_INTIMATE -> Interior(room, 6f)
            VenueFamily.INDOOR_ARENA -> Interior(layout.footprint, (layout.tiers.lastOrNull()?.yTop ?: 10f) + 4f)
            else -> null
        }
    }

    data class Interior(val rect: FloorRect, val height: Float) {
        /** 0 = di luar/di atas ruang, 1 = di dalam; halus di dekat dinding dan atap. */
        fun factor(eye: Vec3): Float {
            val inside = min(min(eye.x - rect.x0, rect.x1 - eye.x), min(eye.z - rect.z0, rect.z1 - eye.z))
            return smoothstep(-1f, 3f, inside) * (1f - smoothstep(height - 1f, height + 3f, eye.y))
        }
    }

    // Dipakai saat init: harus dideklarasikan sebelum blok init.
    private val theme = ShowThemes.of(layout.concert.id)
    private val black = Rgb.hex(0x15151A)
    private val beamWhite = Rgb(0.80f, 0.88f, 1f)
    private val beamAmber = Rgb(1f, 0.62f, 0.28f)

    /** Cahaya tiap panggung untuk shader (diisi saat panggung dibuat). */
    val stageGlows = ArrayList<StageGlow>()
    /** Layar utama panggung ujung; kosong untuk panggung 360° yang layarnya melengkung. */
    val stageScreens = ArrayList<StageScreen>()

    init {
        val mb = MeshBuilder()
        val beams = MeshBuilder()
        val trees = InstanceBatch(Templates.tree)
        val roundTrees = InstanceBatch(Templates.roundTree)
        val palms = InstanceBatch(Templates.palm)
        val cars = InstanceBatch(Templates.car)
        val tents = InstanceBatch(Templates.tent)
        // Pohon: campuran cemara dan pohon rindang.
        val anyTree = object : TreeSink {
            override fun add(p: Vec3, yaw: Float, color: Rgb, scale: Float) {
                if (rnd.nextFloat() < 0.55f) roundTrees.add(p, yaw, color, scale) else trees.add(p, yaw, color, scale)
            }
        }
        mb.material = Mat.ROUGH
        if (usesAsset(asset)) {
            // Kota, kavling, arsitektur, dan struktur tribun dari Blender; di sini hanya tanah jauh.
            farGround(mb)
        } else {
            environment(mb, anyTree, palms, cars)
            shell(mb, tents, anyTree, palms)
            mb.material = Mat.ROUGH
            if (layout.isBowl) bowl(mb)
        }
        mb.material = Mat.ROUGH
        rakedPlatforms(mb)
        mb.material = Mat.MATTE
        stage(mb, beams)
        mb.material = Mat.ROUGH
        if (liveShow && layout.isBowl) eventFloor(mb)
        staticMesh = if (usesAsset(asset)) (if (liveShow && layout.isBowl) withoutPitch(asset!!) else asset!!) + mb.toArray() else mb.toArray()
        beamMesh = beams.toArray()
        staticBatches = mapOf(
            BatchKind.TREES to trees, BatchKind.ROUND_TREES to roundTrees, BatchKind.PALMS to palms,
            BatchKind.CARS to cars, BatchKind.TENTS to tents
        )
    }

    /** Buang lapangan, gawang, dan ring basket dari aset mangkuk: tertutup lantai acara saat konser. */
    private fun withoutPitch(asset: FloatArray): FloatArray {
        val t = layout.tiers.first()
        val rx = t.rx - 0.5f
        val rz = t.rz - 0.5f
        val tri = MeshBuilder.STRIDE * 3
        val out = FloatArray(asset.size)
        var n = 0
        for (i in asset.indices step tri) {
            val onPitch = (0 until 3).all { k ->
                val o = i + k * MeshBuilder.STRIDE
                val x = asset[o] / rx
                val z = asset[o + 2] / rz
                asset[o + 1] < 6f && x * x + z * z < 1f
            }
            if (onPitch) continue
            asset.copyInto(out, n, i, i + tri)
            n += tri
        }
        return out.copyOf(n)
    }

    /** Model Blender dipakai bila ada dan cocok dengan konfigurasi panggung yang diasumsikan aset itu. */
    private fun usesAsset(asset: FloatArray?): Boolean {
        if (asset == null || asset.isEmpty()) return false
        // Teater & amfiteater memodelkan proscenium/cangkang untuk panggung ujung.
        val needsEndStage = layout.family == VenueFamily.THEATER_AUDITORIUM || layout.family == VenueFamily.AMPHITHEATER_SLOPE
        return !needsEndStage || layout.stageConfig == StageConfig.END_STAGE
    }

    /** Tanah di luar jangkauan aset Blender (±2,4 x span) sampai hilang dalam kabut. */
    private fun farGround(mb: MeshBuilder) {
        val outer = worldSpan * 9f
        if (layout.family == VenueFamily.COASTAL_BEACH_CLUB) {
            mb.flat(-outer, -outer, outer, outer, -0.06f, Palette.Sand)
            mb.with(Mat.WATER) { flat(-outer, -outer, outer, layout.footprint.z0 - 14f, -0.045f, Palette.WaterDeep) }
        } else {
            mb.with(Mat.GRASS) { flat(-outer, -outer, outer, outer, -0.06f, Rgb.hex(0x98AE78)) }
        }
    }

    // ============================== Lingkungan ==============================

    private fun environment(mb: MeshBuilder, trees: TreeSink, palms: InstanceBatch, cars: InstanceBatch) {
        val fp = layout.footprint
        val span = worldSpan
        // Tanah sangat luas supaya tepinya hilang dalam kabut, bukan terpotong di depan langit.
        val outer = span * 9f
        val coastal = layout.family == VenueFamily.COASTAL_BEACH_CLUB
        val greenSite = layout.family == VenueFamily.OPEN_FIELD || layout.family == VenueFamily.MULTI_STAGE ||
            layout.family == VenueFamily.AMPHITHEATER_SLOPE

        // Tanah dasar luas: rumput kota (atau pasir untuk pantai), trotoar mengelilingi jalan.
        val site0 = fp.expand(if (layout.isBowl) 14f else 10f)
        val roadOuter = site0.expand(4f + 10f + 3.5f)
        if (coastal) {
            mb.flat(-outer, -outer, outer, outer, -0.05f, Palette.Sand)
        } else {
            mb.with(Mat.GRASS) { flat(-outer, -outer, outer, outer, -0.05f, Rgb.hex(0x98AE78)) }
            mb.flat(roadOuter.x0, roadOuter.z0, roadOuter.x1, roadOuter.z1, -0.02f, Palette.Pave)
        }
        if (coastal) {
            // Laut di sisi panggung (belakang DJ), garis pantai pasir.
            mb.with(Mat.WATER) {
                flat(-outer, -outer, outer, fp.z0 - 14f, 0.0f, Palette.WaterDeep)
                flat(-outer, fp.z0 - 14f, outer, fp.z0 - 9f, 0.01f, Palette.Water)
            }
        }

        // Kavling venue: rumput untuk acara terbuka, plaza untuk bangunan.
        val site = site0
        mb.with(if (greenSite) Mat.GRASS else Mat.ROUGH) {
            flat(site.x0, site.z0, site.x1, site.z1, 0.02f, if (greenSite) Palette.Grass else Palette.Pave)
        }

        // Jalan keliling kavling dengan marka putus-putus.
        val roadW = 10f
        val r = site.expand(4f)
        roadStrip(mb, r.x0 - roadW, r.z1, r.x1 + roadW, r.z1 + roadW, true)
        roadStrip(mb, r.x0 - roadW, r.z0 - roadW, r.x1 + roadW, r.z0, true)
        roadStrip(mb, r.x0 - roadW, r.z0, r.x0, r.z1, false)
        roadStrip(mb, r.x1, r.z0, r.x1 + roadW, r.z1, false)

        // Parkiran di depan (sisi kamera awal) berisi mobil.
        val lot = FloorRect(fp.x0 + fp.width * 0.08f, site.z1 - 2f - min(26f, span * 0.22f), fp.x0 + fp.width * 0.55f, site.z1 - 2f)
        if (lot.depth > 8f && !coastal) {
            mb.flat(lot.x0, lot.z0, lot.x1, lot.z1, 0.04f, Rgb.hex(0xA5A39E))
            var x = lot.x0 + 1.6f
            while (x < lot.x1 - 1.6f) {
                mb.flat(x - 0.06f, lot.z0 + 1f, x + 0.06f, lot.z0 + 5.6f, 0.05f, Palette.RoadLine)
                mb.flat(x - 0.06f, lot.z1 - 5.6f, x + 0.06f, lot.z1 - 1f, 0.05f, Palette.RoadLine)
                if (rnd.nextFloat() < 0.7f) cars.add(Vec3(x + 1.25f, 0.04f, lot.z0 + 3.3f), 0f, carColor(), 1f)
                if (rnd.nextFloat() < 0.7f) cars.add(Vec3(x + 1.25f, 0.04f, lot.z1 - 3.3f), PI.toFloat(), carColor(), 1f)
                x += 2.6f
            }
        }

        // Taman rumput berpohon di empat sudut plaza (di luar bangunan utama dan parkiran).
        if (!greenSite && !coastal) {
            val lw = site.width * 0.2f
            val ld = site.depth * 0.2f
            for ((cx, cz) in listOf(site.x0 to site.z0, site.x1 - lw to site.z0, site.x0 to site.z1 - ld, site.x1 - lw to site.z1 - ld)) {
                val lawn = FloorRect(cx + 1.5f, cz + 1.5f, cx + lw - 1.5f, cz + ld - 1.5f)
                if (lawn.width < 4f || lawn.depth < 4f) continue
                // Mangkuk stadion berbentuk elips, jadi sudut kotak tapaknya masih kosong.
                val core = if (layout.isBowl) fp.expand(-min(fp.width, fp.depth) * 0.2f) else fp.expand(-2f)
                if (overlaps(lawn, lot.expand(1f)) || overlaps(lawn, core)) continue
                mb.with(Mat.GRASS) { flat(lawn.x0, lawn.z0, lawn.x1, lawn.z1, 0.03f, Palette.Grass) }
                mb.box(lawn.x0 - 0.25f, 0.02f, lawn.z0 - 0.25f, lawn.x1 + 0.25f, 0.12f, lawn.z0, Palette.Concrete, ao = 0f)
                mb.box(lawn.x0 - 0.25f, 0.02f, lawn.z1, lawn.x1 + 0.25f, 0.12f, lawn.z1 + 0.25f, Palette.Concrete, ao = 0f)
                val n = (lawn.width * lawn.depth / 40f).toInt().coerceIn(2, 10)
                repeat(n) {
                    val p = Vec3(lerpF(lawn.x0 + 1.5f, lawn.x1 - 1.5f, rnd.nextFloat()), 0f, lerpF(lawn.z0 + 1.5f, lawn.z1 - 1.5f, rnd.nextFloat()))
                    trees.add(p, rnd.nextFloat() * 6f, leafColor(), 0.7f + rnd.nextFloat() * 0.6f)
                }
            }
        }

        // Gedung di luar jalan, pohon di tepi kavling dan sepanjang jalan.
        val ring = r.expand(roadW + 6f)
        repeat(26) {
            val side = rnd.nextInt(4)
            val along = rnd.nextFloat()
            val depthOut = 6f + rnd.nextFloat() * span * 0.5f
            val w = 10f + rnd.nextFloat() * 22f
            val d = 10f + rnd.nextFloat() * 22f
            val (cx, cz) = when (side) {
                0 -> lerpF(ring.x0, ring.x1, along) to (ring.z1 + depthOut + d / 2)
                1 -> lerpF(ring.x0, ring.x1, along) to (ring.z0 - depthOut - d / 2)
                2 -> (ring.x0 - depthOut - w / 2) to lerpF(ring.z0, ring.z1, along)
                else -> (ring.x1 + depthOut + w / 2) to lerpF(ring.z0, ring.z1, along)
            }
            if (coastal && cz < fp.z0) return@repeat
            val h = 6f + rnd.nextFloat() * if (layout.isBowl) 34f else 22f
            building(mb, cx - w / 2, cz - d / 2, cx + w / 2, cz + d / 2, h)
        }
        val treeCount = if (greenSite) 70 else 46
        repeat(treeCount) {
            val t = rnd.nextFloat()
            val side = rnd.nextInt(4)
            val inset = 2f + rnd.nextFloat() * 5f
            val p = when (side) {
                0 -> Vec3(lerpF(site.x0, site.x1, t), 0f, site.z1 - inset)
                1 -> Vec3(lerpF(site.x0, site.x1, t), 0f, site.z0 + inset)
                2 -> Vec3(site.x0 + inset, 0f, lerpF(site.z0, site.z1, t))
                else -> Vec3(site.x1 - inset, 0f, lerpF(site.z0, site.z1, t))
            }
            if (insideRect(p, lot.expand(2f))) return@repeat
            if (coastal) palms.add(p, rnd.nextFloat() * 6f, leafColor(), 0.8f + rnd.nextFloat() * 0.5f)
            else trees.add(p, rnd.nextFloat() * 6f, leafColor(), 0.8f + rnd.nextFloat() * 0.7f)
        }
        // Pohon di seberang jalan untuk kesan kota.
        repeat(40) {
            val side = rnd.nextInt(4)
            val t = rnd.nextFloat()
            val off = roadW + 3f
            val p = when (side) {
                0 -> Vec3(lerpF(r.x0, r.x1, t), 0f, r.z1 + off)
                1 -> Vec3(lerpF(r.x0, r.x1, t), 0f, r.z0 - off)
                2 -> Vec3(r.x0 - off, 0f, lerpF(r.z0, r.z1, t))
                else -> Vec3(r.x1 + off, 0f, lerpF(r.z0, r.z1, t))
            }
            if (coastal && p.z < fp.z0) return@repeat
            trees.add(p, rnd.nextFloat() * 6f, leafColor(), 0.9f + rnd.nextFloat() * 0.6f)
        }
    }

    private fun roadStrip(mb: MeshBuilder, x0: Float, z0: Float, x1: Float, z1: Float, horizontal: Boolean) {
        mb.flat(x0, z0, x1, z1, 0.03f, Palette.Road)
        if (horizontal) {
            val zc = (z0 + z1) / 2f
            var x = x0 + 2f
            while (x < x1 - 4f) { mb.flat(x, zc - 0.12f, x + 3f, zc + 0.12f, 0.04f, Palette.RoadLine); x += 7f }
            mb.flat(x0, z0 - 1.6f, x1, z0, 0.05f, Rgb.hex(0xCFC8B8))
            mb.flat(x0, z1, x1, z1 + 1.6f, 0.05f, Rgb.hex(0xCFC8B8))
        } else {
            val xc = (x0 + x1) / 2f
            var z = z0 + 2f
            while (z < z1 - 4f) { mb.flat(xc - 0.12f, z, xc + 0.12f, z + 3f, 0.04f, Palette.RoadLine); z += 7f }
        }
    }

    private fun building(mb: MeshBuilder, x0: Float, z0: Float, x1: Float, z1: Float, h: Float) {
        val roof = if (rnd.nextBoolean()) Palette.Roof else Palette.RoofLight
        val wall = listOf(Palette.Wall, Rgb.hex(0xE6DCCB), Rgb.hex(0xD9D4CC), Rgb.hex(0xEFE6D6))[rnd.nextInt(4)]
        // Pelataran beton di sekeliling gedung.
        mb.flat(x0 - 2.5f, z0 - 2.5f, x1 + 2.5f, z1 + 2.5f, -0.01f, Palette.Pave)
        mb.with(Mat.ROUGH) { box(x0, 0f, z0, x1, h, z1, wall, top = roof.mix(wall, 0.4f), ao = 0.22f) }
        // Grid jendela kaca di empat sisi.
        val glass = Rgb.hex(0x7FA6AD)
        mb.with(Mat.GLASS) {
            var y = 3.2f
            while (y < h - 1.6f) {
                var x = x0 + 1.2f
                while (x < x1 - 2.2f) {
                    quad(Vec3(x, y, z1 + 0.03f), Vec3(x + 1.5f, y, z1 + 0.03f), Vec3(x + 1.5f, y + 1.6f, z1 + 0.03f), Vec3(x, y + 1.6f, z1 + 0.03f), glass)
                    quad(Vec3(x + 1.5f, y, z0 - 0.03f), Vec3(x, y, z0 - 0.03f), Vec3(x, y + 1.6f, z0 - 0.03f), Vec3(x + 1.5f, y + 1.6f, z0 - 0.03f), glass)
                    x += 2.4f
                }
                var z = z0 + 1.2f
                while (z < z1 - 2.2f) {
                    quad(Vec3(x1 + 0.03f, y, z + 1.5f), Vec3(x1 + 0.03f, y, z), Vec3(x1 + 0.03f, y + 1.6f, z), Vec3(x1 + 0.03f, y + 1.6f, z + 1.5f), glass)
                    quad(Vec3(x0 - 0.03f, y, z), Vec3(x0 - 0.03f, y, z + 1.5f), Vec3(x0 - 0.03f, y + 1.6f, z + 1.5f), Vec3(x0 - 0.03f, y + 1.6f, z), glass)
                    z += 2.4f
                }
                y += 3.3f
            }
        }
        // Unit AC dan tangki di atap.
        mb.box(x0 + 1.5f, h, z0 + 1.5f, x0 + 4f, h + 1.2f, z0 + 3.5f, Palette.Steel)
        if (x1 - x0 > 14f) mb.box(x1 - 5f, h, z1 - 5f, x1 - 2f, h + 2.2f, z1 - 2f, Palette.Concrete)
    }

    private fun carColor(): Rgb = listOf(
        Rgb.hex(0xF4F1EA), Rgb.hex(0x2B2A33), Rgb.hex(0xB33A3A), Rgb.hex(0x3E5C76), Rgb.hex(0x9AA3A2), Rgb.hex(0xE0B84E)
    )[rnd.nextInt(6)]

    private fun leafColor(): Rgb = Rgb.hex(0x5E9F4D).mix(Rgb.hex(0x3F7F3A), rnd.nextFloat()).mix(Rgb.hex(0x9BC36A), rnd.nextFloat() * 0.3f)

    private fun insideRect(p: Vec3, r: FloorRect) = p.x in r.x0..r.x1 && p.z in r.z0..r.z1

    private fun overlaps(a: FloorRect, b: FloorRect) = a.x0 < b.x1 && b.x0 < a.x1 && a.z0 < b.z1 && b.z0 < a.z1

    // ============================== Bangunan per keluarga ==============================

    private fun shell(mb: MeshBuilder, tents: InstanceBatch, trees: TreeSink, palms: InstanceBatch) {
        val w = layout.planW
        val d = layout.planD
        val room = FloorRect(-w / 2f - 1.5f, -d / 2f - 8f, w / 2f + 1.5f, d / 2f + 1.5f)
        when (layout.family) {
            VenueFamily.STADIUM -> {
                // Lapangan rumput bergaris + marka.
                val field = FloorRect(-52f, -35f, 52f, 35f)
                mb.ellipseDisk(0f, 0f, layout.tiers[0].rx, layout.tiers[0].rz, 0.03f, 96, Rgb.hex(0xA8443B)) // lintasan
                mb.with(Mat.GRASS) {
                    ellipseDisk(0f, 0f, layout.tiers[0].rx - 7f, layout.tiers[0].rz - 6f, 0.04f, 96, Rgb.hex(0x6E9D5A))
                    for (i in 0 until 14) {
                        val x0 = lerpF(field.x0, field.x1, i / 14f)
                        val x1 = lerpF(field.x0, field.x1, (i + 1) / 14f)
                        flat(x0, field.z0, x1, field.z1, 0.05f, if (i % 2 == 0) Palette.Grass else Palette.GrassDark)
                    }
                }
                lineRect(mb, field.expand(-1f), 0.06f, 0.15f)
                mb.flat(-0.08f, field.z0 + 1f, 0.08f, field.z1 - 1f, 0.06f, Palette.RoadLine)
            }
            VenueFamily.INDOOR_ARENA -> {
                mb.ellipseDisk(0f, 0f, layout.tiers[0].rx, layout.tiers[0].rz, 0.03f, 72, Rgb.hex(0x3F4448))
                mb.with(Mat.GLOSSY) {
                    flat(-w / 2f, -d / 2f, w / 2f, d / 2f, 0.05f, Palette.Wood)
                    var x = -w / 2f
                    while (x < w / 2f) { flat(x, -d / 2f, x + 0.05f, d / 2f, 0.06f, Palette.Wood * 0.85f); x += 1.2f }
                }
            }
            VenueFamily.THEATER_AUDITORIUM -> {
                interiorRoom(mb, room, height = 13f, inner = Palette.Maroon, floor = Palette.Carpet, frontLow = 3.5f)
                // Menara panggung (fly tower) dan bingkai proscenium.
                val st = layout.stageRects.firstOrNull() ?: FloorRect(-8f, -12f, 8f, -8f)
                mb.box(room.x0, 0f, room.z0 - 12f, room.x1, 21f, room.z0, Palette.Facade, top = Palette.ConcreteDark)
                val front = st.z1 + 0.3f
                val openHalf = st.width / 2f + 1.2f
                mb.box(room.x0, 0f, front, -openHalf, 12.5f, front + 0.8f, Palette.Maroon, top = Palette.Gold)
                mb.box(openHalf, 0f, front, room.x1, 12.5f, front + 0.8f, Palette.Maroon, top = Palette.Gold)
                mb.box(-openHalf, 9f, front, openHalf, 12.5f, front + 0.8f, Palette.Maroon, top = Palette.Gold)
                mb.box(-openHalf - 0.4f, 0f, front + 0.8f, -openHalf, 9f, front + 1.0f, Palette.Gold)
                mb.box(openHalf, 0f, front + 0.8f, openHalf + 0.4f, 9f, front + 1.0f, Palette.Gold)
                // Lampu dinding.
                var z = room.z0 + 6f
                while (z < room.z1 - 2f) {
                    mb.box(room.x0 + 0.5f, 5f, z, room.x0 + 0.7f, 5.6f, z + 0.5f, Rgb.hex(0xFFE2A8), emissive = 1f)
                    mb.box(room.x1 - 0.7f, 5f, z, room.x1 - 0.5f, 5.6f, z + 0.5f, Rgb.hex(0xFFE2A8), emissive = 1f)
                    z += 5f
                }
            }
            VenueFamily.HALL_CONVENTION -> {
                interiorRoom(mb, room, height = 14f, inner = Rgb.hex(0xD6D9D8), floor = Rgb.hex(0xBFC3C2), frontLow = 4f)
                var x = room.x0
                while (x <= room.x1) { mb.flat(x, room.z0, x + 0.06f, room.z1, 0.07f, Rgb.hex(0xAEB2B1)); x += 6f }
                var z = room.z0 + 4f
                while (z < room.z1) {
                    mb.box(room.x0 + 0.3f, 0f, z, room.x0 + 1.3f, 14f, z + 1f, Palette.Concrete)
                    mb.box(room.x1 - 1.3f, 0f, z, room.x1 - 0.3f, 14f, z + 1f, Palette.Concrete)
                    mb.box(room.x0, 13f, z + 0.3f, room.x1, 13.6f, z + 0.7f, Palette.Steel, ao = 0f)
                    z += 9f
                }
            }
            VenueFamily.BALLROOM_HOTEL -> {
                interiorRoom(mb, room, height = 8f, inner = Rgb.hex(0xEFE4D2), floor = Palette.Carpet, frontLow = 2.5f)
                var gx = room.x0
                var odd = false
                while (gx < room.x1) {
                    var gz = room.z0
                    var o2 = odd
                    while (gz < room.z1) {
                        if (o2) mb.flat(gx, gz, gx + 2f, gz + 2f, 0.07f, Palette.Maroon)
                        o2 = !o2
                        gz += 2f
                    }
                    odd = !odd
                    gx += 2f
                }
                for (cx in listOf(-w / 4f, 0f, w / 4f)) for (cz in listOf(-d / 6f, d / 4f)) {
                    mb.cylinder(cx, cz, 1.1f, 6.2f, 6.9f, 10, Rgb.hex(0xFFE7B0), radiusTop = 0.3f, emissive = 1f)
                }
            }
            VenueFamily.CLUB_INTIMATE -> {
                interiorRoom(mb, room, height = 6f, inner = Rgb.hex(0x2A2830), floor = Rgb.hex(0x24222B), frontLow = 2f)
                // Lantai beton mengilap, lis neon di kaki dan atas dinding (bukan garis di lantai).
                mb.with(Mat.GLOSSY) { flat(room.x0 + 0.3f, room.z0 + 0.3f, room.x1 - 0.3f, room.z1 - 0.3f, 0.06f, Rgb.hex(0x2C2A33)) }
                val neonA = Rgb.hex(0x48D1CC)
                val neonB = Rgb.hex(0xE0569B)
                for ((y, c) in listOf(0.25f to neonA, 4.6f to neonB)) {
                    mb.box(room.x0 + 0.25f, y, room.z0, room.x0 + 0.4f, y + 0.12f, room.z1, c, emissive = 1f, ao = 0f)
                    mb.box(room.x1 - 0.4f, y, room.z0, room.x1 - 0.25f, y + 0.12f, room.z1, c, emissive = 1f, ao = 0f)
                    mb.box(room.x0, y, room.z1 - 0.4f, room.x1, y + 0.12f, room.z1 - 0.25f, c, emissive = 1f, ao = 0f)
                }
                // Bar: meja kayu gelap, rak botol bercahaya di dinding, kursi bar.
                mb.box(room.x1 - 3.5f, 0f, room.z0 + 10f, room.x1 - 1.5f, 1.1f, room.z1 - 3f, Palette.Charcoal, top = Rgb.hex(0x5A3E2B))
                mb.box(room.x1 - 0.6f, 1.4f, room.z0 + 10f, room.x1 - 0.3f, 2.6f, room.z1 - 3f, Rgb.hex(0xFFC97A), emissive = 1f, ao = 0f)
                var bz = room.z0 + 11f
                while (bz < room.z1 - 3.5f) {
                    mb.cylinder(room.x1 - 4.3f, bz, 0.05f, 0f, 0.75f, 6, Palette.Steel)
                    mb.cylinder(room.x1 - 4.3f, bz, 0.22f, 0.75f, 0.82f, 10, Rgb.hex(0x3A3540))
                    bz += 1.4f
                }
            }
            VenueFamily.MALL_ATRIUM -> {
                mb.flat(room.x0, room.z0, room.x1, room.z1, 0.05f, Rgb.hex(0xEDE6DA))
                for (level in 1..2) {
                    val y = level * 5.5f
                    val ring = room.expand(2f)
                    mb.box(ring.x0 - 6f, y - 0.5f, ring.z0, ring.x0, y, ring.z1, Palette.Facade)
                    mb.box(ring.x1, y - 0.5f, ring.z0, ring.x1 + 6f, y, ring.z1, Palette.Facade)
                    mb.box(ring.x0 - 6f, y - 0.5f, ring.z0 - 6f, ring.x1 + 6f, y, ring.z0, Palette.Facade)
                    mb.with(Mat.GLASS) { box(ring.x0 - 0.1f, y, ring.z0, ring.x0, y + 1.1f, ring.z1, Rgb.hex(0xBFE0E2)) }
                    mb.with(Mat.GLASS) { box(ring.x1, y, ring.z0, ring.x1 + 0.1f, y + 1.1f, ring.z1, Rgb.hex(0xBFE0E2)) }
                    var z = ring.z0
                    while (z < ring.z1 - 4f) {
                        val c = listOf(Palette.Orange, Palette.TealLight, Palette.Gold, Rgb.hex(0xB33A3A))[rnd.nextInt(4)]
                        mb.box(ring.x0 - 6f, y, z, ring.x0 - 5.5f, y + 4.5f, z + 5f, c * 0.9f)
                        mb.box(ring.x1 + 5.5f, y, z, ring.x1 + 6f, y + 4.5f, z + 5f, c * 0.9f)
                        z += 6f
                    }
                }
                mb.box(room.x0 - 8f, 0f, room.z0 - 8f, room.x1 + 8f, 17f, room.z0 - 6f, Palette.Facade)
            }
            VenueFamily.OPEN_FIELD, VenueFamily.PLAZA_PUBLIC, VenueFamily.MULTI_STAGE -> {
                val plaza = layout.family == VenueFamily.PLAZA_PUBLIC
                mb.with(if (plaza) Mat.ROUGH else Mat.GRASS) { flat(room.x0, room.z0, room.x1, room.z1, 0.04f, if (plaza) Rgb.hex(0x9A9B97) else Palette.Grass) }
                if (plaza) {
                    var x = room.x0 + 2f
                    while (x < room.x1) { mb.flat(x, room.z0 + 2f, x + 0.12f, room.z0 + 7f, 0.05f, Palette.RoadLine); x += 2.6f }
                } else {
                    for (i in 0 until 10) if (i % 2 == 0) mb.flat(room.x0, lerpF(room.z0, room.z1, i / 10f), room.x1, lerpF(room.z0, room.z1, (i + 1) / 10f), 0.045f, Palette.GrassDark)
                }
                fence(mb, room.expand(3f))
                // Menara FOH di sumbu panggung di belakang zona.
                val fohZ = room.z1 - 6f
                mb.box(-3f, 0f, fohZ - 2.5f, 3f, 3.2f, fohZ + 2.5f, Palette.Charcoal, top = Palette.Steel)
                mb.box(-3.4f, 3.2f, fohZ - 2.9f, 3.4f, 3.5f, fohZ + 2.9f, Palette.Facade)
                // Tenda makanan di sisi.
                var z = room.z0 + 14f
                while (z < room.z1 - 8f) {
                    tents.add(Vec3(room.x0 - 2f, 0f, z), 0f, if (rnd.nextBoolean()) Palette.Cream else Palette.Orange)
                    tents.add(Vec3(room.x1 + 2f, 0f, z), 0f, if (rnd.nextBoolean()) Palette.Cream else Palette.TealLight)
                    z += 12f
                }
                if (layout.family == VenueFamily.MULTI_STAGE) {
                    mb.flat(-1.5f, room.z0, 1.5f, room.z1, 0.05f, Rgb.hex(0xD8CBAE))
                    mb.flat(room.x0, -1.5f, room.x1, 1.5f, 0.05f, Rgb.hex(0xD8CBAE))
                    repeat(16) {
                        val p = Vec3(lerpF(room.x0, room.x1, rnd.nextFloat()), 0f, lerpF(room.z0 + 30f, room.z1, rnd.nextFloat()))
                        if (layout.sections.values.none { s -> s.floor?.let { insideRect(p, it.expand(3f)) } == true }) {
                            trees.add(p, rnd.nextFloat() * 6f, leafColor(), 1.2f)
                        }
                    }
                }
            }
            VenueFamily.COASTAL_BEACH_CLUB -> {
                mb.with(Mat.GLOSSY) { box(room.x0, 0f, room.z0, room.x1, 0.5f, room.z1, Palette.Wood, top = Palette.Wood) }
                var x = room.x0
                while (x < room.x1) { mb.flat(x, room.z0, x + 0.06f, room.z1, 0.52f, Palette.Wood * 0.85f); x += 0.9f }
                val pool = FloorRect(room.x1 - 16f, room.z1 - 16f, room.x1 - 3f, room.z1 - 4f)
                mb.with(Mat.WATER) { flat(pool.x0, pool.z0, pool.x1, pool.z1, 0.53f, Rgb.hex(0x5BC0C8)) }
                repeat(10) {
                    palms.add(Vec3(lerpF(room.x0, room.x1, it / 9f), 0f, room.z0 - 3f), rnd.nextFloat() * 6f, leafColor(), 1f + rnd.nextFloat() * 0.3f)
                }
            }
            VenueFamily.AMPHITHEATER_SLOPE -> {
                mb.with(Mat.GRASS) { flat(room.x0, room.z0, room.x1, room.z1, 0.04f, Palette.Grass) }
                // Teras melengkung di belakang zona mengikuti kontur.
                for (k in 0 until 8) {
                    val rx = w * 0.55f + k * 2.2f
                    val rz = d * 0.55f + k * 2.2f
                    mb.ellipseBand(rx, rz, 0.4f + k * 0.9f, rx + 2.2f, rz + 2.2f, 0.4f + k * 0.9f, 0.15f, (PI - 0.15).toFloat(), 40, Palette.GrassDark.mix(Palette.Concrete, 0.4f), cz = -d * 0.2f)
                }
            }
        }
    }

    /** Ruang dalam: lantai, dinding tebal dengan sisi dalam berwarna, dinding depan dibuat rendah (potongan). */
    private fun interiorRoom(mb: MeshBuilder, room: FloorRect, height: Float, inner: Rgb, floor: Rgb, frontLow: Float) {
        val t = 1.2f
        mb.flat(room.x0, room.z0, room.x1, room.z1, 0.05f, floor)
        mb.box(room.x0 - t, 0f, room.z0 - t, room.x1 + t, height, room.z0, Palette.Facade, top = Palette.ConcreteDark)
        mb.box(room.x0 - t, 0f, room.z0, room.x0, height, room.z1, Palette.Facade, top = Palette.ConcreteDark)
        mb.box(room.x1, 0f, room.z0, room.x1 + t, height, room.z1, Palette.Facade, top = Palette.ConcreteDark)
        mb.box(room.x0 - t, 0f, room.z1, room.x1 + t, frontLow, room.z1 + t, Palette.Facade, top = Palette.ConcreteDark)
        // Sisi dalam dinding.
        mb.quad(Vec3(room.x0 + 0.01f, 0f, room.z1), Vec3(room.x0 + 0.01f, 0f, room.z0), Vec3(room.x0 + 0.01f, height, room.z0), Vec3(room.x0 + 0.01f, height, room.z1), inner * 0.8f, colorTop = inner)
        mb.quad(Vec3(room.x1 - 0.01f, 0f, room.z0), Vec3(room.x1 - 0.01f, 0f, room.z1), Vec3(room.x1 - 0.01f, height, room.z1), Vec3(room.x1 - 0.01f, height, room.z0), inner * 0.8f, colorTop = inner)
        mb.quad(Vec3(room.x0, 0f, room.z0 + 0.01f), Vec3(room.x1, 0f, room.z0 + 0.01f), Vec3(room.x1, height, room.z0 + 0.01f), Vec3(room.x0, height, room.z0 + 0.01f), inner * 0.8f, colorTop = inner)
    }

    private fun fence(mb: MeshBuilder, r: FloorRect) {
        fun run(x0: Float, z0: Float, x1: Float, z1: Float) {
            val len = kotlin.math.hypot(x1 - x0, z1 - z0)
            val n = (len / 3f).toInt().coerceAtLeast(1)
            for (i in 0..n) {
                val x = lerpF(x0, x1, i / n.toFloat())
                val z = lerpF(z0, z1, i / n.toFloat())
                mb.box(x - 0.06f, 0f, z - 0.06f, x + 0.06f, 2.1f, z + 0.06f, Palette.Steel, ao = 0f)
            }
            mb.quad(Vec3(x0, 0.2f, z0), Vec3(x1, 0.2f, z1), Vec3(x1, 2.0f, z1), Vec3(x0, 2.0f, z0), Rgb.hex(0x5F7F7D))
        }
        run(r.x0, r.z1, r.x1, r.z1)
        run(r.x1, r.z0, r.x1, r.z1)
        run(r.x0, r.z0, r.x0, r.z1)
    }

    private fun lineRect(mb: MeshBuilder, r: FloorRect, y: Float, wl: Float) {
        mb.flat(r.x0, r.z0, r.x1, r.z0 + wl, y, Palette.RoadLine)
        mb.flat(r.x0, r.z1 - wl, r.x1, r.z1, y, Palette.RoadLine)
        mb.flat(r.x0, r.z0, r.x0 + wl, r.z1, y, Palette.RoadLine)
        mb.flat(r.x1 - wl, r.z0, r.x1, r.z1, y, Palette.RoadLine)
    }

    // ============================== Mangkuk tribun ==============================

    private fun bowl(mb: MeshBuilder) {
        val tau = (2 * PI).toFloat()
        val seg = 128
        val stadium = layout.family == VenueFamily.STADIUM
        layout.tiers.forEachIndexed { ti, t ->
            // Dinding depan (pembatas lapangan / fascia) + papan LED.
            val prevTop = if (ti == 0) 0f else layout.tiers[ti - 1].yTop
            mb.ellipseBand(t.rx, t.rz, prevTop, t.rx, t.rz, t.y, 0f, tau, seg, Palette.ConcreteDark, Palette.Concrete)
            mb.ellipseBand(t.rx - 0.05f, t.rz - 0.05f, t.y - 1.0f, t.rx - 0.05f, t.rz - 0.05f, t.y - 0.1f, 0f, tau, seg,
                if (ti == 0) Palette.Orange else Palette.TealLight, Palette.Cream, emissive = 0.85f)
            for (r in 0 until t.rows) {
                val h0 = t.y + r * t.dy
                val h1 = t.y + (r + 1) * t.dy
                val rx0 = t.rx + r * t.dr
                val rz0 = t.rz + r * t.dr
                // Anak tangga: tegak lalu datar.
                mb.ellipseBand(rx0, rz0, h0, rx0, rz0, h1, 0f, tau, seg, Palette.ConcreteDark)
                mb.ellipseBand(rx0, rz0, h1, rx0 + t.dr, rz0 + t.dr, h1, 0f, tau, seg, Palette.Concrete)
            }
            if (ti < layout.tiers.size - 1) {
                val next = layout.tiers[ti + 1]
                // Selasar antar tingkat.
                mb.ellipseBand(t.rxTop, t.rzTop, t.yTop, next.rx, next.rz, t.yTop, 0f, tau, seg, Rgb.hex(0xD9DDDB))
            }
        }
        val top = layout.tiers.last()
        val fr = top.rxTop + 1.5f
        val fz = top.rzTop + 1.5f
        val fh = top.yTop + 3f
        // Dinding belakang tribun atas & fasad luar.
        mb.ellipseBand(top.rxTop, top.rzTop, top.yTop, top.rxTop, top.rzTop, fh, 0f, tau, seg, Palette.Concrete)
        mb.ellipseBand(fr, fz, 0f, fr, fz, fh, 0f, tau, seg, Palette.Facade * 0.86f, Palette.Facade)
        mb.ellipseBand(top.rxTop, top.rzTop, fh, fr, fz, fh, 0f, tau, seg, Palette.Concrete)
        // Rusuk fasad.
        for (i in 0 until 48) {
            val a = tau * i / 48
            val x = (fr + 0.6f) * cos(a)
            val z = (fz + 0.6f) * sin(a)
            mb.orientedBox(x, z, -a, 0.5f, 0.6f, 0f, fh + 1f, Palette.Facade, top = Palette.Facade)
        }
        // Atap kanopi dengan potongan tengah (gaya denah 3D), plus lampu sorot.
        val roofH = fh + (if (stadium) 6f else 4f)
        val inner = if (stadium) 0.78f else 0.74f
        mb.ellipseBand(fr + 1f, fz + 1f, roofH - 1f, fr * inner, fz * inner, roofH + 1.5f, 0f, tau, seg, Rgb.hex(0xF7F5EF), Rgb.hex(0xE8E6DF))
        mb.ellipseBand(fr * inner, fz * inner, roofH + 1.5f, fr * inner, fz * inner, roofH + 0.6f, 0f, tau, seg, Palette.Steel)
        for (i in 0 until 16) {
            val a = tau * i / 16
            mb.orientedBox((fr + 0.8f) * cos(a), (fz + 0.8f) * sin(a), -a, 0.5f, 0.5f, 0f, roofH, Palette.Steel)
        }
        if (stadium) {
            for (i in 0 until 10) {
                val a = tau * (i + 0.5f) / 10
                val x = fr * inner * cos(a)
                val z = fz * inner * sin(a)
                mb.orientedBox(x, z, -a, 2.4f, 0.3f, roofH + 1.2f, roofH + 2.4f, Rgb.hex(0xFFF6D8), emissive = 1f)
            }
        }
    }

    /** Lantai pelindung acara di atas lapangan mangkuk (garis lapangan tidak terlihat saat konser). */
    private fun eventFloor(mb: MeshBuilder) {
        val t = layout.tiers.first()
        mb.ellipseDisk(0f, 0f, t.rx - 0.12f, t.rz - 0.12f, 0.075f, 96, EventFloor)
        // Sambungan panel lantai.
        mb.with(Mat.MATTE) {
            var x = -t.rx + 3f
            while (x < t.rx - 1f) {
                val z = t.rz * kotlin.math.sqrt(max(0f, 1f - x * x / (t.rx * t.rx))) - 0.4f
                flat(x, -z, x + 0.05f, z, 0.082f, EventFloor * 0.6f)
                x += 3f
            }
            var z = -t.rz + 3f
            while (z < t.rz - 1f) {
                val hx = t.rx * kotlin.math.sqrt(max(0f, 1f - z * z / (t.rz * t.rz))) - 0.4f
                flat(-hx, z, hx, z + 0.05f, 0.082f, EventFloor * 0.6f)
                z += 3f
            }
        }
    }

    /** Panggung berundak untuk tribun persegi (teater, hall, ballroom, kelab), termasuk balkon bertiang. */
    private fun rakedPlatforms(mb: MeshBuilder) {
        val stepColor = when (layout.family) {
            VenueFamily.THEATER_AUDITORIUM, VenueFamily.BALLROOM_HOTEL -> Palette.Carpet * 0.9f
            VenueFamily.CLUB_INTIMATE -> Rgb.hex(0x34313B)
            else -> Palette.Concrete
        }
        layout.sections.values.filter { it.kind == SectionKind.RAKED_RECT }.forEach { s ->
            val rect = s.floor ?: return@forEach
            for (r in 0 until s.rows) {
                val h = s.baseHeight + (r + 1) * s.rowRise
                val a = r.toFloat() / s.rows
                val b = (r + 1f) / s.rows
                val p0 = layout.rakePoint(rect, s.rakeAlongZ, s.rakeSign, a, 0f, 0f)
                val p1 = layout.rakePoint(rect, s.rakeAlongZ, s.rakeSign, b, 1f, 0f)
                val y0 = if (s.baseHeight > 1f) h - s.rowRise - 0.4f else 0f
                mb.box(min(p0.x, p1.x), y0, min(p0.z, p1.z), max(p0.x, p1.x), h, max(p0.z, p1.z), stepColor * 0.85f, top = stepColor)
            }
            if (s.baseHeight > 1f) {
                // Balkon: tiang penyangga dan parapet depan.
                listOf(0.1f to 0.1f, 0.9f to 0.1f, 0.1f to 0.9f, 0.9f to 0.9f).forEach { (l, k) ->
                    val p = layout.rakePoint(rect, s.rakeAlongZ, s.rakeSign, k, l, 0f)
                    mb.cylinder(p.x, p.z, 0.25f, 0f, s.baseHeight, 8, Palette.Gold)
                }
                val f0 = layout.rakePoint(rect, s.rakeAlongZ, s.rakeSign, 0f, 0f, 0f)
                val f1 = layout.rakePoint(rect, s.rakeAlongZ, s.rakeSign, 0.04f, 1f, 0f)
                mb.box(min(f0.x, f1.x), s.baseHeight, min(f0.z, f1.z), max(f0.x, f1.x), s.baseHeight + s.rowRise + 1f, max(f0.z, f1.z), Palette.Maroon, top = Palette.Gold)
            }
        }
    }

    // ============================== Panggung ==============================

    private fun stage(mb: MeshBuilder, beams: MeshBuilder) {
        mb.material = Mat.GLOSSY
        val h = layout.stageHeight
        when (layout.stageConfig) {
            StageConfig.STAGE_360 -> {
                val c = Vec3(layout.px(0.5f), 0f, layout.pz(0.5f))
                val r = layout.stageRadius360
                mb.cylinder(c.x, c.z, r, 0f, h, 24, Palette.Charcoal, top = Palette.StageTop)
                if (liveShow) {
                    liveRound(mb, beams, c, r, h)
                    return
                }
                mb.cylinder(c.x, c.z, r + 0.05f, h - 0.25f, h, 24, Palette.Orange, emissive = 1f, cap = false)
                // Cincin truss menggantung dengan empat layar.
                val trussY = h + 11f
                mb.ellipseBand(r * 0.8f, r * 0.8f, trussY, r * 0.8f, r * 0.8f, trussY + 0.8f, 0f, (2 * PI).toFloat(), 32, Palette.Steel, cx = c.x, cz = c.z)
                for (k in 0 until 4) {
                    val a = (k * PI / 2).toFloat()
                    val sx = c.x + cos(a) * r * 0.82f
                    val sz = c.z + sin(a) * r * 0.82f
                    mb.orientedBox(sx, sz, -a + (PI / 2).toFloat(), r * 0.35f, 0.15f, trussY - 5f, trussY, Palette.Charcoal)
                    screenPanel(mb, Vec3(sx + cos(a) * 0.2f, trussY - 4.6f, sz + sin(a) * 0.2f), Vec3(-sin(a), 0f, cos(a)), r * 0.65f, 4.2f)
                }
                for (k in 0 until 8) {
                    val a = (k * PI / 4).toFloat()
                    beam(beams, Vec3(c.x + cos(a) * r * 0.8f, trussY, c.z + sin(a) * r * 0.8f), Vec3(c.x + cos(a) * r * 2.2f, 0f, c.z + sin(a) * r * 2.2f), 2.4f)
                }
            }
            else -> {
                layout.stageRects.forEachIndexed { i, st ->
                    val isCatwalk = layout.stageConfig == StageConfig.CATWALK_B_STAGE && i == 1
                    mb.box(st.x0, 0f, st.z0, st.x1, h, st.z1, Palette.Charcoal, top = Palette.StageTop)
                    mb.box(st.x0, h - (if (liveShow) 0.07f else 0.2f), st.z1, st.x1, h, st.z1 + 0.08f, if (liveShow) theme.sun else Palette.Orange, emissive = 1f)
                    if (!isCatwalk) if (liveShow) liveRig(mb, beams, st, h) else stageRig(mb, beams, st, h)
                }
                if (layout.stageConfig == StageConfig.CATWALK_B_STAGE) {
                    val b = layout.bStageCenter
                    val r = layout.bStageRadius
                    mb.cylinder(b.x, b.z, r, 0f, h, 16, Palette.Charcoal, top = Palette.StageTop)
                    mb.cylinder(b.x, b.z, r + 0.04f, h - (if (liveShow) 0.07f else 0.2f), h, if (liveShow) 32 else 16, if (liveShow) theme.sun else Palette.Orange, emissive = 1f, cap = false)
                }
            }
        }
    }

    /** Panjang berkas sampai menyentuh dinding/atap ruang tertutup, supaya memudar di sana dan tidak menembus. */
    private fun clipBeam(p: Vec3, d: Vec3, length: Float): Float {
        val room = interior ?: return length
        var l = length
        fun limit(o: Float, v: Float, lo: Float, hi: Float) {
            if (kotlin.math.abs(v) > 1e-4f) l = min(l, max(((if (v > 0f) hi else lo) - o) / v, 0.5f))
        }
        limit(p.x, d.x, room.rect.x0, room.rect.x1)
        limit(p.z, d.z, room.rect.z0, room.rect.z1)
        if (d.y > 0f) limit(p.y, d.y, 0f, room.height)
        return l
    }

    /** Rig panggung ujung untuk mode 3D: layar utama lebar, layar samping, line-array, dan kipas berkas lampu. */
    private fun liveRig(mb: MeshBuilder, beams: MeshBuilder, st: FloorRect, h: Float) {
        val s = (st.width / 18f).coerceIn(0.35f, 2.2f)
        val top = min(h + 9f * s, (interior?.height ?: 1000f) - 0.9f)
        val zb = st.z0 + 0.5f
        val zf = st.z1 - 0.8f
        val post = 0.28f * s.coerceIn(0.6f, 1.6f)
        for (x in listOf(st.x0 + 0.3f, st.x1 - 0.3f - post)) for (z in listOf(zb, zf)) {
            mb.box(x, h, z, x + post, top, z + post, black, ao = 0f)
        }
        for (z in listOf(zb, (zb + zf) / 2f, zf)) {
            mb.box(st.x0 + 0.3f, top - post, z, st.x1 - 0.3f, top - post * 0.7f, z + post, black, ao = 0f, bottom = true)
            mb.box(st.x0 + 0.3f, top - post * 0.3f, z, st.x1 - 0.3f, top, z + post, black, ao = 0f, bottom = true)
        }
        // Layar utama.
        val sw = st.width * 0.84f
        val sb = h + 0.55f * s
        val sh = top - 0.35f - sb
        val zs = st.z0 + 0.32f
        mb.box(st.cx - sw / 2 - 0.15f, sb - 0.15f, zs - 0.2f, st.cx + sw / 2 + 0.15f, sb + sh + 0.15f, zs - 0.03f, black, ao = 0f)
        val crop = coverCrop(sw / sh, 16f / 9f)
        mb.screenQuad(
            Vec3(st.cx - sw / 2, sb, zs), Vec3(st.cx + sw / 2, sb, zs), Vec3(st.cx + sw / 2, sb + sh, zs), Vec3(st.cx - sw / 2, sb + sh, zs),
            Mat.SCREEN, crop[0], crop[1], crop[2], crop[3]
        )
        stageGlows += StageGlow(Vec3(st.cx, sb + sh / 2f, zs + 1f), st.width)
        stageScreens += StageScreen(Vec3(st.cx, sb + sh / 2f, zs), sw / 2f, sh / 2f, crop)
        // Layar samping potret di sisi yang tidak bersebelahan dengan panggung lain.
        val hasSides = layout.family in listOf(
            VenueFamily.INDOOR_ARENA, VenueFamily.STADIUM, VenueFamily.HALL_CONVENTION, VenueFamily.OPEN_FIELD, VenueFamily.MULTI_STAGE
        )
        if (hasSides && st.width > 9f) {
            val w = (st.width * 0.21f).coerceIn(2.6f, 9f)
            val hh = min(w * 1.5f, top - h - 0.6f * s)
            val others = if (layout.stageConfig == StageConfig.MULTI_STAGE) layout.stageRects.filter { it !== st } else emptyList()
            for (sg in listOf(-1f, 1f)) {
                if (others.any { (it.cx - st.cx) * sg > 0f }) continue
                val c = Vec3(st.cx + sg * (st.width / 2 + w / 2 + 1.7f * s), top - hh / 2, st.z1 - 1.4f)
                val yaw = -sg * 0.28f
                val right = Vec3(cos(yaw), 0f, -sin(yaw)) * (w / 2)
                val up = Vec3(0f, hh / 2, 0f)
                val back = Vec3(sin(yaw), 0f, cos(yaw)) * -0.12f
                val k = coverCrop(w / hh, 2f / 3f)
                mb.screenQuad(c - right - up, c + right - up, c + right + up, c - right + up, Mat.SIDE_SCREEN, k[0], k[1], k[2], k[3])
                val r2 = right * 1.05f
                val u2 = up * 1.03f
                mb.quad(c + back - r2 - u2, c + back + r2 - u2, c + back + r2 + u2, c + back - r2 + u2, black)
                mb.box(c.x - post / 2, 0f, c.z - 0.6f - post, c.x + post / 2, top, c.z - 0.6f, black, ao = 0f)
            }
        }
        // Line-array melengkung.
        val n = if (s > 0.8f) 9 else 6
        val bh = min(0.42f * s, (top - h) * 0.5f / n)
        for (sg in listOf(-1f, 1f)) {
            val x = st.cx + sg * (st.width / 2 + 0.75f * s)
            for (i in 0 until n) {
                val back = 0.028f * i * i * bh
                val y = top - 0.5f * s - i * bh
                mb.box(x - 0.56f * s, y - bh * 0.92f, st.z1 - 0.2f - back, x + 0.56f * s, y, st.z1 + 0.42f * s - back, black, ao = 0f, bottom = true)
            }
        }
        // Lampu gerak di truss depan dengan berkas mengipas ke atas penonton.
        val count = if (st.width > 14f) 16 else if (st.width > 8f) 11 else 7
        val reach = worldSpan * (if (interior != null) 0.42f else 0.5f)
        for (i in 0 until count) {
            val k = i / (count - 1f) * 2f - 1f
            val head = Vec3(st.cx + k * (st.width / 2 - 0.6f), top - 0.3f * s, zf + 0.3f)
            val el = 0.20f + 0.16f * (1f - kotlin.math.abs(k)) + (if (i % 2 == 1) 0.06f else 0f) + (if (interior == null) 0.22f else 0f)
            val yaw = k * 0.95f
            val d = Vec3(sin(yaw) * cos(el), sin(el), cos(yaw) * cos(el))
            val color = when {
                kotlin.math.abs(k) < 0.16f -> beamAmber
                i % 5 == 1 -> theme.hot
                else -> beamWhite
            }
            val len = clipBeam(head, d, reach)
            beams.lightCone(head, head + d * len, 0.13f * s, 0.13f * s + len * 0.05f, color)
            val q = 0.16f * s
            mb.box(head.x - q, head.y - q * 0.4f, head.z - q * 2.2f, head.x + q, head.y + q * 1.8f, head.z - q * 0.3f, black, ao = 0f, bottom = true)
            mb.sphere(head.x, head.y, head.z, q * 0.95f, q * 0.95f, q * 0.95f, 6, 10, Rgb.hex(0xF4F7FF).mix(color, 0.25f), emissive = 1f)
        }
        // Sorot warna dari truss belakang ke lantai panggung.
        for (i in 0 until 6) {
            val k = i / 5f * 2f - 1f
            val a = Vec3(st.cx + k * st.width * 0.40f, top - 0.3f * s, zb + 0.9f * s)
            beams.lightCone(a, Vec3(st.cx + k * st.width * 0.26f, h, st.z1 - 0.8f * s), 0.10f * s, 0.75f * s, (if (i % 2 == 0) theme.hot else theme.mid) * 0.6f)
        }
        // Podium drum dan ampli.
        val e = s.coerceIn(0.8f, 1.35f)
        val dz = st.z0 + max(1.9f, st.depth * 0.34f)
        mb.box(st.cx - 1.5f * e, h, dz - 1.15f * e, st.cx + 1.5f * e, h + 0.44f * e, dz + 1.15f * e, black)
        mb.box(st.cx - 1.5f * e, h + 0.38f * e, dz + 1.15f * e, st.cx + 1.5f * e, h + 0.43f * e, dz + 1.17f * e, theme.sun, emissive = 1f, ao = 0f)
        mb.cylinder(st.cx, dz + 0.3f * e, 0.42f * e, h + 0.44f * e, h + 1.05f * e, 14, Rgb.hex(0x7A1C22))
        for (sg in listOf(-1f, 1f)) for (j in 0 until 2) {
            val ax = st.cx + sg * (2.3f + j) * e
            if (kotlin.math.abs(ax - st.cx) > st.width / 2 - 0.9f) continue
            mb.box(ax - 0.4f * e, h, dz - 0.3f * e, ax + 0.4f * e, h + 1.1f * e, dz + 0.15f * e, Rgb.hex(0x1E1D22))
        }
    }

    /** Rig panggung 360°: silinder LED menggantung, cincin truss, dan berkas ke segala arah. */
    private fun liveRound(mb: MeshBuilder, beams: MeshBuilder, c: Vec3, r: Float, h: Float) {
        val tau = (2 * PI).toFloat()
        mb.cylinder(c.x, c.z, r + 0.04f, h - 0.07f, h, 48, theme.sun, emissive = 1f, cap = false)
        // Lis LED di muka panggung: dari bawah, dinding panggung tidak lagi hitam polos.
        mb.cylinder(c.x, c.z, r + 0.03f, h * 0.62f, h - 0.12f, 48, theme.deep * 0.7f, top = theme.mid, emissive = 0.55f, cap = false)
        val y0 = h + 6.5f
        val y1 = h + 12f
        val outer = r * 0.82f
        val inner = outer * 0.965f
        val n = 48
        fun p(rad: Float, a: Float, y: Float) = Vec3(c.x + cos(a) * rad, y, c.z + sin(a) * rad)
        for (i in 0 until n) {
            val a0 = tau * i / n
            val a1 = tau * (i + 1) / n
            val u0 = (1f - (i + 1f) / n) * 4f + 0.5f
            val u1 = (1f - i.toFloat() / n) * 4f + 0.5f
            mb.screenQuad(p(outer, a1, y0), p(outer, a0, y0), p(outer, a0, y1), p(outer, a1, y1), Mat.SCREEN, u0, 0.2f, u1, 0.8f)
            // Sisi dalam dibalik supaya teksnya terbaca dari bawah layar.
            mb.screenQuad(p(inner, a0, y0), p(inner, a1, y0), p(inner, a1, y1), p(inner, a0, y1), Mat.SCREEN, 1f - u1, 0.2f, 1f - u0, 0.8f)
        }
        mb.ellipseBand(outer, outer, y1 - 0.02f, outer, outer, y1 + 0.8f, 0f, tau, n, black, cx = c.x, cz = c.z)
        mb.ellipseBand(outer, outer, y0 - 0.6f, outer, outer, y0 + 0.02f, 0f, tau, n, black, cx = c.x, cz = c.z)
        // Celah antara layar luar dan dalam ditutup supaya sisi belakang layar tidak terlihat dari bawah.
        mb.ellipseBand(outer, outer, y0 - 0.1f, inner, inner, y0 + 0.03f, 0f, tau, n, black, cx = c.x, cz = c.z)
        mb.ellipseBand(inner, inner, y1 - 0.03f, outer, outer, y1 + 0.2f, 0f, tau, n, black, cx = c.x, cz = c.z)
        for (i in 0 until 24) {
            val a = tau * i / 24
            val el = if (i % 2 == 1) 0.55f else 0.30f
            val d = Vec3(cos(a) * cos(el), sin(el), sin(a) * cos(el))
            val head = p(outer + 0.4f, a, y1 + 0.2f)
            val len = worldSpan * 0.42f
            beams.lightCone(head, head + d * len, 0.2f, 0.2f + len * 0.05f, if (i % 3 != 0) beamWhite else theme.hot)
        }
        for (i in 0 until 8) {
            val a = tau * (i + 0.5f) / 8
            beams.lightCone(p(outer, a, y0 - 0.4f), p(r * 0.3f, a, h), 0.15f, 1.2f, (if (i % 2 == 0) theme.mid else theme.hot) * 0.6f)
        }
        stageGlows += StageGlow(Vec3(c.x, (y0 + y1) / 2f, c.z), r * 1.6f)
    }

    /** Potongan gambar [imageAspect] agar menutupi panel [panelAspect] tanpa gepeng: u0, v0, u1, v1. */
    private fun coverCrop(panelAspect: Float, imageAspect: Float): FloatArray = if (panelAspect > imageAspect) {
        val k = (1f - imageAspect / panelAspect) / 2f
        floatArrayOf(0f, k, 1f, 1f - k)
    } else {
        val k = (1f - panelAspect / imageAspect) / 2f
        floatArrayOf(k, 0f, 1f - k, 1f)
    }

    /** Rangka truss, layar LED, speaker line-array, lampu, dan sorot cahaya untuk panggung ujung. */
    private fun stageRig(mb: MeshBuilder, beams: MeshBuilder, st: FloorRect, h: Float) {
        val scale = (st.width / 18f).coerceIn(0.35f, 2.2f)
        val top = h + 9f * scale
        val z = st.z0 + 0.4f
        val post = 0.25f * scale.coerceAtLeast(0.6f)
        // Tiang dan balok atas.
        for (x in listOf(st.x0 + 0.3f, st.x1 - 0.3f - post)) {
            mb.box(x, h, z, x + post, top, z + post, Palette.Steel, ao = 0f)
            mb.box(x, h, st.z1 - 1f, x + post, top, st.z1 - 1f + post, Palette.Steel, ao = 0f)
        }
        mb.box(st.x0 + 0.3f, top, z, st.x1 - 0.3f, top + post, z + post, Palette.Steel, ao = 0f)
        mb.box(st.x0 + 0.3f, top, st.z1 - 1f, st.x1 - 0.3f, top + post, st.z1 - 1f + post, Palette.Steel, ao = 0f)
        // Layar LED utama di belakang.
        val screenW = st.width * 0.62f
        mb.box(st.cx - screenW / 2 - 0.2f, h + 0.6f * scale, z - 0.3f, st.cx + screenW / 2 + 0.2f, top - 0.6f * scale, z, Palette.Charcoal)
        screenPanel(mb, Vec3(st.cx, h + 0.8f * scale, z + 0.02f), Vec3(1f, 0f, 0f), screenW, top - h - 1.6f * scale)
        // Speaker line-array menggantung di kiri-kanan.
        for (sx in listOf(st.x0 - 1.2f * scale, st.x1 + 0.2f * scale)) {
            mb.box(sx, top - 6f * scale, st.z1 - 1.5f, sx + 1f * scale, top - 0.6f, st.z1 - 0.6f, Palette.Charcoal)
        }
        // Lampu di balok depan dan sorotnya.
        val lights = 6
        for (k in 0 until lights) {
            val x = lerpF(st.x0 + 1f, st.x1 - 1f, k / (lights - 1f))
            mb.box(x - 0.25f, top - 0.5f, st.z1 - 1.1f, x + 0.25f, top, st.z1 - 0.6f, Rgb.hex(0xFFF1C9), emissive = 1f)
            val spread = (k - (lights - 1) / 2f) * 1.6f * scale
            beam(beams, Vec3(x, top - 0.5f, st.z1 - 0.9f), Vec3(x + spread, 0f, st.z1 + 6f * scale), 1.6f * scale)
        }
    }

    /** Layar LED bergradasi (teal ke oranye) menghadap [normalRight] x up. */
    private fun screenPanel(mb: MeshBuilder, bottomCenter: Vec3, right: Vec3, width: Float, height: Float) {
        val cols = 6
        val rows = 4
        val left = bottomCenter - right * (width / 2f)
        for (i in 0 until cols) for (j in 0 until rows) {
            val u0 = i / cols.toFloat()
            val u1 = (i + 1) / cols.toFloat()
            val v0 = j / rows.toFloat()
            val v1 = (j + 1) / rows.toFloat()
            val c0 = Rgb.hex(0x1B6F6A).mix(Palette.Orange, (u0 + v0) / 2f).mix(Palette.Cream, if ((i + j) % 3 == 0) 0.25f else 0f)
            val p0 = left + right * (width * u0) + Vec3(0f, height * v0, 0f)
            val p1 = left + right * (width * u1) + Vec3(0f, height * v0, 0f)
            val p2 = left + right * (width * u1) + Vec3(0f, height * v1, 0f)
            val p3 = left + right * (width * u0) + Vec3(0f, height * v1, 0f)
            mb.quad(p0, p1, p2, p3, c0, emissive = 1f)
        }
    }

    /** Kerucut cahaya transparan (dirender aditif). */
    private fun beam(mb: MeshBuilder, from: Vec3, to: Vec3, radius: Float) {
        val dir = (to - from).normalized()
        var side = dir.cross(Vec3.UP)
        if (side.length() < 1e-3f) side = Vec3(1f, 0f, 0f)
        side = side.normalized()
        val up2 = side.cross(dir).normalized()
        val n = 10
        for (i in 0 until n) {
            val a0 = (2 * PI * i / n).toFloat()
            val a1 = (2 * PI * (i + 1) / n).toFloat()
            val b0 = to + side * (cos(a0) * radius) + up2 * (sin(a0) * radius)
            val b1 = to + side * (cos(a1) * radius) + up2 * (sin(a1) * radius)
            mb.triangle(from, b0, b1, Rgb.hex(0xFFE9B8), emissive = 1f)
        }
    }

    // ============================== Bagian dinamis ==============================

    /** Status tampilan yang memengaruhi warna kursi/zona. */
    data class ViewState(
        val selectedCategoryId: String?,
        val focusCategoryId: String?,
        val selectedSeatId: String?,
        val hiddenSeatId: String?,
        /** Kursi lain yang ikut dipilih (pilih banyak kursi sekaligus). */
        val selectedSeatIds: Set<String> = emptySet(),
        /** Untuk render foto: lantai zona tanpa warna status (status ditampilkan lapisan UI). */
        val neutral: Boolean = false,
        /** Pandangan dari kursi: kursi dan lantai berwarna bahan aslinya, tanpa warna status. */
        val immersive: Boolean = false
    )

    /** Lantai zona berwarna status (lantai berdiri, meja, dan alas tribun mangkuk tidak perlu). */
    fun zoneFloors(state: ViewState): FloatArray {
        val mb = MeshBuilder()
        layout.sections.values.forEach { s ->
            val rect = s.floor ?: return@forEach
            if (s.kind == SectionKind.RAKED_RECT) return@forEach
            val y = if (layout.family == VenueFamily.COASTAL_BEACH_CLUB) 0.56f else 0.09f
            // Kursi lantai membawa warna statusnya sendiri, seperti tribun.
            if (!state.neutral && s.kind != SectionKind.SEATED_FLOOR) mb.with(if (state.immersive) Mat.ROUGH else Mat.MATTE) {
                flat(rect.x0, rect.z0, rect.x1, rect.z1, y, if (state.immersive) EventFloor else zoneColor(s, state))
            }
            // Bingkai pembatas (barikade) di tepi zona.
            val e = 0.12f
            val steel = if (liveShow) Barricade else Palette.Steel
            mb.box(rect.x0, y, rect.z0, rect.x1, y + 1.05f, rect.z0 + e, steel, ao = 0f)
            mb.box(rect.x0, y, rect.z1 - e, rect.x1, y + 1.05f, rect.z1, steel, ao = 0f)
            mb.box(rect.x0, y, rect.z0, rect.x0 + e, y + 1.05f, rect.z1, steel, ao = 0f)
            mb.box(rect.x1 - e, y, rect.z0, rect.x1, y + 1.05f, rect.z1, steel, ao = 0f)
        }
        return mb.toArray()
    }

    /** Lantai zona: warna status dibaurkan ke lantai venue gelap supaya tampak seperti lantai sungguhan. */
    private fun zoneColor(s: ZoneSection, state: ViewState): Rgb = when {
        s.category.id == state.selectedCategoryId -> Palette.Selected
        s.category.isSoldOut -> Palette.Sold
        s.category.isRestrictedView -> Palette.ZoneAvailable.mix(Palette.Restricted, 0.45f).mix(FloorBase, 0.55f)
        else -> Palette.ZoneAvailable.mix(FloorBase, 0.55f)
    }

    private companion object {
        val FloorBase = Rgb.hex(0x2F3A3E)
        /** Lantai pelindung acara yang menutup lapangan. */
        val EventFloor = Rgb.hex(0x3A393E)
        val Barricade = Rgb.hex(0x5C6068)
        /** Kain kursi abu-abu kebiruan saat dilihat dari kursi. */
        val SeatFabric = Rgb.hex(0x7C8799)
    }

    /** Semua kursi dengan warna sesuai status. */
    fun seatInstances(state: ViewState): InstanceBatch {
        val batch = InstanceBatch(Templates.seat)
        val dataSeats = layout.concert.categories.flatMap { it.seats }.associateBy { it.id }
        layout.seats.forEach { slot ->
            if (slot.dataSeatId != null && slot.dataSeatId == state.hiddenSeatId) return@forEach
            val cat = slot.categoryId?.let { id -> layout.sections[id]?.category }
            val color = when {
                slot.closed -> Palette.Closed
                state.immersive -> SeatFabric * (0.92f + 0.16f * ((batch.count * 37 % 11) / 10f))
                cat == null -> Palette.HouseSeat
                state.focusCategoryId == cat.id && cat.seats.isNotEmpty() -> {
                    val seat = slot.dataSeatId?.let { dataSeats[it] }
                    when {
                        seat == null -> Palette.OutsideBlock
                        seat.id == state.selectedSeatId || seat.id in state.selectedSeatIds -> Palette.Selected
                        seat.isSold -> Palette.Sold
                        seat.isWheelchairAccessible -> Palette.Wheelchair
                        seat.isRestrictedView -> Palette.Restricted
                        else -> Palette.SeatAvailable
                    }
                }
                cat.id == state.selectedCategoryId -> Palette.Selected
                cat.isSoldOut -> Palette.Sold
                cat.isRestrictedView -> Palette.SeatAvailable.mix(Palette.Restricted, 0.5f)
                else -> Palette.SeatAvailable
            }
            batch.add(slot.pos, slot.yaw, color)
        }
        return batch
    }

    /** Penonton berdiri di zona lantai dan meja di zona meja/sesi. */
    fun crowd(): Pair<InstanceBatch, InstanceBatch> {
        val people = InstanceBatch(if (liveShow) HeroTemplates.crowd else Templates.person)
        val tables = InstanceBatch(if (liveShow) HeroTemplates.table else Templates.table)
        val r = Random(layout.concert.id.hashCode().toLong() * 31)
        val clothes = if (liveShow) listOf(
            Rgb.hex(0xD9A441), Rgb.hex(0x3F5F9E), Rgb.hex(0x7A2E3A), Rgb.hex(0xE8DCC8), Rgb.hex(0x2B7A7F),
            Rgb.hex(0x3A3F4E), Rgb.hex(0x7C5FB0), Rgb.hex(0xC4583A)
        ) else listOf(
            Rgb.hex(0x2B2A33), Rgb.hex(0x3E5C76), Rgb.hex(0x8C3B3B), Rgb.hex(0xF2E8CF), Rgb.hex(0x0B3D3B),
            Rgb.hex(0xE07A2E), Rgb.hex(0x6B6F73), Rgb.hex(0xF4F1EA)
        )
        val baseY = if (layout.family == VenueFamily.COASTAL_BEACH_CLUB) 0.56f else 0.09f
        // Mode 3D: orang tidak saling menembus. Ekspor ke Blender punya penyaring sendiri (`pov_render.py`).
        val apart = if (liveShow) Spacing(0.54f) else null
        // Jangan menaruh orang tepat di titik POV zona (kepala menutupi kamera).
        val povSpots = layout.sections.values.map { it.povPoint }
        fun clearOfPov(p: Vec3) = povSpots.none { q ->
            val dx = p.x - q.x
            val dz = p.z - q.z
            dx * dx + dz * dz < 1.8f * 1.8f
        }
        layout.sections.values.forEach { s ->
            val rect = s.floor ?: return@forEach
            when (s.kind) {
                SectionKind.FLOOR -> {
                    val density = if (s.category.isSoldOut) 1.1f else 0.75f
                    val n = (rect.width * rect.depth * density).toInt().coerceIn(10, 4500)
                    fun spot() = Vec3(lerpF(rect.x0 + 0.4f, rect.x1 - 0.4f, r.nextFloat()), baseY, lerpF(rect.z0 + 0.4f, rect.z1 - 0.4f, r.nextFloat()))
                    repeat(n) {
                        var p = spot()
                        if (apart != null) {
                            var left = 6
                            while (!clearOfPov(p) || layout.onStage(p, 0.35f) || !apart.claim(p)) {
                                if (left-- == 0) return@repeat
                                p = spot()
                            }
                        } else if (!clearOfPov(p)) return@repeat
                        val yaw = VenueLayout.yawFacing((layout.stageFocus - p).let { Vec3(it.x, 0f, it.z) }.normalized()) + (r.nextFloat() - 0.5f) * 0.6f
                        people.add(p, yaw, clothes[r.nextInt(clothes.size)], 0.9f + r.nextFloat() * 0.2f)
                    }
                }
                SectionKind.TABLES -> {
                    val units = max(s.category.tableUnits.size, (rect.width * rect.depth / 16f).toInt()).coerceAtMost(60)
                    val cols = kotlin.math.ceil(kotlin.math.sqrt(units * rect.width / rect.depth)).toInt().coerceAtLeast(1)
                    val rows = kotlin.math.ceil(units / cols.toFloat()).toInt().coerceAtLeast(1)
                    for (i in 0 until cols) for (j in 0 until rows) {
                        val p = Vec3(lerpF(rect.x0, rect.x1, (i + 0.5f) / cols), baseY, lerpF(rect.z0, rect.z1, (j + 0.5f) / rows))
                        tables.add(p, r.nextFloat(), Palette.Cream)
                    }
                }
                else -> Unit
            }
        }
        if (liveShow && layout.stageConfig != StageConfig.STAGE_360) {
            layout.stageRects.forEachIndexed { i, st ->
                if (layout.stageConfig == StageConfig.CATWALK_B_STAGE && i == 1) return@forEachIndexed
                for ((k, f) in listOf(-0.24f to 0.62f, 0f to 0.74f, 0.24f to 0.62f)) {
                    people.add(Vec3(st.cx + k * st.width, layout.stageHeight, st.z0 + st.depth * f), PI.toFloat(), Rgb.hex(0x1B1B22), InstanceBatch.PERFORMER_SCALE)
                }
            }
        }
        return people to tables
    }
}
