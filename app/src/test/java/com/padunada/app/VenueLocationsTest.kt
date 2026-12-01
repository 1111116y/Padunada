package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.ui.components.VenueLocations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VenueLocationsTest {
    private val concerts = PadunadaRepository().concerts.value

    @Test
    fun simulatedOrUnlistedVenuesHaveNoMapLink() {
        concerts.filter { it.isSimulationEvent || it.venueName.contains("belum tercantum", true) }.forEach {
            assertNull(it.id, VenueLocations.mapsQuery(it))
        }
        assertNull(VenueLocations.mapsQuery(concerts.first { it.id == "sore-di-jogja" }))
    }

    @Test
    fun everyRealSeedVenueHasAnExactVerifiedLocation() {
        val real = concerts.filter { !it.isSimulationEvent && !it.venueName.contains("belum tercantum", true) && !it.venueName.contains("(Simulasi)", true) }
        assertTrue(real.size >= 15)
        real.forEach { c ->
            val q = VenueLocations.mapsQuery(c)
            assertNotNull(c.id, q)
            // Setiap venue seed punya kueri tepat yang sudah dicek di Google Maps (bukan pencarian umum).
            assertTrue("${c.id} belum punya lokasi tepat: ${c.venueName}", VenueLocations.hasExactLocation(c))
        }
        assertEquals(
            "Stadion Utama Gelora Bung Karno, Jl. Pintu Satu Senayan, Jakarta Pusat",
            VenueLocations.mapsQuery(concerts.first { it.id == "bts-arirang-gbk" })
        )
    }

    @Test
    fun unknownVenueFromAdminFallsBackToNameAndCity() {
        val c = concerts.first { it.id == "bts-arirang-gbk" }.copy(venueName = "Gedung Baru Musik", city = "Bandung")
        assertEquals("Gedung Baru Musik, Bandung", VenueLocations.mapsQuery(c))
    }
}
