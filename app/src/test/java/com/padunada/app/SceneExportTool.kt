package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.InstanceBatch
import com.padunada.app.ui.components.venue3d.Rgb
import com.padunada.app.ui.components.venue3d.Templates
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueAsset
import com.padunada.app.ui.components.venue3d.VenueCameras
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenueModel
import com.padunada.app.ui.components.venue3d.VenuePhotos
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bukan tes biasa: mengekspor scene lengkap tiap konser (geometri + kamera) untuk dirender
 * fotorealistis oleh `tools/blender/photo_render.py` dan untuk dipanggang cahayanya oleh
 * `tools/blender/light_bake.py`. Tidak melakukan apa pun kecuali dijalankan:
 *
 *   gradlew testDebugUnitTest --tests "*SceneExportTool*" -PpadunadaExportDir=<repo>/tools/blender/out/scenes
 */
class SceneExportTool {

    @Test
    fun exportScenes() {
        val dir = System.getProperty("padunada.exportDir").orEmpty()
        if (dir.isBlank()) return
        val only = System.getProperty("padunada.exportOnly").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val assets = File("src/main/assets/venues")
        PadunadaRepository().concerts.value
            .filter { it.hasFloorPlan && it.categories.isNotEmpty() }
            .filter { only.isEmpty() || it.id in only }
            .forEach { concert ->
                val layout = VenueLayout(concert)
                val asset = File(assets, "${concert.venueFamily.name}.pvm").takeIf { it.exists() }?.inputStream()?.use { VenueAsset.decode(it) }
                val model = VenueModel(layout, asset)
                val out = File(dir, concert.id).apply { mkdirs() }
                val neutral = VenueModel.ViewState(null, null, null, null, neutral = true)

                writeFloats(File(out, "static.f32"), model.staticMesh + model.zoneFloors(neutral))
                writeFloats(File(out, "beams.f32"), model.beamMesh)
                writeFloats(File(out, "seat_template.f32"), Templates.seat)
                writeFloats(File(out, "seat_inst.f32"), recolor(model.seatInstances(neutral), photoSeatColor(concert.venueFamily)))
                val (people, tables) = model.crowd()
                writeFloats(File(out, "person_template.f32"), Templates.person)
                writeFloats(File(out, "person_inst.f32"), people.toArray())
                writeFloats(File(out, "table_template.f32"), Templates.table)
                writeFloats(File(out, "table_inst.f32"), tables.toArray())

                // Scene persis seperti mode 3D (rig panggung hidup) untuk memanggang cahaya: tools/blender/light_bake.py.
                val live = VenueModel(layout, asset, liveShow = true)
                writeFloats(File(out, "live.f32"), live.staticMesh + live.zoneFloors(neutral))
                writeFloats(File(out, "live_seat_template.f32"), Templates.seatFar)
                writeFloats(File(out, "live_seat_inst.f32"), live.seatInstances(neutral).toArray())
                val (crowd, crowdTables) = live.crowd()
                writeFloats(File(out, "live_person_inst.f32"), crowd.toArray())
                writeFloats(File(out, "live_table_inst.f32"), crowdTables.toArray())

                val meta = buildJsonObject {
                    put("concertId", concert.id)
                    put("family", concert.venueFamily.name)
                    put("layoutHash", VenuePhotos.layoutHash(concert))
                    put("width", VenuePhotos.PHOTO_WIDTH)
                    put("height", VenuePhotos.PHOTO_HEIGHT)
                    put("panoWidth", VenuePhotos.PANO_WIDTH)
                    put("span", VenueCameras.span(layout))
                    put("overview", pose(VenueCameras.overview(layout)))
                    putJsonArray("zones") {
                        concert.categories.forEach { c ->
                            add(buildJsonObject {
                                put("id", c.id)
                                put("name", c.name)
                                put("focus", pose(VenueCameras.focus(layout, c.id)))
                                put("pov", pose(VenueCameras.pov(layout, c.id, null)))
                            })
                        }
                    }
                    putJsonObject("stageFocus") { vec(layout.stageFocus) }
                    putJsonArray("glows") {
                        live.stageGlows.forEach { g ->
                            add(buildJsonObject {
                                putJsonObject("center") { vec(g.center) }
                                put("size", g.size)
                            })
                        }
                    }
                    model.interior?.let { room ->
                        putJsonObject("interior") {
                            put("x0", room.rect.x0); put("z0", room.rect.z0)
                            put("x1", room.rect.x1); put("z1", room.rect.z1)
                            put("height", room.height)
                        }
                    }
                }
                File(out, "meta.json").writeText(meta.toString())
                println("EXPORT ${concert.id} static=${model.staticMesh.size / 11 / 3} tris")
            }
    }

    private fun pose(p: CameraPose): JsonObject = buildJsonObject {
        putJsonObject("eye") { vec(p.eye) }
        putJsonObject("target") { vec(p.target) }
        put("fov", p.fovDeg)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.vec(v: Vec3) {
        put("x", v.x); put("y", v.y); put("z", v.z)
    }

    /** Kursi di foto memakai warna asli venue (status kursi ditampilkan lapisan UI aplikasi). */
    private fun photoSeatColor(f: VenueFamily): Rgb = when (f) {
        VenueFamily.THEATER_AUDITORIUM, VenueFamily.BALLROOM_HOTEL -> Rgb.hex(0x8E2B33)
        VenueFamily.HALL_CONVENTION -> Rgb.hex(0x3A3F47)
        VenueFamily.CLUB_INTIMATE -> Rgb.hex(0x5A3E2B)
        VenueFamily.COASTAL_BEACH_CLUB -> Rgb.hex(0xEDE3D1)
        else -> Rgb.hex(0x2F5FB3)
    }

    private fun recolor(batch: InstanceBatch, c: Rgb): FloatArray {
        val a = batch.toArray()
        for (i in a.indices step InstanceBatch.STRIDE) {
            a[i + 4] = c.r; a[i + 5] = c.g; a[i + 6] = c.b
        }
        return a
    }

    private fun writeFloats(f: File, data: FloatArray) {
        val buf = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.asFloatBuffer().put(data)
        f.writeBytes(buf.array())
    }

}
