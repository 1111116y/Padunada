package com.padunada.app.data.seed

import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.ConcertAuditEntry
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.SeatItem
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TableOrSessionUnit
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketOrder
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily
import com.padunada.app.model.AuthProvider
import com.padunada.app.model.UserAccount
import com.padunada.app.model.UserRole

/** Bagian jadwal yang bisa berubah menurut sumber resmi, tanpa data tiket dan kursi. */
data class ScheduleFacts(
    val venueName: String,
    val venueTypeLabel: String,
    val venueFamily: VenueFamily,
    val promoter: String,
    val officialChannel: String,
    val availabilityStatus: TicketAvailabilityStatus,
    val statusNote: String = "",
    val officialGuidance: String = ""
) {
    constructor(c: Concert) : this(
        c.venueName, c.venueTypeLabel, c.venueFamily, c.promoter, c.officialChannel, c.availabilityStatus,
        c.statusNote, c.officialGuidance
    )
}

object PadunadaSeedData {
    /**
     * Naikkan setiap kali katalog contoh (konser, band) diubah, agar perangkat yang sudah punya data
     * tersimpan ikut menerima koreksi untuk konser yang belum diubah di perangkat itu.
     */
    const val SEED_VERSION = 8

    // ---- Akun demo (kredensial uji, hanya untuk simulasi) ----
    const val DEMO_AUDIENCE_ID = "acc-demo-raka"
    const val DEMO_ADMIN_ID = "acc-demo-dina"
    const val DEMO_AUDIENCE_EMAIL = "raka@padunada.test"
    const val DEMO_AUDIENCE_PASSWORD = "penonton123"
    const val DEMO_ADMIN_EMAIL = "admin@padunada.test"
    const val DEMO_ADMIN_PASSWORD = "admin12345"

    /**
     * Dua akun demo. Hash PBKDF2 (60.000 iterasi, salt tetap) sudah dihitung sebelumnya agar aplikasi tidak
     * menghitungnya di thread utama saat dibuka. Pesanan contoh "Raka Pratama" milik akun penonton.
     */
    val demoAccounts: List<UserAccount> = listOf(
        UserAccount(
            id = DEMO_AUDIENCE_ID,
            name = UserRole.AUDIENCE.displayName,
            email = DEMO_AUDIENCE_EMAIL,
            phone = "+6281200000001",
            passwordSalt = "5a1d2b7c9e0f4a3b8c6d1e2f3a4b5c6d",
            passwordHash = "a92c41ae3f1b3072ecbec6c5cc9b8ab1ffad245a5ca77857eb22b1634c560bc6",
            provider = AuthProvider.EMAIL,
            role = UserRole.AUDIENCE
        ),
        UserAccount(
            id = DEMO_ADMIN_ID,
            name = UserRole.ADMIN.displayName,
            email = DEMO_ADMIN_EMAIL,
            passwordSalt = "9f8e7d6c5b4a39281706f5e4d3c2b1a0",
            passwordHash = "16137c276b667cf4eb3b68ebbff74f3b5ec80cf45a16bb699847625b49e4d8fb",
            provider = AuthProvider.EMAIL,
            role = UserRole.ADMIN
        )
    )

    // ---- Akun Admin Padunada (bukan akun contoh) ----
    const val ADMIN_ID = "acc-admin-padunada"
    const val ADMIN_EMAIL = "padunada12@gmail.com"

    /**
     * Akun Admin tetap, tersedia di setiap perangkat. Hanya hash PBKDF2 kata sandinya yang disimpan di kode
     * (kata sandi aslinya tidak pernah ditulis di repositori). Admin hanya bisa masuk lewat email + kata sandi.
     */
    val adminAccounts: List<UserAccount> = listOf(
        UserAccount(
            id = ADMIN_ID,
            name = "Admin Padunada",
            email = ADMIN_EMAIL,
            passwordSalt = "019c27c39d76739e7b03b3864eac470f",
            passwordHash = "4d1c2704cab158781d099bcc07dafb1b10720a0e177cd2b37e4c3d5773b9b891",
            provider = AuthProvider.EMAIL,
            role = UserRole.ADMIN
        )
    )

    /** Semua akun bawaan yang selalu ada di perangkat: akun contoh + akun Admin. */
    val builtInAccounts: List<UserAccount> get() = demoAccounts + adminAccounts


    /** Kolom yang tidak dicantumkan panduan sumber (lampiran md memakai tanda "—"). */
    private const val NOT_LISTED = "Belum tercantum di sumber"
    private const val SIMULATION_SOURCE = "Data simulasi Padunada (tanpa sumber eksternal)"
    private const val SNAPSHOT = "29 Nov 2026 • 14:00 WIB"

    /** Jadwal yang dicek ulang ke situs resmi atau penjual tiketnya. */
    private const val RECHECKED = "30 Des 2026 • 16:00 WIB"

    /** Penanda jujur untuk acara yang jam pertunjukannya belum diumumkan sumber resmi. */
    private fun timeNotAnnounced(zone: String) = "Jam belum diumumkan • $zone"

    /**
     * Jadwal resmi dari lampiran "Panduan Tiket dan Jadwal Konser" (snapshot 29 Nov 2026), ditambah konser
     * yang diumumkan sesudahnya (lihat [RECHECKED]).
     * Denah dan kategori belum dimodelkan, jadi acara tampil dengan keterangan "Denah belum tersedia"
     * dan penonton diarahkan ke kanal resmi.
     */
    private fun officialListing(
        id: String,
        title: String,
        eventType: String,
        artistNames: String,
        city: String,
        venueName: String,
        venueFamily: VenueFamily,
        dateLabel: String,
        timeZone: String,
        officialChannel: String,
        time: String? = null,
        sourceUrl: String,
        promoter: String = NOT_LISTED,
        artistIds: List<String> = emptyList(),
        availability: TicketAvailabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
        statusNote: String = "",
        lastUpdated: String = SNAPSHOT
    ) = Concert(
        id = id,
        title = title,
        eventType = eventType,
        artistIds = artistIds,
        artistNamesDisplay = artistNames,
        city = city,
        venueName = venueName,
        venueTypeLabel = venueFamily.label,
        venueFamily = venueFamily,
        stageConfig = StageConfig.END_STAGE,
        dateLabel = dateLabel,
        timeAndTimezone = time ?: timeNotAnnounced(timeZone),
        promoter = promoter,
        officialChannel = officialChannel,
        sourceUrl = sourceUrl,
        editorialStatus = EditorialStatus.PUBLISHED,
        availabilityStatus = availability,
        hasFloorPlan = false,
        statusNote = statusNote,
        officialGuidance = "Denah dan kategori tiket belum tersedia.",
        lastUpdated = lastUpdated
    )

    fun buildSeatGrid(
        categoryId: String,
        tier: String,
        block: String,
        rows: List<String>,
        seatsPerRow: Int,
        soldIds: Set<String> = emptySet(),
        restrictedRows: Set<String> = emptySet(),
        wheelchairIds: Set<String> = emptySet(),
        baseElevation: Float = 2.8f,
        baseAngleDeg: Float = 0f,
        baseDistanceMeters: Float = 24f
    ): List<SeatItem> {
        val result = mutableListOf<SeatItem>()
        rows.forEachIndexed { rIdx, rowLabel ->
            val y = 0.25f + (rIdx.toFloat() / maxOf(1, rows.size - 1)) * 0.58f
            val elevation = baseElevation + rIdx * 0.95f
            val distance = baseDistanceMeters + rIdx * 2.6f
            for (num in 1..seatsPerRow) {
                val id = "$rowLabel-${num.toString().padStart(2, '0')}"
                val x = 0.08f + ((num - 1).toFloat() / maxOf(1, seatsPerRow - 1)) * 0.84f
                val angle = baseAngleDeg + ((num - (seatsPerRow + 1) / 2f) / seatsPerRow) * 42f
                result.add(
                    SeatItem(
                        id = id,
                        categoryId = categoryId,
                        tier = tier,
                        block = block,
                        row = rowLabel,
                        number = num,
                        isSold = id in soldIds,
                        isRestrictedView = rowLabel in restrictedRows,
                        isWheelchairAccessible = id in wheelchairIds,
                        normalizedX = x,
                        normalizedY = y,
                        elevationMeters = elevation,
                        angleFromStageDeg = angle,
                        distanceMeters = distance
                    )
                )
            }
        }
        return result
    }

    val bands: List<Band> = listOf(
        Band(
            id = "paper-coast",
            name = "Paper Coast",
            origin = "Melbourne, Australia",
            isIndonesian = false,
            genre = "Indie Folk / Dream Pop",
            bio = "Band fiktif untuk simulasi Padunada: kuartet indie folk dengan aransemen akustik ruang. Memimpin malam utama Sore di Jogja.",
            followersLabel = "428 rb pengikut",
            isFollowed = true
        ),
        Band(
            id = "langit-senja",
            name = "Langit Senja",
            origin = "Yogyakarta, Indonesia",
            isIndonesian = true,
            genre = "Folk Alternatif",
            bio = "Band fiktif untuk simulasi Padunada: kolektif folk yang memadukan vokal harmoni dan instrumen senar.",
            followersLabel = "312 rb pengikut",
            isFollowed = true
        ),
        Band(
            id = "sheila-on-7",
            name = "Sheila on 7",
            origin = "Yogyakarta, Indonesia",
            isIndonesian = true,
            genre = "Pop Rock",
            bio = "Grup band legendaris Indonesia dari Yogyakarta dengan deretan tur stadion dan lapangan di berbagai kota.",
            followersLabel = "2,9 jt pengikut",
            isFollowed = true
        ),
        Band(
            id = "boynextdoor",
            name = "BOYNEXTDOOR",
            origin = "Seoul, Korea Selatan",
            isIndonesian = false,
            genre = "K-Pop",
            bio = "Grup vokal dan tari di bawah KOZ Entertainment dengan tur Asia KNOCK ON Vol. 2.",
            followersLabel = "3,4 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "dmasiv",
            name = "D'MASIV",
            origin = "Jakarta, Indonesia",
            isIndonesian = true,
            genre = "Pop Rock",
            bio = "Band pop rock Indonesia peraih berbagai penghargaan yang menggelar konser spesial Asia Home Run.",
            followersLabel = "1,8 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "5sos",
            name = "5 Seconds of Summer",
            origin = "Sydney, Australia",
            isIndonesian = false,
            genre = "Pop Rock / Pop Punk",
            bio = "Kuartet pop rock Australia dengan tur arena dunia Everyone's a Star!.",
            followersLabel = "6,1 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "bts",
            name = "BTS",
            origin = "Seoul, Korea Selatan",
            isIndonesian = false,
            genre = "K-Pop / Hip-Hop",
            bio = "Ikon musik global asal Korea Selatan dengan rangkaian tur stadion ARIRANG selama tiga malam di Jakarta.",
            followersLabel = "42 jt pengikut",
            isFollowed = true
        ),
        Band(
            id = "bigbang",
            name = "BIGBANG",
            origin = "Seoul, Korea Selatan",
            isIndonesian = false,
            genre = "K-Pop / Electronic",
            bio = "Grup pionir K-Pop yang membawa tur XX: COSMOS ke Jakarta International Stadium.",
            followersLabel = "14,2 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "enhypen",
            name = "ENHYPEN",
            origin = "Seoul, Korea Selatan",
            isIndonesian = false,
            genre = "K-Pop",
            bio = "Grup generasi keempat Korea Selatan dengan konser berskala stadion Blood Saga di Jakarta.",
            followersLabel = "8,7 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "iu",
            name = "IU",
            origin = "Seoul, Korea Selatan",
            isIndonesian = false,
            genre = "K-Pop / Ballad",
            bio = "Solois dan penulis lagu terkemuka Korea Selatan yang kembali menyapa penggemar lewat 2027 World Tour.",
            followersLabel = "12,5 jt pengikut",
            isFollowed = true
        ),
        Band(
            id = "perunggu",
            name = "Perunggu",
            origin = "Jakarta, Indonesia",
            isIndonesian = true,
            genre = "Rock Alternatif",
            bio = "Unit rock alternatif Jakarta dengan anthem melodi gitar yang akrab di panggung festival nasional.",
            followersLabel = "490 rb pengikut",
            isFollowed = false
        ),
        Band(
            id = "banda-neira",
            name = "Banda Neira",
            origin = "Bandung, Indonesia",
            isIndonesian = true,
            genre = "Indie Folk",
            bio = "Proyek musik folk puitis dengan katalog lagu akustik intim yang selalu dinanti pendengar Indonesia.",
            followersLabel = "720 rb pengikut",
            isFollowed = false
        ),
        Band(
            id = "maroon-5",
            name = "Maroon 5",
            origin = "Los Angeles, Amerika Serikat",
            isIndonesian = false,
            genre = "Pop / Funk Rock",
            bio = "Band pop-rock peraih Grammy asal California dengan penampilan stadion di JIS Jakarta.",
            followersLabel = "25 jt pengikut",
            isFollowed = false
        ),
        Band(
            id = "westlife",
            name = "Westlife",
            origin = "Sligo, Irlandia",
            isIndonesian = false,
            genre = "Pop Vokal",
            bio = "Grup vokal Irlandia yang merayakan 25 tahun perjalanan musiknya di Stadion Utama GBK.",
            followersLabel = "5,9 jt pengikut",
            isFollowed = false
        )
    )

    val concerts: List<Concert> = listOf(
        // 1. Skenario Simulasi Utama: Sore di Jogja
        Concert(
            id = "sore-di-jogja",
            title = "Sore di Jogja",
            eventType = "Konser Simulasi Spasial",
            artistIds = listOf("paper-coast", "langit-senja"),
            artistNamesDisplay = "Paper Coast (Australia) & Langit Senja",
            city = "Yogyakarta",
            venueName = "Arena Suara Yogyakarta",
            venueTypeLabel = "Akustik Hall • Arena Suara",
            venueFamily = VenueFamily.THEATER_AUDITORIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "12 Des 2026",
            timeAndTimezone = "19.30 WIB",
            promoter = "Padunada Simulasi Kurasi",
            officialChannel = "Padunada Simulasi",
            sourceUrl = SIMULATION_SOURCE,
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            isFeatured = true,
            isArchiveSimulation = false,
            isSimulationEvent = true,
            hasSpatial360Badge = true,
            statusNote = "Denah Ruang 360° Aktif • Kapasitas Terbatas",
            officialGuidance = "Gunakan simulasi Lihat dari Kursi untuk mengecek sudut pandang tribun sebelum konfirmasi pesanan.",
            lastUpdated = "29 Nov 2026 • 10:15 WIB",
            categories = listOf(
                TicketCategory(
                    id = "sdj-reguler",
                    name = "Reguler Berdiri",
                    price = 150_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area lantai depan panggung akustik. Berdiri bebas tanpa nomor kursi.",
                    subZones = listOf("Lantai Tengah", "Lantai Sayap"),
                    remainingQuota = 84,
                    zoneNormX = 0.22f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.56f,
                    zoneNormH = 0.24f,
                    elevationMeters = 0.4f,
                    angleFromStageDeg = 0f,
                    distanceMeters = 12f
                ),
                TicketCategory(
                    id = "sdj-vip-tribun",
                    name = "VIP Tribun",
                    price = 250_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Tribun bertingkat dengan kursi bernomor dan simulasi POV Lihat dari Kursi.",
                    subZones = listOf("Blok A", "Blok B", "Blok C"),
                    remainingQuota = 39,
                    isWheelchairAccessible = true,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.56f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.30f,
                    elevationMeters = 3.2f,
                    angleFromStageDeg = 0f,
                    distanceMeters = 25f,
                    seats = buildSeatGrid(
                        categoryId = "sdj-vip-tribun",
                        tier = "VIP Tribun",
                        block = "Blok Tengah",
                        rows = listOf("A", "B", "C"),
                        seatsPerRow = 16,
                        soldIds = setOf("A-05", "A-06", "A-11", "B-03", "B-04", "B-12", "B-13", "C-08", "C-09"),
                        restrictedRows = emptySet(),
                        wheelchairIds = setOf("A-01", "A-02", "A-15", "A-16"),
                        baseElevation = 2.6f,
                        baseAngleDeg = 0f,
                        baseDistanceMeters = 22f
                    )
                ),
                TicketCategory(
                    id = "sdj-balkon-samping",
                    name = "Balkon Samping (Terbatas)",
                    price = 185_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Kursi ditentukan sistem di balkon sayap kiri. Sudut miring dengan tiang audio.",
                    remainingQuota = 18,
                    isRestrictedView = true,
                    // Balkon sayap kiri berhenti sebelum tribun VIP (x 0.14, y 0.56) agar zona tidak bertumpuk.
                    zoneNormX = 0.03f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.11f,
                    zoneNormH = 0.36f,
                    elevationMeters = 5.0f,
                    angleFromStageDeg = -48f,
                    distanceMeters = 24f
                )
            )
        ),

        // 2. Skenario Arsip & Simulasi Lapangan: Sheila on 7 — Makassar
        Concert(
            id = "so7-makassar",
            title = "Sheila on 7 - Tunggu Aku di Makassar",
            eventType = "Arsip & Simulasi Lapangan",
            artistIds = listOf("sheila-on-7"),
            artistNamesDisplay = "Sheila on 7",
            city = "Makassar",
            venueName = "Sport Centre Plasa Telkom",
            venueTypeLabel = "Lapangan Terbuka",
            venueFamily = VenueFamily.OPEN_FIELD,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "10 Agu 2024",
            timeAndTimezone = "20.00 WITA (open gate 15.00)",
            promoter = "Promotor (denah dimuat detikSulsel)",
            officialChannel = "Arsip denah promotor • detikSulsel",
            sourceUrl = "https://www.detik.com/sulsel/berita/d-7483157/denah-konser-sheila-on-7-makassar-2024-cek-di-sini",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.ARCHIVE_SIMULATION,
            hasFloorPlan = true,
            isFeatured = false,
            isArchiveSimulation = true,
            hasSpatial360Badge = true,
            statusNote = "Arsip 10 Agustus 2024. Prototipe menyederhanakan denah promotor menjadi dua kategori.",
            officialGuidance = "Mode arsip simulasi: pilih Festival A (subzona A1/A3) atau Festival B untuk menguji perhitungan dua tiket.",
            lastUpdated = "29 Nov 2026 • 09:00 WIB",
            categories = listOf(
                TicketCategory(
                    id = "so7-fest-a",
                    name = "Festival A",
                    price = 525_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Zona berdiri tepat di depan panggung utama dengan pintu masuk subzona A1 dan A3.",
                    subZones = listOf("A1", "A3"),
                    remainingQuota = 120,
                    zoneNormX = 0.18f,
                    zoneNormY = 0.25f,
                    zoneNormW = 0.64f,
                    zoneNormH = 0.26f,
                    elevationMeters = 0.0f,
                    angleFromStageDeg = 0f,
                    distanceMeters = 14f
                ),
                TicketCategory(
                    id = "so7-fest-b",
                    name = "Festival B",
                    price = 325_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Zona berdiri di belakang Festival A. Contoh: 2 tiket = Rp650.000.",
                    remainingQuota = 240,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.56f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.30f,
                    elevationMeters = 0.0f,
                    angleFromStageDeg = 0f,
                    distanceMeters = 42f
                )
            )
        ),

        // 3. BOYNEXTDOOR — KNOCK ON Vol. 2
        Concert(
            id = "boynextdoor-knock-on",
            title = "BOYNEXTDOOR - KNOCK ON Vol. 2",
            eventType = "Konser",
            artistIds = listOf("boynextdoor"),
            artistNamesDisplay = "BOYNEXTDOOR",
            city = "Tangerang",
            venueName = "ICE BSD Hall 5–6",
            venueTypeLabel = "Hall Pameran / Konvensi",
            venueFamily = VenueFamily.HALL_CONVENTION,
            stageConfig = StageConfig.CATWALK_B_STAGE,
            dateLabel = "5 Des 2026",
            timeAndTimezone = "19.00 WIB",
            promoter = "PK Entertainment & CT Corp",
            officialChannel = "Situs konser / tiket.com",
            sourceUrl = "https://bndinjakarta.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Promotor PK Entertainment dan CT Corp.",
            lastUpdated = "29 Nov 2026 • 11:30 WIB",
            categories = listOf(
                TicketCategory(
                    id = "bnd-vip-pit",
                    name = "VIP Soundcheck Pit",
                    price = 2_950_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area berdiri di sisi catwalk dan B-stage.",
                    subZones = listOf("Pit Kiri", "Pit Kanan"),
                    remainingQuota = 42,
                    zoneNormX = 0.24f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.52f,
                    zoneNormH = 0.24f,
                    elevationMeters = 0.0f,
                    distanceMeters = 10f
                ),
                TicketCategory(
                    id = "bnd-cat1",
                    name = "CAT 1 Seated",
                    price = 2_250_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Kursi berjenjang menghadap catwalk utama.",
                    remainingQuota = 32,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.55f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.28f,
                    elevationMeters = 2.4f,
                    distanceMeters = 28f,
                    seats = buildSeatGrid(
                        categoryId = "bnd-cat1",
                        tier = "CAT 1",
                        block = "Hall 6 Tengah",
                        rows = listOf("D", "E", "F"),
                        seatsPerRow = 12,
                        soldIds = setOf("D-04", "D-05", "E-07", "F-02"),
                        wheelchairIds = setOf("D-01", "D-12")
                    )
                ),
                TicketCategory(
                    id = "bnd-cat2",
                    name = "CAT 2 (Pandangan Terbatas)",
                    price = 1_550_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Sektor samping mendekati sudut panggung utama.",
                    remainingQuota = 26,
                    isRestrictedView = true,
                    // Sektor samping berhenti di atas CAT 1 (y 0.55) agar zona tidak bertumpuk.
                    zoneNormX = 0.04f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.16f,
                    zoneNormH = 0.26f,
                    elevationMeters = 1.8f,
                    angleFromStageDeg = -52f,
                    distanceMeters = 22f
                )
            )
        ),

        // 4. D'MASIV — Asia Home Run
        Concert(
            id = "dmasiv-asia-home-run",
            title = "D'MASIV - Asia Home Run",
            eventType = "Konser",
            artistIds = listOf("dmasiv"),
            artistNamesDisplay = "D'MASIV",
            city = "Jakarta",
            venueName = "Tennis Indoor Senayan",
            venueTypeLabel = "Arena Indoor / GOR",
            venueFamily = VenueFamily.INDOOR_ARENA,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "5 Des 2026",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = NOT_LISTED,
            officialChannel = "Situs tur / LOKET",
            sourceUrl = "https://dmasivtour.com/ticket-information/indonesia",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = "29 Nov 2026 • 10:45 WIB",
            categories = listOf(
                TicketCategory(
                    id = "dm-festival",
                    name = "Festival Floor",
                    price = 450_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Lantai datar tengah arena di depan panggung utama.",
                    remainingQuota = 110,
                    zoneNormX = 0.25f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.50f,
                    zoneNormH = 0.28f,
                    elevationMeters = 0.0f,
                    distanceMeters = 15f
                ),
                TicketCategory(
                    id = "dm-tribun",
                    name = "Tribun Tengah",
                    price = 650_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Kursi tribun permanen menghadap langsung panggung.",
                    remainingQuota = 22,
                    isWheelchairAccessible = true,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.62f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.26f,
                    elevationMeters = 4.2f,
                    distanceMeters = 30f,
                    seats = buildSeatGrid(
                        categoryId = "dm-tribun",
                        tier = "Tribun Tengah",
                        block = "Sektor B",
                        rows = listOf("A", "B"),
                        seatsPerRow = 12,
                        soldIds = setOf("A-03", "B-08"),
                        wheelchairIds = setOf("A-01", "A-12")
                    )
                )
            )
        ),

        // 5. 5 Seconds of Summer — Everyone's a Star!
        Concert(
            id = "5sos-everyones-a-star",
            title = "5 Seconds of Summer - Everyone's a Star!",
            eventType = "Konser",
            artistIds = listOf("5sos"),
            artistNamesDisplay = "5 Seconds of Summer",
            city = "Jakarta",
            venueName = "Indonesia Arena",
            venueTypeLabel = "Arena Indoor / GOR",
            venueFamily = VenueFamily.INDOOR_ARENA,
            stageConfig = StageConfig.CATWALK_B_STAGE,
            dateLabel = "6 Des 2026",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = NOT_LISTED,
            officialChannel = "Situs konser",
            sourceUrl = "https://5sosjakarta.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = "29 Nov 2026 • 11:00 WIB",
            categories = listOf(
                TicketCategory(
                    id = "5sos-pit",
                    name = "Starlight Pit",
                    price = 2_400_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Berdiri mengelilingi B-stage dan catwalk.",
                    remainingQuota = 65,
                    zoneNormX = 0.26f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.48f,
                    zoneNormH = 0.26f,
                    distanceMeters = 12f
                ),
                TicketCategory(
                    id = "5sos-upper",
                    name = "Tribun Atas Kategori 3",
                    price = 1_150_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Kursi ditentukan sistem di tingkat atas arena.",
                    remainingQuota = 88,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.62f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.25f,
                    elevationMeters = 8.5f,
                    distanceMeters = 46f
                )
            )
        ),

        // 6. Jaga Irama (Venue pindah dari Ex Arena MTQ + Audit History)
        Concert(
            id = "jaga-irama-jambi",
            title = "Jaga Irama",
            eventType = "Konser",
            artistIds = emptyList(),
            artistNamesDisplay = "Penampil sesuai pengumuman penyelenggara",
            city = "Jambi",
            venueName = "Lapangan Bandara Lama",
            venueTypeLabel = "Lapangan Terbuka",
            venueFamily = VenueFamily.OPEN_FIELD,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "12 Des 2026",
            // Jam sesuai halaman tiket resmi jambieventtix.com/event/jaga-irama-jambi-2026.
            timeAndTimezone = "16.38 WIB",
            promoter = "Jayantara Ganesha Group",
            officialChannel = "Jambi Event Tix",
            sourceUrl = "https://www.jambieventtix.com/news/demi-keamanan-dan-kenyamanan-penonton-jaga-irama-2026-resmi-pindah-ke-lapangan-bandara-lama-jambi",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Venue pindah dari Ex Arena MTQ ke Lapangan Bandara Lama.",
            officialGuidance = "Untuk tiket yang dibeli sebelum pemindahan lokasi, ikuti arahan resmi penyelenggara.",
            lastUpdated = "28 Nov 2026 • 16:40 WIB",
            categories = listOf(
                TicketCategory(
                    id = "ji-reguler",
                    name = "Reguler Terbuka",
                    price = 125_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area plaza terbuka menghadap panggung utama.",
                    remainingQuota = 210,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.36f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.44f,
                    distanceMeters = 24f
                ),
                TicketCategory(
                    id = "ji-vip",
                    name = "VIP Depan Panggung",
                    price = 225_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Akses barisan depan dekat jalur FOH.",
                    remainingQuota = 45,
                    zoneNormX = 0.24f,
                    zoneNormY = 0.20f,
                    zoneNormW = 0.52f,
                    zoneNormH = 0.14f,
                    distanceMeters = 9f
                )
            ),
            auditHistory = listOf(
                ConcertAuditEntry(
                    id = "aud-ji-1",
                    fieldChanged = "Lokasi Venue",
                    oldValue = "Ex Arena MTQ, Jambi",
                    newValue = "Lapangan Bandara Lama, Jambi",
                    sourceUrl = "https://www.jambieventtix.com/news/demi-keamanan-dan-kenyamanan-penonton-jaga-irama-2026-resmi-pindah-ke-lapangan-bandara-lama-jambi",
                    adminName = "Dina Kusuma (Admin)",
                    timestamp = "28 Nov 2026 • 16:40 WIB"
                ),
                ConcertAuditEntry(
                    id = "aud-ji-2",
                    fieldChanged = "Status Denah",
                    oldValue = "Denah lama ditinjau (venue berubah)",
                    newValue = "Tersedia (denah simulasi dicocokkan ke Lapangan Bandara Lama)",
                    sourceUrl = "https://jambieventtix.com/events",
                    adminName = "Dina Kusuma (Admin)",
                    timestamp = "28 Nov 2026 • 16:45 WIB"
                )
            )
        ),

        // 7. BTS — ARIRANG (Habis)
        Concert(
            id = "bts-arirang-gbk",
            title = "BTS - ARIRANG",
            eventType = "Konser",
            artistIds = listOf("bts"),
            artistNamesDisplay = "BTS",
            city = "Jakarta",
            venueName = "Stadion Utama GBK",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.CATWALK_B_STAGE,
            dateLabel = "26, 27, 29 Des 2026",
            timeAndTimezone = "${timeNotAnnounced("WIB")} (3 pertunjukan)",
            promoter = "iMe",
            officialChannel = "Situs konser / tiket.com",
            sourceUrl = "https://btstourariranginjkt.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.SOLD_OUT,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Habis. 29 Des adalah pertunjukan tambahan.",
            officialGuidance = "Tiket reguler tercatat habis untuk 26, 27, dan 29 Des 2026 (per 29 Nov 2026).",
            lastUpdated = "29 Nov 2026 • 12:00 WIB",
            categories = listOf(
                TicketCategory(
                    id = "bts-soundcheck",
                    name = "VIP Soundcheck Standing",
                    price = 4_200_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Zona lapangan tengah di sisi extended stage.",
                    remainingQuota = 0,
                    isSoldOut = true,
                    zoneNormX = 0.25f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.50f,
                    zoneNormH = 0.24f
                ),
                TicketCategory(
                    id = "bts-cat1",
                    name = "CAT 1 Tribun Bawah",
                    price = 3_400_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Tribun bawah Stadion Utama GBK.",
                    remainingQuota = 0,
                    isSoldOut = true,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.56f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.28f
                ),
                TicketCategory(
                    id = "bts-restricted",
                    name = "CAT 5 Samping (Pandangan Terbatas)",
                    price = 1_650_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Sektor samping panggung dengan kemungkinan terhalang menara speaker.",
                    remainingQuota = 0,
                    isSoldOut = true,
                    isRestrictedView = true,
                    // Berhenti sebelum CAT 1 (x 0.14) agar zona tidak bertumpuk.
                    zoneNormX = 0.03f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.10f,
                    zoneNormH = 0.36f
                )
            )
        ),

        // 8. BIGBANG — XX: COSMOS (Stadion Panggung Tengah 360°)
        Concert(
            id = "bigbang-xx-cosmos",
            title = "BIGBANG - XX: COSMOS",
            eventType = "Konser",
            artistIds = listOf("bigbang"),
            artistNamesDisplay = "BIGBANG",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Atap Tertutup",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.STAGE_360,
            dateLabel = "16–17 Jan 2027",
            timeAndTimezone = "19.00 WIB",
            promoter = "AEG Presents Asia, PK Entertainment & Sound Rhythm",
            officialChannel = "Situs konser / LOKET",
            sourceUrl = "https://bigbanginjakarta.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            hasSpatial360Badge = true,
            statusNote = "17 Januari merupakan hari tambahan. Kursi tambahan dijual terbatas.",
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "bb-cosmos-ring",
                    name = "COSMOS Ring 360°",
                    price = 3_600_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Zona festival melingkari panggung tengah 360°.",
                    subZones = listOf("Utara", "Timur", "Selatan", "Barat"),
                    remainingQuota = 90,
                    zoneNormX = 0.28f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.44f,
                    zoneNormH = 0.44f,
                    elevationMeters = 0.0f,
                    angleFromStageDeg = 0f,
                    distanceMeters = 14f
                ),
                TicketCategory(
                    id = "bb-tribun-selatan",
                    name = "Tribun Selatan (VIP Seated)",
                    price = 2_850_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Tribun menghadap selatan ke panggung tengah 360°.",
                    remainingQuota = 22,
                    isWheelchairAccessible = true,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.76f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.16f,
                    elevationMeters = 5.4f,
                    angleFromStageDeg = 180f,
                    distanceMeters = 36f,
                    seats = buildSeatGrid(
                        categoryId = "bb-tribun-selatan",
                        tier = "Tribun Selatan",
                        block = "Sektor S2",
                        rows = listOf("A", "B"),
                        seatsPerRow = 12,
                        soldIds = setOf("A-06", "A-07"),
                        wheelchairIds = setOf("A-01", "A-12"),
                        baseElevation = 5.4f,
                        baseAngleDeg = 180f,
                        baseDistanceMeters = 36f
                    )
                ),
                TicketCategory(
                    id = "bb-tribun-timur",
                    name = "Tribun Timur (Assigned)",
                    price = 2_100_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Kursi ditentukan sistem di tribun timur mengarah ke panggung tengah.",
                    remainingQuota = 54,
                    zoneNormX = 0.78f,
                    zoneNormY = 0.24f,
                    zoneNormW = 0.16f,
                    zoneNormH = 0.52f,
                    elevationMeters = 6.2f,
                    angleFromStageDeg = 90f,
                    distanceMeters = 38f
                )
            )
        ),

        // 9. ENHYPEN — Blood Saga
        Concert(
            id = "enhypen-blood-saga",
            title = "ENHYPEN - Blood Saga",
            eventType = "Konser",
            artistIds = listOf("enhypen"),
            artistNamesDisplay = "ENHYPEN",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "23 Jan 2027",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = "PK Entertainment",
            officialChannel = "Situs konser / LOKET",
            sourceUrl = "https://enhypeninjakarta.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Sebagian kategori habis.",
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "enh-pink",
                    name = "FLOOR A Standing",
                    price = 3_200_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area lapangan dekat panggung utama.",
                    remainingQuota = 70,
                    zoneNormX = 0.22f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.56f,
                    zoneNormH = 0.26f,
                    distanceMeters = 14f
                ),
                TicketCategory(
                    id = "enh-cat2",
                    name = "Tribun Bawah Barat",
                    price = 2_200_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Kursi ditentukan sistem di tribun barat.",
                    remainingQuota = 44,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.60f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.26f,
                    elevationMeters = 4.6f,
                    distanceMeters = 38f
                )
            )
        ),

        // 10. IU — 2027 World Tour ("Detail tiket menyusul / Denah belum tersedia")
        Concert(
            id = "iu-world-tour-2027",
            title = "IU - 2027 World Tour",
            eventType = "Konser",
            artistIds = listOf("iu"),
            artistNamesDisplay = "IU",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "8–9 Mei 2027",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = "iMe",
            officialChannel = "Pengumuman iMe",
            sourceUrl = "https://ime.co/blog/tour/2027-iu-world-tour-concert-in-jakarta/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = false,
            statusNote = "Detail tiket menyusul.",
            officialGuidance = "Jadwal tercatat dari pengumuman iMe. Kategori tiket dan denah ditampilkan setelah diumumkan.",
            lastUpdated = RECHECKED,
            categories = emptyList()
        ),

        // 11. Prambanan Jazz Festival (Festival Multipanggung)
        Concert(
            id = "prambanan-jazz-2027",
            title = "Prambanan Jazz Festival",
            eventType = "Festival musik",
            artistIds = emptyList(),
            artistNamesDisplay = "Lineup sesuai pengumuman festival",
            city = "Sleman",
            venueName = "Kompleks Candi Prambanan",
            venueTypeLabel = "Festival Multipanggung",
            venueFamily = VenueFamily.MULTI_STAGE,
            stageConfig = StageConfig.MULTI_STAGE,
            dateLabel = "2–4 Jul 2027",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = "Rajawali Indonesia",
            officialChannel = "Traveloka",
            sourceUrl = "https://www.traveloka.com/id-id/promotion/prambanan-jazz-2027",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "pjf-festival",
                    name = "Festival Pass (3 Hari)",
                    price = 750_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Akses seluruh panggung festival di kawasan Candi Prambanan.",
                    subZones = listOf("Panggung A", "Panggung B"),
                    remainingQuota = 150,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.32f,
                    distanceMeters = 26f
                ),
                TicketCategory(
                    id = "pjf-super-vip",
                    name = "Super VIP Lounge",
                    price = 1_850_000L,
                    unitType = TicketUnitType.TABLE_OR_SESSION,
                    description = "Meja lounge dengan pandangan langsung ke Panggung A.",
                    remainingQuota = 12,
                    isWheelchairAccessible = true,
                    zoneNormX = 0.22f,
                    zoneNormY = 0.66f,
                    zoneNormW = 0.56f,
                    zoneNormH = 0.22f,
                    elevationMeters = 1.6f,
                    distanceMeters = 34f,
                    tableUnits = listOf(
                        TableOrSessionUnit("PJF-T1", "Meja Candi #01", "4 Orang", "Termasuk akses jalur cepat & minuman selamat datang"),
                        TableOrSessionUnit("PJF-T2", "Meja Candi #02", "4 Orang", "Termasuk akses jalur cepat & minuman selamat datang"),
                        TableOrSessionUnit("PJF-T3", "Meja Candi #03", "6 Orang", "Dekat akses kursi roda & area FOH", isSold = true)
                    )
                )
            )
        ),

        // 12. Carl Cox, Nic Fanciulli & Prospa — Savaya Bali (Pesisir / Beach Club + Daybed/Sofa)
        Concert(
            id = "savaya-nye-bali",
            title = "Carl Cox, Nic Fanciulli & Prospa",
            eventType = "Pertunjukan DJ",
            artistIds = emptyList(),
            artistNamesDisplay = "Carl Cox, Nic Fanciulli & Prospa",
            city = "Uluwatu, Bali",
            venueName = "Savaya",
            venueTypeLabel = "Pesisir / Resort / Beach Club",
            venueFamily = VenueFamily.COASTAL_BEACH_CLUB,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "31 Des 2026",
            timeAndTimezone = "21.00 WITA",
            promoter = NOT_LISTED,
            officialChannel = "Megatix",
            sourceUrl = "https://megatix.co.id/events/nye-carl-cox-nic-fanciulli-prospa",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "sav-ga",
                    name = "General Admission Deck",
                    price = 1_200_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Akses dek terbuka menghadap booth DJ.",
                    remainingQuota = 90,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.28f,
                    distanceMeters = 18f
                ),
                TicketCategory(
                    id = "sav-daybed",
                    name = "Cliffside Daybed & Sofa",
                    price = 5_500_000L,
                    unitType = TicketUnitType.TABLE_OR_SESSION,
                    description = "Unit reservasi daybed atau sofa di tepi kolam dan dek VIP.",
                    remainingQuota = 8,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.64f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.24f,
                    elevationMeters = 1.5f,
                    distanceMeters = 24f,
                    tableUnits = listOf(
                        TableOrSessionUnit("SAV-D1", "Cliffside Daybed #01", "Maks 6 Tamu", "Minimum spend termasuk kredit minuman, check-in sebelum 20.00 WITA"),
                        TableOrSessionUnit("SAV-D2", "Poolside Sofa #04", "Maks 8 Tamu", "Dekat bar utama dan pandangan lurus ke booth DJ"),
                        TableOrSessionUnit("SAV-D3", "Sunset Cabana #02", "Maks 10 Tamu", "Area teduh privat dengan pelayan khusus", isSold = true)
                    )
                )
            )
        ),

        // 13. Ruang Berpesta — Sleman (Perunggu, Banda Neira, Dongker)
        Concert(
            id = "ruang-berpesta-sleman",
            title = "Ruang Berpesta - Perunggu, Banda Neira, Dongker, dan lainnya",
            eventType = "Festival musik",
            artistIds = listOf("perunggu", "banda-neira"),
            artistNamesDisplay = "Perunggu, Banda Neira, Dongker, dan lainnya",
            city = "Sleman",
            venueName = "Stadion Maguwoharjo",
            venueTypeLabel = "Stadion",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "26–27 Mar 2027",
            timeAndTimezone = "11.00–23.59 WIB",
            promoter = "Catalyst Promoter",
            officialChannel = "FindTix",
            sourceUrl = "https://findtix.id/ruangberpestayogyakarta",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "rb-fest",
                    name = "Festival Lapangan",
                    price = 195_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area rumput stadion di depan panggung utama.",
                    remainingQuota = 180,
                    zoneNormX = 0.22f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.56f,
                    zoneNormH = 0.34f,
                    distanceMeters = 20f
                ),
                TicketCategory(
                    id = "rb-tribun",
                    name = "Tribun Barat",
                    price = 285_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Tribun sisi barat Stadion Maguwoharjo.",
                    remainingQuota = 64,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.68f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.20f,
                    elevationMeters = 4.0f,
                    distanceMeters = 36f
                )
            )
        ),

        // 14. Maroon 5 — Jakarta (pindah dari JIS; id lama dipertahankan karena dipakai pesanan tersimpan)
        Concert(
            id = "maroon5-jis",
            title = "Maroon 5",
            eventType = "Konser",
            artistIds = listOf("maroon-5"),
            artistNamesDisplay = "Maroon 5",
            city = "Jakarta",
            venueName = "Indonesia Arena",
            venueTypeLabel = "Arena Indoor / GOR",
            venueFamily = VenueFamily.INDOOR_ARENA,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "5 Feb 2027",
            timeAndTimezone = "19.00 WIB",
            promoter = "TEM Presents",
            officialChannel = "Situs konser / tiket.com",
            sourceUrl = "https://maroon5jakarta2027.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Venue pindah dari Jakarta International Stadium ke Indonesia Arena.",
            officialGuidance = "Tanggal tidak berubah dan tiket yang sudah dibeli tetap berlaku. Nomor kursi baru tercantum di e-ticket.",
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "m5-fest",
                    name = "Festival Standing",
                    price = 2_750_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area berdiri utama di lantai arena.",
                    remainingQuota = 92,
                    zoneNormX = 0.22f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.56f,
                    zoneNormH = 0.28f
                ),
                TicketCategory(
                    id = "m5-cat1",
                    name = "CAT 1 Tribun",
                    price = 3_500_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Kursi pilihan sendiri di tribun bawah.",
                    remainingQuota = 18,
                    zoneNormX = 0.14f,
                    zoneNormY = 0.58f,
                    zoneNormW = 0.72f,
                    zoneNormH = 0.26f,
                    elevationMeters = 4.5f,
                    seats = buildSeatGrid(
                        categoryId = "m5-cat1",
                        tier = "CAT 1",
                        block = "Tribun Bawah",
                        rows = listOf("A", "B"),
                        seatsPerRow = 10,
                        soldIds = setOf("A-04", "B-05")
                    )
                )
            ),
            auditHistory = listOf(
                ConcertAuditEntry(
                    id = "aud-m5-1",
                    fieldChanged = "Lokasi Venue",
                    oldValue = "Jakarta International Stadium, Jakarta",
                    newValue = "Indonesia Arena, Jakarta",
                    sourceUrl = "https://maroon5jakarta2027.com/",
                    adminName = "Dina Kusuma (Admin)",
                    timestamp = RECHECKED
                )
            )
        ),

        // 15. Westlife — 25: The Anniversary World Tour
        Concert(
            id = "westlife-25-gbk",
            title = "Westlife - 25: The Anniversary World Tour",
            eventType = "Konser",
            artistIds = listOf("westlife"),
            artistNamesDisplay = "Westlife",
            city = "Jakarta",
            venueName = "Stadion Utama GBK",
            venueTypeLabel = "Stadion",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "23 Jan 2027",
            timeAndTimezone = timeNotAnnounced("WIB"),
            promoter = "Folagopro & Sound Rhythm",
            officialChannel = "Situs konser / LOKET",
            sourceUrl = "https://westlifestadiumshowjkt.com/",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            statusNote = "Sebagian besar kategori habis. Tiket tambahan dijual sejak 4 Desember 2026.",
            lastUpdated = RECHECKED,
            categories = listOf(
                TicketCategory(
                    id = "wl-vvip",
                    name = "VVIP Seated",
                    price = 3_200_000L,
                    unitType = TicketUnitType.SELF_SELECTED_SEAT,
                    description = "Kursi terdepan di area lapangan.",
                    remainingQuota = 16,
                    zoneNormX = 0.25f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.50f,
                    zoneNormH = 0.24f,
                    seats = buildSeatGrid(
                        categoryId = "wl-vvip",
                        tier = "VVIP",
                        block = "Lantai Tengah",
                        rows = listOf("A", "B"),
                        seatsPerRow = 10,
                        soldIds = setOf("A-01", "A-02", "A-03", "B-06")
                    )
                ),
                TicketCategory(
                    id = "wl-silver",
                    name = "Silver Tribun",
                    price = 1_450_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Tribun atas dengan sudut pandang menyeluruh.",
                    remainingQuota = 40,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.58f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.26f,
                    elevationMeters = 7.2f
                )
            )
        ),

        // 16. Sudden Gig — Bengkel Space (Kelab / ruang musik intim)
        Concert(
            id = "sudden-gig-bengkel",
            title = "Sudden Gig - Efek Rumah Kaca, The Adams, Seringai",
            eventType = "Gig",
            artistIds = emptyList(),
            artistNamesDisplay = "Efek Rumah Kaca, The Adams, Seringai",
            city = "Jakarta",
            venueName = "Bengkel Space",
            venueTypeLabel = "Kelab / Ruang Musik Intim",
            venueFamily = VenueFamily.CLUB_INTIMATE,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "1 Des 2026",
            timeAndTimezone = "18.10 WIB",
            promoter = NOT_LISTED,
            officialChannel = "Bochi Ticket",
            sourceUrl = "https://ticket.bochihub.com/events/sudden-gig-mw4orooz",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = "29 Nov 2026 • 09:30 WIB",
            categories = listOf(
                TicketCategory(
                    id = "sg-floor",
                    name = "Lantai Utama (Standing)",
                    price = 285_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Lantai penonton di depan panggung intim Bengkel Space.",
                    remainingQuota = 75,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.34f
                ),
                TicketCategory(
                    id = "sg-sofa",
                    name = "Sofa Mezzanine",
                    price = 1_900_000L,
                    unitType = TicketUnitType.TABLE_OR_SESSION,
                    description = "Sofa mezzanine lantai 2 menghadap panggung.",
                    remainingQuota = 4,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.66f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.22f,
                    elevationMeters = 3.8f,
                    tableUnits = listOf(
                        TableOrSessionUnit("SG-M1", "Sofa Mezzanine M1", "4 Orang", "Posisi tengah atas, pemandangan bebas penghalang"),
                        TableOrSessionUnit("SG-M2", "Sofa Mezzanine M2", "4 Orang", "Sisi kanan atas dekat tangga akses")
                    )
                )
            )
        ),

        // 17. Deliwafa Festival Vol. 6 — Surabaya (Ballroom / Jatim Expo)
        Concert(
            id = "deliwafa-surabaya",
            title = "Deliwafa Festival Vol. 6",
            eventType = "Festival musik",
            artistIds = emptyList(),
            artistNamesDisplay = "Lineup sesuai pengumuman penyelenggara",
            city = "Surabaya",
            venueName = "Jatim Expo",
            venueTypeLabel = "Hall Pameran / Konvensi",
            venueFamily = VenueFamily.HALL_CONVENTION,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "26 Des 2026",
            timeAndTimezone = "14.00–23.00 WIB",
            promoter = NOT_LISTED,
            officialChannel = "TiketEvent",
            sourceUrl = "https://tiketevent.com/event/deliwafa-festival-vol-6/2",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            hasFloorPlan = true,
            isTicketDataSimulated = true,
            lastUpdated = "29 Nov 2026 • 10:20 WIB",
            categories = listOf(
                TicketCategory(
                    id = "dlw-fest",
                    name = "Festival Hall",
                    price = 165_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Zona berdiri ruang datar Jatim Expo.",
                    remainingQuota = 190,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.48f
                )
            )
        ),

        // 18. ADMIN DRAFT (simulasi): amfiteater lereng untuk menguji alur Draf
        Concert(
            id = "admin-draft-sim-lereng",
            title = "Gema Lereng (Simulasi)",
            eventType = "Festival Amfiteater Simulasi",
            artistIds = listOf("langit-senja"),
            artistNamesDisplay = "Langit Senja",
            city = "Yogyakarta",
            venueName = "Amfiteater Teras Kabut (Simulasi)",
            venueTypeLabel = "Amfiteater / Lereng",
            venueFamily = VenueFamily.AMPHITHEATER_SLOPE,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "19 Jun 2027",
            timeAndTimezone = "15.30 WIB",
            promoter = "Padunada Simulasi Kurasi",
            officialChannel = "Padunada Simulasi",
            sourceUrl = SIMULATION_SOURCE,
            editorialStatus = EditorialStatus.DRAFT,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = true,
            isSimulationEvent = true,
            statusNote = "Draf simulasi untuk alur validasi admin: menunggu verifikasi kategori tribun lereng.",
            lastUpdated = "29 Nov 2026 • 14:15 WIB",
            categories = listOf(
                TicketCategory(
                    id = "jgb-tribun",
                    name = "Tribun Lereng Terbuka",
                    price = 600_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Teras bertingkat mengikuti kontur lereng.",
                    remainingQuota = 100,
                    zoneNormX = 0.16f,
                    zoneNormY = 0.34f,
                    zoneNormW = 0.68f,
                    zoneNormH = 0.44f,
                    elevationMeters = 4.0f
                )
            )
        ),

        // 19. ADMIN NEEDS CLARIFICATION: Veteran Festival 8.0 (Perlu Klarifikasi)
        Concert(
            id = "admin-clarif-veteran-fest",
            title = "Veteran Festival 8.0",
            eventType = "Festival musik",
            artistIds = emptyList(),
            artistNamesDisplay = "Lineup sesuai pengumuman penyelenggara",
            city = "Yogyakarta",
            venueName = "Stadion Kridosono",
            venueTypeLabel = "Stadion",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "18 Des 2026",
            timeAndTimezone = "14.00–22.00 WIB",
            promoter = NOT_LISTED,
            officialChannel = "LotGig",
            sourceUrl = "https://www.lotgig.com/e/veteran-festival-80",
            editorialStatus = EditorialStatus.NEEDS_CLARIFICATION,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = false,
            statusNote = "LotGig sekarang mencantumkan Stadion Kridosono sebagai venue. Acaranya sudah lewat, jadi tentukan apakah jadwal ini masih perlu diterbitkan.",
            lastUpdated = RECHECKED,
            categories = emptyList()
        ),

        // 20. ADMIN IN VALIDATION (simulasi): ballroom meja bundar untuk menguji alur Dalam Validasi
        Concert(
            id = "admin-val-sim-ballroom",
            title = "Malam Senandika (Simulasi)",
            eventType = "Showcase Ballroom Simulasi",
            artistIds = listOf("paper-coast"),
            artistNamesDisplay = "Paper Coast",
            city = "Yogyakarta",
            venueName = "Ballroom Senandika (Simulasi)",
            venueTypeLabel = "Ballroom / Aula Hotel",
            venueFamily = VenueFamily.BALLROOM_HOTEL,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "14 Feb 2027",
            timeAndTimezone = "19.30 WIB",
            promoter = "Padunada Simulasi Kurasi",
            officialChannel = "Padunada Simulasi",
            sourceUrl = SIMULATION_SOURCE,
            editorialStatus = EditorialStatus.IN_VALIDATION,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            isSimulationEvent = true,
            statusNote = "Simulasi: sedang validasi pembagian meja bundar dan kursi baris VIP.",
            lastUpdated = "29 Nov 2026 • 15:00 WIB",
            categories = listOf(
                TicketCategory(
                    id = "bhb-table",
                    name = "Meja Bundar Gala",
                    price = 1_600_000L,
                    unitType = TicketUnitType.TABLE_OR_SESSION,
                    description = "Meja bundar berkapasitas 4 orang menghadap panggung ballroom.",
                    remainingQuota = 10,
                    zoneNormX = 0.18f,
                    zoneNormY = 0.32f,
                    zoneNormW = 0.64f,
                    zoneNormH = 0.42f,
                    tableUnits = listOf(
                        TableOrSessionUnit("BHB-1", "Meja Bundar #01", "4 Orang", "Baris depan tengah"),
                        TableOrSessionUnit("BHB-2", "Meja Bundar #02", "4 Orang", "Baris kedua tengah")
                    )
                )
            )
        ),

        // ---- Lampiran md: jadwal November–Desember 2026 (snapshot 29 Nov 2026) ----
        officialListing(
            id = "joyland-sessions-2026", title = "Joyland Sessions - Caribou", eventType = "Festival musik",
            artistNames = "Caribou", city = "Jakarta", venueName = "GBK City Park",
            venueFamily = VenueFamily.MULTI_STAGE, dateLabel = "29 Nov 2026", timeZone = "WIB",
            officialChannel = "Joyland", sourceUrl = "https://joylandfest.com/festival/joyland-sessions-2026/",
            statusNote = "Hari kedua."
        ),
        officialListing(
            id = "kings-of-convenience-jkt", title = "Kings of Convenience", eventType = "Konser",
            artistNames = "Kings of Convenience", city = "Jakarta", venueName = "JIExpo Convention Centre & Theatre",
            venueFamily = VenueFamily.THEATER_AUDITORIUM, dateLabel = "29 Nov 2026", timeZone = "WIB",
            officialChannel = "Situs konser", sourceUrl = "https://kocjakarta.com/"
        ),
        officialListing(
            id = "syahrini-aku-kembali", title = "Syahrini - Aku Kembali", eventType = "Konser",
            artistNames = "Syahrini", city = "Jakarta", venueName = "Tennis Indoor Senayan",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "1 Des 2026", timeZone = "WIB", time = "20.00 WIB (open gate 15.00)",
            officialChannel = "GUEHADIR", sourceUrl = "https://guehadir.id/event/syahrini-aku-kembali",
            statusNote = "BRI mencantumkan tanggal 1 Desember."
        ),
        officialListing(
            id = "simak-siar-37", title = "Simak Siar Vol. 37", eventType = "Gig",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Yogyakarta", venueName = "JNM Bloc",
            venueFamily = VenueFamily.PLAZA_PUBLIC, dateLabel = "3 Des 2026", timeZone = "WIB", time = "18.00–23.00 WIB",
            officialChannel = "Artatix", sourceUrl = "https://artatix.co.id/event/simak_siar_vol_37"
        ),
        officialListing(
            id = "mikado-festival", title = "Mikado Festival", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Pontianak",
            venueName = "Halaman Grand Mahkota Hotel", venueFamily = VenueFamily.PLAZA_PUBLIC,
            dateLabel = "4 Des 2026", timeZone = "WIB", time = "15.00–23.00 WIB",
            officialChannel = "Artatix", sourceUrl = "https://artatix.co.id/event/mikado_festival"
        ),
        officialListing(
            id = "solo-city-jazz-2026", title = "Solo City Jazz", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Surakarta", venueName = "Lokananta",
            venueFamily = VenueFamily.PLAZA_PUBLIC, dateLabel = "4–5 Des 2026", timeZone = "WIB", time = "15.00–23.00 WIB",
            officialChannel = "Artatix", sourceUrl = "https://artatix.co.id/event/solo_city_jazz_2026"
        ),
        officialListing(
            id = "dinamit-fest-2026", title = "Dinamit Fest", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Yogyakarta",
            venueName = "Stadion Kridosono", venueFamily = VenueFamily.STADIUM,
            dateLabel = "5 Des 2026", timeZone = "WIB", time = "15.00–23.00 WIB",
            officialChannel = "Artatix", sourceUrl = "https://artatix.co.id/event/dinamit_fest_2026"
        ),
        officialListing(
            id = "swaralaya-fest-2026", title = "Swaralaya Fest", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Semarang", venueName = "PRPP",
            venueFamily = VenueFamily.PLAZA_PUBLIC, dateLabel = "5 Des 2026", timeZone = "WIB",
            officialChannel = "Situs festival", sourceUrl = "https://swaralayafest.com/"
        ),
        officialListing(
            id = "micon-festival-2026", title = "MicOn Festival", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Cirebon", venueName = "Grage City Hub",
            venueFamily = VenueFamily.MALL_ATRIUM, dateLabel = "5 Des 2026", timeZone = "WIB", time = "15.30–23.00 WIB",
            officialChannel = "Ditix", sourceUrl = "https://ditix.id/events/micon-festival-cirebon-2026"
        ),
        officialListing(
            id = "maxim-music-festival-2026", title = "Maxim Music Festival", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Dobo, Kepulauan Aru",
            venueName = "Gedung Aula Cendrawasih", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "5 Des 2026", timeZone = "WIT", time = "19.00 WIT",
            officialChannel = "KiosTix", sourceUrl = "https://kiostix.com/e/maxim-music-festival-2026"
        ),
        officialListing(
            id = "soundrenaline-medan-2026", title = "Soundrenaline LIVE Medan", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman penyelenggara", city = "Medan",
            venueName = "Lapangan Parkir Lotte Grosir", venueFamily = VenueFamily.PLAZA_PUBLIC,
            dateLabel = "6 Des 2026", timeZone = "WIB", time = "16.00–23.59 WIB", officialChannel = "GOERS",
            sourceUrl = "https://www.goersapp.com/events/soundrenaline-live-medan-2026--sondrenalinelivemedan"
        ),
        officialListing(
            id = "boyz-ii-men-dewa19", title = "Boyz II Men + Dewa 19 feat. Ari Lasso & Virzha",
            eventType = "Konser", artistNames = "Boyz II Men, Dewa 19 feat. Ari Lasso & Virzha", city = "Jakarta",
            venueName = "Indonesia Arena", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "9 Des 2026", timeZone = "WIB", officialChannel = "Situs konser / LOKET",
            sourceUrl = "https://boyziimenjakarta.com/", promoter = "Rajawali Indonesia"
        ),
        officialListing(
            id = "dwp-2026", title = "Djakarta Warehouse Project", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman festival", city = "Jakarta", venueName = "JIExpo Kemayoran",
            venueFamily = VenueFamily.MULTI_STAGE, dateLabel = "11–13 Des 2026", timeZone = "WIB",
            officialChannel = "DWP", sourceUrl = "https://dwpfest.com/", promoter = "Ismaya Live"
        ),
        officialListing(
            id = "dimash-dimensions-ina", title = "Dimash Qudaibergen - DIMENSIONS", eventType = "Konser",
            artistNames = "Dimash Qudaibergen", city = "Kabupaten Bogor", venueName = "SICC Sentul",
            venueFamily = VenueFamily.HALL_CONVENTION, dateLabel = "12 Des 2026", timeZone = "WIB",
            officialChannel = "Situs konser / LOKET", sourceUrl = "https://dqdimensionsworldtourina.com/"
        ),
        officialListing(
            id = "malcolm-todd-jkt", title = "Malcolm Todd - Do That Again Tour", eventType = "Konser",
            artistNames = "Malcolm Todd", city = "Jakarta", venueName = "GBK Basket Hall",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "12 Des 2026", timeZone = "WIB", time = "20.30–22.00 WIB",
            officialChannel = "TipTip", sourceUrl = "https://tiptip.id/event/82b3097d-f05e-48da-a81c-17833d50405e",
            availability = TicketAvailabilityStatus.LIMITED,
            statusNote = "Sebagian kategori habis. Tiga kategori yang ditampilkan berstatus habis."
        ),
        officialListing(
            id = "jkt48-ayo-senyumlah", title = "JKT48 - Ayo Senyumlah, konser ulang tahun ke-15",
            eventType = "Konser", artistNames = "JKT48", city = "Surabaya", venueName = "Graha UNESA",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "19 Des 2026", timeZone = "WIB", time = "18.30 WIB",
            officialChannel = "JKT48 / LOKET",
            sourceUrl = "https://jkt48.com/news/pengumuman-mengenai-ayo-senyumlah-jkt48-15th-anniversary-concert?lang=id",
            availability = TicketAvailabilityStatus.SOLD_OUT
        ),
        officialListing(
            id = "big-bang-festival-2026", title = "Big Bang Festival", eventType = "Festival musik",
            artistNames = "Lineup sesuai pengumuman festival", city = "Jakarta", venueName = "JIExpo Kemayoran",
            venueFamily = VenueFamily.MULTI_STAGE, dateLabel = "25 Des 2026–5 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs festival", sourceUrl = "https://bigbangfest.id/bbf-2026.html",
            statusNote = "Pilih tiket konser untuk akses pertunjukan.",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "sorak-sorai-fest-3", title = "Sorak Sorai Fest Vol. 3", eventType = "Festival musik",
            artistNames = "NDX A.K.A., for Revenge, Guyon Waton, dan lainnya", city = "Jakarta",
            venueName = "Taman Mini Indonesia Indah", venueFamily = VenueFamily.OPEN_FIELD,
            dateLabel = "31 Des 2026–2 Jan 2027", timeZone = "WIB",
            officialChannel = "Tiket TMII",
            sourceUrl = "https://tiket.tamanmini.com/id/",
            lastUpdated = RECHECKED
        ),

        // ---- Lampiran md: jadwal konser 2027 (snapshot 29 Nov 2026) ----
        officialListing(
            id = "nflying-surabaya-2027", title = "N.Flying - Into REM", eventType = "Konser",
            artistNames = "N.Flying", city = "Surabaya", venueName = "Jawa Pos Arena",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "8 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs konser / LOKET", sourceUrl = "https://nflyingsurabaya2027.com/",
            promoter = "Karalas Live",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "ruang-bermusik-2027", title = "Ruang Bermusik", eventType = "Festival musik",
            artistNames = "Sal Priadi, Denny Caknan, for Revenge, dan lainnya", city = "Tasikmalaya",
            venueName = "Lanud Wiriadinata", venueFamily = VenueFamily.OPEN_FIELD,
            dateLabel = "9 Jan 2027", timeZone = "WIB", time = "14.00–22.00 WIB",
            officialChannel = "Snaptix", sourceUrl = "https://snaptix.id/events/ruang-bermusik-2027",
            promoter = "Ruang Bermusik",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "nflying-jakarta-2027", title = "N.Flying - Into REM", eventType = "Konser",
            artistNames = "N.Flying", city = "Jakarta", venueName = "GBK Basket Hall",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "10 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs konser / LOKET", sourceUrl = "https://nflyingjakarta2027.com/",
            promoter = "Karalas Live",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "sienna-spiro-jkt", title = "Sienna Spiro - My House Tour", eventType = "Konser",
            artistNames = "Sienna Spiro", city = "Jakarta", venueName = "Bengkel Space",
            venueFamily = VenueFamily.CLUB_INTIMATE, dateLabel = "12 Jan 2027", timeZone = "WIB",
            officialChannel = "Ismaya Live", sourceUrl = "https://ismayalive.com/siennaspirojkt",
            promoter = "Ismaya Live",
            availability = TicketAvailabilityStatus.SOLD_OUT,
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "sound-groove-festival-5", title = "Sound Groove Festival Vol. 5", eventType = "Festival musik",
            artistNames = ".Feast, The Panturas, Idgitaf, dan lainnya", city = "Tangerang",
            venueName = "Uptown Park Summarecon Mall Serpong", venueFamily = VenueFamily.PLAZA_PUBLIC,
            dateLabel = "16 Jan 2027", timeZone = "WIB", time = "13.00–23.00 WIB",
            officialChannel = "GOERS",
            sourceUrl = "https://www.goersapp.com/events/sound-groove-festival-vol-5--soundgroovefestivalvol5",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "buzz-youth-fest-5", title = "Buzz Youth Fest #5", eventType = "Festival musik",
            artistNames = "Sheila on 7, Kahitna, MALIQ & D'Essentials, dan lainnya", city = "Palembang",
            venueName = "Stadion Gelora Sriwijaya", venueFamily = VenueFamily.STADIUM,
            dateLabel = "16 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs festival",
            sourceUrl = "https://buzzyouthfest.com/",
            promoter = "Hectic Creative",
            artistIds = listOf("sheila-on-7"),
            availability = TicketAvailabilityStatus.LIMITED,
            statusNote = "Situs resmi menampilkan tiket bundling.",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "lalala-fest-2027", title = "LaLaLa Festival - Olivia Dean, Jungle, dan lainnya",
            eventType = "Festival musik", artistNames = "Olivia Dean, Jungle, St. Vincent, dan lainnya", city = "Tangerang",
            venueName = "ICE BSD", venueFamily = VenueFamily.HALL_CONVENTION,
            dateLabel = "17 Jan 2027", timeZone = "WIB", officialChannel = "Situs festival",
            sourceUrl = "https://lalalafest.com/jakarta", promoter = "PK Entertainment",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "akmu-akdongdeul-jkt", title = "AKMU - AKDONGDEUL", eventType = "Konser",
            artistNames = "AKMU", city = "Jakarta",
            venueName = "The Kasablanka Hall", venueFamily = VenueFamily.HALL_CONVENTION,
            dateLabel = "23 Jan 2027", timeZone = "WIB", time = "19.00–21.00 WIB",
            officialChannel = "LOKET",
            sourceUrl = "https://www.loket.com/event/akmu-asia-tour-2027-akdongdeul-in-jakarta_wJDg",
            promoter = "Dream Factory Entertainment",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "mandopop-gala-2027", title = "A Gala Mandopop Evening", eventType = "Konser",
            artistNames = "Hai Lai A Mu, Nicholas Teo, Desy Huang", city = "PIK 2",
            venueName = "NICE", venueFamily = VenueFamily.HALL_CONVENTION,
            dateLabel = "24 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs konser / ADDTix",
            sourceUrl = "https://mandopopgala.com/",
            promoter = "Color Asia Live",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "twilite-beatles-queen-2027", title = "Twilite Orchestra - The Beatles & Queen", eventType = "Konser",
            artistNames = "Twilite Orchestra, Marcello Tahitoe, Sandhy Sondoro", city = "Jakarta",
            venueName = "Tennis Indoor Senayan", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "24 Jan 2027", timeZone = "WIB", time = "19.30 WIB (open gate 16.00)",
            officialChannel = "TipTip",
            sourceUrl = "https://www.idntimes.com/hype/entertainment/ludes-12-menit-twilite-orchestra-the-beatles-queen-jakarta-tambah-jadwal-00-tdr9z-nc31m1",
            statusNote = "Jadwal tambahan.",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "campur-campur-fest", title = "Campur-Campur Fest", eventType = "Festival musik",
            artistNames = "Afgan, BCL, Kangen Band", city = "Makassar", venueName = "Phinisi Point",
            venueFamily = VenueFamily.MALL_ATRIUM, dateLabel = "24 Jan 2027", timeZone = "WITA", time = "13.00–23.00 WITA",
            officialChannel = "Artatix", sourceUrl = "https://artatix.co.id/event/campur-campur_fest",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "nancy-ajram-jkt-2027", title = "Nancy Ajram", eventType = "Konser",
            artistNames = "Nancy Ajram", city = "Jakarta", venueName = "Istora Senayan",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "30 Jan 2027", timeZone = "WIB", time = "15.00–22.00 WIB",
            officialChannel = "Traveloka",
            sourceUrl = "https://www.traveloka.com/id-id/activities/indonesia/product/nancy-ajram-live-in-jakarta-2027-tickets-8745573405209",
            promoter = "Rajawali Indonesia",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "exo-kase-silent-city-jkt", title = "EXO-KASE - SILENT CITY", eventType = "Fancon",
            artistNames = "EXO-KASE", city = "Jakarta",
            venueName = "Beach City International Stadium", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "30 Jan 2027", timeZone = "WIB", time = "19.00 WIB",
            officialChannel = "Situs konser",
            sourceUrl = "https://kaisehunjakarta2027.com/",
            promoter = "CK Star Entertainment",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "kadin-fest-bekasi-2027", title = "KADIN Fest Bekasi", eventType = "Festival musik",
            artistNames = "Slank, Kotak, Tipe-X, dan lainnya", city = "Bekasi",
            venueName = "Transera Waterpark", venueFamily = VenueFamily.OPEN_FIELD,
            dateLabel = "30–31 Jan 2027", timeZone = "WIB",
            officialChannel = "Situs festival / GOERS",
            sourceUrl = "https://kadinfest.id/",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "txt-steal-the-wind-jkt", title = "TOMORROW X TOGETHER - STEAL THE WIND", eventType = "Konser",
            artistNames = "TOMORROW X TOGETHER", city = "Jakarta",
            venueName = "Beach City International Stadium", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "20 Mar 2027", timeZone = "WIB", time = "19.00 WIB",
            officialChannel = "iMe Indonesia",
            sourceUrl = "https://rri.co.id/hiburan/2940305/siap-siap-war-tiket-txt-akan-gelar-konser-di-jakarta-tahun-2027",
            promoter = "iMe Indonesia",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "larc-en-ciel-beyond-jkt", title = "L'Arc-en-Ciel - BEYOND", eventType = "Konser",
            artistNames = "L'Arc-en-Ciel", city = "Jakarta",
            venueName = "Stadion Madya GBK", venueFamily = VenueFamily.STADIUM,
            dateLabel = "27 Mar 2027", timeZone = "WIB",
            officialChannel = "Situs konser",
            sourceUrl = "https://larc-en-ciel-jakarta.com/",
            promoter = "TEM Presents & Live Nation",
            statusNote = "Bagian dari tur ulang tahun ke-35.",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "toto-50th-jkt", title = "TOTO - 50th Anniversary Tour", eventType = "Konser",
            artistNames = "TOTO", city = "Jakarta",
            venueName = "Beach City International Stadium", venueFamily = VenueFamily.INDOOR_ARENA,
            dateLabel = "2 Apr 2027", timeZone = "WIB",
            officialChannel = "Situs konser",
            sourceUrl = "https://totojkt.com/",
            promoter = "Color Asia Live",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "the-script-jkt-2027", title = "The Script - Man in the Arena", eventType = "Konser",
            artistNames = "The Script, The Calling", city = "Jakarta", venueName = "Indonesia Arena",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "3 Apr 2027", timeZone = "WIB",
            officialChannel = "Situs konser / TipTip", sourceUrl = "https://thescriptjkt.com/",
            promoter = "Color Asia Live",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "m2m-two-tour-jkt", title = "M2M - TWO. Tour", eventType = "Konser",
            artistNames = "M2M", city = "Jakarta", venueName = "Tennis Indoor Senayan",
            venueFamily = VenueFamily.INDOOR_ARENA, dateLabel = "10 Apr 2027", timeZone = "WIB",
            officialChannel = "Situs konser / LOKET", sourceUrl = "https://m2minjakarta.com/",
            promoter = "Akselerasi Entertainment",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "nct-wish-face-our-wish", title = "NCT WISH - Face Our WISH", eventType = "Konser",
            artistNames = "NCT WISH", city = "Tangerang", venueName = "ICE BSD Hall 5",
            venueFamily = VenueFamily.HALL_CONVENTION, dateLabel = "10 Apr 2027", timeZone = "WIB",
            officialChannel = "Weverse", sourceUrl = "https://weverse.io/nctwish/notice/39830?hl=ko",
            availability = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            statusNote = "Detail tiket menyusul.",
            lastUpdated = RECHECKED
        ),
        officialListing(
            id = "java-jazz-2027", title = "Java Jazz Festival", eventType = "Festival musik",
            artistNames = "Tori Kelly, Vincen García, pami, dan lainnya", city = "PIK 2", venueName = "NICE",
            venueFamily = VenueFamily.MULTI_STAGE, dateLabel = "28–30 Mei 2027", timeZone = "WIB",
            officialChannel = "Situs festival",
            sourceUrl = "https://www.javajazzfestival.com/",
            promoter = "Java Festival Production",
            statusNote = "Tori Kelly tampil 29 Mei.",
            lastUpdated = RECHECKED
        )
    )

    /**
     * Fakta jadwal versi data sebelumnya. Konser yang sudah dipesan di perangkat memakai salinan tersimpan; selama
     * faktanya masih sama dengan ini (tidak diedit admin), salinan itu ikut menerima jadwal terbaru.
     */
    val previousSchedules: Map<String, ScheduleFacts> = mapOf(
        "maroon5-jis" to ScheduleFacts(
            venueName = "Jakarta International Stadium", venueTypeLabel = "Stadion", venueFamily = VenueFamily.STADIUM,
            promoter = NOT_LISTED, officialChannel = "Situs konser / tiket.com",
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL
        ),
        "westlife-25-gbk" to ScheduleFacts(
            venueName = "Stadion Utama GBK", venueTypeLabel = "Stadion", venueFamily = VenueFamily.STADIUM,
            promoter = NOT_LISTED, officialChannel = "Situs konser",
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            statusNote = "Tiket tambahan dijadwalkan 4 Desember 2026 pukul 14.00 WIB."
        ),
        "bigbang-xx-cosmos" to ScheduleFacts(
            venueName = "Jakarta International Stadium", venueTypeLabel = "Stadion Atap Tertutup", venueFamily = VenueFamily.STADIUM,
            promoter = NOT_LISTED, officialChannel = "Situs konser",
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL,
            statusNote = "17 Januari merupakan hari tambahan."
        ),
        "enhypen-blood-saga" to ScheduleFacts(
            venueName = "Jakarta International Stadium", venueTypeLabel = "Stadion Utama", venueFamily = VenueFamily.STADIUM,
            promoter = "PK Entertainment", officialChannel = "Situs konser / LOKET",
            availabilityStatus = TicketAvailabilityStatus.CHECK_OFFICIAL
        )
    )

    // Pre-seeded order PN-260002 (Sore di Jogja, B-12 & B-13, Rp500.000)
    val initialOrders: List<TicketOrder> = listOf(
        TicketOrder(
            orderCode = "PN-260002",
            concertId = "sore-di-jogja",
            concertTitle = "Sore di Jogja",
            artistDisplay = "Paper Coast (Australia) & Langit Senja",
            dateLabel = "12 Des 2026 • 19.30 WIB",
            venueName = "Arena Suara Yogyakarta",
            city = "Yogyakarta",
            categoryName = "VIP Tribun",
            unitType = TicketUnitType.SELF_SELECTED_SEAT,
            selectedSeatLabels = listOf("B-12", "B-13"),
            quantity = 2,
            unitPrice = 250_000L,
            totalPrice = 500_000L,
            createdAt = "29 Nov 2026 • 09:42 WIB",
            isArchiveSimulation = false,
            concertEditorialStatus = EditorialStatus.PUBLISHED,
            statusNote = "Simulasi pesanan aktif • Denah Ruang 360° Aktif",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            paymentStatus = PaymentStatus.PAID,
            payerName = "Raka Pratama",
            paidAmount = 500_000L,
            paymentReference = "TRF-1129-0942",
            paymentSubmittedAt = "29 Nov 2026 • 09:51 WIB",
            paymentValidatedBy = "Dina Kusuma (Admin)",
            paymentValidatedAt = "29 Nov 2026 • 10:02 WIB"
        ),
        // Antrean validasi pembayaran admin: pesanan pembeli lain (data simulasi).
        TicketOrder(
            orderCode = "PN-260001",
            concertId = "sore-di-jogja",
            concertTitle = "Sore di Jogja",
            artistDisplay = "Paper Coast (Australia) & Langit Senja",
            dateLabel = "12 Des 2026 • 19.30 WIB",
            venueName = "Arena Suara Yogyakarta",
            city = "Yogyakarta",
            categoryName = "Reguler Berdiri",
            unitType = TicketUnitType.STANDING_OR_FREE,
            selectedSeatLabels = listOf("Reguler Berdiri • Subzona Lantai Tengah (2 tiket)"),
            quantity = 2,
            unitPrice = 150_000L,
            totalPrice = 300_000L,
            createdAt = "29 Nov 2026 • 10:31 WIB",
            statusNote = "Pesanan Simulasi • Teater / auditorium",
            buyerName = "Sekar Ayu Lestari",
            paymentMethod = PaymentMethod.BANK_TRANSFER,
            paymentStatus = PaymentStatus.AWAITING_VALIDATION,
            payerName = "Sekar Ayu Lestari",
            paidAmount = 300_000L,
            paymentReference = "TRF-1129-3317",
            paymentSubmittedAt = "29 Nov 2026 • 10:44 WIB"
        ),
        TicketOrder(
            orderCode = "PN-260000",
            concertId = "sore-di-jogja",
            concertTitle = "Sore di Jogja",
            artistDisplay = "Paper Coast (Australia) & Langit Senja",
            dateLabel = "12 Des 2026 • 19.30 WIB",
            venueName = "Arena Suara Yogyakarta",
            city = "Yogyakarta",
            categoryName = "Balkon Samping (Terbatas)",
            unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
            selectedSeatLabels = listOf("Baris S-21"),
            quantity = 1,
            unitPrice = 185_000L,
            totalPrice = 185_000L,
            createdAt = "29 Nov 2026 • 10:12 WIB",
            statusNote = "Pesanan Simulasi • Teater / auditorium",
            buyerName = "Bima Saputra",
            paymentMethod = PaymentMethod.E_WALLET,
            paymentStatus = PaymentStatus.AWAITING_VALIDATION,
            payerName = "Bima Saputra",
            // Nominal sengaja tidak cocok untuk contoh penolakan.
            paidAmount = 158_000L,
            paymentReference = "QRIS-5512-0934",
            paymentSubmittedAt = "29 Nov 2026 • 10:20 WIB"
        ),
        TicketOrder(
            orderCode = "PN-259999",
            concertId = "sore-di-jogja",
            concertTitle = "Sore di Jogja",
            artistDisplay = "Paper Coast (Australia) & Langit Senja",
            dateLabel = "12 Des 2026 • 19.30 WIB",
            venueName = "Arena Suara Yogyakarta",
            city = "Yogyakarta",
            categoryName = "Reguler Berdiri",
            unitType = TicketUnitType.STANDING_OR_FREE,
            selectedSeatLabels = listOf("Reguler Berdiri • Subzona Lantai Sayap (1 tiket)"),
            quantity = 1,
            unitPrice = 150_000L,
            totalPrice = 150_000L,
            createdAt = "29 Nov 2026 • 08:55 WIB",
            statusNote = "Pesanan Simulasi • Teater / auditorium",
            buyerName = "Nadia Putri",
            paymentMethod = PaymentMethod.VIRTUAL_ACCOUNT,
            paymentStatus = PaymentStatus.AWAITING_PAYMENT
        )
    )

    // Pre-seeded report LP-002 linked to PN-260002
    val initialReports: List<BuyerReport> = listOf(
        BuyerReport(
            reportId = "LP-002",
            orderCode = "PN-260002",
            concertTitle = "Sore di Jogja",
            buyerName = "Raka Pratama",
            category = "Posisi Kursi & Akses",
            subject = "Konfirmasi jarak pandang kursi B-12 dan B-13",
            description = "Halo Admin Padunada, saya memesan kursi B-12 dan B-13 di VIP Tribun untuk Sore di Jogja. Mohon pastikan apakah ada menara audio di depan baris B dan bagaimana akses masuknya.",
            status = ReportStatus.WAITING,
            createdAt = "29 Nov 2026 • 10:05 WIB",
            adminReply = null,
            updatedAt = "29 Nov 2026 • 10:05 WIB"
        )
    )
}
