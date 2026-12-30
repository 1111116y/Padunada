package com.padunada.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.padunada.app.data.FileStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.data.local.PadunadaDatabase
import com.padunada.app.data.local.RoomStateStore
import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketOrder
import com.padunada.app.data.AuthResult
import com.padunada.app.data.OtpChallenge
import com.padunada.app.data.PasswordHasher
import com.padunada.app.model.UserAccount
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

    companion object {
        /** ViewModel aplikasi: pesanan disimpan di database Room, state lain di file internal. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val store = RoomStateStore(
                    dao = PadunadaDatabase.get(app).ticketOrderDao(),
                    file = FileStateStore(File(app.filesDir, "padunada-state.json"))
                )
                PadunadaViewModel(PadunadaRepository(store = store, loadOnInit = false))
            }
        }
        private const val EXPIRY_CHECK_MILLIS = 15_000L
    }

    init {
        // Lepas kursi pesanan yang tenggat bayarnya lewat, walau tidak ada yang membuka layar pesanan.
        viewModelScope.launch {
            // Baca database & file simpanan di thread latar, terapkan di thread utama.
            if (!repository.ready.value) {
                val snapshot = withContext(Dispatchers.IO) { repository.loadSnapshot() }
                repository.applySnapshot(snapshot)
            }
            while (isActive) {
                repository.expireOverduePayments()
                delay(EXPIRY_CHECK_MILLIS)
            }
        }
    }

    /** false selama data tersimpan masih dimuat; UI menampilkan layar muat. */
    val ready: StateFlow<Boolean> = repository.ready
    val currentRole: StateFlow<UserRole> = repository.currentRole
    val concerts: StateFlow<List<Concert>> = repository.concerts
    val bands: StateFlow<List<Band>> = repository.bands
    val orders: StateFlow<List<TicketOrder>> = repository.orders
    val reports: StateFlow<List<BuyerReport>> = repository.reports
    val activeDraft: StateFlow<OrderDraft?> = repository.activeDraft
    val currentAccount: StateFlow<UserAccount?> = repository.currentAccount
    val otp: StateFlow<OtpChallenge?> = repository.otp

    // ---- Masuk / daftar ----
    // Hanya perhitungan hash PBKDF2 yang berjalan di thread latar; semua perubahan state (akun, sesi,
    // penyimpanan) terjadi di thread utama agar tidak berebut dengan pemroses tenggat pembayaran.
    suspend fun registerWithEmail(name: String, email: String, password: String): AuthResult {
        repository.validateRegistration(name, email, password)?.let { return AuthResult.Failure(it) }
        val salt = PasswordHasher.newSalt()
        val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(password, salt) }
        return repository.createEmailAccount(name, email, salt, hash)
    }

    suspend fun loginWithEmail(email: String, password: String): AuthResult =
        when (val r = withContext(Dispatchers.Default) { repository.checkEmailCredentials(email, password) }) {
            is AuthResult.Success -> repository.completeSignIn(r.account)
            is AuthResult.Failure -> r
        }

    fun requestPhoneOtp(phone: String): AuthResult? = repository.requestPhoneOtp(phone)

    fun hasPhoneAccount(phone: String): Boolean = repository.hasPhoneAccount(phone)

    fun verifyPhoneOtp(phone: String, code: String, nameIfNew: String): AuthResult =
        repository.verifyPhoneOtp(phone, code, nameIfNew)

    fun loginWithGoogle(email: String, displayName: String?, verified: Boolean): AuthResult =
        repository.loginWithGoogle(email, displayName, verified)

    fun loginDemo(accountId: String): AuthResult = repository.loginDemo(accountId)

    fun logout() = repository.logout()

    // ---- Profil ----
    fun updateProfileName(name: String): AuthResult = repository.updateProfileName(name)

    /** Ganti kata sandi: verifikasi + hash di thread latar, simpan di thread utama. */
    suspend fun changePassword(current: String, new: String): AuthResult {
        withContext(Dispatchers.Default) { repository.checkPasswordChange(current, new) }
            ?.let { return AuthResult.Failure(it) }
        val salt = PasswordHasher.newSalt()
        val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(new, salt) }
        return repository.applyNewPassword(salt, hash)
    }

    fun deleteCurrentAccount(): AuthResult = repository.deleteCurrentAccount()

    /** Akun contoh (bawaan aplikasi) tidak bisa dihapus. */
    fun isDemoAccount(): Boolean = repository.isDemoAccount(repository.currentAccount.value?.id)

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

    fun assignSystemSeats(concertId: String, categoryId: String, quantity: Int): List<String> =
        repository.assignSystemSeats(concertId, categoryId, quantity)

    fun confirmOrder(paymentMethod: PaymentMethod): TicketOrder? {
        val draft = repository.activeDraft.value ?: return null
        return repository.confirmSimulatedOrder(draft, paymentMethod)
    }

    fun submitPaymentProof(orderCode: String, payerName: String, paidAmount: Long, reference: String): Boolean =
        repository.submitPaymentProof(orderCode, payerName, paidAmount, reference)

    fun validatePayment(orderCode: String, approve: Boolean, note: String): Boolean =
        repository.validatePaymentByAdmin(orderCode, approve, note)

    fun cancelOrder(orderCode: String, byAdmin: Boolean, reason: String): Boolean =
        repository.cancelOrder(orderCode, byAdmin, reason)

    fun resetDemoData() = repository.resetDemoData()

    /** Proses tenggat bayar sekarang (mis. tepat saat hitung mundur habis). */
    fun expireOverduePayments() {
        repository.expireOverduePayments()
    }

    /** Pesanan milik akun yang sedang masuk (pesanan pembeli lain hanya terlihat oleh admin). */
    // ---- Notifikasi penonton ----
    val notifications: StateFlow<List<com.padunada.app.model.AudienceNotification>> = repository.notifications

    fun myNotifications(all: List<com.padunada.app.model.AudienceNotification>) =
        repository.notificationsFor(all, repository.currentAccount.value)

    fun markNotificationsRead() = repository.markNotificationsRead()

    fun myOrders(all: List<TicketOrder>): List<TicketOrder> {
        val me = repository.currentAccount.value?.id ?: return emptyList()
        return all.filter { repository.ownerOf(it) == me }
    }

    /** Laporan milik akun yang sedang masuk. */
    fun myReports(all: List<BuyerReport>): List<BuyerReport> {
        val me = repository.currentAccount.value?.id ?: return emptyList()
        return all.filter { repository.ownerOf(it) == me }
    }

    fun canUseAdmin(): Boolean = repository.canUseAdmin()

    /** Pesanan/laporan boleh dilihat pemiliknya, atau Admin yang sedang memakai peran Admin. */
    fun canView(order: TicketOrder): Boolean = repository.canView(order)

    fun canView(report: BuyerReport): Boolean = repository.canView(report)

    /** Pintasan skenario PDF yang merujuk data akun demo penonton. */
    fun isDemoAudience(): Boolean = repository.currentAccount.value?.id == com.padunada.app.data.seed.PadunadaSeedData.DEMO_AUDIENCE_ID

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
        categories: List<TicketCategory>,
        floorPlanReviewConfirmed: Boolean = false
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
        categories = categories,
        floorPlanReviewConfirmed = floorPlanReviewConfirmed
    )

    /**
     * Konser yang tampil untuk penonton di Jelajah, pencarian, filter, dan profil band: sudah terbit
     * (atau ditunda/dibatalkan) dan jadwalnya belum lewat. Konser yang hari terakhirnya sudah lewat
     * otomatis hilang dari daftar; pesanannya tetap bisa dibuka dari Tiket Saya.
     */
    fun visibleAudienceConcerts(all: List<Concert>, today: java.time.LocalDate = java.time.LocalDate.now(com.padunada.app.model.ShowDates.ZONE)): List<Concert> {
        return all.filter {
            (it.editorialStatus == EditorialStatus.PUBLISHED ||
                it.editorialStatus == EditorialStatus.POSTPONED ||
                it.editorialStatus == EditorialStatus.CANCELLED) &&
                !com.padunada.app.model.ShowDates.isPast(it.dateLabel, today)
        }
    }

    fun filteredConcerts(all: List<Concert>, filter: ConcertFilterState): List<Concert> {
        return visibleAudienceConcerts(all).filter { concert ->
            val cityOk = filter.city == "Semua" || concert.city.equals(filter.city, ignoreCase = true)
            val familyOk = filter.venueFamily == null || concert.venueFamily == filter.venueFamily
            val floorPlanOk = !filter.onlyWithFloorPlan || concert.hasFloorPlan
            val availOk = filter.availability == null ||
                concert.availabilityStatus == filter.availability ||
                (filter.availability == TicketAvailabilityStatus.AVAILABLE &&
                    concert.availabilityStatus == TicketAvailabilityStatus.CHECK_OFFICIAL)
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
