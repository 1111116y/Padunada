package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.screens.audience.VenuePick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pilih kursi/jumlah langsung di denah lalu langsung ke ringkasan (tanpa halaman daftar kursi). */
class VenuePickTest {

    private val repo = PadunadaRepository()
    private val concert = repo.concerts.value.first { it.id == "sore-di-jogja" }
    private val vip = concert.categories.first { it.id == "sdj-vip-tribun" }

    @Test
    fun seatsToggleUpToSixAndBecomeAnOrder() {
        val pick = VenuePick()
        val free = vip.seats.filter { !it.isSold }
        free.take(6).forEach { assertTrue(pick.toggleSeat(vip, it)) }
        assertFalse("kursi ke-7 ditolak", pick.toggleSeat(vip, free[6]))
        assertEquals(6, pick.count(vip))
        assertTrue("ketuk lagi = batal", pick.toggleSeat(vip, free[0]))
        assertEquals(5, pick.count(vip))
        assertEquals(vip.price * 5, pick.total(vip))

        val draft = pick.draft(concert, vip) { error("bukan kursi sistem") }
        assertNotNull(draft)
        assertEquals(free.subList(1, 6).map { it.id }, draft!!.selectedSeatIds)
        assertNotNull("draf bisa dibayar", repo.confirmSimulatedOrder(draft))
    }

    @Test
    fun soldSeatsCannotBePicked() {
        val repo = PadunadaRepository()
        val seat = vip.seats.first { !it.isSold }
        assertNotNull(repo.confirmSimulatedOrder(com.padunada.app.model.OrderDraft(concert.id, vip.id, selectedSeatIds = listOf(seat.id))))
        val fresh = repo.concerts.value.first { it.id == concert.id }.categories.first { it.id == vip.id }
        val pick = VenuePick()
        assertFalse(pick.toggleSeat(fresh, fresh.seats.first { it.id == seat.id }))
        assertNull("tanpa kursi belum bisa ke ringkasan", pick.draft(concert, fresh) { emptyList() })
    }

    @Test
    fun pickingInAnotherZoneStartsFresh() {
        val pick = VenuePick()
        pick.toggleSeat(vip, vip.seats.first { !it.isSold })
        val standing = concert.categories.first { it.unitType == TicketUnitType.STANDING_OR_FREE && !it.isSoldOut }
        pick.setQuantity(standing, 3)
        assertEquals(0, pick.count(vip))
        assertEquals(3, pick.draft(concert, standing) { emptyList() }!!.quantity)
    }

    @Test
    fun systemAssignedZoneGetsSeatNumbersFromRepository() {
        val zone = concert.categories.first { it.unitType == TicketUnitType.SYSTEM_ASSIGNED_SEAT && !it.isSoldOut }
        val pick = VenuePick()
        pick.setQuantity(zone, 99)
        assertEquals(VenuePick.maxQuantity(zone), pick.quantity(zone))
        pick.setQuantity(zone, 2)
        val draft = pick.draft(concert, zone) { n -> repo.assignSystemSeats(concert.id, zone.id, n) }!!
        assertEquals(listOf("S-01", "S-02"), draft.assignedSeatLabels)
        assertNotNull(repo.confirmSimulatedOrder(draft))
    }

    @Test
    fun tableUnitsAreChosenByTapping() {
        val (c, table) = repo.concerts.value.firstNotNullOf { c ->
            c.categories.firstOrNull { it.unitType == TicketUnitType.TABLE_OR_SESSION && it.tableUnits.any { u -> !u.isSold } && c.isOrderable }
                ?.let { c to it }
        }
        val pick = VenuePick()
        assertNull(pick.draft(c, table) { emptyList() })
        val unit = table.tableUnits.first { !it.isSold }
        pick.toggleUnit(table, unit.id)
        assertEquals(listOf(unit.id), pick.draft(c, table) { emptyList() }!!.selectedUnitIds)
    }
}
