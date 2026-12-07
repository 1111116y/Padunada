package com.padunada.app

import com.padunada.app.data.InMemoryStateStore
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.venue3d.VenueLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeatingTest {

    /** Setiap kursi bernomor yang tampil kosong bisa dibeli: sisa kuota = kursi kosong, dan semuanya ada di denah 3D. */
    @Test
    fun everyFreeNumberedSeatCanBeBought() {
        PadunadaRepository().concerts.value.forEach { c ->
            val layout = VenueLayout(c)
            c.categories.filter { it.unitType == TicketUnitType.SELF_SELECTED_SEAT && it.seats.isNotEmpty() }.forEach { cat ->
                assertEquals("kuota ${c.id}/${cat.id}", cat.seats.count { !it.isSold }, cat.remainingQuota)
                cat.seats.forEach { assertNotNull("kursi ${it.id} di 3D ${cat.id}", layout.seatPosition(it.id)) }
            }
        }
    }

    @Test
    fun allFreeNumberedSeatsCanBeOrderedUntilSoldOut() {
        val repo = PadunadaRepository()
        fun vip() = repo.concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-vip-tribun" }
        vip().seats.filter { !it.isSold }.chunked(6).forEach { chunk ->
            assertNotNull(repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = chunk.map { it.id })))
        }
        assertEquals(0, vip().remainingQuota)
        assertTrue(vip().isSoldOut)
        assertTrue(vip().seats.all { it.isSold })
    }

    /** Data tersimpan lama dengan kuota yang tidak sama dengan kursi kosong dikoreksi saat aplikasi dibuka. */
    @Test
    fun savedStaleQuotaIsSyncedOnRestart() {
        val store = InMemoryStateStore()
        val first = PadunadaRepository(store)
        assertNotNull(first.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("A-01"))))
        val snap = store.load()!!
        store.save(snap.copy(concerts = snap.concerts.map { c ->
            if (c.id != "sore-di-jogja") c
            else c.copy(categories = c.categories.map { if (it.id == "sdj-vip-tribun") it.copy(remainingQuota = 33) else it })
        }))
        val vip = PadunadaRepository(store).concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-vip-tribun" }
        assertEquals(vip.seats.count { !it.isSold }, vip.remainingQuota)
    }

    @Test
    fun systemAssignedSeatsAreUniqueAndReusedAfterCancel() {
        val repo = PadunadaRepository()
        val c = "sore-di-jogja"
        val cat = "sdj-balkon-samping"
        fun order(qty: Int) = repo.confirmSimulatedOrder(
            OrderDraft(concertId = c, categoryId = cat, quantity = qty, assignedSeatLabels = repo.assignSystemSeats(c, cat, qty))
        )!!
        val a = order(2)
        val b = order(3)
        val all = a.selectedSeatLabels + b.selectedSeatLabels
        assertEquals("tidak ada kursi ganda", all.size, all.distinct().size)
        // Kursi pesanan contoh "Baris S-21" di kategori ini juga tidak diberikan lagi.
        assertFalse(all.any { it.endsWith("S-21") })

        // Ringkasan lama yang memakai nomor yang sudah terpakai ditetapkan ulang saat konfirmasi.
        val stale = repo.confirmSimulatedOrder(OrderDraft(concertId = c, categoryId = cat, quantity = 1, assignedSeatLabels = a.selectedSeatLabels.take(1)))!!
        assertFalse(stale.selectedSeatLabels.first() in all)

        assertTrue(repo.cancelOrder(a.orderCode, byAdmin = false, reason = ""))
        assertEquals(a.selectedSeatLabels, repo.assignSystemSeats(c, cat, 2))
    }

    /** Titik POV zona tidak boleh berada di atas catwalk atau B-stage. */
    @Test
    fun zonePovIsNeverOnTheRunwayOrBStage() {
        val catwalkConcerts = PadunadaRepository().concerts.value.filter { it.stageConfig == StageConfig.CATWALK_B_STAGE }
        assertTrue(catwalkConcerts.isNotEmpty())
        catwalkConcerts.forEach { c ->
            val layout = VenueLayout(c)
            val walk = layout.stageRects[1]
            layout.sections.values.forEach { s ->
                val p = s.povPoint
                val onWalk = p.x in walk.x0..walk.x1 && p.z in walk.z0..walk.z1
                val dx = p.x - layout.bStageCenter.x
                val dz = p.z - layout.bStageCenter.z
                val onB = dx * dx + dz * dz < layout.bStageRadius * layout.bStageRadius
                assertFalse("POV ${c.id}/${s.category.id} di catwalk", onWalk)
                assertFalse("POV ${c.id}/${s.category.id} di B-stage", onB)
                s.floor?.let { r -> assertTrue("POV ${s.category.id} di dalam zonanya", p.x in r.x0..r.x1 && p.z in r.z0..r.z1) }
            }
        }
    }
}
