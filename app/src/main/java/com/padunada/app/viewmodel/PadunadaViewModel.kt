package com.padunada.app.viewmodel

import androidx.lifecycle.ViewModel
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketOrder
import com.padunada.app.model.UserRole
import com.padunada.app.model.VenueFamily
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PriceRangeFilter(val label: String) {
    ALL("Semua Harga"),
    UNDER_300K("< Rp300 rb"),
    RANGE_300K_1M("Rp300 rb – Rp1 jt"),
    OVER_1M("> Rp1 jt")
}

data class ConcertFilterState(
    val city: String = "Semua",
    val venueFamily: VenueFamily? = null,
    val priceRange: PriceRangeFilter = PriceRangeFilter.ALL,
    val onlyWithFloorPlan: Boolean = false,
    val availability: TicketAvailabilityStatus? = null
)

class PadunadaViewModel(
    private val repository: PadunadaRepository = PadunadaRepository()
) : ViewModel() {

    val currentRole: StateFlow<UserRole> = repository.currentRole
    val concerts: StateFlow<List<Concert>> = repository.concerts
    val bands: StateFlow<List<Band>> = repository.bands
    val orders: StateFlow<List<TicketOrder>> = repository.orders
    val reports: StateFlow<List<BuyerReport>> = repository.reports
    val activeDraft: StateFlow<OrderDraft?> = repository.activeDraft

    private val _selectedCity = MutableStateFlow("Semua")
    val selectedCity: StateFlow<String> = _selectedCity.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterState = MutableStateFlow(ConcertFilterState())
    val filterState: StateFlow<ConcertFilterState> = _filterState.asStateFlow()

    fun selectCity(city: String) {
        _selectedCity.value = city
        _filterState.update { it.copy(city = city) }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateFilterState(newState: ConcertFilterState) {
        _filterState.value = newState
        _selectedCity.value = newState.city
    }

    fun resetFilters() {
        _filterState.value = ConcertFilterState()
        _selectedCity.value = "Semua"
    }

    fun switchRole(role: UserRole) {
        repository.switchRole(role)
    }

    fun toggleFollowBand(bandId: String) {
        repository.toggleFollowBand(bandId)
    }

    fun setOrderDraft(draft: OrderDraft) {
        repository.setOrderDraft(draft)
    }

    fun confirmOrder(): TicketOrder? {
        val draft = repository.activeDraft.value ?: return null
        return repository.confirmSimulatedOrder(draft)
    }

    fun submitReport(
        orderCode: String,
        category: String,
        subject: String,
        description: String
    ): BuyerReport = repository.submitBuyerReport(orderCode, category, subject, description)

    fun updateReportByAdmin(
        reportId: String,
        newStatus: ReportStatus,
        replyText: String
    ) {
        repository.updateReportByAdmin(reportId, newStatus, replyText)
    }

    fun saveConcertByAdmin(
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
    ): Concert = repository.saveOrUpdateConcertByAdmin(
        existingConcertId = existingConcertId,
        title = title,
        eventType = eventType,
        artistNames = artistNames,
        city = city,
        venueName = venueName,
        venueFamily = venueFamily,
        stageConfig = stageConfig,
        dateLabel = dateLabel,
        timeAndTimezone = timeAndTimezone,
        promoter = promoter,
        officialChannel = officialChannel,
        sourceUrl = sourceUrl,
        hasFloorPlan = hasFloorPlan,
        targetEditorialStatus = targetEditorialStatus,
        availabilityStatus = availabilityStatus,
        statusNote = statusNote,
        officialGuidance = officialGuidance,
        categories = categories
    )

    fun visibleAudienceConcerts(all: List<Concert>): List<Concert> {
        return all.filter {
            it.editorialStatus == EditorialStatus.PUBLISHED ||
                it.editorialStatus == EditorialStatus.POSTPONED ||
                it.editorialStatus == EditorialStatus.CANCELLED
        }
    }

    fun filteredConcerts(all: List<Concert>, filter: ConcertFilterState): List<Concert> {
        return visibleAudienceConcerts(all).filter { concert ->
            val cityOk = filter.city == "Semua" || concert.city.equals(filter.city, ignoreCase = true)
            val familyOk = filter.venueFamily == null || concert.venueFamily == filter.venueFamily
            val floorPlanOk = !filter.onlyWithFloorPlan || concert.hasFloorPlan
            val availOk = filter.availability == null || concert.availabilityStatus == filter.availability
            val priceOk = when (filter.priceRange) {
                PriceRangeFilter.ALL -> true
                PriceRangeFilter.UNDER_300K -> concert.minPrice in 1L..299_999L
                PriceRangeFilter.RANGE_300K_1M -> concert.minPrice in 300_000L..1_000_000L
                PriceRangeFilter.OVER_1M -> concert.minPrice > 1_000_000L
            }
            cityOk && familyOk && floorPlanOk && availOk && priceOk
        }
    }
}
