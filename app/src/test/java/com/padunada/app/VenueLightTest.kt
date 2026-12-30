package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenueLight
import com.padunada.app.ui.components.venue3d.VenueModel
import com.padunada.app.ui.components.venue3d.VenuePhotos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

/** Kisi cahaya hasil `tools/blender/light_bake.py` harus cocok dengan denah konser dan masuk akal isinya. */
class VenueLightTest {

    private val concerts = PadunadaRepository().concerts.value.associateBy { it.id }
    private val files = File("src/main/assets/venue_light").listFiles { f -> f.extension == "pvl" }.orEmpty()

    @Test
    fun everyBakedLightBelongsToAConcertAndCoversItsAudience() {
        assertTrue("belum ada cahaya yang dipanggang", files.isNotEmpty())
        files.forEach { file ->
            val concert = concerts[file.nameWithoutExtension]
            assertNotNull("cahaya untuk konser yang tidak ada: ${file.name}", concert)
            assertEquals("venue_light/${file.name}", VenueLight.path(concert!!.id))
            val light = read(file, VenuePhotos.layoutHash(concert))
            val layout = VenueLayout(concert)
            val points = layout.seats.map { it.pos } + layout.stageFocus +
                layout.sections.values.mapNotNull { it.floor }.flatMap { listOf(Vec3(it.x0, 0f, it.z0), Vec3(it.x1, 0f, it.z1)) }
            points.forEach { p ->
                assertTrue("${file.name}: $p di luar kisi", p.x in light.min.x..light.min.x + light.size.x)
                assertTrue("${file.name}: $p di luar kisi", p.y + 0.5f in light.min.y..light.min.y + light.size.y)
                assertTrue("${file.name}: $p di luar kisi", p.z in light.min.z..light.min.z + light.size.z)
            }
        }
    }

    @Test
    fun audienceInFrontOfTheScreenIsBrighterThanBehindIt() {
        files.forEach { file ->
            val concert = concerts.getValue(file.nameWithoutExtension)
            val light = read(file, VenuePhotos.layoutHash(concert))
            val screen = VenueModel(VenueLayout(concert), null, liveShow = true).stageScreens.first()
            // Penonton menghadap layar dari arah z positif: sisi 5 (-z) menerima cahaya panggung.
            val front = stage(light, Vec3(screen.center.x, 3f, screen.center.z + 18f), side = 5)
            val behind = stage(light, Vec3(screen.center.x, 3f, screen.center.z - 12f), side = 5)
            assertTrue("${file.name}: depan $front, belakang $behind", front > behind * 4f)
        }
    }

    @Test
    fun lightFromAnotherLayoutIsRejected() {
        files.forEach { file -> assertTrue(runCatching { read(file, "denah-lain") }.isFailure) }
    }

    @Test
    fun halfFloatConversionKeepsTheValue() {
        for (v in listOf(0f, 1e-3f, 0.0312f, 0.5f, 0.9999f, 1f, 2.53f, 5.97f, 1000f)) {
            assertEquals(v, fromHalf(VenueLight.toHalf(v)), v * 0.001f)
        }
    }

    private fun read(file: File, hash: String) = file.inputStream().use { VenueLight.decode(it, hash) }

    /** Terang cahaya panggung pada titik kisi terdekat, dari arah [side]. */
    private fun stage(light: VenueLight, p: Vec3, side: Int): Float {
        fun near(v: Float, min: Float, size: Float, n: Int) = ((v - min) / size * (n - 1) + 0.5f).toInt().coerceIn(0, n - 1)
        val x = near(p.x, light.min.x, light.size.x, light.nx)
        val y = near(p.y, light.min.y, light.size.y, light.ny)
        val z = near(p.z, light.min.z, light.size.z, light.nz)
        return fromHalf(light.texels.getShort((((z * VenueLight.SIDES + side) * light.ny + y) * light.nx + x) * 4))
    }

    private fun fromHalf(h: Short): Float {
        val bits = h.toInt() and 0xFFFF
        val exponent = bits ushr 10
        return if (exponent == 0) 0f else (1f + (bits and 0x3FF) / 1024f) * 2f.pow(exponent - 15)
    }
}
