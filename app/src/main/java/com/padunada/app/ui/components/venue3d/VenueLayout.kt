package com.padunada.app.ui.components.venue3d

import com.padunada.app.model.Concert
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Persegi di lantai (x0 < x1, z0 < z1). */
data class FloorRect(val x0: Float, val z0: Float, val x1: Float, val z1: Float) {
    val cx get() = (x0 + x1) / 2f
    val cz get() = (z0 + z1) / 2f
    val width get() = x1 - x0
    val depth get() = z1 - z0
    fun expand(m: Float) = FloorRect(x0 - m, z0 - m, x1 + m, z1 + m)
}

/** Satu tingkat tribun mangkuk elips (stadion/arena). Baris r: radius rx + r*dr, tinggi y + r*dy. */
data class BowlTier(
    val rx: Float, val rz: Float, val y: Float,
    val rows: Int, val dr: Float, val dy: Float, val sections: Int
) {
    val rxTop get() = rx + rows * dr
    val rzTop get() = rz + rows * dr
    val yTop get() = y + rows * dy
}

/** Posisi satu kursi: alas kursi di [pos], [yaw] memutar kursi agar menghadap panggung/lapangan. */
class SeatSlot(
    val pos: Vec3,
    val yaw: Float,
    val categoryId: String?,
    val dataSeatId: String?,
    val closed: Boolean,
    val tier: Int,
    val row: Int
)

/** [SEATED_FLOOR]: kursi berbaris di lantai datar lapangan, di depan panggung stadion/arena. */
enum class SectionKind { FLOOR, SEATED_FLOOR, RAKED_RECT, BOWL_SECTOR, TABLES }

class ZoneSection(
    val category: TicketCategory,
    val kind: SectionKind,
    val floor: FloorRect?,
    val baseHeight: Float,
    val topHeight: Float,
    val pickBoxes: List<Aabb>,
    val labelAnchor: Vec3,
    val focusTarget: Vec3,
    /** Titik asal kamera fokus (kamera berada di arah titik ini dari target). */
    val focusFrom: Vec3,
    val focusDistance: Float,
    val povPoint: Vec3,
    /** Arah undakan menjauhi panggung untuk tribun persegi (sumbu z? dan tandanya). */
    val rakeAlongZ: Boolean = true,
    val rakeSign: Float = 1f,
    val rows: Int = 0,
    val rowDepth: Float = 0f,
    val rowRise: Float = 0f
)

/**
 * Tata letak 3D venue dari data denah 2D. Skala dunia mengikuti keluarga venue (meter nyata);
 * zona tribun di stadion/arena menjadi sektor mangkuk elips, zona lain menjadi lantai atau
 * tribun berundak. Kursi bernomor dari data dipasang sebagai blok di baris depan tengah zonanya.
 */
class VenueLayout(val concert: Concert) {
    val family = concert.venueFamily
    val stageConfig = concert.stageConfig

    /** Ukuran dunia denah ternormalisasi (lebar x, dalam z) dalam meter. */
    val planW: Float
    val planD: Float

    init {
        val (w, d) = when (family) {
            VenueFamily.STADIUM -> 96f to 66f
            VenueFamily.INDOOR_ARENA -> 46f to 34f
            VenueFamily.HALL_CONVENTION -> 80f to 58f
            VenueFamily.THEATER_AUDITORIUM -> 30f to 34f
            VenueFamily.BALLROOM_HOTEL -> 36f to 26f
            VenueFamily.CLUB_INTIMATE -> 22f to 18f
            VenueFamily.OPEN_FIELD -> 110f to 84f
            VenueFamily.PLAZA_PUBLIC -> 90f to 66f
            VenueFamily.AMPHITHEATER_SLOPE -> 64f to 56f
            VenueFamily.MULTI_STAGE -> 150f to 110f
            VenueFamily.COASTAL_BEACH_CLUB -> 64f to 46f
            VenueFamily.MALL_ATRIUM -> 34f to 28f
        }
        planW = w
        planD = d
    }

    fun px(nx: Float) = (nx - 0.5f) * planW
    fun pz(ny: Float) = (ny - 0.5f) * planD
    fun planRect(nx: Float, ny: Float, nw: Float, nh: Float) = FloorRect(px(nx), pz(ny), px(nx + nw), pz(ny + nh))

    val isBowl = family == VenueFamily.STADIUM || family == VenueFamily.INDOOR_ARENA

    /** Tingkat tribun mangkuk untuk stadion/arena; kosong untuk keluarga lain. */
    val tiers: List<BowlTier> = when (family) {
        VenueFamily.STADIUM -> listOf(
            BowlTier(rx = 60f, rz = 45f, y = 1.2f, rows = 16, dr = 0.85f, dy = 0.5f, sections = 26),
            BowlTier(rx = 77f, rz = 62f, y = 13f, rows = 14, dr = 0.85f, dy = 0.66f, sections = 22)
        )
        VenueFamily.INDOOR_ARENA -> listOf(
            BowlTier(rx = 29f, rz = 22f, y = 1.0f, rows = 13, dr = 0.85f, dy = 0.45f, sections = 16),
            BowlTier(rx = 42f, rz = 35f, y = 9.5f, rows = 11, dr = 0.85f, dy = 0.62f, sections = 18)
        )
        else -> emptyList()
    }

    // ---------- Panggung ----------
    val stageRects: List<FloorRect> = when (stageConfig) {
        StageConfig.STAGE_360 -> emptyList()
        StageConfig.CATWALK_B_STAGE -> listOf(planRect(0.30f, 0.08f, 0.40f, 0.11f), planRect(0.465f, 0.19f, 0.07f, 0.19f))
        StageConfig.MULTI_STAGE -> listOf(planRect(0.14f, 0.10f, 0.30f, 0.11f), planRect(0.56f, 0.10f, 0.30f, 0.11f))
        else -> listOf(planRect(0.28f, 0.08f, 0.44f, 0.12f))
    }
    val stageRadius360 = min(planW, planD) * 0.12f
    val bStageCenter = Vec3(px(0.5f), 0f, pz(0.42f))
    val bStageRadius = min(planW, planD) * 0.06f
    val stageHeight = when (family) {
        VenueFamily.STADIUM, VenueFamily.OPEN_FIELD, VenueFamily.MULTI_STAGE -> 2.0f
        VenueFamily.CLUB_INTIMATE -> 0.6f
        else -> 1.2f
    }

    /** Titik yang dilihat penonton (POV dan arah undakan). */
    val stageFocus: Vec3 = when (stageConfig) {
        StageConfig.STAGE_360 -> Vec3(px(0.5f), stageHeight + 1.2f, pz(0.5f))
        StageConfig.CATWALK_B_STAGE -> Vec3(px(0.5f), stageHeight + 1.2f, pz(0.24f))
        StageConfig.MULTI_STAGE -> Vec3(px(0.5f), stageHeight + 1.2f, pz(0.155f))
        else -> Vec3(px(0.5f), stageHeight + 1.2f, pz(0.14f))
    }

    /** Batas luar bangunan venue (untuk lingkungan sekitar dan kamera overview). */
    val footprint: FloorRect = if (isBowl) {
        val t = tiers.last()
        FloorRect(-t.rxTop - 8f, -t.rzTop - 8f, t.rxTop + 8f, t.rzTop + 8f)
    } else {
        FloorRect(-planW / 2f - 4f, -planD / 2f - 10f, planW / 2f + 4f, planD / 2f + 4f)
    }

    val seats = ArrayList<SeatSlot>()
    val sections = LinkedHashMap<String, ZoneSection>()

    /** Indeks kursi data per id kursi (untuk pewarnaan status dan ketukan). */
    val dataSeatIndex = HashMap<String, Int>()

    init {
        val bowlClaims = ArrayList<Triple<Int, Float, Float>>() // tier, a0, a1 (radian, sudut elips)
        val bowlOwners = ArrayList<String>()
        concert.categories.forEach { cat ->
            val raked = isRaked(cat)
            val rect = planRect(cat.zoneNormX, cat.zoneNormY, cat.zoneNormW, cat.zoneNormH)
            val section = when {
                isFieldSeating(cat, rect) -> seatedFloorSection(cat, rect)
                raked && isBowl -> {
                    val tierIdx = if (cat.elevationMeters >= 5f && tiers.size > 1) 1 else 0
                    val (a0, a1) = sectorAngles(rect, tiers[tierIdx])
                    bowlClaims += Triple(tierIdx, a0, a1)
                    bowlOwners += cat.id
                    bowlSection(cat, tierIdx, a0, a1)
                }
                raked -> rakedRectSection(cat, rect)
                cat.unitType == TicketUnitType.TABLE_OR_SESSION -> floorSection(cat, rect, SectionKind.TABLES)
                else -> floorSection(cat, rect, SectionKind.FLOOR)
            }
            sections[cat.id] = section
        }
        if (isBowl) buildBowlSeats(bowlClaims, bowlOwners)
        assignDataSeats()
    }

    fun isRaked(cat: TicketCategory) =
        cat.unitType == TicketUnitType.SELF_SELECTED_SEAT ||
            cat.unitType == TicketUnitType.SYSTEM_ASSIGNED_SEAT ||
            cat.elevationMeters >= 1.5f

    /**
     * Kursi di lapangan stadion/arena, bukan di tribun: zona rendah tepat di depan panggung yang belum
     * melewati tengah lapangan. Sektor mangkuk dipilih dari arah zona terhadap tengah lapangan, dan arah
     * zona seperti ini menunjuk ke panggung, jadi sebagai tribun ia jatuh di belakang panggung.
     */
    private fun isFieldSeating(cat: TicketCategory, rect: FloorRect): Boolean {
        if (!isBowl || stageConfig == StageConfig.STAGE_360) return false
        val seated = cat.unitType == TicketUnitType.SELF_SELECTED_SEAT || cat.unitType == TicketUnitType.SYSTEM_ASSIGNED_SEAT
        return seated && cat.elevationMeters < 1.5f &&
            stageFocus.x > rect.x0 && stageFocus.x < rect.x1 &&
            rect.cz > stageRects[0].z1 && rect.cz < 0f
    }

    // ---------- Zona lantai ----------
    private fun floorSection(cat: TicketCategory, rect: FloorRect, kind: SectionKind): ZoneSection {
        val y = 0.08f
        val eyeHeight = if (kind == SectionKind.SEATED_FLOOR) 1.25f else 1.65f
        val center = Vec3(rect.cx, y, rect.cz)
        val away = center + (center - Vec3(stageFocus.x, y, stageFocus.z)).normalized() * 10f
        // Zona cincin yang mengelilingi panggung 360°: pusat zona = pusat panggung, jadi POV ditaruh di
        // tengah cincin (antara tepi panggung dan tepi zona), di sisi penonton (+z).
        val ringsStage = stageConfig == StageConfig.STAGE_360 &&
            abs(rect.cx - stageFocus.x) < 3f && abs(rect.cz - stageFocus.z) < 3f
        val pov = if (ringsStage) {
            val ringMid = (stageRadius360 + rect.depth / 2f) / 2f
            Vec3(stageFocus.x, y + eyeHeight, stageFocus.z + max(stageRadius360 + 2f, ringMid))
        } else {
            // Bagian zona yang tertutup panggung (zona menempel/bertumpuk panggung) tidak bisa ditempati:
            // POV diambil dari tengah bagian zona yang bebas.
            var z0 = rect.z0
            stageRects.forEach { st ->
                if (st.x0 < rect.x1 && st.x1 > rect.x0 && st.z1 > z0 && st.z1 < rect.z1) z0 = max(z0, st.z1 + 0.6f)
            }
            val p = Vec3(rect.cx, y + eyeHeight, (z0 + rect.z1) / 2f)
            besideRunway(rect, p) ?: p
        }
        return ZoneSection(
            category = cat,
            kind = kind,
            floor = rect,
            baseHeight = 0f,
            topHeight = y,
            pickBoxes = listOf(Aabb(Vec3(rect.x0, -0.2f, rect.z0), Vec3(rect.x1, 2.2f, rect.z1))),
            labelAnchor = center + Vec3(0f, 3f, 0f),
            focusTarget = center,
            focusFrom = Vec3(away.x, 0f, away.z),
            focusDistance = max(14f, max(rect.width, rect.depth) * 1.25f),
            povPoint = pov
        )
    }

    /** Kursi berbaris di lantai datar, semua menghadap panggung; baris 0 paling dekat panggung. */
    private fun seatedFloorSection(cat: TicketCategory, rect: FloorRect): ZoneSection {
        val rows = floor(rect.depth / ROW_DEPTH).toInt().coerceAtLeast(max(1, cat.seats.map { it.row }.distinct().size))
        val perRow = floor(rect.width / SEAT_SPACING).toInt().coerceAtLeast(1)
        val yaw = yawFacing(Vec3(0f, 0f, -1f))
        for (r in 0 until rows) {
            for (i in 0 until perRow) {
                if (perRow > 16 && i % 15 == 14) continue // lorong
                val p = rakePoint(rect, alongZ = true, sign = 1f, rake = (r + 0.45f) / rows, lateral = (i + 0.5f) / perRow, y = 0.09f)
                if (!onStage(p)) seats += SeatSlot(p, yaw, cat.id, null, closed = false, tier = 0, row = r)
            }
        }
        return floorSection(cat, rect, SectionKind.SEATED_FLOOR)
    }

    /** Titik lantai yang tertutup panggung, catwalk, atau B-stage (termasuk jarak aman di sekelilingnya). */
    fun onStage(p: Vec3, margin: Float = 1.5f): Boolean {
        if (stageConfig == StageConfig.STAGE_360) {
            val x = p.x - stageFocus.x
            val z = p.z - stageFocus.z
            return x * x + z * z < (stageRadius360 + margin) * (stageRadius360 + margin)
        }
        if (stageRects.any { p.x > it.x0 - margin && p.x < it.x1 + margin && p.z > it.z0 - margin && p.z < it.z1 + margin }) return true
        if (stageConfig != StageConfig.CATWALK_B_STAGE) return false
        val dx = p.x - bStageCenter.x
        val dz = p.z - bStageCenter.z
        return dx * dx + dz * dz < (bStageRadius + margin) * (bStageRadius + margin)
    }

    /**
     * Catwalk dan B-stage bukan tempat penonton: bila titik POV zona jatuh di atasnya (zona yang dibelah
     * catwalk), pindahkan ke tengah bagian zona di kiri catwalk (sisi kiri penonton, subzona pertama).
     */
    private fun besideRunway(rect: FloorRect, p: Vec3): Vec3? {
        if (stageConfig != StageConfig.CATWALK_B_STAGE) return null
        val walk = stageRects[1]
        val margin = 1.5f
        val onWalk = p.x > walk.x0 - margin && p.x < walk.x1 + margin && p.z > walk.z0 - margin && p.z < walk.z1 + margin
        val dbx = p.x - bStageCenter.x
        val dbz = p.z - bStageCenter.z
        val onB = dbx * dbx + dbz * dbz < (bStageRadius + margin) * (bStageRadius + margin)
        if (!onWalk && !onB) return null
        val edge = min(walk.x0, bStageCenter.x - bStageRadius) - margin
        if (edge - rect.x0 < 2f) return null
        var z0 = rect.z0
        val main = stageRects[0]
        if (main.x0 < edge && main.x1 > rect.x0 && main.z1 > z0 && main.z1 < rect.z1) z0 = max(z0, main.z1 + 0.6f)
        return Vec3((rect.x0 + edge) / 2f, p.y, (z0 + rect.z1) / 2f)
    }

    // ---------- Tribun berundak persegi ----------
    private fun rakedRectSection(cat: TicketCategory, rect: FloorRect): ZoneSection {
        val dx = rect.cx - stageFocus.x
        val dz = rect.cz - stageFocus.z
        val alongZ = abs(dz) >= abs(dx) * 0.8f
        val sign = if (alongZ) (if (dz >= 0) 1f else -1f) else (if (dx >= 0) 1f else -1f)
        val depth = if (alongZ) rect.depth else rect.width
        val lateral = if (alongZ) rect.width else rect.depth
        val dataRows = cat.seats.map { it.row }.distinct().size
        val rows = max(dataRows, floor(depth / ROW_DEPTH).toInt()).coerceIn(2, 30)
        val rowDepth = depth / rows
        val rise = when (family) {
            VenueFamily.THEATER_AUDITORIUM -> 0.32f
            VenueFamily.HALL_CONVENTION -> 0.45f
            else -> 0.4f
        }
        val base = if (cat.elevationMeters >= 4f) max(2.6f, cat.elevationMeters - rows * rise * 0.5f) else 0.15f
        val top = base + rows * rise

        // Kursi: baris 0 di tepi dekat panggung.
        val perRow = floor(lateral / SEAT_SPACING).toInt().coerceAtLeast(1)
        val faceYaw = yawFacing(if (alongZ) Vec3(0f, 0f, -sign) else Vec3(-sign, 0f, 0f))
        for (r in 0 until rows) {
            val f = (r + 0.45f) / rows
            val h = base + (r + 1) * rise
            for (i in 0 until perRow) {
                if (perRow > 16 && i % 15 == 14) continue // lorong
                val l = (i + 0.5f) / perRow
                val p = rakePoint(rect, alongZ, sign, f, l, h)
                seats += SeatSlot(p, faceYaw, cat.id, null, closed = false, tier = 0, row = r)
            }
        }

        val center = rakePoint(rect, alongZ, sign, 0.5f, 0.5f, (base + top) / 2f)
        val front = rakePoint(rect, alongZ, sign, 0f, 0.5f, base)
        val towardStage = front + (front - center) * 2f
        return ZoneSection(
            category = cat,
            kind = SectionKind.RAKED_RECT,
            floor = rect,
            baseHeight = base,
            topHeight = top,
            pickBoxes = listOf(Aabb(Vec3(rect.x0, 0f, rect.z0), Vec3(rect.x1, top + 1.2f, rect.z1))),
            labelAnchor = rakePoint(rect, alongZ, sign, 1f, 0.5f, top + 3f),
            focusTarget = center,
            focusFrom = Vec3(towardStage.x, 0f, towardStage.z),
            focusDistance = max(14f, max(rect.width, rect.depth) * 1.15f),
            povPoint = rakePoint(rect, alongZ, sign, 0.5f, 0.5f, base + rows / 2 * rise + 1.25f),
            rakeAlongZ = alongZ,
            rakeSign = sign,
            rows = rows,
            rowDepth = rowDepth,
            rowRise = rise
        )
    }

    /** Titik pada tribun persegi: [rake] 0 = dekat panggung, [lateral] 0..1 sepanjang baris. */
    fun rakePoint(rect: FloorRect, alongZ: Boolean, sign: Float, rake: Float, lateral: Float, y: Float): Vec3 {
        val r = if (sign >= 0) rake else 1f - rake
        return if (alongZ) {
            Vec3(rect.x0 + rect.width * lateral, y, rect.z0 + rect.depth * r)
        } else {
            Vec3(rect.x0 + rect.width * r, y, rect.z0 + rect.depth * lateral)
        }
    }

    // ---------- Sektor mangkuk ----------
    private fun ellipseAngle(x: Float, z: Float, t: BowlTier) = atan2(z / t.rz, x / t.rx)

    private fun sectorAngles(rect: FloorRect, t: BowlTier): Pair<Float, Float> {
        val center = ellipseAngle(rect.cx, rect.cz, t)
        val corners = listOf(rect.x0 to rect.z0, rect.x1 to rect.z0, rect.x1 to rect.z1, rect.x0 to rect.z1)
        var lo = 0f
        var hi = 0f
        corners.forEach { (x, z) ->
            val d = wrap(ellipseAngle(x, z, t) - center)
            lo = min(lo, d)
            hi = max(hi, d)
        }
        // Sektor minimal ~20° agar bisa diketuk.
        val minHalf = 0.17f
        if (hi - lo < 2 * minHalf) {
            val mid = (hi + lo) / 2f
            lo = mid - minHalf
            hi = mid + minHalf
        }
        return (center + lo) to (center + hi)
    }

    private fun bowlSection(cat: TicketCategory, tierIdx: Int, a0: Float, a1: Float): ZoneSection {
        val t = tiers[tierIdx]
        val mid = (a0 + a1) / 2f
        val midRow = t.rows / 2f
        fun at(a: Float, row: Float, up: Float = 0f) =
            Vec3((t.rx + row * t.dr) * cos(a), t.y + row * t.dy + up, (t.rz + row * t.dr) * sin(a))
        val boxes = ArrayList<Aabb>()
        val pieces = 8
        for (i in 0 until pieces) {
            val b0 = a0 + (a1 - a0) * i / pieces
            val b1 = a0 + (a1 - a0) * (i + 1) / pieces
            val pts = listOf(at(b0, 0f), at(b1, 0f), at(b0, t.rows.toFloat()), at(b1, t.rows.toFloat()))
            boxes += Aabb(
                Vec3(pts.minOf { it.x } - 0.5f, t.y - 0.5f, pts.minOf { it.z } - 0.5f),
                Vec3(pts.maxOf { it.x } + 0.5f, t.yTop + 1.5f, pts.maxOf { it.z } + 0.5f)
            )
        }
        val target = at(mid, midRow)
        val span = (at(a0, midRow) - at(a1, midRow)).length()
        return ZoneSection(
            category = cat,
            kind = SectionKind.BOWL_SECTOR,
            floor = null,
            baseHeight = t.y,
            topHeight = t.yTop,
            pickBoxes = boxes,
            labelAnchor = at(mid, t.rows.toFloat(), 4f),
            focusTarget = target,
            focusFrom = Vec3(0f, 0f, 0f),
            focusDistance = max(26f, span * 0.95f),
            povPoint = at(mid, midRow, 1.2f)
        )
    }

    /** Kursi seluruh mangkuk: per tingkat, per baris, dibagi sektor dengan lorong; diklaim zona bila sudutnya cocok. */
    private fun buildBowlSeats(claims: List<Triple<Int, Float, Float>>, owners: List<String>) {
        val closedCenter = when (stageConfig) {
            StageConfig.STAGE_360 -> null
            else -> atan2(stageFocus.z, stageFocus.x) // sudut kasar ke arah panggung
        }
        tiers.forEachIndexed { ti, t ->
            for (r in 0 until t.rows) {
                val rx = t.rx + (r + 0.45f) * t.dr
                val rz = t.rz + (r + 0.45f) * t.dr
                val y = t.y + (r + 1) * t.dy
                val table = ArcTable(rx, rz)
                val secLen = table.length / t.sections
                val perSec = floor((secLen - AISLE) / BOWL_SEAT_SPACING).toInt()
                for (s in 0 until t.sections) {
                    for (k in 0 until perSec) {
                        val len = s * secLen + AISLE / 2f + (k + 0.5f) * BOWL_SEAT_SPACING
                        val a = table.angleAt(len)
                        val owner = claims.indices.firstOrNull { i ->
                            claims[i].first == ti && angleWithin(a, claims[i].second, claims[i].third)
                        }?.let { owners[it] }
                        val closed = owner == null && closedCenter != null && ti == 0 &&
                            abs(wrap(a - closedCenter)) < 0.6f
                        val p = Vec3(rx * cos(a), y, rz * sin(a))
                        // Normal ke dalam elips = arah hadap kursi.
                        val inward = Vec3(-cos(a) / rx, 0f, -sin(a) / rz).normalized()
                        seats += SeatSlot(p, yawFacing(inward), owner, null, closed, ti, r)
                    }
                }
            }
        }
    }

    /** Pasang kursi data (A-01, B-12, ...) sebagai blok di baris depan tengah zonanya. */
    private fun assignDataSeats() {
        concert.categories.forEach { cat ->
            if (cat.seats.isEmpty()) return@forEach
            val zoneSeats = seats.indices.filter { seats[it].categoryId == cat.id }
            if (zoneSeats.isEmpty()) return@forEach
            val dataRows = cat.seats.map { it.row }.distinct()
            val right = audienceRight(zoneSeats.map { seats[it].pos })
            val rowsInZone = zoneSeats.map { seats[it].tier * 100 + seats[it].row }.distinct().sorted()
            dataRows.forEachIndexed { k, rowLabel ->
                val rowKey = rowsInZone.getOrNull(min(k + if (rowsInZone.size > dataRows.size + 1) 1 else 0, rowsInZone.size - 1))
                    ?: return@forEachIndexed
                val slots = zoneSeats.filter { seats[it].tier * 100 + seats[it].row == rowKey }
                    .sortedBy { -seats[it].pos.dot(right) }
                val rowSeats = cat.seats.filter { it.row == rowLabel }.sortedBy { it.number }
                // Serapat mungkin (tidak terbelah lorong), lalu sedekat mungkin dengan tengah zona.
                val middle = seats[slots[slots.size / 2]].pos
                val start = (0..(slots.size - rowSeats.size).coerceAtLeast(0)).minBy { i ->
                    val first = seats[slots[i]].pos
                    val last = seats[slots[min(i + rowSeats.size, slots.size) - 1]].pos
                    (last - first).length() * 4f + ((first + last) * 0.5f - middle).length()
                }
                rowSeats.forEachIndexed { j, seat ->
                    val idx = slots.getOrNull(start + j) ?: return@forEachIndexed
                    val old = seats[idx]
                    seats[idx] = SeatSlot(old.pos, old.yaw, cat.id, seat.id, false, old.tier, old.row)
                    dataSeatIndex[seat.id] = idx
                }
            }
        }
    }

    /** Arah kanan penonton satu zona yang menghadap panggung; satu arah untuk semua barisnya, juga saat panggung di tengah. */
    private fun audienceRight(zone: List<Vec3>): Vec3 {
        val mid = zone.fold(Vec3(0f, 0f, 0f)) { a, p -> a + p } * (1f / zone.size)
        return Vec3(stageFocus.x - mid.x, 0f, stageFocus.z - mid.z).normalized().cross(Vec3.UP)
    }

    /** Titik mata POV untuk kursi data, atau titik acuan zona. */
    fun povEye(categoryId: String, seatId: String?): Vec3 {
        val idx = seatId?.let { dataSeatIndex[it] }
        if (idx != null) {
            val s = seats[idx]
            val forward = Vec3(-sin(s.yaw), 0f, -cos(s.yaw))
            return s.pos + Vec3(0f, 1.18f, 0f) + forward * 0.12f
        }
        return sections[categoryId]?.povPoint ?: stageFocus
    }

    /** Posisi dunia sebuah kursi data (untuk label). */
    fun seatPosition(seatId: String): Vec3? = dataSeatIndex[seatId]?.let { seats[it].pos }

    /**
     * Titik gelembung info zona saat memilih kursi. Kursi lantai dilihat dari belakang penonton, jadi
     * gelembungnya di belakang blok agar baris depan tidak tertutup.
     */
    fun infoAnchor(categoryId: String): Vec3? = sections[categoryId]?.let { s ->
        dataSeats(categoryId).maxByOrNull { it.y }?.let { top -> return seatBlock(categoryId)?.first?.copy(y = top.y + 1.8f) }
        if (s.kind == SectionKind.SEATED_FLOOR && s.floor != null) Vec3(s.floor.cx, s.topHeight, s.floor.z1 + 2f) else s.labelAnchor
    }

    private fun dataSeats(categoryId: String): List<Vec3> =
        concert.categories.find { it.id == categoryId }?.seats.orEmpty().mapNotNull { seatPosition(it.id) }

    /** Titik tengah blok kursi bernomor satu zona dan jarak ke kursi terjauhnya. Null bila zona itu tanpa nomor kursi. */
    fun seatBlock(categoryId: String): Pair<Vec3, Float>? {
        val seats = dataSeats(categoryId).ifEmpty { return null }
        val center = Vec3(
            (seats.minOf { it.x } + seats.maxOf { it.x }) / 2f,
            (seats.minOf { it.y } + seats.maxOf { it.y }) / 2f + 0.5f,
            (seats.minOf { it.z } + seats.maxOf { it.z }) / 2f
        )
        return center to seats.maxOf { (it - center).length() }
    }

    /** Label baris: posisi ujung kiri tiap baris kursi data, dilihat dari kamera zonanya. */
    fun rowAnchors(categoryId: String): List<Pair<String, Vec3>> {
        val cat = concert.categories.find { it.id == categoryId } ?: return emptyList()
        // Tribun dilihat dari arah panggung; kursi lantai dari belakang penonton, jadi urutan nomornya terbalik.
        val fromBehind = sections[categoryId]?.kind == SectionKind.SEATED_FLOOR
        return cat.seats.map { it.row }.distinct().mapNotNull { row ->
            val inRow = cat.seats.filter { it.row == row }
            val end = (if (fromBehind) inRow.maxByOrNull { it.number } else inRow.minByOrNull { it.number }) ?: return@mapNotNull null
            seatPosition(end.id)?.let { row to it + Vec3(0f, 1.0f, 0f) }
        }
    }

    // ---------- Ketukan ----------
    fun pickZone(origin: Vec3, dir: Vec3): String? {
        var best: String? = null
        var bestT = Float.MAX_VALUE
        sections.values.forEach { s ->
            s.pickBoxes.forEach { b ->
                val t = b.intersect(origin, dir)
                if (t != null && t < bestT) {
                    bestT = t
                    best = s.category.id
                }
            }
        }
        return best
    }

    fun pickDataSeat(categoryId: String, origin: Vec3, dir: Vec3): String? {
        var best: String? = null
        var bestT = Float.MAX_VALUE
        dataSeatIndex.forEach { (id, idx) ->
            val s = seats[idx]
            if (s.categoryId != categoryId) return@forEach
            val t = raySphere(origin, dir, s.pos + Vec3(0f, 0.5f, 0f), 0.48f)
            if (t != null && t < bestT) {
                bestT = t
                best = id
            }
        }
        return best
    }

    companion object {
        const val SEAT_SPACING = 0.56f
        const val BOWL_SEAT_SPACING = 0.6f
        const val ROW_DEPTH = 0.9f
        const val AISLE = 1.3f

        fun wrap(a: Float): Float {
            var x = a
            while (x > PI) x -= (2 * PI).toFloat()
            while (x < -PI) x += (2 * PI).toFloat()
            return x
        }

        fun angleWithin(a: Float, a0: Float, a1: Float): Boolean {
            val span = a1 - a0
            val d = wrap(a - a0)
            val dd = if (d < 0) d + (2 * PI).toFloat() else d
            return dd <= span
        }

        /** Yaw agar sumbu -z lokal (depan kursi) menghadap [dir] (rotasi shader: p' = (c x + s z, -s x + c z)). */
        fun yawFacing(dir: Vec3): Float = atan2(-dir.x, -dir.z)
    }
}

/** Tabel panjang busur elips untuk menempatkan kursi berjarak sama. */
class ArcTable(private val rx: Float, private val rz: Float, samples: Int = 720) {
    private val angles = FloatArray(samples + 1)
    private val lengths = FloatArray(samples + 1)
    val length: Float

    init {
        var acc = 0f
        var prevX = rx
        var prevZ = 0f
        for (i in 0..samples) {
            val a = (2 * PI * i / samples).toFloat()
            val x = rx * cos(a)
            val z = rz * sin(a)
            if (i > 0) acc += sqrt((x - prevX) * (x - prevX) + (z - prevZ) * (z - prevZ))
            angles[i] = a
            lengths[i] = acc
            prevX = x
            prevZ = z
        }
        length = acc
    }

    fun angleAt(len: Float): Float {
        var lo = 0
        var hi = lengths.size - 1
        while (lo < hi - 1) {
            val m = (lo + hi) / 2
            if (lengths[m] < len) lo = m else hi = m
        }
        val span = lengths[hi] - lengths[lo]
        val t = if (span > 0f) (len - lengths[lo]) / span else 0f
        return angles[lo] + (angles[hi] - angles[lo]) * t
    }
}
