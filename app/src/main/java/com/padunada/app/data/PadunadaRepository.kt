package com.padunada.app.data

import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.ConcertAuditEntry
import com.padunada.app.model.EditorialStatus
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
 * Single source of truth reaktif in-memory untuk seluruh aplikasi Padunada.
 * Perubahan oleh Admin (publikasi/pembaruan jadwal atau balasan laporan)
 * langsung tercermin di alur Penonton secara real-time.
 */
class PadunadaRepository {

    private val _currentRole = MutableStateFlow(UserRole.AUDIENCE)
    val currentRole: StateFlow<UserRole> = _currentRole.asStateFlow()

    private val _concerts = MutableStateFlow(PadunadaSeedData.concerts)
    val concerts: StateFlow<List<Concert>> = _concerts.asStateFlow()

    private val _bands = MutableStateFlow(PadunadaSeedData.bands)
    val bands: StateFlow<List<Band>> = _bands.asStateFlow()

    private val _orders = MutableStateFlow(PadunadaSeedData.initialOrders)
    val orders: StateFlow<List<TicketOrder>> = _orders.asStateFlow()

    private val _reports = MutableStateFlow(PadunadaSeedData.initialReports)
    val reports: StateFlow<List<BuyerReport>> = _reports.asStateFlow()

    private val _activeDraft = MutableStateFlow<OrderDraft?>(null)
    val activeDraft: StateFlow<OrderDraft?> = _activeDraft.asStateFlow()

    private var orderCounter = 260003
    private var reportCounter = 3

    private fun nowFormatted(): String {
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
        return sdf.format(Date())
    }

    fun switchRole(role: UserRole) {
        _currentRole.value = role
    }

    fun toggleFollowBand(bandId: String) {
        _bands.update { list ->
            list.map { band ->
                if (band.id == bandId) band.copy(isFollowed = !band.isFollowed) else band
            }
        }
    }

    fun setOrderDraft(draft: OrderDraft) {
        _activeDraft.value = draft
    }

    fun clearOrderDraft() {
        _activeDraft.value = null
    }

    fun confirmSimulatedOrder(draft: OrderDraft): TicketOrder? {
        val concert = _concerts.value.find { it.id == draft.concertId } ?: return null
        val category = concert.categories.find { it.id == draft.categoryId } ?: return null

        val qty: Int
        val labels: List<String>

        when (category.unitType) {
            TicketUnitType.SELF_SELECTED_SEAT -> {
                val chosen = draft.selectedSeatIds.ifEmpty { return null }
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
                if (chosenUnits.isEmpty()) return null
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
            }
        )

        // Update sold state & remaining quota in concert catalog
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
        categories: List<TicketCategory>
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
                        sourceUrl = sourceUrl.trim().ifBlank { "https://padunada.id/admin" },
                        adminName = adminName,
                        timestamp = timestamp
                    )
                )
            )
            _concerts.update { listOf(created) + it }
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

            recordIfChanged("Judul Acara", existing.title, title)
            recordIfChanged("Lokasi Venue", existing.venueName, venueName)
            recordIfChanged("Tanggal", existing.dateLabel, dateLabel)
            recordIfChanged("Jam & Zona Waktu", existing.timeAndTimezone, timeAndTimezone)
            recordIfChanged("Konfigurasi Panggung", existing.stageConfig.label, stageConfig.label)
            recordIfChanged("Status Editorial", existing.editorialStatus.label, targetEditorialStatus.label)
            recordIfChanged(
                "Status Denah",
                if (existing.hasFloorPlan) "Tersedia" else "Denah belum tersedia",
                if (hasFloorPlan) "Tersedia" else "Denah belum tersedia"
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
                statusNote = statusNote.trim(),
                officialGuidance = officialGuidance.trim(),
                lastUpdated = timestamp,
                categories = categories.ifEmpty { existing.categories },
                auditHistory = audits
            )

            _concerts.update { list -> list.map { if (it.id == existing.id) updated else it } }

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
            return updated
        }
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
