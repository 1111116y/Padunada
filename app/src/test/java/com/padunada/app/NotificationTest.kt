package com.padunada.app

import com.padunada.app.data.AuthResult
import com.padunada.app.data.InMemoryStateStore
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.Concert
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.NotificationKind
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationTest {
    private var now = 1_800_000_000_000L
    private fun repo(store: InMemoryStateStore? = null) = PadunadaRepository(store = store, clock = { now })

    private fun PadunadaRepository.update(c: Concert, date: String = c.dateLabel, venue: String = c.venueName, status: EditorialStatus = c.editorialStatus) =
        saveOrUpdateConcertByAdmin(
            existingConcertId = c.id, title = c.title, eventType = c.eventType, artistNames = c.artistNamesDisplay,
            city = c.city, venueName = venue, venueFamily = c.venueFamily, stageConfig = c.stageConfig,
            dateLabel = date, timeAndTimezone = c.timeAndTimezone, promoter = c.promoter,
            officialChannel = c.officialChannel, sourceUrl = c.sourceUrl, hasFloorPlan = c.hasFloorPlan,
            targetEditorialStatus = status, availabilityStatus = c.availabilityStatus, statusNote = c.statusNote,
            officialGuidance = c.officialGuidance, categories = c.categories, floorPlanReviewConfirmed = true
        )

    private fun PadunadaRepository.mine() = notificationsFor(notifications.value, currentAccount.value)

    @Test
    fun scheduleChangeAndCancellationNotifyAudience() {
        val r = repo()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)
        val c = r.concerts.value.first { it.editorialStatus == EditorialStatus.PUBLISHED }

        r.update(c, date = "31 Des 2026")
        assertEquals(NotificationKind.SCHEDULE_CHANGED, r.mine().first().kind)
        assertTrue(r.mine().first().body.contains("31 Des 2026"))

        r.update(r.concerts.value.first { it.id == c.id }, status = EditorialStatus.POSTPONED)
        assertEquals(NotificationKind.CONCERT_POSTPONED, r.mine().first().kind)

        r.update(r.concerts.value.first { it.id == c.id }, status = EditorialStatus.CANCELLED)
        assertEquals(NotificationKind.CONCERT_CANCELLED, r.mine().first().kind)
        assertEquals(3, r.mine().size)

        // Menyimpan tanpa perubahan jadwal/status tidak membuat notifikasi.
        r.update(r.concerts.value.first { it.id == c.id })
        assertEquals(3, r.mine().size)
    }

    @Test
    fun draftChangesAreNotAnnounced() {
        val r = repo()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)
        val draft = r.concerts.value.firstOrNull { it.editorialStatus == EditorialStatus.DRAFT } ?: return
        r.update(draft, date = "1 Jan 2027", venue = "Venue Baru")
        assertTrue(r.mine().isEmpty())
    }

    @Test
    fun adminCancellationNotifiesOnlyTheBuyer() {
        val store = InMemoryStateStore()
        val r = repo(store)
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123")
        val ayu = r.currentAccount.value!!
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val order = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.QRIS)!!
        assertTrue(r.cancelOrder(order.orderCode, byAdmin = true, reason = "Kuota salah input"))

        val n = r.mine().single()
        assertEquals(NotificationKind.ORDER_CANCELLED, n.kind)
        assertEquals(order.orderCode, n.orderCode)
        assertTrue(n.body.contains("Kuota salah input"))

        // Akun lain tidak melihatnya.
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)
        assertTrue(r.mine().none { it.orderCode == order.orderCode })

        // Dibaca, lalu tetap dibaca setelah aplikasi dibuka ulang.
        r.logout()
        r.loginEmailOk("ayu@contoh.id")
        r.markNotificationsRead()
        val again = repo(store)
        assertTrue(again.mine().all { ayu.id in it.readBy })
    }

    @Test
    fun newAccountsDoNotGetOldAnnouncements() {
        val r = repo()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)
        val c = r.concerts.value.first { it.editorialStatus == EditorialStatus.PUBLISHED }
        r.update(c, date = "31 Des 2026")
        r.logout()
        now += 60_000
        r.registerWithEmail("Budi Santoso", "budi@contoh.id", "sandiku123")
        assertTrue(r.mine().isEmpty())
        r.update(r.concerts.value.first { it.id == c.id }, date = "2 Jan 2027")
        assertEquals(1, r.mine().size)
    }

    private fun PadunadaRepository.loginEmailOk(email: String) {
        val res = loginWithEmail(email, "sandiku123")
        assertTrue(res is AuthResult.Success)
    }

    @Test
    fun paymentConfirmationRecordsTheSignedInAdmin() {
        val r = repo()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val order = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.QRIS)!!
        assertTrue(r.submitPaymentProof(order.orderCode, "Raka Pratama", order.totalPrice, "Konfirmasi pembeli"))
        r.logout()
        r.loginDemo(PadunadaSeedData.ADMIN_ID)
        assertTrue(r.validatePaymentByAdmin(order.orderCode, approve = true, note = ""))
        val paid = r.orders.value.first { it.orderCode == order.orderCode }
        assertEquals("Admin Padunada (Admin)", paid.paymentValidatedBy)
        assertTrue(paid.isTicketIssued)
    }
}
