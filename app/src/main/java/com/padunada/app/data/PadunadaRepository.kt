package com.padunada.app.data

import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.ConcertAuditEntry
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketOrder
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.UserRole
import com.padunada.app.model.VenueFamily
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single source of truth reaktif untuk seluruh aplikasi Padunada. Perubahan oleh Admin (validasi
 * pembayaran, jadwal, balasan laporan) langsung tercermin di alur Penonton. Bila [store] diberikan,
 * state dipulihkan saat start dan disimpan setiap kali berubah sehingga bertahan saat aplikasi ditutup.
 *
 * [loadOnInit] = true memuat snapshot langsung di konstruktor (tes). Aplikasi memakai false lalu
 * memanggil [loadSnapshot] di thread latar dan [applySnapshot] di thread utama; selama itu
 * [ready] = false dan tidak ada yang disimpan, sehingga data tersimpan tidak tertimpa data contoh.
 */
class PadunadaRepository(
    private val store: StateStore? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    loadOnInit: Boolean = true
) {
    private val _ready = MutableStateFlow(store == null)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _currentRole = MutableStateFlow(UserRole.AUDIENCE)
    val currentRole: StateFlow<UserRole> = _currentRole.asStateFlow()

    private val _concerts = MutableStateFlow(PadunadaSeedData.concerts)
    val concerts: StateFlow<List<Concert>> = _concerts.asStateFlow()

    private val _bands = MutableStateFlow(PadunadaSeedData.bands)
    val bands: StateFlow<List<Band>> = _bands.asStateFlow()

    private val _orders = MutableStateFlow(seedOrdersWithDeadlines())
    val orders: StateFlow<List<TicketOrder>> = _orders.asStateFlow()

    private val _reports = MutableStateFlow(PadunadaSeedData.initialReports)
    val reports: StateFlow<List<BuyerReport>> = _reports.asStateFlow()

    private val _activeDraft = MutableStateFlow<OrderDraft?>(null)
    val activeDraft: StateFlow<OrderDraft?> = _activeDraft.asStateFlow()

    private var orderCounter = 260003
    private var reportCounter = 3

    /** Konser yang berubah di perangkat ini (pesanan/kursi, edit admin): tidak diganti data contoh baru. */
    private val modifiedConcertIds = linkedSetOf<String>()

    init {
        if (store == null || loadOnInit) applySnapshot(store?.load())
    }

    /** Baca snapshot dari penyimpanan. Aman dipanggil di thread latar. */
    fun loadSnapshot(): PadunadaSnapshot? = store?.load()

    /**
     * Pulihkan state dari [snapshot] (null = mulai dari data contoh), lalu tandai siap dan proses
     * tenggat yang lewat selama aplikasi tertutup. Panggil di thread utama.
     */
    fun applySnapshot(snapshot: PadunadaSnapshot?) {
        if (snapshot != null) {
            val seedChanged = snapshot.seedVersion != PadunadaSeedData.SEED_VERSION
            modifiedConcertIds.clear()
            modifiedConcertIds += if (snapshot.seedVersion == 0) legacyModifiedIds(snapshot) else snapshot.modifiedConcertIds
            _currentRole.value = snapshot.role
            _concerts.value = if (seedChanged) mergeConcertsWithSeed(snapshot.concerts) else snapshot.concerts
            _bands.value = if (seedChanged) mergeBandsWithSeed(snapshot.bands) else snapshot.bands
            _orders.value = snapshot.orders
            _reports.value = snapshot.reports
            orderCounter = snapshot.orderCounter
            reportCounter = snapshot.reportCounter
            _ready.value = true
            if (seedChanged) persist()
        } else {
            _ready.value = true
        }
        // Tenggat yang lewat selama aplikasi tertutup langsung diproses saat dibuka.
        expireOverduePayments()
    }

    /**
     * Snapshot versi awal tidak mencatat konser yang berubah: anggap berubah bila berbeda dari data
     * contoh saat ini atau masih menahan kursi untuk pesanan.
     */
    private fun legacyModifiedIds(snapshot: PadunadaSnapshot): Set<String> {
        val seedById = PadunadaSeedData.concerts.associateBy { it.id }
        val held = snapshot.orders.filter { it.inventoryHeld }.map { it.concertId }
        return snapshot.concerts.filter { seedById[it.id] != it }.map { it.id }.toSet() + held
    }

    /**
     * Data contoh versi baru (konser baru, koreksi tanggal/harga) dipakai untuk konser yang tidak
     * diubah di perangkat ini; konser yang diubah (pesanan, edit admin) dan konser buatan admin tetap.
     */
    private fun mergeConcertsWithSeed(saved: List<Concert>): List<Concert> {
        val savedById = saved.associateBy { it.id }
        val seed = PadunadaSeedData.concerts
        val seedIds = seed.map { it.id }.toSet()
        val adminCreated = saved.filter { it.id !in seedIds }
        return adminCreated + seed.map { s -> if (s.id in modifiedConcertIds) savedById[s.id] ?: s else s }
    }

    private fun mergeBandsWithSeed(saved: List<Band>): List<Band> {
        val followed = saved.filter { it.isFollowed }.map { it.id }.toSet()
        val unfollowed = saved.filter { !it.isFollowed }.map { it.id }.toSet()
        return PadunadaSeedData.bands.map { b ->
            when (b.id) {
                in followed -> b.copy(isFollowed = true)
                in unfollowed -> b.copy(isFollowed = false)
                else -> b
            }
        }
    }

    /** Pesanan contoh yang menunggu pembayaran diberi tenggat relatif terhadap saat data dibuat. */
    private fun seedOrdersWithDeadlines(): List<TicketOrder> {
        val now = clock()
        return PadunadaSeedData.initialOrders.map {
            if (it.paymentStatus == PaymentStatus.AWAITING_PAYMENT && it.paymentDueAtMillis == null) {
                it.copy(createdAtMillis = now, paymentDueAtMillis = now + PAYMENT_WINDOW_MILLIS)
            } else it
        }
    }

    private fun persist() {
        // Sebelum data tersimpan selesai dimuat, jangan tulis apa pun (bisa menimpa dengan data contoh).
        if (!_ready.value) return
        store?.save(
            PadunadaSnapshot(
                role = _currentRole.value,
                concerts = _concerts.value,
                bands = _bands.value,
                orders = _orders.value,
                reports = _reports.value,
                orderCounter = orderCounter,
                reportCounter = reportCounter,
                seedVersion = PadunadaSeedData.SEED_VERSION,
                modifiedConcertIds = modifiedConcertIds.toList()
            )
        )
    }

    /** Kembalikan semua data ke data contoh awal dan hapus data tersimpan. */
    fun resetDemoData() {
        _currentRole.value = UserRole.AUDIENCE
        _concerts.value = PadunadaSeedData.concerts
        _bands.value = PadunadaSeedData.bands
        _orders.value = seedOrdersWithDeadlines()
        _reports.value = PadunadaSeedData.initialReports
        _activeDraft.value = null
        orderCounter = 260003
        reportCounter = 3
        modifiedConcertIds.clear()
        store?.clear()
    }

    /**
     * Pesanan yang tenggat bayarnya lewat tanpa bukti bayar menjadi Kedaluwarsa dan kursinya dilepas.
     * Dipanggil saat start, berkala oleh ViewModel, dan sebelum aksi yang menyentuh pesanan.
     * Mengembalikan jumlah pesanan yang kedaluwarsa.
     */
    fun expireOverduePayments(): Int {
        val now = clock()
        val overdue = _orders.value.filter { o ->
            o.paymentStatus.awaitsBuyer && o.paymentDueAtMillis != null && o.paymentDueAtMillis <= now
        }
        if (overdue.isEmpty()) return 0
        overdue.forEach { releaseInventory(it) }
        val codes = overdue.map { it.orderCode }.toSet()
        _orders.update { list ->
            list.map {
                if (it.orderCode !in codes) it
                else it.copy(
                    paymentStatus = PaymentStatus.EXPIRED,
                    paymentNote = "Tenggat bayar lewat; kursi/kuota dilepas otomatis.",
                    inventoryHeld = false
                )
            }
        }
        persist()
        return overdue.size
    }

    /**
     * Batalkan pesanan yang belum lunas (pembeli: hanya saat menunggu bayar/ditolak; admin: juga saat
     * menunggu validasi, wajib alasan). Kursi/kuota dilepas. Pesanan lunas perlu proses refund terpisah.
     */
    fun cancelOrder(orderCode: String, byAdmin: Boolean, reason: String): Boolean {
        expireOverduePayments()
        val order = _orders.value.find { it.orderCode == orderCode } ?: return false
        val allowed = order.paymentStatus.awaitsBuyer ||
            (byAdmin && order.paymentStatus == PaymentStatus.AWAITING_VALIDATION)
        if (!allowed) return false
        if (byAdmin && reason.isBlank()) return false
        releaseInventory(order)
        val who = if (byAdmin) "${UserRole.ADMIN.displayName} (Admin)" else order.buyerName
        _orders.update { list ->
            list.map {
                if (it.orderCode != orderCode) it
                else it.copy(
                    paymentStatus = PaymentStatus.CANCELLED,
                    paymentNote = reason.trim().ifBlank { "Dibatalkan oleh pembeli." },
                    cancelledBy = who,
                    paymentValidatedAt = if (byAdmin) nowFormatted() else it.paymentValidatedAt,
                    inventoryHeld = false
                )
            }
        }
        persist()
        return true
    }

    /** Kembalikan kursi (pilih sendiri), unit meja/sesi, dan kuota yang ditahan pesanan ke katalog. */
    private fun releaseInventory(order: TicketOrder) {
        if (!order.inventoryHeld) return
        modifiedConcertIds += order.concertId
        _concerts.update { list ->
            list.map { c ->
                if (c.id != order.concertId) c
                else c.copy(
                    categories = c.categories.map { cat ->
                        if (if (order.categoryId.isNotBlank()) cat.id != order.categoryId else cat.name != order.categoryName) cat
                        else {
                            val quota = cat.remainingQuota + order.quantity
                            cat.copy(
                                remainingQuota = quota,
                                isSoldOut = quota == 0,
                                seats = cat.seats.map { s -> if (s.id in order.heldUnitIds) s.copy(isSold = false) else s },
                                tableUnits = cat.tableUnits.map { u -> if (u.id in order.heldUnitIds) u.copy(isSold = false) else u }
                            )
                        }
                    }
                )
            }
        }
    }

    private fun nowFormatted(): String {
        // Label "WIB" hanya benar bila jamnya memang dihitung di zona Asia/Jakarta, apa pun zona perangkat.
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
            .apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Jakarta") }
        return sdf.format(Date())
    }

    fun switchRole(role: UserRole) {
        _currentRole.value = role
        persist()
    }

    fun toggleFollowBand(bandId: String) {
        _bands.update { list ->
            list.map { band ->
                if (band.id == bandId) band.copy(isFollowed = !band.isFollowed) else band
            }
        }
        persist()
    }

    fun setOrderDraft(draft: OrderDraft) {
        _activeDraft.value = draft
    }

    fun clearOrderDraft() {
        _activeDraft.value = null
    }

    /**
     * Pembeli mengirim data bukti bayar. Hanya dari status Menunggu Pembayaran atau Ditolak (kirim ulang).
     * Mengembalikan false bila pesanan tidak ada, status tidak sesuai, atau data kosong.
     */
    fun submitPaymentProof(orderCode: String, payerName: String, paidAmount: Long, reference: String): Boolean {
        expireOverduePayments()
        val order = _orders.value.find { it.orderCode == orderCode } ?: return false
        if (order.paymentStatus != PaymentStatus.AWAITING_PAYMENT && order.paymentStatus != PaymentStatus.REJECTED) return false
        if (payerName.isBlank() || reference.isBlank() || paidAmount <= 0L) return false
        val timestamp = nowFormatted()
        _orders.update { list ->
            list.map {
                if (it.orderCode != orderCode) it
                else it.copy(
                    paymentStatus = PaymentStatus.AWAITING_VALIDATION,
                    payerName = payerName.trim(),
                    paidAmount = paidAmount,
                    paymentReference = reference.trim(),
                    paymentSubmittedAt = timestamp,
                    // Menunggu admin: tidak kedaluwarsa selama diperiksa.
                    paymentDueAtMillis = null
                )
            }
        }
        persist()
        return true
    }

    /**
     * Admin memutuskan pembayaran yang menunggu validasi. Diterima = e-tiket terbit; ditolak wajib
     * disertai alasan dan pembeli dapat mengirim ulang bukti. Kursi tetap ditahan selama proses.
     */
    fun validatePaymentByAdmin(orderCode: String, approve: Boolean, note: String): Boolean {
        val order = _orders.value.find { it.orderCode == orderCode } ?: return false
        if (order.paymentStatus != PaymentStatus.AWAITING_VALIDATION) return false
        if (!approve && note.isBlank()) return false
        val timestamp = nowFormatted()
        _orders.update { list ->
            list.map {
                if (it.orderCode != orderCode) it
                else it.copy(
                    paymentStatus = if (approve) PaymentStatus.PAID else PaymentStatus.REJECTED,
                    paymentValidatedBy = "${UserRole.ADMIN.displayName} (Admin)",
                    paymentValidatedAt = timestamp,
                    paymentNote = note.trim(),
                    // Ditolak: pembeli mendapat tenggat baru untuk mengirim ulang bukti.
                    paymentDueAtMillis = if (approve) null else clock() + PAYMENT_WINDOW_MILLIS
                )
            }
        }
        persist()
        return true
    }

    fun confirmSimulatedOrder(draft: OrderDraft, paymentMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER): TicketOrder? {
        val concert = _concerts.value.find { it.id == draft.concertId } ?: return null
        // Ditunda/batal, denah belum ada, atau denah lama sedang ditinjau: aksi pesan dihentikan.
        if (!concert.isOrderable) return null
        val category = concert.categories.find { it.id == draft.categoryId } ?: return null
        if (category.isSoldOut) return null

        val qty: Int
        val labels: List<String>

        when (category.unitType) {
            TicketUnitType.SELF_SELECTED_SEAT -> {
                val chosen = draft.selectedSeatIds.distinct().ifEmpty { return null }
                // Setiap kursi harus ada di kategori ini dan belum terjual/ditahan pesanan lain.
                val seatsById = category.seats.associateBy { it.id }
                if (chosen.any { id -> seatsById[id]?.isSold != false }) return null
                qty = chosen.size
                labels = chosen
            }
            TicketUnitType.SYSTEM_ASSIGNED_SEAT -> {
                qty = draft.quantity.coerceAtLeast(1)
                labels = draft.assignedSeatLabels.ifEmpty {
                    val startNum = (10..32).random()
                    List(qty) { idx -> "Baris S-${startNum + idx}" }
                }
            }
            TicketUnitType.TABLE_OR_SESSION -> {
                val chosenUnits = category.tableUnits.filter { it.id in draft.selectedUnitIds }
                if (chosenUnits.isEmpty() || chosenUnits.size != draft.selectedUnitIds.distinct().size) return null
                if (chosenUnits.any { it.isSold }) return null
                qty = chosenUnits.size
                labels = chosenUnits.map { "${it.name} (${it.capacityLabel})" }
            }
            TicketUnitType.STANDING_OR_FREE -> {
                qty = draft.quantity.coerceAtLeast(1)
                val sub = category.subZones.firstOrNull()
                labels = listOf(
                    if (sub != null) "${category.name} • Subzona $sub ($qty tiket)"
                    else "${category.name} ($qty tiket)"
                )
            }
        }

        // Tidak boleh melebihi sisa kuota: kuota yang dikurangi harus sama dengan yang nanti dilepas.
        if (qty > category.remainingQuota) return null

        val orderCode = "PN-${orderCounter++}"
        val order = TicketOrder(
            orderCode = orderCode,
            concertId = concert.id,
            concertTitle = concert.title,
            artistDisplay = concert.artistNamesDisplay,
            dateLabel = "${concert.dateLabel} • ${concert.timeAndTimezone}",
            venueName = concert.venueName,
            city = concert.city,
            categoryName = category.name,
            unitType = category.unitType,
            selectedSeatLabels = labels,
            quantity = qty,
            unitPrice = category.price,
            totalPrice = category.price * qty,
            createdAt = nowFormatted(),
            isArchiveSimulation = concert.isArchiveSimulation,
            concertEditorialStatus = concert.editorialStatus,
            statusNote = if (concert.isArchiveSimulation) {
                "Pesanan Simulasi Arsip"
            } else {
                "Pesanan Simulasi • ${concert.venueTypeLabel}"
            },
            buyerName = UserRole.AUDIENCE.displayName,
            paymentMethod = paymentMethod,
            // Kursi/kuota ditahan sekarang; e-tiket terbit setelah admin memvalidasi pembayaran.
            paymentStatus = PaymentStatus.AWAITING_PAYMENT,
            inventoryHeld = true,
            categoryId = category.id,
            heldUnitIds = when (category.unitType) {
                TicketUnitType.SELF_SELECTED_SEAT -> draft.selectedSeatIds
                TicketUnitType.TABLE_OR_SESSION -> draft.selectedUnitIds
                else -> emptyList()
            },
            createdAtMillis = clock(),
            paymentDueAtMillis = clock() + PAYMENT_WINDOW_MILLIS
        )

        // Update sold state & remaining quota in concert catalog
        modifiedConcertIds += concert.id
        _concerts.update { list ->
            list.map { c ->
                if (c.id != concert.id) c
                else c.copy(
                    categories = c.categories.map { cat ->
                        if (cat.id != category.id) cat
                        else {
                            val updatedSeats = if (cat.unitType == TicketUnitType.SELF_SELECTED_SEAT) {
                                cat.seats.map { s -> if (s.id in draft.selectedSeatIds) s.copy(isSold = true) else s }
                            } else cat.seats
                            val updatedUnits = if (cat.unitType == TicketUnitType.TABLE_OR_SESSION) {
                                cat.tableUnits.map { u -> if (u.id in draft.selectedUnitIds) u.copy(isSold = true) else u }
                            } else cat.tableUnits
                            val newQuota = (cat.remainingQuota - qty).coerceAtLeast(0)
                            cat.copy(
                                remainingQuota = newQuota,
                                isSoldOut = newQuota == 0,
                                seats = updatedSeats,
                                tableUnits = updatedUnits
                            )
                        }
                    }
                )
            }
        }

        _orders.update { listOf(order) + it }
        _activeDraft.value = null
        persist()
        return order
    }

    fun submitBuyerReport(
        orderCode: String,
        category: String,
        subject: String,
        description: String
    ): BuyerReport {
        val order = _orders.value.find { it.orderCode == orderCode }
        val reportId = "LP-${reportCounter++.toString().padStart(3, '0')}"
        val timestamp = nowFormatted()
        val report = BuyerReport(
            reportId = reportId,
            orderCode = orderCode,
            concertTitle = order?.concertTitle ?: "Pesanan Simulasi",
            buyerName = UserRole.AUDIENCE.displayName,
            category = category,
            subject = subject.trim(),
            description = description.trim(),
            status = ReportStatus.WAITING,
            createdAt = timestamp,
            adminReply = null,
            updatedAt = timestamp
        )
        _reports.update { listOf(report) + it }
        persist()
        return report
    }

    fun updateReportByAdmin(
        reportId: String,
        newStatus: ReportStatus,
        replyText: String
    ) {
        val timestamp = nowFormatted()
        _reports.update { list ->
            list.map { report ->
                if (report.reportId != reportId) report
                else report.copy(
                    status = newStatus,
                    adminReply = replyText.trim().ifBlank { report.adminReply },
                    updatedAt = timestamp
                )
            }
        }
        persist()
    }

    fun saveOrUpdateConcertByAdmin(
        existingConcertId: String?,
        title: String,
        eventType: String,
        artistNames: String,
        city: String,
        venueName: String,
        venueFamily: VenueFamily,
        stageConfig: StageConfig,
        dateLabel: String,
        timeAndTimezone: String,
        promoter: String,
        officialChannel: String,
        sourceUrl: String,
        hasFloorPlan: Boolean,
        targetEditorialStatus: EditorialStatus,
        availabilityStatus: TicketAvailabilityStatus,
        statusNote: String,
        officialGuidance: String,
        categories: List<TicketCategory>,
        floorPlanReviewConfirmed: Boolean = false
    ): Concert {
        val timestamp = nowFormatted()
        val adminName = "${UserRole.ADMIN.displayName} (Admin)"
        val existing = existingConcertId?.let { id -> _concerts.value.find { it.id == id } }

        if (existing == null) {
            val newId = "admin-concert-${System.currentTimeMillis()}"
            val created = Concert(
                id = newId,
                title = title.trim(),
                eventType = eventType.trim().ifBlank { "Konser" },
                artistIds = emptyList(),
                artistNamesDisplay = artistNames.trim(),
                city = city.trim(),
                venueName = venueName.trim(),
                venueTypeLabel = venueFamily.label,
                venueFamily = venueFamily,
                stageConfig = stageConfig,
                dateLabel = dateLabel.trim(),
                timeAndTimezone = timeAndTimezone.trim().ifBlank { "19.00 WIB" },
                promoter = promoter.trim().ifBlank { "Promotor Resmi" },
                officialChannel = officialChannel.trim().ifBlank { "LOKET" },
                sourceUrl = sourceUrl.trim(),
                editorialStatus = targetEditorialStatus,
                availabilityStatus = if (!hasFloorPlan && targetEditorialStatus == EditorialStatus.PUBLISHED) {
                    TicketAvailabilityStatus.DETAILS_COMING_SOON
                } else availabilityStatus,
                hasFloorPlan = hasFloorPlan,
                statusNote = statusNote.trim(),
                officialGuidance = officialGuidance.trim(),
                lastUpdated = timestamp,
                categories = categories.ifEmpty { defaultCategoriesForNewConcert(venueFamily) },
                auditHistory = listOf(
                    ConcertAuditEntry(
                        id = "aud-${System.currentTimeMillis()}",
                        fieldChanged = "Pembuatan & Status Editorial",
                        oldValue = "Baru",
                        newValue = targetEditorialStatus.label,
                        sourceUrl = sourceUrl.trim().ifBlank { "Sumber belum diisi admin" },
                        adminName = adminName,
                        timestamp = timestamp
                    )
                )
            )
            _concerts.update { listOf(created) + it }
            modifiedConcertIds += created.id
            persist()
            return created
        } else {
            val audits = existing.auditHistory.toMutableList()
            fun recordIfChanged(field: String, oldVal: String, newVal: String) {
                if (oldVal.trim() != newVal.trim()) {
                    audits.add(
                        0,
                        ConcertAuditEntry(
                            id = "aud-${System.currentTimeMillis()}-${audits.size}",
                            fieldChanged = field,
                            oldValue = oldVal,
                            newValue = newVal,
                            sourceUrl = sourceUrl.trim().ifBlank { existing.sourceUrl },
                            adminName = adminName,
                            timestamp = timestamp
                        )
                    )
                }
            }

            // Lokasi pindah: denah lama ditahan untuk ditinjau sampai admin mencocokkannya
            // dengan venue dan data tiket yang berlaku.
            val venueChanged = existing.venueName.trim() != venueName.trim() ||
                existing.city.trim() != city.trim()
            val needsReview = hasFloorPlan && !floorPlanReviewConfirmed &&
                (venueChanged || existing.floorPlanNeedsReview)

            recordIfChanged("Judul Acara", existing.title, title)
            recordIfChanged("Kota", existing.city, city)
            recordIfChanged("Lokasi Venue", existing.venueName, venueName)
            recordIfChanged("Tanggal", existing.dateLabel, dateLabel)
            recordIfChanged("Jam & Zona Waktu", existing.timeAndTimezone, timeAndTimezone)
            recordIfChanged("Konfigurasi Panggung", existing.stageConfig.label, stageConfig.label)
            recordIfChanged("Status Editorial", existing.editorialStatus.label, targetEditorialStatus.label)
            recordIfChanged(
                "Status Denah",
                floorPlanStatusLabel(existing.hasFloorPlan, existing.floorPlanNeedsReview),
                floorPlanStatusLabel(hasFloorPlan, needsReview)
            )

            val updated = existing.copy(
                title = title.trim(),
                eventType = eventType.trim().ifBlank { existing.eventType },
                artistNamesDisplay = artistNames.trim(),
                city = city.trim(),
                venueName = venueName.trim(),
                venueTypeLabel = venueFamily.label,
                venueFamily = venueFamily,
                stageConfig = stageConfig,
                dateLabel = dateLabel.trim(),
                timeAndTimezone = timeAndTimezone.trim(),
                promoter = promoter.trim(),
                officialChannel = officialChannel.trim(),
                sourceUrl = sourceUrl.trim(),
                editorialStatus = targetEditorialStatus,
                availabilityStatus = availabilityStatus,
                hasFloorPlan = hasFloorPlan,
                floorPlanNeedsReview = needsReview,
                statusNote = statusNote.trim(),
                officialGuidance = officialGuidance.trim(),
                lastUpdated = timestamp,
                categories = mergeAdminCategories(live = existing.categories, edited = categories),
                auditHistory = audits
            )

            _concerts.update { list -> list.map { if (it.id == existing.id) updated else it } }
            modifiedConcertIds += updated.id

            // Propagate schedule/status changes to existing user ticket orders for this concert
            _orders.update { orderList ->
                orderList.map { order ->
                    if (order.concertId == updated.id) {
                        order.copy(
                            concertTitle = updated.title,
                            dateLabel = "${updated.dateLabel} • ${updated.timeAndTimezone}",
                            venueName = updated.venueName,
                            city = updated.city,
                            concertEditorialStatus = updated.editorialStatus,
                            statusNote = updated.statusNote
                        )
                    } else order
                }
            }
            persist()
            return updated
        }
    }

    companion object {
        /** Lama waktu pembeli mengirim bukti bayar sebelum kursi dilepas. */
        const val PAYMENT_WINDOW_MINUTES = 15
        const val PAYMENT_WINDOW_MILLIS = PAYMENT_WINDOW_MINUTES * 60_000L
    }

    /**
     * Form admin memegang salinan kategori sejak dibuka, sementara kursi/kuota bisa berubah di
     * latar (pesanan baru, kedaluwarsa, pembatalan). Data editorial diambil dari form; status
     * persediaan (kursi, unit, sisa kuota, habis) selalu dari kategori terkini agar tidak tertimpa.
     */
    private fun mergeAdminCategories(live: List<TicketCategory>, edited: List<TicketCategory>): List<TicketCategory> {
        if (edited.isEmpty()) return live
        val liveById = live.associateBy { it.id }
        val merged = edited.map { e ->
            val cur = liveById[e.id] ?: return@map e
            e.copy(
                remainingQuota = cur.remainingQuota,
                isSoldOut = cur.isSoldOut,
                seats = cur.seats,
                tableUnits = cur.tableUnits
            )
        }
        // Kategori yang muncul setelah form dibuka tidak ikut terhapus.
        val editedIds = edited.map { it.id }.toSet()
        return merged + live.filter { it.id !in editedIds }
    }

    private fun floorPlanStatusLabel(hasFloorPlan: Boolean, needsReview: Boolean): String = when {
        !hasFloorPlan -> "Denah belum tersedia"
        needsReview -> "Denah lama ditinjau (venue berubah)"
        else -> "Tersedia"
    }

    private fun defaultCategoriesForNewConcert(venueFamily: VenueFamily): List<TicketCategory> {
        return listOf(
            TicketCategory(
                id = "cat-reg-${System.currentTimeMillis()}",
                name = "Reguler Area",
                price = 200_000L,
                unitType = TicketUnitType.STANDING_OR_FREE,
                description = "Kategori standar untuk ${venueFamily.label}.",
                remainingQuota = 100,
                zoneNormX = 0.20f,
                zoneNormY = 0.30f,
                zoneNormW = 0.60f,
                zoneNormH = 0.36f
            )
        )
    }
}
