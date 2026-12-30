package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueAsset
import com.padunada.app.ui.components.venue3d.VenueCameras
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenueLight
import com.padunada.app.ui.components.venue3d.VenueModel
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bukan tes biasa: mengekspor geometri mode 3D tiap konser supaya cahayanya bisa dipanggang oleh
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
                writeFloats(File(out, "live.f32"), model.staticMesh + model.zoneFloors(neutral))

                val meta = buildJsonObject {
                    put("concertId", concert.id)
                    put("family", concert.venueFamily.name)
                    put("layoutHash", VenueLight.layoutHash(concert))
                    put("span", VenueCameras.span(layout))
                    putJsonObject("overview") { putJsonObject("target") { vec(VenueCameras.overviewTarget(layout)) } }
                    putJsonArray("glows") {
                        model.stageGlows.forEach { g ->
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

    private fun JsonObjectBuilder.vec(v: Vec3) {
        put("x", v.x); put("y", v.y); put("z", v.z)
    }

    private fun writeFloats(f: File, data: FloatArray) {
        val buf = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.asFloatBuffer().put(data)
        f.writeBytes(buf.array())
    }
}
