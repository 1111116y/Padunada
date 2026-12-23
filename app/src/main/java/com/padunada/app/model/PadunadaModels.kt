package com.padunada.app.model

import kotlinx.serialization.Serializable

enum class UserRole(val label: String, val displayName: String, val subtitle: String) {
    AUDIENCE(
        label = "Penonton",
        displayName = "Raka Pratama",
        subtitle = "Penjelajah Konser • Yogyakarta"
    ),
    ADMIN(
        label = "Admin Padunada",
        displayName = "Dina Kusuma",
        subtitle = "Pembayaran • Jadwal • Layanan Pelanggan"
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
    ARCHIVE_SIMULATION("Arsip • Simulasi"),
    /**
     * Jadwal resmi tercatat, ketersediaan tiket tidak dicantumkan sumber. Penonton melihatnya
     * sebagai "Tersedia"; admin tetap bisa membedakannya lewat [adminLabel].
     */
    CHECK_OFFICIAL("Tersedia");

    /** Label di panel admin, agar dua status yang tampil "Tersedia" tetap bisa dibedakan. */
    val adminLabel: String
        get() = if (this == CHECK_OFFICIAL) "Tersedia (kanal resmi)" else label
}

enum class ReportStatus(val label: String) {
    WAITING("Menunggu"),
    IN_PROGRESS("Diproses"),
    RESOLVED("Selesai")
}

@Serializable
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

@Serializable
data class TableOrSessionUnit(
    val id: String,
    val name: String,
    val capacityLabel: String,
    val terms: String,
    val isSold: Boolean = false
)

@Serializable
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

@Serializable
data class ConcertAuditEntry(
    val id: String,
    val fieldChanged: String,
    val oldValue: String,
    val newValue: String,
    val sourceUrl: String,
    val adminName: String,
    val timestamp: String
)

@Serializable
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
    val auditHistory: List<ConcertAuditEntry> = emptyList(),
    /** Seluruh acara (venue, penampil, tiket) adalah data simulasi Padunada, bukan acara nyata. */
    val isSimulationEvent: Boolean = false,
    /** Jadwal bersumber resmi, tetapi kategori, harga, dan denah di prototipe adalah contoh simulasi. */
    val isTicketDataSimulated: Boolean = false,
    /** Venue berubah: denah lama ditahan untuk ditinjau sampai cocok dengan lokasi dan data tiket baru. */
    val floorPlanNeedsReview: Boolean = false
) {
    val minPrice: Long
        get() = categories.minOfOrNull { it.price } ?: 0L

    /** Nama penampil yang benar-benar diumumkan; null bila penampil belum diumumkan. */
    val announcedArtists: String?
        get() = artistNamesDisplay.trim().takeIf {
            it.isNotEmpty() && ARTISTS_NOT_ANNOUNCED_PREFIXES.none { p -> it.startsWith(p, ignoreCase = true) }
        }

    companion object {
        /** Awalan teks pengganti untuk penampil yang belum diumumkan ("Penampil/Lineup sesuai pengumuman …"). */
        val ARTISTS_NOT_ANNOUNCED_PREFIXES = listOf("Penampil sesuai", "Lineup sesuai")
    }

    val isOrderable: Boolean
        get() = editorialStatus == EditorialStatus.PUBLISHED &&
            availabilityStatus != TicketAvailabilityStatus.SOLD_OUT &&
            availabilityStatus != TicketAvailabilityStatus.DETAILS_COMING_SOON &&
            hasFloorPlan &&
            !floorPlanNeedsReview &&
            categories.any { !it.isSoldOut }

    /** Keterangan asal data tiket yang wajib terlihat penonton, atau null bila data tiket bersumber resmi. */
    val ticketDataNotice: String?
        get() = when {
            isSimulationEvent ->
                "Acara, venue, penampil, dan tiket ini adalah data simulasi Padunada untuk menguji alur aplikasi."
            isArchiveSimulation ->
                "Arsip acara yang sudah lewat. Harga kategori mengikuti denah promotor; pemesanan hanya simulasi."
            isTicketDataSimulated ->
                "Jadwal bersumber resmi. Kategori, harga, denah, dan konfigurasi panggung di sini adalah contoh simulasi Padunada, " +
                    "bukan data penjualan resmi. Cek harga dan ketersediaan di kanal resmi penyelenggara."
            else -> null
        }
}

@Serializable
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

/** Metode pembayaran simulasi; tujuan bayar hanya contoh, bukan rekening sungguhan. */
/**
 * Metode pembayaran. Nomor tujuan Transfer Bank, Virtual Account, dan Dompet Digital adalah angka dummy.
 * QRIS menampilkan kode QR dari `assets/payment_qr/<nama metode>.png` (mis. `qris.png`) bila ada; QRIS yang
 * terpasang adalah QRIS statis sungguhan, jadi pembeli mengetik sendiri nominal tagihan saat membayar.
 */
enum class PaymentMethod(
    val label: String,
    /** Judul nomor tujuan di instruksi bayar, mis. "Nomor rekening". null = tanpa nomor (cukup kode QR). */
    val numberLabel: String?,
    /** Penyedia / bank tujuan (dummy). */
    val provider: String,
    /** Nama pemilik rekening / merchant (dummy). */
    val holder: String,
    val referenceHint: String
) {
    BANK_TRANSFER("Transfer Bank", "Nomor rekening", "Bank Simulasi", "PT Padunada Simulasi", "No. referensi / berita transfer"),
    VIRTUAL_ACCOUNT("Virtual Account", "Nomor Virtual Account", "VA Simulasi", "Padunada Tiket", "No. referensi transaksi VA"),
    E_WALLET("Dompet Digital", "Nomor tujuan", "Dompet Simulasi", "Padunada Tiket", "ID transaksi dompet digital"),
    QRIS("QRIS", null, "QRIS Simulasi", "Padunada Tiket", "ID transaksi QRIS");

    /**
     * Nomor tujuan dummy untuk pesanan [orderCode]. Virtual Account berbeda untuk tiap pesanan
     * (prefiks 8808 + nomor pesanan), seperti VA sungguhan. null untuk QRIS.
     */
    fun numberFor(orderCode: String): String? = when (this) {
        BANK_TRANSFER -> "1234 5678 90"
        VIRTUAL_ACCOUNT -> ("8808" + orderCode.filter(Char::isDigit).padStart(12, '0').takeLast(12)).chunked(4).joinToString(" ")
        E_WALLET -> "0812 3456 7890"
        QRIS -> null
    }

    /** Ringkasan satu baris tujuan bayar, untuk pilihan metode dan detail admin. */
    fun destinationFor(orderCode: String? = null): String = when (this) {
        VIRTUAL_ACCOUNT -> if (orderCode != null) "$provider • ${numberFor(orderCode)}" else "Nomor VA khusus untuk tiap pesanan"
        QRIS -> "Pindai kode QRIS dengan aplikasi bank / dompet digital"
        else -> "$provider • ${numberFor(orderCode ?: "")} a.n. $holder"
    }

    /** Nama file kode QR opsional di assets, mis. `payment_qr/qris.png`. */
    val qrAssetPath: String get() = "payment_qr/${name.lowercase()}.png"
}

/**
 * Siklus pembayaran pesanan. Kursi ditahan sejak pesanan dibuat; e-tiket (QR) hanya terbit setelah
 * admin menerima pembayaran. Pembayaran ditolak bisa dikirim ulang oleh pembeli.
 */
enum class PaymentStatus(val label: String) {
    AWAITING_PAYMENT("Menunggu Pembayaran"),
    AWAITING_VALIDATION("Menunggu Validasi"),
    PAID("Lunas"),
    REJECTED("Pembayaran Ditolak"),
    /** Tenggat bayar lewat tanpa bukti bayar: kursi/kuota dilepas otomatis. */
    EXPIRED("Kedaluwarsa"),
    /** Dibatalkan pembeli atau admin sebelum lunas: kursi/kuota dilepas. */
    CANCELLED("Dibatalkan");

    /** Status akhir yang tidak lagi menahan kursi dan tidak bisa diproses. */
    val isClosed: Boolean get() = this == EXPIRED || this == CANCELLED

    /** Pembeli masih bisa (ulang) mengirim bukti bayar sebelum tenggat. */
    val awaitsBuyer: Boolean get() = this == AWAITING_PAYMENT || this == REJECTED
}

@Serializable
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
    val statusNote: String = "",
    // ---- Pembeli & pembayaran ----
    val buyerName: String = UserRole.AUDIENCE.displayName,
    /** Akun pemesan; null untuk pesanan lama/contoh (dikenali lewat [buyerName]). */
    val buyerAccountId: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER,
    val paymentStatus: PaymentStatus = PaymentStatus.PAID,
    /** Data yang diisi pembeli saat mengirim bukti bayar. */
    val payerName: String = "",
    val paidAmount: Long = 0L,
    val paymentReference: String = "",
    val paymentSubmittedAt: String? = null,
    /** Keputusan admin: siapa, kapan, dan catatan (wajib bila ditolak). */
    val paymentValidatedBy: String? = null,
    val paymentValidatedAt: String? = null,
    val paymentNote: String = "",
    // ---- Penahanan kursi & tenggat ----
    /** Pesanan ini benar-benar mengurangi kuota/kursi katalog (pesanan contoh seed tidak). */
    val inventoryHeld: Boolean = false,
    /** ID kategori yang ditahan (pesanan lama tanpa ID dicocokkan lewat nama). */
    val categoryId: String = "",
    /** ID kursi (pilih sendiri) atau unit meja/sesi yang ditahan, untuk dilepas saat batal/kedaluwarsa. */
    val heldUnitIds: List<String> = emptyList(),
    val createdAtMillis: Long = 0L,
    /** Batas kirim bukti bayar (epoch ms); null = tanpa tenggat. */
    val paymentDueAtMillis: Long? = null,
    val cancelledBy: String? = null
) {
    /** E-tiket (QR) hanya berlaku setelah pembayaran diterima admin. */
    val isTicketIssued: Boolean get() = paymentStatus == PaymentStatus.PAID

    /** "Kategori • kursi/area" tanpa mengulang nama kategori bila label area sudah memuatnya. */
    val unitLabel: String
        get() {
            val labels = selectedSeatLabels.joinToString(", ")
            return if (labels.startsWith(categoryName)) labels else "$categoryName • $labels"
        }
}

@Serializable
data class BuyerReport(
    val reportId: String,
    val orderCode: String,
    val concertTitle: String,
    val buyerName: String,
    val buyerAccountId: String? = null,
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

/** Cara pengguna masuk. */
enum class AuthProvider(val label: String) {
    EMAIL("Email"),
    PHONE("Nomor HP"),
    GOOGLE("Google")
}

/**
 * Akun pengguna yang tersimpan di perangkat. Kata sandi hanya disimpan sebagai hash PBKDF2 + salt.
 * [role] menentukan tampilan awal (Penonton / Admin) setelah masuk.
 */
@Serializable
data class UserAccount(
    val id: String,
    val name: String,
    val email: String? = null,
    val phone: String? = null,
    val passwordSalt: String? = null,
    val passwordHash: String? = null,
    val provider: AuthProvider,
    val role: UserRole = UserRole.AUDIENCE,
    val createdAtMillis: Long = 0L,
    /** Google: true bila identitas berasal dari ID token Google (Credential Manager), false bila dari pemilih akun perangkat. */
    val googleVerified: Boolean = false
) {
    val contactLabel: String get() = email ?: phone ?: ""
}

/** Jenis notifikasi untuk penonton. */
enum class NotificationKind { SCHEDULE_CHANGED, CONCERT_POSTPONED, CONCERT_CANCELLED, ORDER_CANCELLED }

/**
 * Notifikasi untuk penonton: perubahan jadwal/lokasi konser, konser ditunda/dibatalkan, atau pesanan
 * dibatalkan Admin. [accountId] null = untuk semua penonton; selain itu hanya untuk akun pemesan.
 */
@Serializable
data class AudienceNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val concertId: String? = null,
    val orderCode: String? = null,
    val accountId: String? = null,
    val createdAtMillis: Long,
    val createdAtLabel: String,
    /** Akun yang sudah membuka notifikasi ini. */
    val readBy: List<String> = emptyList()
)
