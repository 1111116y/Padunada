package com.padunada.app

import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PadunadaRepositoryTest {

    @Test
    fun seedDataContainsRequiredScenariosAndEnums() {
        val repo = PadunadaRepository()
        val concerts = repo.concerts.value
        val orders = repo.orders.value
        val reports = repo.reports.value

        assertEquals(12, VenueFamily.entries.size)
        assertEquals(5, StageConfig.entries.size)
        assertEquals(4, TicketUnitType.entries.size)
        assertEquals(6, EditorialStatus.entries.size)

        assertTrue(concerts.any { it.id == "sore-di-jogja" })
        assertTrue(concerts.any { it.id == "so7-makassar" })
        assertTrue(concerts.any { it.id == "jaga-irama-jambi" && it.auditHistory.isNotEmpty() })
        assertTrue(concerts.any { it.id == "bts-arirang-gbk" && it.availabilityStatus == TicketAvailabilityStatus.SOLD_OUT })
        assertTrue(concerts.any { it.id == "iu-world-tour-2027" && !it.hasFloorPlan })
        assertTrue(concerts.any { it.editorialStatus == EditorialStatus.DRAFT })
        assertTrue(concerts.any { it.editorialStatus == EditorialStatus.NEEDS_CLARIFICATION })

        val pn260002 = orders.find { it.orderCode == "PN-260002" }
        assertNotNull(pn260002)
        assertEquals(500_000L, pn260002!!.totalPrice)
        assertEquals(listOf("B-12", "B-13"), pn260002.selectedSeatLabels)

        val lp002 = reports.find { it.reportId == "LP-002" }
        assertNotNull(lp002)
        assertEquals("PN-260002", lp002!!.orderCode)
    }

    @Test
    fun adminReplyAndScheduleUpdateSyncImmediately() {
        val repo = PadunadaRepository()

        repo.updateReportByAdmin("LP-002", ReportStatus.RESOLVED, "Kursi bebas penghalang.")
        val updatedReport = repo.reports.value.first { it.reportId == "LP-002" }
        assertEquals(ReportStatus.RESOLVED, updatedReport.status)
        assertEquals("Kursi bebas penghalang.", updatedReport.adminReply)

        val sore = repo.concerts.value.first { it.id == "sore-di-jogja" }
        repo.saveOrUpdateConcertByAdmin(
            existingConcertId = sore.id,
            title = sore.title,
            eventType = sore.eventType,
            artistNames = sore.artistNamesDisplay,
            city = sore.city,
            venueName = "Arena Suara Hall Utama",
            venueFamily = sore.venueFamily,
            stageConfig = sore.stageConfig,
            dateLabel = sore.dateLabel,
            timeAndTimezone = sore.timeAndTimezone,
            promoter = sore.promoter,
            officialChannel = sore.officialChannel,
            sourceUrl = sore.sourceUrl,
            hasFloorPlan = true,
            targetEditorialStatus = EditorialStatus.POSTPONED,
            availabilityStatus = sore.availabilityStatus,
            statusNote = "Jadwal ditunda sementara.",
            officialGuidance = "Pantau pengumuman resmi.",
            categories = sore.categories
        )

        val updatedOrder = repo.orders.value.first { it.orderCode == "PN-260002" }
        assertEquals(EditorialStatus.POSTPONED, updatedOrder.concertEditorialStatus)
        assertEquals("Arena Suara Hall Utama", updatedOrder.venueName)

        val updatedConcert = repo.concerts.value.first { it.id == "sore-di-jogja" }
        assertTrue(updatedConcert.auditHistory.isNotEmpty())
    }

    @Test
    fun archiveSimulationTwoFestivalBEquals650k() {
        val repo = PadunadaRepository()
        val order = repo.confirmSimulatedOrder(
            OrderDraft(
                concertId = "so7-makassar",
                categoryId = "so7-fest-b",
                quantity = 2
            )
        )
        assertNotNull(order)
        assertEquals(650_000L, order!!.totalPrice)
    }
}
