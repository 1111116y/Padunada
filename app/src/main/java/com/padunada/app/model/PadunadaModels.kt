package com.padunada.app.model

enum class UserRole(val label: String, val displayName: String, val subtitle: String) {
    AUDIENCE(
        label = "Penonton",
        displayName = "Raka Pratama",
        subtitle = "Penjelajah Konser • Yogyakarta"
    ),
    ADMIN(
        label = "Admin Padunada",
        displayName = "Dina Kusuma",
        subtitle = "Validator Jadwal & Admin Tiket"
    )
}

enum class VenueFamily(val label: String, val geometryDescription: String) {
    STADIUM(
        label = "Stadion",
        geometryDescription = "Lapangan tengah, tribun melengkung atau bersisi lurus, beberapa tingkat dan blok."
    ),
    INDOOR_ARENA(
        label = "Arena indoor / GOR",
        geometryDescription = "Lantai datar di tengah, tribun di tepi, atap tinggi, lantai fleksibel untuk kursi atau berdiri."
    ),
    HALL_CONVENTION(
        label = "Hall pameran / konvensi",
        geometryDescription = "Ruang datar modular dengan panggung sementara, partisi, kursi lepas, dan koridor."
    ),
    THEATER_AUDITORIUM(
        label = "Teater / auditorium",
        geometryDescription = "Panggung di depan, baris kursi permanen bertingkat, lantai utama, balkon, atau boks samping."
    ),
    BALLROOM_HOTEL(
        label = "Ballroom / aula hotel",
        geometryDescription = "Ruangan fleksibel dengan kursi per baris, meja bundar, atau area berdiri."
    ),
    CLUB_INTIMATE(
        label = "Kelab / ruang musik intim",
        geometryDescription = "Panggung kecil atau booth DJ, lantai penonton, serta sofa atau mezzanine."
    ),
    OPEN_FIELD(
        label = "Lapangan terbuka",
        geometryDescription = "Batas lahan luas, panggung utama, pagar pembatas, dan zona berdiri bernomor subzona."
    ),
    PLAZA_PUBLIC(
        label = "Plaza / parkiran / ruang publik",
        geometryDescription = "Batas tidak beraturan mengikuti bangunan sekitar, jalur acara, dan area penonton terbuka."
    ),
    AMPHITHEATER_SLOPE(
        label = "Amfiteater / lereng",
        geometryDescription = "Teras atau bangku bertingkat mengikuti kontur; ketinggian tiap blok memengaruhi sudut pandang."
    ),
    MULTI_STAGE(
        label = "Festival multipanggung",
        geometryDescription = "Peta kawasan dengan beberapa panggung, jalur penghubung, dan denah lokal per panggung."
    ),
    COASTAL_BEACH_CLUB(
        label = "Pesisir / resort / beach club",
        geometryDescription = "Dek terbuka dan zona umum dipadukan dengan sofa, daybed, atau unit reservasi."
    ),
    MALL_ATRIUM(
        label = "Atrium mal / showcase",
        geometryDescription = "Panggung sementara di lantai atrium dengan orientasi keliling dan opsi sesi."
    )
}

enum class StageConfig(val label: String, val behaviorNote: String) {
    END_STAGE(
        label = "Panggung Ujung",
        behaviorNote = "Menampilkan sektor hadap panggung dan area belakang panggung yang ditutup."
    ),
    CATWALK_B_STAGE(
        label = "Catwalk / B-stage",
        behaviorNote = "Panggung utama dan perpanjangan bentuk T/B-stage tergambar terpisah dengan dua arah pandang."
    ),
    STAGE_360(
        label = "Panggung Tengah 360°",
        behaviorNote = "Kamera mengarah ke panggung tengah dari sisi blok penonton yang dipilih."
    ),
    MULTI_STAGE(
        label = "Beberapa Panggung",
        behaviorNote = "Menampilkan peta kawasan untuk orientasi panggung serta zona tiket per area."
    ),
    LOOSE_SEATING_TABLE(
        label = "Kursi Lepas / Meja",
        behaviorNote = "Susunan unit meja, sofa, daybed, atau kursi produksi lengkap dengan lorong dan kapasitas."
    )
}

enum class TicketUnitType(val label: String, val helperText: String) {
    STANDING_OR_FREE(
        label = "Zona Berdiri / Duduk Bebas",
        helperText = "Pilih zona atau blok lalu tentukan jumlah tiket. POV memakai titik acuan zona."
    ),
    SYSTEM_ASSIGNED_SEAT(
        label = "Kursi Ditentukan Sistem",
        helperText = "Pilih kategori dan jumlah tiket; nomor kursi ditetapkan otomatis saat ringkasan."
    ),
    SELF_SELECTED_SEAT(
        label = "Kursi Dipilih Sendiri",
        helperText = "Pilih tingkat, blok, baris, dan nomor kursi serta tinjau simulasi Lihat dari Kursi."
    ),
    TABLE_OR_SESSION(
        label = "Meja / Sofa / Daybed / Sesi",
        helperText = "Pilih unit meja, sofa, daybed, atau sesi sesuai kapasitas dan ketentuannya."
    )
}

enum class EditorialStatus(val label: String) {
    DRAFT("Draf"),
    IN_VALIDATION("Dalam Validasi"),
    NEEDS_CLARIFICATION("Perlu Klarifikasi"),
    PUBLISHED("Terbit"),
    POSTPONED("Ditunda"),
    CANCELLED("Dibatalkan")
}

enum class TicketAvailabilityStatus(val label: String) {
    AVAILABLE("Tersedia"),
    LIMITED("Terbatas"),
    SOLD_OUT("Habis"),
    DETAILS_COMING_SOON("Detail Menyusul"),
    ARCHIVE_SIMULATION("Arsip • Simulasi")
}

enum class ReportStatus(val label: String) {
    WAITING("Menunggu"),
    IN_PROGRESS("Diproses"),
    RESOLVED("Selesai")
}

data class SeatItem(
    val id: String,
    val categoryId: String,
    val tier: String,
    val block: String,
    val row: String,
    val number: Int,
    val isSold: Boolean = false,
    val isRestrictedView: Boolean = false,
    val isWheelchairAccessible: Boolean = false,
    val normalizedX: Float,
    val normalizedY: Float,
    val elevationMeters: Float = 2.5f,
    val angleFromStageDeg: Float = 0f,
    val distanceMeters: Float = 26f
)

data class TableOrSessionUnit(
    val id: String,
    val name: String,
    val capacityLabel: String,
    val terms: String,
    val isSold: Boolean = false
)

data class TicketCategory(
    val id: String,
    val name: String,
    val price: Long,
    val unitType: TicketUnitType,
    val description: String,
    val subZones: List<String> = emptyList(),
    val remainingQuota: Int = 40,
    val isSoldOut: Boolean = false,
    val isRestrictedView: Boolean = false,
    val isWheelchairAccessible: Boolean = false,
    val zoneNormX: Float,
    val zoneNormY: Float,
    val zoneNormW: Float,
    val zoneNormH: Float,
    val elevationMeters: Float = 1.2f,
    val angleFromStageDeg: Float = 0f,
    val distanceMeters: Float = 22f,
    val seats: List<SeatItem> = emptyList(),
    val tableUnits: List<TableOrSessionUnit> = emptyList()
)

data class ConcertAuditEntry(
    val id: String,
    val fieldChanged: String,
    val oldValue: String,
    val newValue: String,
    val sourceUrl: String,
    val adminName: String,
    val timestamp: String
)

data class Concert(
    val id: String,
    val title: String,
    val eventType: String,
    val artistIds: List<String>,
    val artistNamesDisplay: String,
    val city: String,
    val venueName: String,
    val venueTypeLabel: String,
    val venueFamily: VenueFamily,
    val stageConfig: StageConfig,
    val dateLabel: String,
    val timeAndTimezone: String,
    val promoter: String,
    val officialChannel: String,
    val sourceUrl: String,
    val editorialStatus: EditorialStatus,
    val availabilityStatus: TicketAvailabilityStatus,
    val hasFloorPlan: Boolean = true,
    val isFeatured: Boolean = false,
    val isArchiveSimulation: Boolean = false,
    val hasSpatial360Badge: Boolean = false,
    val statusNote: String = "",
    val officialGuidance: String = "",
    val lastUpdated: String = "29 Nov 2026 • 14:00 WIB",
    val categories: List<TicketCategory> = emptyList(),
    val auditHistory: List<ConcertAuditEntry> = emptyList()
) {
    val minPrice: Long
        get() = categories.minOfOrNull { it.price } ?: 0L

    val isOrderable: Boolean
        get() = editorialStatus == EditorialStatus.PUBLISHED &&
            availabilityStatus != TicketAvailabilityStatus.SOLD_OUT &&
            availabilityStatus != TicketAvailabilityStatus.DETAILS_COMING_SOON &&
            hasFloorPlan &&
            categories.any { !it.isSoldOut }
}

data class Band(
    val id: String,
    val name: String,
    val origin: String,
    val isIndonesian: Boolean,
    val genre: String,
    val bio: String,
    val followersLabel: String,
    val isFollowed: Boolean = false
)

data class TicketOrder(
    val orderCode: String,
    val concertId: String,
    val concertTitle: String,
    val artistDisplay: String,
    val dateLabel: String,
    val venueName: String,
    val city: String,
    val categoryName: String,
    val unitType: TicketUnitType,
    val selectedSeatLabels: List<String>,
    val quantity: Int,
    val unitPrice: Long,
    val totalPrice: Long,
    val createdAt: String,
    val isArchiveSimulation: Boolean = false,
    val concertEditorialStatus: EditorialStatus = EditorialStatus.PUBLISHED,
    val statusNote: String = ""
)

data class BuyerReport(
    val reportId: String,
    val orderCode: String,
    val concertTitle: String,
    val buyerName: String,
    val category: String,
    val subject: String,
    val description: String,
    val status: ReportStatus,
    val createdAt: String,
    val adminReply: String? = null,
    val updatedAt: String
)

data class OrderDraft(
    val concertId: String,
    val categoryId: String,
    val selectedSeatIds: List<String> = emptyList(),
    val selectedUnitIds: List<String> = emptyList(),
    val assignedSeatLabels: List<String> = emptyList(),
    val quantity: Int = 1
)
