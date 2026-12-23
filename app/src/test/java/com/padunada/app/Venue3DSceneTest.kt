package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.ui.components.venue3d.CameraFlight
import com.padunada.app.ui.components.venue3d.CameraMatrices
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.MeshBuilder
import com.padunada.app.ui.components.venue3d.Projector
import com.padunada.app.ui.components.venue3d.SectionKind
import com.padunada.app.ui.components.venue3d.InstanceBatch
import com.padunada.app.ui.components.venue3d.PeopleAsset
import com.padunada.app.ui.components.venue3d.Rgb
import com.padunada.app.ui.components.venue3d.Templates
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenueAsset
import com.padunada.app.ui.components.venue3d.VenueCameras
import com.padunada.app.ui.components.venue3d.VenueModel
import com.padunada.app.ui.components.venue3d.VenuePhotos
import kotlinx.serialization.json.Json
import com.padunada.app.model.StageConfig
import com.padunada.app.model.VenueFamily
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Venue3DSceneTest {

    private val concerts = PadunadaRepository().concerts.value
    private val sore = concerts.first { it.id == "sore-di-jogja" }
    private val vip = sore.categories.first { it.id == "sdj-vip-tribun" }

    @Test
    fun everyDataSeatGetsAPlaceInItsZoneAndFrontRowsAreLower() {
        val layout = VenueLayout(sore)
        vip.seats.forEach { assertNotNull(it.id, layout.seatPosition(it.id)) }
        val rowA = layout.seatPosition("A-08")!!
        val rowC = layout.seatPosition("C-08")!!
        assertTrue("baris C lebih tinggi dari A", rowC.y > rowA.y)
        assertTrue("baris A lebih dekat ke panggung", dist(rowA, layout.stageFocus) < dist(rowC, layout.stageFocus))
        // Kursi bernomor berurutan dari kiri ke kanan penonton dan berjarak nyata (bukan blok raksasa).
        val a1 = layout.seatPosition("A-07")!!
        val a2 = layout.seatPosition("A-08")!!
        assertTrue(dist(a1, a2) in 0.4f..1.2f)
    }

    @Test
    fun stadiumTribunesBecomeBowlSectorsAndStandingZonesStayOnTheField() {
        val bts = concerts.first { it.id == "bts-arirang-gbk" }
        val layout = VenueLayout(bts)
        assertTrue(layout.isBowl)
        assertEquals(SectionKind.FLOOR, layout.sections["bts-soundcheck"]!!.kind)
        assertEquals(SectionKind.BOWL_SECTOR, layout.sections["bts-cat1"]!!.kind)
        // Ribuan kursi mangkuk seperti stadion sungguhan, dan sektor belakang panggung ditutup.
        assertTrue(layout.seats.size > 10_000)
        assertTrue(layout.seats.any { it.closed })
        assertTrue(layout.seats.any { it.categoryId == "bts-cat1" })
    }

    /**
     * "VVIP Seated" Westlife adalah kursi di lapangan, bukan tribun: dulu dipasang di tribun belakang
     * panggung sehingga POV-nya memandang punggung layar.
     */
    @Test
    fun fieldSeatsStandInFrontOfTheStageAndFaceIt() {
        val westlife = concerts.first { it.id == "westlife-25-gbk" }
        val layout = VenueLayout(westlife)
        val stageFront = layout.stageRects.maxOf { it.z1 }
        val section = layout.sections["wl-vvip"]!!
        val rect = section.floor
        assertNotNull("wl-vvip punya tapak di lapangan", rect)
        assertTrue("mata POV di depan panggung", section.povPoint.z > stageFront)
        assertTrue("mata POV di dalam zonanya", section.povPoint.x in rect!!.x0..rect.x1 && section.povPoint.z in rect.z0..rect.z1)
        assertTrue("tinggi mata duduk di lantai", section.povPoint.y in 1f..1.6f)

        val seats = layout.seats.filter { it.categoryId == "wl-vvip" }
        assertTrue("zona terisi kursi", seats.size > 100)
        seats.forEach {
            assertTrue("kursi di depan panggung", it.pos.z > stageFront)
            assertTrue("kursi di lantai", it.pos.y < 0.5f)
            assertEquals("kursi menghadap panggung", 0f, it.yaw, 0.01f)
        }
        westlife.categories.first { it.id == "wl-vvip" }.seats.forEach { s ->
            val eye = layout.povEye("wl-vvip", s.id)
            assertTrue("mata ${s.id} di depan panggung", eye.z > stageFront)
        }
        // Kamera zona ada di belakang penonton: label zona dan label baris tidak menutupi kursi yang dipilih.
        val picked = layout.seats.filter { it.categoryId == "wl-vvip" && it.dataSeatId != null }.map { it.pos }
        assertTrue("kamera di belakang blok", VenueCameras.focus(layout, "wl-vvip").eye.z > rect.z1)
        assertTrue("info zona di belakang blok", layout.infoAnchor("wl-vvip")!!.z > rect.z1)
        assertTrue("pin zona di atas blok", section.labelAnchor.z in rect.z0..rect.z1)
        layout.rowAnchors("wl-vvip").forEach { (row, p) -> assertEquals("label baris $row", picked.minOf { it.x }, p.x, 0.01f) }
        // Tribun di belakang panggung kembali tertutup, dan tribun lain tetap sektor mangkuk.
        assertTrue(layout.seats.any { it.closed && it.pos.z < layout.stageFocus.z && abs(it.pos.x) < 1f })
        assertEquals(SectionKind.BOWL_SECTOR, layout.sections["wl-silver"]!!.kind)
    }

    /** Panggung bercatwalk: kursi lapangan memberi jalan, tidak berdiri di atas catwalk atau B-stage. */
    @Test
    fun fieldSeatsLeaveTheRunwayFree() {
        val westlife = concerts.first { it.id == "westlife-25-gbk" }
        val layout = VenueLayout(westlife.copy(stageConfig = StageConfig.CATWALK_B_STAGE))
        val seats = layout.seats.filter { it.categoryId == "wl-vvip" }
        assertTrue(seats.size > 100)
        seats.forEach { s ->
            assertTrue(layout.stageRects.none { s.pos.x in it.x0..it.x1 && s.pos.z in it.z0..it.z1 })
            assertTrue(dist(Vec3(s.pos.x, 0f, s.pos.z), layout.bStageCenter) > layout.bStageRadius)
        }
    }

    /**
     * Sidik denah hanya mencakup data konser, jadi perubahan aturan di [VenueLayout] tidak membuatnya
     * berbeda. Titik POV di meta foto harus tetap sama dengan yang dihitung aplikasi sekarang, dan mata
     * panorama yang dipakai saat render tidak boleh berada di belakang panggung.
     */
    @Test
    fun renderedPhotosUseTheCurrentViewpoints() {
        val root = java.io.File("src/main/assets/venue_photos")
        val json = Json { ignoreUnknownKeys = true }
        root.listFiles { f -> f.isDirectory && !f.name.endsWith(".tmp") }.orEmpty().forEach { dir ->
            val layout = VenueLayout(concerts.first { it.id == dir.name })
            val meta = json.decodeFromString(VenuePhotos.Meta.serializer(), java.io.File(dir, "meta.json").readText())
            meta.zones.forEach { z ->
                val now = VenueCameras.pov(layout, z.id, null)
                assertTrue("POV ${dir.name}/${z.id}: foto ${z.pov.eye}, aplikasi ${now.eye}", dist(now.eye, z.pov.eye.toVec()) < 0.05f)
            }
        }
        val westlife = json.decodeFromString(VenuePhotos.Meta.serializer(), java.io.File(root, "westlife-25-gbk/meta.json").readText())
        val layout = VenueLayout(concerts.first { it.id == "westlife-25-gbk" })
        val eye = westlife.zones.first { it.id == "wl-vvip" }.panoEye!!
        assertTrue("mata panorama wl-vvip di depan panggung", eye.z > layout.stageRects.maxOf { it.z1 })
    }

    @Test
    fun tapRayHitsTheZoneUnderTheCursor() {
        val layout = VenueLayout(sore)
        val target = layout.sections["sdj-reguler"]!!.focusTarget
        val pose = CameraPose.around(target, yawRad = 0.3f, pitchRad = 0.9f, distance = 40f)
        val projector = Projector(pose, 1080f, 2000f)
        val screen = projector.project(target)!!
        assertEquals("sdj-reguler", layout.pickZone(pose.eye, projector.ray(screen)))
        // Ketuk kursi data dari dekat, dari sisi panggung (seperti kamera fokus tribun di aplikasi).
        val seat = layout.seatPosition("B-08")!! + Vec3(0f, 0.5f, 0f)
        val close = CameraPose.around(seat, CameraPose.yawFrom(layout.stageFocus, seat), 0.7f, 8f)
        val p2 = Projector(close, 1080f, 2000f)
        assertEquals("B-08", layout.pickDataSeat(vip.id, close.eye, p2.ray(p2.project(seat)!!)))
    }

    @Test
    fun gpuMatrixMatchesCpuProjection() {
        val pose = CameraPose.around(Vec3(3f, 1f, -4f), 0.5f, 0.8f, 60f)
        val w = 1080f
        val h = 2200f
        val m = CameraMatrices.viewProjection(pose, w, h)
        val p = Vec3(10f, 2f, 5f)
        val cx = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
        val cy = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
        val cw = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
        val gpu = Offset(w / 2f + cx / cw * w / 2f, h / 2f - cy / cw * h / 2f)
        val cpu = Projector(pose, w, h).project(p)!!
        assertTrue(abs(gpu.x - cpu.x) < 0.5f && abs(gpu.y - cpu.y) < 0.5f)
        assertNull(Projector(pose, w, h).project(pose.eye + (pose.eye - pose.target)))
    }

    @Test
    fun flightStartsAndEndsAtTheRequestedPoses() {
        val a = CameraPose.around(Vec3(0f, 0f, 0f), 0f, 0.8f, 100f)
        val b = CameraPose(Vec3(5f, 3f, 20f), Vec3(0f, 2f, -20f), 62f)
        val f = CameraFlight(a, b, lift = 12f, approach = 6f)
        assertTrue(dist(f.at(0f).eye, a.eye) < 0.01f)
        assertTrue(dist(f.at(1f).eye, b.eye) < 0.01f)
        assertEquals(62f, f.at(1f).fovDeg, 0.01f)
    }

    @Test
    fun everyVenueFamilyBuildsGeometryWithoutErrors() {
        concerts.filter { it.hasFloorPlan && it.categories.isNotEmpty() }.forEach { c ->
            val model = VenueModel(VenueLayout(c))
            assertTrue(c.id, model.staticMesh.size % MeshBuilder.STRIDE == 0 && model.staticMesh.isNotEmpty())
            val state = VenueModel.ViewState(null, null, null, null)
            assertTrue(c.id, model.seatInstances(state).count >= 0)
            assertTrue(c.id, model.staticMesh.none { it.isNaN() })
        }
    }

    @Test
    fun povSeatIsHiddenFromItsOwnView() {
        val model = VenueModel(VenueLayout(sore))
        val all = model.seatInstances(VenueModel.ViewState(vip.id, vip.id, "B-08", null)).count
        val hidden = model.seatInstances(VenueModel.ViewState(null, vip.id, "B-08", "B-08")).count
        assertEquals(all - 1, hidden)
    }

    private fun dist(a: Vec3, b: Vec3) = (a - b).length()

    /** Penonton nyata mode 3D: ukuran badan wajar, berdiri di lantai, dan tiap tingkat rincian makin ringan. */
    @Test
    fun peopleAssetIsReadableAndStandsOnTheFloor() {
        val people = java.io.File("src/main/assets/venues/people.pvp").inputStream().use { PeopleAsset.decode(it) }
        assertTrue("jumlah orang ${people.size}", people.size >= 10)
        val s = MeshBuilder.STRIDE
        people.forEachIndexed { i, who ->
            val levels = listOf(who.near, who.mid, who.far)
            assertTrue("orang $i: makin jauh makin ringan", levels.zipWithNext().all { (a, b) -> a.size > b.size })
            levels.forEach { mesh ->
                assertEquals(0, mesh.size % (3 * s))
                val y = mesh.indices.step(s).map { mesh[it + 1] }
                assertTrue("orang $i: tinggi ${y.max()}", y.max() in 1.5f..2.2f)
                assertTrue("orang $i: telapak ${y.min()}", y.min() > -0.02f)
                assertTrue("orang $i: lebar badan", mesh.indices.step(s).all { abs(mesh[it]) < 0.9f && abs(mesh[it + 2]) < 0.9f })
            }
            // Yang dekat dan sedang bertekstur (r, g = koordinat atlas), yang jauh cukup warna titik.
            listOf(who.near, who.mid).forEach { mesh ->
                val textured = mesh.indices.step(s).filter { mesh[it + 10] == PeopleAsset.TEXTURED.toFloat() }
                assertTrue("orang $i: tubuhnya bertekstur", textured.size > mesh.size / s * 0.9f)
                assertTrue("orang $i: koordinat atlas", textured.all { mesh[it + 6] in 0f..1f && mesh[it + 7] in 0f..1f } && textured.map { mesh[it + 6] }.distinct().size > 100)
            }
            assertTrue("orang $i: tingkat jauh tanpa tekstur", who.far.indices.step(s).none { who.far[it + 10] == PeopleAsset.TEXTURED.toFloat() })
        }
        assertTrue("sebagian baju berwarna beda-beda", people.count { p -> p.far.indices.step(s).any { p.far[it + 6] == p.far[it + 7] && p.far[it + 7] == p.far[it + 8] && p.far[it + 6] > 0.5f } } >= 6)
        assertTrue("atlas ada", java.io.File("src/main/assets/venues/people.webp").length() > 100_000)
        // Setiap penonton tetap ada tepat sekali, dan yang di dekat kamera memakai model rinci.
        val crowd = InstanceBatch(Templates.person)
        repeat(60) { crowd.add(Vec3(0f, 0.08f, -it.toFloat()), 0f, Rgb(0.2f, 0.2f, 0.2f), 1f) }
        val batches = crowd.asPeople(people, Vec3(0f, 1.6f, 0f), near = 6f, mid = 17f)
        assertEquals(60, batches.sumOf { it.count })
        val near = people.map { it.near }.toSet()
        assertEquals(6, batches.filter { b -> near.any { it === b.template } }.sumOf { it.count })
        // Orang yang sama tidak berdiri berdekatan, dan musisi hanya ada di panggung.
        val chosen = PeopleAsset.casting(people, crowd.toArray())
        chosen.toList().windowed(3).forEach { w -> assertEquals("berurutan: $w", 3, w.toSet().size) }
        assertTrue(chosen.none { it >= 21 })
        val stage = InstanceBatch(Templates.person)
        repeat(3) { stage.add(Vec3(it * 2f, 1f, 0f), 0f, Rgb(0.1f, 0.1f, 0.1f), InstanceBatch.PERFORMER_SCALE) }
        assertEquals(setOf(20, 21, 22), PeopleAsset.casting(people, stage.toArray()).toSet())
    }

    /** Penonton mode 3D tidak saling menembus, dan tidak berdiri di dalam panggung, catwalk, atau B-stage. */
    @Test
    fun spectatorsKeepTheirDistanceAndStayOffTheStage() {
        concerts.filter { it.hasFloorPlan && it.categories.isNotEmpty() }.forEach { concert ->
            val layout = VenueLayout(concert)
            val o = InstanceBatch.STRIDE
            val data = VenueModel(layout, liveShow = true).crowd().first.toArray()
            val people = (data.indices step o).filter { data[it + 7] != InstanceBatch.PERFORMER_SCALE }.map { Vec3(data[it], data[it + 1], data[it + 2]) }
            assertTrue("${concert.id}: penonton di panggung", people.none { layout.onStage(it, 0.3f) })
            val sorted = people.sortedBy { it.x }
            sorted.forEachIndexed { i, p ->
                var k = i + 1
                while (k < sorted.size && sorted[k].x - p.x < 0.5f) {
                    assertTrue("${concert.id}: dua orang bertumpuk di $p", dist(p, sorted[k]) >= 0.5f)
                    k++
                }
            }
        }
    }

    /** Gambar layar LED mode 3D memuat sidik judul konser; judul contoh yang berubah harus dibuatkan gambar baru. */
    @Test
    fun ledImagesMatchTheConcertTitles() {
        val led = java.io.File("src/main/assets/led")
        java.io.File("src/main/assets/venue_photos").listFiles { f -> f.isDirectory && !f.name.endsWith(".tmp") }.orEmpty().forEach { dir ->
            val title = concerts.first { it.id == dir.name }.title
            val crc = java.util.zip.CRC32().apply { update(title.toByteArray()) }.value
            for (kind in listOf("main", "side", "ribbon")) {
                val f = java.io.File(led, "${dir.name}_%08x_$kind.webp".format(crc))
                assertTrue("${f.name} belum dibuat: python tools/blender/pov_art.py --app", f.exists())
            }
        }
    }

    @Test
    fun blenderAssetsExistForEveryFamilyAndMatchTheLayout() {
        // Tes JVM berjalan dari folder modul app.
        val dir = java.io.File("src/main/assets/venues")
        val concerts = PadunadaRepository().concerts.value
        VenueFamily.entries.forEach { family ->
            val file = java.io.File(dir, "${family.name}.pvm")
            assertTrue("Aset Blender ${family.name} belum dibuat (tools/blender/venue_builder.py)", file.exists())
            val mesh = file.inputStream().use { VenueAsset.decode(it) }
            assertEquals(0, mesh.size % (3 * MeshBuilder.STRIDE))
            assertTrue("${family.name}: aset kosong", mesh.size > 3 * MeshBuilder.STRIDE * 1000)
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE
            for (i in mesh.indices step MeshBuilder.STRIDE) {
                assertTrue("${family.name}: NaN", !mesh[i].isNaN() && !mesh[i + 1].isNaN() && !mesh[i + 2].isNaN())
                minX = minOf(minX, mesh[i]); maxX = maxOf(maxX, mesh[i]); minY = minOf(minY, mesh[i + 1])
                val mat = mesh[i + 10]
                assertTrue("${family.name}: material $mat", mat in 0f..6f)
            }
            // Aset harus menutupi tapak venue dari tata letak aplikasi (koordinat sama, tidak tergeser).
            val sample = concerts.firstOrNull { it.venueFamily == family && it.categories.isNotEmpty() }
            if (sample != null) {
                val fp = VenueLayout(sample).footprint
                assertTrue("${family.name}: aset tidak menutupi tapak", minX < fp.x0 && maxX > fp.x1)
                val model = VenueModel(VenueLayout(sample), mesh)
                assertTrue(model.staticMesh.size > mesh.size)
            }
            // Bukit & batu karang sengaja terbenam sebagian; cukup pastikan tidak ada geometri liar.
            assertTrue("${family.name}: geometri terlalu jauh di bawah tanah", minY > -40f)
        }
    }

    /**
     * Setiap folder foto render Blender harus cocok dengan denah konser saat ini (sidik denah sama) dan
     * lengkap: overview, foto zona, dan panorama untuk setiap kategori. Foto basi = aplikasi jatuh ke 3D.
     */
    @Test
    fun renderedPhotosMatchTheirConcertLayouts() {
        val root = java.io.File("src/main/assets/venue_photos")
        val dirs = root.listFiles { f -> f.isDirectory && !f.name.endsWith(".tmp") }.orEmpty()
        val concerts = PadunadaRepository().concerts.value.associateBy { it.id }
        val json = Json { ignoreUnknownKeys = true }
        dirs.forEach { dir ->
            val concert = concerts[dir.name]
            assertNotNull("foto untuk konser yang tidak ada: ${dir.name}", concert)
            val meta = json.decodeFromString(VenuePhotos.Meta.serializer(), java.io.File(dir, "meta.json").readText())
            assertEquals("sidik denah ${dir.name}", VenuePhotos.layoutHash(concert!!), meta.layoutHash)
            assertTrue(java.io.File(dir, "overview.webp").isFile)
            concert.categories.forEach { c ->
                assertNotNull("zona ${c.id} di meta ${dir.name}", meta.zones.find { it.id == c.id })
                assertTrue("zone_${c.id}.webp", java.io.File(dir, "zone_${c.id}.webp").isFile)
                assertTrue("pano_${c.id}.webp", java.io.File(dir, "pano_${c.id}.webp").isFile)
            }
        }
    }
}
