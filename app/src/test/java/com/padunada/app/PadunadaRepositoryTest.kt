package com.padunada.app

import com.padunada.app.data.FileStateStore
import com.padunada.app.data.InMemoryStateStore
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.screens.admin.replyTemplateFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun venueChangeHoldsFloorPlanForReviewUntilAdminConfirms() {
        val repo = PadunadaRepository()
        val sore = repo.concerts.value.first { it.id == "sore-di-jogja" }

        fun save(venue: String, confirmed: Boolean) = repo.saveOrUpdateConcertByAdmin(
            existingConcertId = sore.id,
            title = sore.title,
            eventType = sore.eventType,
            artistNames = sore.artistNamesDisplay,
            city = sore.city,
            venueName = venue,
            venueFamily = sore.venueFamily,
            stageConfig = sore.stageConfig,
            dateLabel = sore.dateLabel,
            timeAndTimezone = sore.timeAndTimezone,
            promoter = sore.promoter,
            officialChannel = sore.officialChannel,
            sourceUrl = sore.sourceUrl,
            hasFloorPlan = true,
            targetEditorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = sore.availabilityStatus,
            statusNote = sore.statusNote,
            officialGuidance = sore.officialGuidance,
            categories = sore.categories,
            floorPlanReviewConfirmed = confirmed
        )

        val moved = save("Gedung Kesenian Suara", confirmed = false)
        assertTrue(moved.floorPlanNeedsReview)
        assertFalse(moved.isOrderable)
        assertTrue(moved.auditHistory.any { it.fieldChanged == "Status Denah" })
        val blocked = repo.confirmSimulatedOrder(
            OrderDraft(concertId = sore.id, categoryId = "sdj-reguler", quantity = 1)
        )
        assertNull(blocked)

        val reviewed = save("Gedung Kesenian Suara", confirmed = true)
        assertFalse(reviewed.floorPlanNeedsReview)
        assertTrue(reviewed.isOrderable)
        assertNotNull(
            repo.confirmSimulatedOrder(OrderDraft(concertId = sore.id, categoryId = "sdj-reguler", quantity = 1))
        )
    }

    @Test
    fun floorPlanZonesStayInsideCanvasAndDoNotOverlap() {
        val repo = PadunadaRepository()
        repo.concerts.value.forEach { concert ->
            concert.categories.forEach { c ->
                assertTrue("${concert.id}/${c.id} di luar kanvas", c.zoneNormX >= 0f && c.zoneNormY >= 0f)
                assertTrue("${concert.id}/${c.id} di luar kanvas", c.zoneNormX + c.zoneNormW <= 1f)
                assertTrue("${concert.id}/${c.id} di luar kanvas", c.zoneNormY + c.zoneNormH <= 1f)
            }
            concert.categories.forEachIndexed { i, a ->
                concert.categories.drop(i + 1).forEach { b ->
                    val overlapX = a.zoneNormX < b.zoneNormX + b.zoneNormW && b.zoneNormX < a.zoneNormX + a.zoneNormW
                    val overlapY = a.zoneNormY < b.zoneNormY + b.zoneNormH && b.zoneNormY < a.zoneNormY + a.zoneNormH
                    assertFalse("${concert.id}: zona ${a.id} bertumpuk dengan ${b.id}", overlapX && overlapY)
                }
            }
        }
    }

    @Test
    fun realEventsUseOfficialSourcesAndLabelSimulatedTicketData() {
        val concerts = PadunadaRepository().concerts.value
        concerts.filter { !it.isSimulationEvent }.forEach { c ->
            assertTrue("${c.id}: sumber bukan URL https", c.sourceUrl.startsWith("https://"))
            assertFalse("${c.id}: sumber memakai domain rekaan", c.sourceUrl.contains("padunada.id"))
            // Acara nyata dengan kategori wajib diberi label simulasi (kecuali arsip yang harganya dari md).
            if (c.categories.isNotEmpty() && !c.isArchiveSimulation) {
                assertTrue("${c.id}: harga simulasi tanpa label", c.isTicketDataSimulated)
            }
        }
        // Seluruh baris lampiran jadwal md tercatat.
        listOf(
            "joyland-sessions-2026", "kings-of-convenience-jkt", "dwp-2026", "jkt48-ayo-senyumlah",
            "the-script-jkt-2027", "nct-wish-face-our-wish", "java-jazz-2027", "malcolm-todd-jkt"
        ).forEach { id -> assertTrue("$id belum ada", concerts.any { it.id == id }) }
        assertEquals(59, concerts.size)
        assertEquals("ID konser harus unik", concerts.size, concerts.map { it.id }.toSet().size)
        assertEquals(
            TicketAvailabilityStatus.SOLD_OUT,
            concerts.first { it.id == "jkt48-ayo-senyumlah" }.availabilityStatus
        )
    }

    @Test
    fun replyTemplateFollowsReportCategory() {
        val repo = PadunadaRepository()
        val lp002 = repo.reports.value.first { it.reportId == "LP-002" }
        val order = repo.orders.value.first { it.orderCode == lp002.orderCode }

        val (seatReply, seatStatus) = replyTemplateFor(lp002, order)
        assertTrue(seatReply.contains("B-12, B-13"))
        assertEquals(ReportStatus.IN_PROGRESS, seatStatus)

        val (qrReply, qrStatus) = replyTemplateFor(lp002.copy(category = "QR Code & Check-in"), order)
        assertTrue(qrReply.contains("QR"))
        assertEquals(ReportStatus.RESOLVED, qrStatus)
    }

    @Test
    fun paymentMustBeValidatedByAdminBeforeTicketIssues() {
        val repo = PadunadaRepository()
        assertTrue(repo.orders.value.first { it.orderCode == "PN-260002" }.isTicketIssued)
        assertTrue(repo.orders.value.any { it.paymentStatus == PaymentStatus.AWAITING_VALIDATION })

        val order = repo.confirmSimulatedOrder(
            OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = 2),
            PaymentMethod.VIRTUAL_ACCOUNT
        )!!
        assertEquals(PaymentStatus.AWAITING_PAYMENT, order.paymentStatus)
        assertFalse(order.isTicketIssued)
        // Admin tidak bisa memvalidasi sebelum ada bukti bayar.
        assertFalse(repo.validatePaymentByAdmin(order.orderCode, approve = true, note = ""))

        assertFalse(repo.submitPaymentProof(order.orderCode, "", 300_000L, "VA-1"))
        assertTrue(repo.submitPaymentProof(order.orderCode, "Raka Pratama", 280_000L, "VA-1"))
        fun current() = repo.orders.value.first { it.orderCode == order.orderCode }
        assertEquals(PaymentStatus.AWAITING_VALIDATION, current().paymentStatus)

        // Penolakan wajib beralasan; pembeli lalu kirim ulang.
        assertFalse(repo.validatePaymentByAdmin(order.orderCode, approve = false, note = " "))
        assertTrue(repo.validatePaymentByAdmin(order.orderCode, approve = false, note = "Nominal kurang"))
        assertEquals(PaymentStatus.REJECTED, current().paymentStatus)
        assertEquals("Nominal kurang", current().paymentNote)
        assertTrue(repo.submitPaymentProof(order.orderCode, "Raka Pratama", 300_000L, "VA-2"))

        assertTrue(repo.validatePaymentByAdmin(order.orderCode, approve = true, note = ""))
        assertEquals(PaymentStatus.PAID, current().paymentStatus)
        assertTrue(current().isTicketIssued)
        assertNotNull(current().paymentValidatedAt)
        // Keputusan final: tidak bisa divalidasi dua kali.
        assertFalse(repo.validatePaymentByAdmin(order.orderCode, approve = false, note = "x"))
    }

    @Test
    fun stateSurvivesAppRestartThroughStore() {
        val store = InMemoryStateStore()
        val first = PadunadaRepository(store)
        first.toggleFollowBand(first.bands.value.first { !it.isFollowed }.id)
        val order = first.confirmSimulatedOrder(
            OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-vip-tribun", selectedSeatIds = listOf("B-08"))
        )!!
        assertTrue(first.submitPaymentProof(order.orderCode, "Raka Pratama", 250_000L, "TRF-1"))
        assertNotNull(store.stored)

        // "Buka ulang aplikasi": repository baru membaca dari store yang sama.
        val second = PadunadaRepository(store)
        val restored = second.orders.value.first { it.orderCode == order.orderCode }
        assertEquals(PaymentStatus.AWAITING_VALIDATION, restored.paymentStatus)
        assertEquals("TRF-1", restored.paymentReference)
        assertEquals(first.bands.value, second.bands.value)
        val seat = second.concerts.value.first { it.id == "sore-di-jogja" }
            .categories.first { it.id == "sdj-vip-tribun" }.seats.first { it.id == "B-08" }
        assertTrue(seat.isSold)
        // Penomoran pesanan berlanjut, tidak mengulang kode lama.
        val next = second.confirmSimulatedOrder(OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = 1))!!
        assertFalse(next.orderCode == order.orderCode)

        second.resetDemoData()
        assertTrue(second.orders.value.none { it.orderCode == order.orderCode })
        // Reset menghapus data demo (juga setelah dibuka ulang), tetapi akun dan sesi tetap disimpan.
        val third = PadunadaRepository(store)
        assertTrue(third.orders.value.none { it.orderCode == order.orderCode })
        assertTrue(third.accounts.value.isNotEmpty())
    }

    @Test
    fun unpaidOrderExpiresAndReleasesSeatsAndQuota() {
        var now = 1_000_000L
        val repo = PadunadaRepository(clock = { now })
        fun vip() = repo.concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-vip-tribun" }
        val quotaBefore = vip().remainingQuota

        val order = repo.confirmSimulatedOrder(
            OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-vip-tribun", selectedSeatIds = listOf("C-01", "C-02"))
        )!!
        assertEquals(quotaBefore - 2, vip().remainingQuota)
        assertTrue(vip().seats.first { it.id == "C-01" }.isSold)

        fun status() = repo.orders.value.first { it.orderCode == order.orderCode }.paymentStatus
        now += PadunadaRepository.PAYMENT_WINDOW_MILLIS - 1
        repo.expireOverduePayments()
        assertEquals(PaymentStatus.AWAITING_PAYMENT, status())
        now += 2
        assertTrue(repo.expireOverduePayments() >= 1)

        val expired = repo.orders.value.first { it.orderCode == order.orderCode }
        assertEquals(PaymentStatus.EXPIRED, expired.paymentStatus)
        assertEquals(quotaBefore, vip().remainingQuota)
        assertFalse(vip().seats.first { it.id == "C-01" }.isSold)
        // Pesanan kedaluwarsa tidak bisa dibayar atau divalidasi lagi.
        assertFalse(repo.submitPaymentProof(order.orderCode, "Raka", 500_000L, "X"))
    }

    @Test
    fun proofSubmittedStopsTheClockAndRejectionGivesNewDeadline() {
        var now = 0L
        val repo = PadunadaRepository(clock = { now })
        val order = repo.confirmSimulatedOrder(OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = 1))!!
        fun status() = repo.orders.value.first { it.orderCode == order.orderCode }.paymentStatus
        repo.submitPaymentProof(order.orderCode, "Raka", 150_000L, "R1")
        now += PadunadaRepository.PAYMENT_WINDOW_MILLIS * 4
        repo.expireOverduePayments()
        assertEquals(PaymentStatus.AWAITING_VALIDATION, status())   // admin belum memeriksa: tidak kedaluwarsa

        repo.validatePaymentByAdmin(order.orderCode, approve = false, note = "Referensi salah")
        now += PadunadaRepository.PAYMENT_WINDOW_MILLIS - 1
        repo.expireOverduePayments()
        assertEquals(PaymentStatus.REJECTED, status())               // tenggat baru masih berjalan
        now += 2
        repo.expireOverduePayments()
        assertEquals(PaymentStatus.EXPIRED, status())                // tidak kirim ulang dalam tenggat baru
    }

    @Test
    fun cancellationRulesForBuyerAndAdmin() {
        val repo = PadunadaRepository()
        fun reguler() = repo.concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-reguler" }
        val quota = reguler().remainingQuota

        val a = repo.confirmSimulatedOrder(OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = 3))!!
        assertTrue(repo.cancelOrder(a.orderCode, byAdmin = false, reason = ""))
        assertEquals(PaymentStatus.CANCELLED, repo.orders.value.first { it.orderCode == a.orderCode }.paymentStatus)
        assertEquals(quota, reguler().remainingQuota)

        val b = repo.confirmSimulatedOrder(OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = 1))!!
        repo.submitPaymentProof(b.orderCode, "Raka", 150_000L, "R")
        assertFalse(repo.cancelOrder(b.orderCode, byAdmin = false, reason = ""))   // sudah menunggu admin
        assertFalse(repo.cancelOrder(b.orderCode, byAdmin = true, reason = " "))   // admin wajib alasan
        assertTrue(repo.cancelOrder(b.orderCode, byAdmin = true, reason = "Pesanan ganda"))

        // Pesanan lunas perlu refund, bukan pembatalan; pesanan contoh tidak mengubah kuota katalog.
        assertFalse(repo.cancelOrder("PN-260002", byAdmin = true, reason = "x"))
        assertTrue(repo.cancelOrder("PN-260001", byAdmin = true, reason = "Uji"))
        assertEquals(quota, reguler().remainingQuota)
    }

    @Test
    fun ordersCannotExceedQuotaOrReuseSoldSeats() {
        val repo = PadunadaRepository()
        val reguler = repo.concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-reguler" }
        assertNull(
            repo.confirmSimulatedOrder(
                OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-reguler", quantity = reguler.remainingQuota + 1)
            )
        )
        // B-12 sudah terjual di data contoh; kursi yang tidak ada di kategori juga ditolak.
        assertNull(repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("B-12"))))
        assertNull(repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("Z-99"))))
        assertNotNull(repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("B-09"))))
        // Kursi yang sudah ditahan pesanan pertama tidak bisa dipesan lagi.
        assertNull(repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("B-09"))))
    }

    @Test
    fun adminSaveKeepsLiveSeatsAndQuota() {
        val repo = PadunadaRepository()
        val staleConcert = repo.concerts.value.first { it.id == "sore-di-jogja" }   // form admin dibuka
        val order = repo.confirmSimulatedOrder(OrderDraft("sore-di-jogja", "sdj-vip-tribun", selectedSeatIds = listOf("C-03")))!!
        val edited = staleConcert.categories.map { if (it.id == "sdj-vip-tribun") it.copy(price = 275_000L) else it }

        repo.saveOrUpdateConcertByAdmin(
            existingConcertId = staleConcert.id, title = staleConcert.title, eventType = staleConcert.eventType,
            artistNames = staleConcert.artistNamesDisplay, city = staleConcert.city, venueName = staleConcert.venueName,
            venueFamily = staleConcert.venueFamily, stageConfig = staleConcert.stageConfig, dateLabel = staleConcert.dateLabel,
            timeAndTimezone = staleConcert.timeAndTimezone, promoter = staleConcert.promoter,
            officialChannel = staleConcert.officialChannel, sourceUrl = staleConcert.sourceUrl, hasFloorPlan = true,
            targetEditorialStatus = EditorialStatus.PUBLISHED, availabilityStatus = staleConcert.availabilityStatus,
            statusNote = staleConcert.statusNote, officialGuidance = staleConcert.officialGuidance, categories = edited
        )
        fun vip() = repo.concerts.value.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-vip-tribun" }
        assertEquals(275_000L, vip().price)                                  // editan admin masuk
        assertTrue(vip().seats.first { it.id == "C-03" }.isSold)             // tahanan pesanan tidak tertimpa
        val quotaWhileHeld = vip().remainingQuota

        assertTrue(repo.cancelOrder(order.orderCode, byAdmin = false, reason = ""))
        assertFalse(vip().seats.first { it.id == "C-03" }.isSold)
        assertEquals(quotaWhileHeld + 1, vip().remainingQuota)
    }

    @Test
    fun newSeedCatalogReachesUntouchedConcertsOnly() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val sore = seed.first { it.id == "sore-di-jogja" }
        val soreSold = sore.copy(categories = sore.categories.map { c ->
            if (c.id == "sdj-vip-tribun") c.copy(seats = c.seats.map { s -> if (s.id == "C-10") s.copy(isSold = true) else s }) else c
        })
        val adminMade = sore.copy(id = "admin-concert-1", title = "Konser Buatan Admin")
        val dropped = seed.last()   // anggap konser ini baru ditambahkan di data contoh versi terbaru
        val savedConcerts = listOf(adminMade) + seed.filter { it.id != dropped.id }.map {
            when (it.id) {
                "sore-di-jogja" -> soreSold
                "jaga-irama-jambi" -> it.copy(title = "Judul Lama Sebelum Koreksi")
                else -> it
            }
        }
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = savedConcerts,
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = emptyList(), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = -1, modifiedConcertIds = listOf("sore-di-jogja", "admin-concert-1")
            )
        )
        val concerts = PadunadaRepository(store).concerts.value
        assertEquals(seed.first { it.id == "jaga-irama-jambi" }.title, concerts.first { it.id == "jaga-irama-jambi" }.title)
        assertTrue(concerts.first { it.id == "sore-di-jogja" }.categories.first { it.id == "sdj-vip-tribun" }
            .seats.first { it.id == "C-10" }.isSold)
        assertTrue(concerts.any { it.id == "admin-concert-1" })
        assertTrue(concerts.any { it.id == dropped.id })
        // Setelah digabung, snapshot ditulis ulang dengan versi data contoh terbaru.
        assertEquals(com.padunada.app.data.seed.PadunadaSeedData.SEED_VERSION, store.load()!!.seedVersion)
    }

    @Test
    fun modifiedConcertDropsLegacyTimePlaceholderOnSeedUpgrade() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val bnd = seed.first { it.id == "boynextdoor-knock-on" }
        val sore = seed.first { it.id == "sore-di-jogja" }
        val savedConcerts = seed.map {
            when (it.id) {
                bnd.id -> it.copy(timeAndTimezone = "Jam lihat sumber resmi • WIB", title = "Judul Tersimpan")
                sore.id -> it.copy(timeAndTimezone = "20.00 WIB")
                else -> it
            }
        }
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = savedConcerts,
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = emptyList(), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = -1, modifiedConcertIds = listOf(bnd.id, sore.id)
            )
        )
        val concerts = PadunadaRepository(store).concerts.value
        val mergedBnd = concerts.first { it.id == bnd.id }
        assertEquals(bnd.timeAndTimezone, mergedBnd.timeAndTimezone)
        assertEquals("Judul Tersimpan", mergedBnd.title)
        // Jam yang memang diisi tetap dipertahankan.
        assertEquals("20.00 WIB", concerts.first { it.id == sore.id }.timeAndTimezone)
    }

    @Test
    fun movedVenueReachesOrderedConcertAndItsTickets() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val m5 = seed.first { it.id == "maroon5-jis" }
        val old = com.padunada.app.data.seed.PadunadaSeedData.previousSchedules.getValue(m5.id)
        assertEquals("Indonesia Arena", m5.venueName)
        assertEquals("Jakarta International Stadium", old.venueName)
        // Salinan di perangkat: venue lama, sebagian kuota sudah terjual, dan promotor diedit admin.
        val soldQuota = m5.categories.first().copy(remainingQuota = 1, description = "Area berdiri utama di lapangan stadion.")
        val saved = m5.copy(
            venueName = old.venueName, venueTypeLabel = old.venueTypeLabel, venueFamily = old.venueFamily,
            promoter = "Promotor Editan Admin", statusNote = "", officialGuidance = "", auditHistory = emptyList(),
            categories = listOf(soldQuota) + m5.categories.drop(1)
        )
        val order = com.padunada.app.data.seed.PadunadaSeedData.initialOrders.first()
            .copy(concertId = m5.id, concertTitle = m5.title, venueName = old.venueName, city = "Jakarta")
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = seed.map { if (it.id == m5.id) saved else it },
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = listOf(order), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = 7, modifiedConcertIds = listOf(m5.id)
            )
        )
        val repo = PadunadaRepository(store)
        val merged = repo.concerts.value.first { it.id == m5.id }
        assertEquals("Indonesia Arena", merged.venueName)
        assertEquals(m5.venueFamily, merged.venueFamily)
        assertEquals(m5.statusNote, merged.statusNote)
        assertEquals(m5.auditHistory, merged.auditHistory)
        assertEquals("Promotor Editan Admin", merged.promoter)
        assertEquals(1, merged.categories.first().remainingQuota)
        assertEquals(m5.categories.first().description, merged.categories.first().description)
        assertEquals("Indonesia Arena", repo.orders.value.first().venueName)
        assertEquals(m5.statusNote, repo.orders.value.first().statusNote)
    }

    @Test
    fun venueEditedByAdminSurvivesSeedUpgrade() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val m5 = seed.first { it.id == "maroon5-jis" }
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = seed.map { if (it.id == m5.id) it.copy(venueName = "Venue Pilihan Admin") else it },
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = emptyList(), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = 7, modifiedConcertIds = listOf(m5.id)
            )
        )
        assertEquals("Venue Pilihan Admin", PadunadaRepository(store).concerts.value.first { it.id == m5.id }.venueName)
    }

    @Test
    fun orderDateLabelDropsLegacyTimePlaceholderOnSeedUpgrade() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val bnd = seed.first { it.id == "boynextdoor-knock-on" }
        val order = com.padunada.app.data.seed.PadunadaSeedData.initialOrders.first()
        val legacyOrder = order.copy(concertId = bnd.id, dateLabel = "${bnd.dateLabel} • Jam lihat sumber resmi • WIB")
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = seed,
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = listOf(legacyOrder), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = -1, modifiedConcertIds = emptyList()
            )
        )
        val repo = PadunadaRepository(store)
        assertEquals("${bnd.dateLabel} • ${bnd.timeAndTimezone}", repo.orders.value.first().dateLabel)
    }

    @Test
    fun savedTitlesWithLongDashFollowSeedOnUpgrade() {
        val seed = com.padunada.app.data.seed.PadunadaSeedData.concerts
        val bnd = seed.first { it.id == "boynextdoor-knock-on" }
        val oldTitle = bnd.title.replace(" - ", " — ")
        val order = com.padunada.app.data.seed.PadunadaSeedData.initialOrders.first()
            .copy(concertId = bnd.id, concertTitle = oldTitle)
        val store = InMemoryStateStore()
        store.save(
            com.padunada.app.data.PadunadaSnapshot(
                concerts = seed.map { if (it.id == bnd.id) it.copy(title = oldTitle) else it },
                bands = com.padunada.app.data.seed.PadunadaSeedData.bands,
                orders = listOf(order), reports = emptyList(), orderCounter = 270000, reportCounter = 9,
                seedVersion = -1, modifiedConcertIds = listOf(bnd.id)
            )
        )
        val repo = PadunadaRepository(store)
        assertEquals(bnd.title, repo.concerts.value.first { it.id == bnd.id }.title)
        assertEquals(bnd.title, repo.orders.value.first().concertTitle)
    }

    @Test
    fun nothingIsSavedBeforeStoredDataIsLoaded() {
        val store = InMemoryStateStore()
        PadunadaRepository(store).apply { switchRole(com.padunada.app.model.UserRole.ADMIN) }
        val saved = store.stored

        val repo = PadunadaRepository(store, loadOnInit = false)
        assertFalse(repo.ready.value)
        repo.switchRole(com.padunada.app.model.UserRole.AUDIENCE)     // belum siap: tidak boleh menimpa
        assertEquals(saved, store.stored)

        repo.applySnapshot(repo.loadSnapshot())
        assertTrue(repo.ready.value)
        assertEquals(com.padunada.app.model.UserRole.ADMIN, repo.currentRole.value)
    }

    @Test
    fun deadlineClockIsAlwaysWib() {
        // 00:00 UTC = 07:00 WIB, apa pun zona waktu perangkat yang menjalankan tes.
        assertEquals("07:00 WIB", com.padunada.app.ui.screens.audience.formatClock(0L))
    }

    @Test
    fun unreadableSnapshotIsBackedUpNotOverwritten() {
        val dir = java.nio.file.Files.createTempDirectory("padunada").toFile()
        val file = java.io.File(dir, "padunada-state.json").apply { writeText("{ rusak") }
        val store = FileStateStore(file)
        assertNull(store.load())
        assertFalse(file.exists())
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("padunada-state.json.bak-") && it.readText() == "{ rusak" })
        dir.deleteRecursively()
    }

    @Test
    fun paymentReplyTemplateFollowsPaymentStatus() {
        val repo = PadunadaRepository()
        val lp002 = repo.reports.value.first { it.reportId == "LP-002" }.copy(category = "Pembayaran & Tagihan")
        val paid = repo.orders.value.first { it.orderCode == "PN-260002" }
        assertEquals(ReportStatus.RESOLVED, replyTemplateFor(lp002, paid).second)
        val (text, status) = replyTemplateFor(
            lp002,
            paid.copy(paymentStatus = PaymentStatus.REJECTED, paymentNote = "Referensi tidak ditemukan.")
        )
        assertTrue(text.contains("Referensi tidak ditemukan."))
        assertEquals(ReportStatus.IN_PROGRESS, status)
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
