package com.padunada.app.data.seed

import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.ConcertAuditEntry
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.SeatItem
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TableOrSessionUnit
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketOrder
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily

object PadunadaSeedData {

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
            bio = "Kuartet indie folk asal Australia dengan aransemen akustik ruang yang hangat. Memimpin malam utama Sore di Jogja.",
            followersLabel = "428 rb pengikut",
            isFollowed = true
        ),
        Band(
            id = "langit-senja",
            name = "Langit Senja",
            origin = "Yogyakarta, Indonesia",
            isIndonesian = true,
            genre = "Folk Alternatif",
            bio = "Kolektif musik asal Yogyakarta yang memadukan vokal harmoni dan instrumen senar dengan lirik puitis.",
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
            bio = "Grup pionir K-Pop yang hadir dengan produksi panggung tengah 360° XX: COSMOS di Jakarta International Stadium.",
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
            sourceUrl = "https://padunada.id/kurasi/sore-di-jogja",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            isFeatured = true,
            isArchiveSimulation = false,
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
                    remainingQuota = 36,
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
                    zoneNormX = 0.04f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.14f,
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
            title = "Sheila on 7 — Tunggu Aku di Makassar",
            eventType = "Arsip & Simulasi Lapangan",
            artistIds = listOf("sheila-on-7"),
            artistNamesDisplay = "Sheila on 7",
            city = "Makassar",
            venueName = "Sport Centre Plasa Telkom",
            venueTypeLabel = "Lapangan Terbuka",
            venueFamily = VenueFamily.OPEN_FIELD,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "10 Agu 2024",
            timeAndTimezone = "20.00 WITA",
            promoter = "Antara Suara & Goldlive",
            officialChannel = "Loket / Arsip Simulasi",
            sourceUrl = "https://padunada.id/arsip/sheila-on-7-makassar",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.ARCHIVE_SIMULATION,
            hasFloorPlan = true,
            isFeatured = false,
            isArchiveSimulation = true,
            hasSpatial360Badge = true,
            statusNote = "Simulasi zona lapangan terbuka berbasis arsip denah promotor.",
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
                    description = "Zona berdiri area belakang panggung lapangan terbuka. Contoh: 2 tiket = Rp650.000.",
                    subZones = listOf("B1", "B2"),
                    remainingQuota = 240,
                    isWheelchairAccessible = true,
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
            title = "BOYNEXTDOOR — KNOCK ON Vol. 2",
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
            officialChannel = "tiket.com",
            sourceUrl = "https://www.tiket.com/to-do/boynextdoor-knock-on-vol2",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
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
                    zoneNormX = 0.04f,
                    zoneNormY = 0.26f,
                    zoneNormW = 0.16f,
                    zoneNormH = 0.42f,
                    elevationMeters = 1.8f,
                    angleFromStageDeg = -52f,
                    distanceMeters = 22f
                )
            )
        ),

        // 4. D'MASIV — Asia Home Run
        Concert(
            id = "dmasiv-asia-home-run",
            title = "D'MASIV — Asia Home Run",
            eventType = "Konser",
            artistIds = listOf("dmasiv"),
            artistNamesDisplay = "D'MASIV",
            city = "Jakarta",
            venueName = "Tennis Indoor Senayan",
            venueTypeLabel = "Arena Indoor / GOR",
            venueFamily = VenueFamily.INDOOR_ARENA,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "5 Des 2026",
            timeAndTimezone = "19.30 WIB",
            promoter = "MASIVER Live",
            officialChannel = "LOKET",
            sourceUrl = "https://www.loket.com/event/dmasiv-asia-home-run",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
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
                    remainingQuota = 40,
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
            title = "5 Seconds of Summer — Everyone's a Star!",
            eventType = "Konser",
            artistIds = listOf("5sos"),
            artistNamesDisplay = "5 Seconds of Summer",
            city = "Jakarta",
            venueName = "Indonesia Arena",
            venueTypeLabel = "Arena Indoor / GOR",
            venueFamily = VenueFamily.INDOOR_ARENA,
            stageConfig = StageConfig.CATWALK_B_STAGE,
            dateLabel = "6 Des 2026",
            timeAndTimezone = "20.00 WIB",
            promoter = "Sound Rhythm",
            officialChannel = "Situs Konser",
            sourceUrl = "https://padunada.id/events/5sos-jakarta-2026",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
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
            eventType = "Konser Daerah",
            artistIds = listOf("dmasiv"),
            artistNamesDisplay = "Jaga Irama Collective & Bintang Tamu",
            city = "Jambi",
            venueName = "Lapangan Bandara Lama",
            venueTypeLabel = "Plaza / Ruang Publik",
            venueFamily = VenueFamily.PLAZA_PUBLIC,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "12 Des 2026",
            timeAndTimezone = "19.00 WIB",
            promoter = "Jambi Kreatif",
            officialChannel = "Jambi Event Tix",
            sourceUrl = "https://jambieventtix.id/jaga-irama-update",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            statusNote = "Venue pindah dari Ex Arena MTQ ke Lapangan Bandara Lama.",
            officialGuidance = "Penonton yang membeli tiket sebelum pemindahan lokasi tetap dapat masuk menggunakan e-tiket yang berlaku dengan denah lapangan baru.",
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
                    sourceUrl = "https://jambieventtix.id/pengumuman-venue-baru",
                    adminName = "Dina Kusuma (Admin)",
                    timestamp = "28 Nov 2026 • 16:40 WIB"
                ),
                ConcertAuditEntry(
                    id = "aud-ji-2",
                    fieldChanged = "Denah Acara",
                    oldValue = "Denah Ex Arena MTQ v1",
                    newValue = "Denah Lapangan Bandara Lama v2 (Terverifikasi)",
                    sourceUrl = "https://jambieventtix.id/jaga-irama-update",
                    adminName = "Dina Kusuma (Admin)",
                    timestamp = "28 Nov 2026 • 16:45 WIB"
                )
            )
        ),

        // 7. BTS — ARIRANG (Habis)
        Concert(
            id = "bts-arirang-gbk",
            title = "BTS — ARIRANG",
            eventType = "Konser Stadion",
            artistIds = listOf("bts"),
            artistNamesDisplay = "BTS",
            city = "Jakarta",
            venueName = "Stadion Utama GBK",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.CATWALK_B_STAGE,
            dateLabel = "26, 27, 29 Des 2026",
            timeAndTimezone = "19.00 WIB (3 Hari)",
            promoter = "iMe Indonesia",
            officialChannel = "tiket.com",
            sourceUrl = "https://www.tiket.com/to-do/bts-arirang-jakarta",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.SOLD_OUT,
            hasFloorPlan = true,
            statusNote = "Habis. Pertunjukan tambahan 29 Des; tiket reguler di tiket.com habis.",
            officialGuidance = "Seluruh kategori reguler pada 26, 27, dan 29 Des 2026 tercatat habis di tiket.com. Pantau kanal resmi promotor untuk pengumuman reselling.",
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
                    zoneNormX = 0.04f,
                    zoneNormY = 0.28f,
                    zoneNormW = 0.14f,
                    zoneNormH = 0.36f
                )
            )
        ),

        // 8. BIGBANG — XX: COSMOS (Stadion Panggung Tengah 360°)
        Concert(
            id = "bigbang-xx-cosmos",
            title = "BIGBANG — XX: COSMOS",
            eventType = "Konser Stadion 360°",
            artistIds = listOf("bigbang"),
            artistNamesDisplay = "BIGBANG",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Atap Tertutup",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.STAGE_360,
            dateLabel = "16–17 Jan 2027",
            timeAndTimezone = "19.00 WIB",
            promoter = "YG Live & Mitra Indonesia",
            officialChannel = "LOKET / Situs Konser",
            sourceUrl = "https://padunada.id/events/bigbang-cosmos-jis",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            hasSpatial360Badge = true,
            statusNote = "17 Januari merupakan hari tambahan dengan tata panggung tengah 360°.",
            lastUpdated = "29 Nov 2026 • 13:10 WIB",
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
                    remainingQuota = 36,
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
            title = "ENHYPEN — Blood Saga",
            eventType = "Konser",
            artistIds = listOf("enhypen"),
            artistNamesDisplay = "ENHYPEN",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "23 Jan 2027",
            timeAndTimezone = "18.30 WIB",
            promoter = "PK Entertainment",
            officialChannel = "LOKET",
            sourceUrl = "https://www.loket.com/event/enhypen-blood-saga-jis",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            lastUpdated = "29 Nov 2026 • 12:30 WIB",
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
            title = "IU — 2027 World Tour",
            eventType = "Konser Stadion",
            artistIds = listOf("iu"),
            artistNamesDisplay = "IU",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "8–9 Mei 2027",
            timeAndTimezone = "19.00 WIB",
            promoter = "iMe Indonesia",
            officialChannel = "Pengumuman iMe",
            sourceUrl = "https://imeindonesia.com/iu-2027-world-tour",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = false,
            statusNote = "Detail tiket menyusul / Denah belum tersedia.",
            officialGuidance = "Jadwal resmi sudah terkonfirmasi oleh promotor iMe. Kategori harga dan denah kursi akan diterbitkan setelah pengumuman penjualan.",
            lastUpdated = "29 Nov 2026 • 13:30 WIB",
            categories = emptyList()
        ),

        // 11. Prambanan Jazz Festival (Festival Multipanggung)
        Concert(
            id = "prambanan-jazz-2027",
            title = "Prambanan Jazz Festival",
            eventType = "Festival Multipanggung",
            artistIds = listOf("langit-senja", "banda-neira"),
            artistNamesDisplay = "Lineup Multipanggung & Jazz Internasional",
            city = "Sleman",
            venueName = "Kompleks Candi Prambanan",
            venueTypeLabel = "Kawasan Candi & Multipanggung",
            venueFamily = VenueFamily.MULTI_STAGE,
            stageConfig = StageConfig.MULTI_STAGE,
            dateLabel = "2–4 Jul 2027",
            timeAndTimezone = "15.00–23.00 WIB",
            promoter = "Rajawali Indonesia",
            officialChannel = "Traveloka Xperience",
            sourceUrl = "https://www.traveloka.com/prambanan-jazz-2027",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            statusNote = "Peta kawasan dengan Panggung Rorojonggrang, Panggung Brahma, dan jalur penghubung.",
            lastUpdated = "29 Nov 2026 • 11:45 WIB",
            categories = listOf(
                TicketCategory(
                    id = "pjf-festival",
                    name = "Festival Pass (3 Hari)",
                    price = 750_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Akses seluruh panggung festival di pelataran Candi Prambanan.",
                    subZones = listOf("Rorojonggrang Stage", "Brahma Stage"),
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
                    description = "Meja lounge teduh dengan pandangan langsung ke Panggung Rorojonggrang.",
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
            city = "Bali",
            venueName = "Savaya Uluwatu",
            venueTypeLabel = "Pesisir / Resort / Beach Club",
            venueFamily = VenueFamily.COASTAL_BEACH_CLUB,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "31 Des 2026",
            timeAndTimezone = "17.00 WITA",
            promoter = "Savaya Group",
            officialChannel = "Megatix Indonesia",
            sourceUrl = "https://megatix.co.id/events/savaya-nye-2026",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            lastUpdated = "29 Nov 2026 • 10:00 WIB",
            categories = listOf(
                TicketCategory(
                    id = "sav-ga",
                    name = "General Admission Deck",
                    price = 1_200_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Akses dek terbuka menghadap tebing Uluwatu dan booth DJ.",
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
            title = "Ruang Berpesta — Perunggu, Banda Neira, Dongker",
            eventType = "Festival Musik",
            artistIds = listOf("perunggu", "banda-neira"),
            artistNamesDisplay = "Perunggu, Banda Neira, Dongker",
            city = "Sleman",
            venueName = "Stadion Maguwoharjo",
            venueTypeLabel = "Stadion Terbuka",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "26–27 Mar 2027",
            timeAndTimezone = "16.00 WIB",
            promoter = "Ruang Berpesta Live",
            officialChannel = "FindTix",
            sourceUrl = "https://findtix.id/ruang-berpesta-sleman",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            lastUpdated = "29 Nov 2026 • 11:20 WIB",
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
                    description = "Tribun beratap Stadion Maguwoharjo.",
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

        // 14. Maroon 5 — Jakarta
        Concert(
            id = "maroon5-jis",
            title = "Maroon 5",
            eventType = "Konser Stadion",
            artistIds = listOf("maroon-5"),
            artistNamesDisplay = "Maroon 5",
            city = "Jakarta",
            venueName = "Jakarta International Stadium",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "5 Feb 2027",
            timeAndTimezone = "20.00 WIB",
            promoter = "PK Entertainment",
            officialChannel = "tiket.com",
            sourceUrl = "https://www.tiket.com/to-do/maroon5-jakarta-2027",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            lastUpdated = "29 Nov 2026 • 12:15 WIB",
            categories = listOf(
                TicketCategory(
                    id = "m5-fest",
                    name = "Festival Standing",
                    price = 2_750_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area berdiri utama di lapangan stadion.",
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
                    remainingQuota = 28,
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
            )
        ),

        // 15. Westlife — 25: The Anniversary World Tour
        Concert(
            id = "westlife-25-gbk",
            title = "Westlife — 25: The Anniversary World Tour",
            eventType = "Konser",
            artistIds = listOf("westlife"),
            artistNamesDisplay = "Westlife",
            city = "Jakarta",
            venueName = "Stadion Utama GBK",
            venueTypeLabel = "Stadion Utama",
            venueFamily = VenueFamily.STADIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "23 Jan 2027",
            timeAndTimezone = "19.30 WIB",
            promoter = "PK Entertainment",
            officialChannel = "Situs Konser",
            sourceUrl = "https://padunada.id/events/westlife-25-gbk",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.LIMITED,
            hasFloorPlan = true,
            statusNote = "Tiket tambahan dijadwalkan. 4 Desember 2026 pukul 14.00 WIB.",
            lastUpdated = "29 Nov 2026 • 12:40 WIB",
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
            title = "Sudden Gig — Efek Rumah Kaca, The Adams, Seringai",
            eventType = "Gig Intim",
            artistIds = listOf("perunggu"),
            artistNamesDisplay = "Efek Rumah Kaca, The Adams, Seringai",
            city = "Jakarta",
            venueName = "Bengkel Space SCBD",
            venueTypeLabel = "Kelab / Ruang Musik Intim",
            venueFamily = VenueFamily.CLUB_INTIMATE,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "1 Des 2026",
            timeAndTimezone = "20.00 WIB",
            promoter = "Bochi Live",
            officialChannel = "Bochi Ticket",
            sourceUrl = "https://bochiticket.id/sudden-gig",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            statusNote = "Halaman acara mengarahkan pembelian ke mitra.",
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
            eventType = "Festival Musik",
            artistIds = listOf("sheila-on-7"),
            artistNamesDisplay = "Lineup Pop & Dangdut Kontemporer",
            city = "Surabaya",
            venueName = "Jatim Expo",
            venueTypeLabel = "Hall Pameran / Konvensi",
            venueFamily = VenueFamily.HALL_CONVENTION,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "26 Des 2026",
            timeAndTimezone = "17.00 WIB",
            promoter = "Deliwafa Event",
            officialChannel = "TiketEvent",
            sourceUrl = "https://tiketevent.id/deliwafa-vol-6",
            editorialStatus = EditorialStatus.PUBLISHED,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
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

        // 18. ADMIN DRAFT: Jazz Gunung Bromo (Draf untuk workflow Admin)
        Concert(
            id = "admin-draft-jazz-bromo",
            title = "Jazz Gunung Bromo — Edisi Pembuka 2027",
            eventType = "Festival Amfiteater",
            artistIds = listOf("langit-senja"),
            artistNamesDisplay = "Langit Senja & Kolaborasi Etnik",
            city = "Probolinggo",
            venueName = "Amfiteater Jiwa Jawa Bromo",
            venueTypeLabel = "Amfiteater / Lereng",
            venueFamily = VenueFamily.AMPHITHEATER_SLOPE,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "19 Jun 2027",
            timeAndTimezone = "15.30 WIB",
            promoter = "Jazz Gunung Indonesia",
            officialChannel = "Situs Resmi Jazz Gunung",
            sourceUrl = "https://jazzgunung.com/pengumuman-2027",
            editorialStatus = EditorialStatus.DRAFT,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = true,
            statusNote = "Draf awal dari kalender promotor, menunggu verifikasi kategori tribun lereng.",
            lastUpdated = "29 Nov 2026 • 14:15 WIB",
            categories = listOf(
                TicketCategory(
                    id = "jgb-tribun",
                    name = "Tribun Lereng Terbuka",
                    price = 600_000L,
                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                    description = "Teras bertingkat mengikuti kontur lereng Bromo.",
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
            eventType = "Festival Musik",
            artistIds = listOf("perunggu"),
            artistNamesDisplay = "Perunggu & Penampil Kampus",
            city = "Yogyakarta",
            venueName = "Menunggu Konfirmasi Venue DIY",
            venueTypeLabel = "Atrium / Lapangan Kampus",
            venueFamily = VenueFamily.MALL_ATRIUM,
            stageConfig = StageConfig.END_STAGE,
            dateLabel = "18 Des 2026",
            timeAndTimezone = "18.00 WIB",
            promoter = "Veteran Fest Committee",
            officialChannel = "LotGig",
            sourceUrl = "https://lotgig.id/veteran-festival-8",
            editorialStatus = EditorialStatus.NEEDS_CLARIFICATION,
            availabilityStatus = TicketAvailabilityStatus.DETAILS_COMING_SOON,
            hasFloorPlan = false,
            statusNote = "Nama venue belum tercantum di panduan sumber LotGig (tercatat '—'). Perlu konfirmasi promotor sebelum terbit.",
            lastUpdated = "29 Nov 2026 • 14:30 WIB",
            categories = listOf(
                TicketCategory(
                    id = "vet-presale",
                    name = "Presale Festival",
                    price = 95_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Tiket masuk area acara.",
                    remainingQuota = 150,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.34f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.42f
                )
            )
        ),

        // 20. ADMIN IN VALIDATION: Ballroom Showcase (Hard Rock Hotel Bali - Ballroom)
        Concert(
            id = "admin-val-ballroom-bali",
            title = "Acoustic Intimate Ballroom Night",
            eventType = "Showcase Ballroom",
            artistIds = listOf("banda-neira"),
            artistNamesDisplay = "Banda Neira",
            city = "Bali",
            venueName = "Hard Rock Hotel Bali Ballroom",
            venueTypeLabel = "Ballroom / Aula Hotel",
            venueFamily = VenueFamily.BALLROOM_HOTEL,
            stageConfig = StageConfig.LOOSE_SEATING_TABLE,
            dateLabel = "14 Feb 2027",
            timeAndTimezone = "19.30 WITA",
            promoter = "Bali Sound Collective",
            officialChannel = "KiosTix",
            sourceUrl = "https://kiostix.com/bali-ballroom-acoustic",
            editorialStatus = EditorialStatus.IN_VALIDATION,
            availabilityStatus = TicketAvailabilityStatus.AVAILABLE,
            hasFloorPlan = true,
            statusNote = "Sedang validasi pembagian meja bundar dan kursi baris VIP.",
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
            statusNote = "Simulasi pesanan aktif • Denah Ruang 360° Aktif"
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
