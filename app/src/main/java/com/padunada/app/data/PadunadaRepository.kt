package com.padunada.app.data

import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.data.seed.ScheduleFacts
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
import com.padunada.app.model.AuthProvider
import com.padunada.app.model.AudienceNotification
import com.padunada.app.model.NotificationKind
import com.padunada.app.model.UserAccount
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

    private val _notifications = MutableStateFlow<List<AudienceNotification>>(emptyList())
    val notifications: StateFlow<List<AudienceNotification>> = _notifications.asStateFlow()

    // ---- Akun & sesi ----
    private val _accounts = MutableStateFlow<List<UserAccount>>(emptyList())
    val accounts: StateFlow<List<UserAccount>> = _accounts.asStateFlow()

    private val _currentAccount = MutableStateFlow<UserAccount?>(null)
    /** Akun yang sedang masuk; null = belum masuk (tampilkan halaman masuk). */
    val currentAccount: StateFlow<UserAccount?> = _currentAccount.asStateFlow()

    private val _otp = MutableStateFlow<OtpChallenge?>(null)
    /** Kode OTP yang sedang berlaku (SMS simulasi). Tidak disimpan ke disk. */
    val otp: StateFlow<OtpChallenge?> = _otp.asStateFlow()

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
            _concerts.value = (if (seedChanged) mergeConcertsWithSeed(snapshot.concerts) else snapshot.concerts)
                .map(::withSeatQuotaInSync)
            _bands.value = if (seedChanged) mergeBandsWithSeed(snapshot.bands) else snapshot.bands
            _orders.value = if (seedChanged) withRefreshedOrderLabels(snapshot.orders) else snapshot.orders
            _reports.value = snapshot.reports
            _notifications.value = snapshot.notifications
            // Kode pesanan adalah kunci utama tabel: nomor berikutnya tidak boleh mengulang kode yang sudah ada.
            val lastCode = snapshot.orders.mapNotNull { it.orderCode.removePrefix(ORDER_PREFIX).toIntOrNull() }.maxOrNull() ?: 0
            orderCounter = maxOf(snapshot.orderCounter, lastCode + 1)
            reportCounter = snapshot.reportCounter
            _accounts.value = withDemoAccounts(snapshot.accounts)
            _currentAccount.value = snapshot.sessionAccountId?.let { id -> _accounts.value.find { it.id == id } }
            _ready.value = true
            if (seedChanged) persist()
        } else {
            _accounts.value = withDemoAccounts(emptyList())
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
        return adminCreated + seed.map { s ->
            if (s.id in modifiedConcertIds) savedById[s.id]?.let { withSeedCorrections(it, s) } ?: s else s
        }
    }

    /**
     * Pesanan menyalin judul dan jam konser saat dibeli. Saat data contoh diperbarui, ganti teks jam lama
     * "Jam lihat sumber resmi" dengan jam terkini dan judul lama yang hanya beda tanda pisah ("—" menjadi
     * "-") dengan judul terkini (dipanggil setelah [_concerts] digabung dengan data contoh).
     */
    private fun withRefreshedOrderLabels(orders: List<TicketOrder>): List<TicketOrder> {
        val byId = _concerts.value.associateBy { it.id }
        return orders.map { o ->
            val concert = byId[o.concertId] ?: return@map o
            var updated = o
            if (o.dateLabel.contains(LEGACY_TIME_PLACEHOLDER)) {
                updated = updated.copy(dateLabel = "${concert.dateLabel} • ${concert.timeAndTimezone}")
            }
            if (o.concertTitle != concert.title && withShortDash(o.concertTitle) == concert.title) {
                updated = updated.copy(concertTitle = concert.title)
            }
            // Venue pindah menurut data contoh terbaru: tiket yang sudah dibeli ikut menampilkan venue baru.
            val previousVenue = PadunadaSeedData.previousSchedules[o.concertId]?.venueName
            if (o.venueName == previousVenue && concert.venueName != previousVenue) {
                updated = updated.copy(venueName = concert.venueName, city = concert.city, statusNote = concert.statusNote)
            }
            updated
        }
    }

    /**
     * Konser yang diubah tetap memakai salinan tersimpan, kecuali koreksi data contoh: teks jam lama
     * "Jam lihat sumber resmi" (bukan data asli), judul yang hanya beda tanda pisah ("—" menjadi "-"), dan
     * fakta jadwal yang belum diedit admin.
     */
    private fun withSeedCorrections(saved: Concert, seed: Concert): Concert {
        var updated = saved
        if (saved.timeAndTimezone.startsWith(LEGACY_TIME_PLACEHOLDER)) {
            updated = updated.copy(timeAndTimezone = seed.timeAndTimezone)
        }
        if (saved.title != seed.title && withShortDash(saved.title) == seed.title) {
            updated = updated.copy(title = seed.title)
        }
        return withLatestSchedule(updated, seed)
    }

    /**
     * Pakai jadwal terbaru per kolom: hanya kolom yang isinya masih sama dengan data versi sebelumnya, sehingga
     * editan admin tetap. Kuota, kursi, dan harga di salinan tersimpan tidak disentuh.
     */
    private fun withLatestSchedule(saved: Concert, seed: Concert): Concert {
        val old = PadunadaSeedData.previousSchedules[saved.id] ?: return saved
        val now = ScheduleFacts(saved)
        val new = ScheduleFacts(seed)
        fun <T> pick(field: (ScheduleFacts) -> T): T = if (field(now) == field(old)) field(new) else field(now)
        val updated = saved.copy(
            promoter = pick { it.promoter },
            officialChannel = pick { it.officialChannel },
            availabilityStatus = pick { it.availabilityStatus },
            statusNote = pick { it.statusNote },
            officialGuidance = pick { it.officialGuidance },
            lastUpdated = if (now == old) seed.lastUpdated else saved.lastUpdated
        )
        if (now.venueName != old.venueName || new.venueName == old.venueName) return updated
        val descriptions = seed.categories.associate { it.id to it.description }
        return updated.copy(
            venueName = seed.venueName,
            venueTypeLabel = seed.venueTypeLabel,
            venueFamily = seed.venueFamily,
            categories = saved.categories.map { c -> c.copy(description = descriptions[c.id] ?: c.description) },
            auditHistory = seed.auditHistory + saved.auditHistory
        )
    }

    private fun withShortDash(text: String) = text.replace(" — ", " - ")

    /**
     * Kursi pilih sendiri: sisa kuota = jumlah kursi bernomor yang belum terjual, supaya setiap kursi yang
     * tampil kosong benar-benar bisa dibeli (data simpanan lama bisa punya kuota yang tidak sama).
     */
    private fun withSeatQuotaInSync(concert: Concert): Concert {
        if (concert.categories.none { it.unitType == TicketUnitType.SELF_SELECTED_SEAT && it.seats.isNotEmpty() }) return concert
        return concert.copy(categories = concert.categories.map { cat ->
            if (cat.unitType != TicketUnitType.SELF_SELECTED_SEAT || cat.seats.isEmpty()) cat
            else {
                val free = cat.seats.count { !it.isSold }
                cat.copy(remainingQuota = free, isSoldOut = free == 0)
            }
        })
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
                modifiedConcertIds = modifiedConcertIds.toList(),
                accounts = _accounts.value,
                sessionAccountId = _currentAccount.value?.id,
                notifications = _notifications.value
            )
        )
    }

    // ============================== Akun & masuk ==============================

    private fun withDemoAccounts(saved: List<UserAccount>): List<UserAccount> {
        val ids = saved.map { it.id }.toSet()
        return PadunadaSeedData.builtInAccounts.filter { it.id !in ids } + saved
    }

    /** Pemilik laporan: akun pelapor, atau akun penonton demo untuk laporan contoh atas nama Raka. */
    fun ownerOf(report: BuyerReport): String? =
        report.buyerAccountId ?: if (report.buyerName == UserRole.AUDIENCE.displayName) PadunadaSeedData.DEMO_AUDIENCE_ID else null

    /** Pemilik pesanan: akun pemesan, atau akun penonton demo untuk pesanan contoh atas nama Raka. */
    fun ownerOf(order: TicketOrder): String? =
        order.buyerAccountId ?: if (order.buyerName == UserRole.AUDIENCE.displayName) PadunadaSeedData.DEMO_AUDIENCE_ID else null

    /** Pesanan/laporan boleh dilihat pemiliknya, atau akun Admin yang sedang memakai peran Admin. */
    fun canView(order: TicketOrder): Boolean = isActingAdmin() || ownerOf(order).let { it != null && it == _currentAccount.value?.id }

    fun canView(report: BuyerReport): Boolean = isActingAdmin() || ownerOf(report).let { it != null && it == _currentAccount.value?.id }

    private fun isActingAdmin() = _currentRole.value == UserRole.ADMIN && canUseAdmin()

    /**
     * Pesanan & laporan yang dibuat di perangkat ini sebelum ada fitur masuk tidak punya pemilik akun.
     * Diserahkan ke akun pertama yang masuk setelah pembaruan, supaya tiket lama tidak "hilang".
     */
    private fun claimLegacyItems(account: UserAccount) {
        val seedOrderCodes = PadunadaSeedData.initialOrders.map { it.orderCode }.toSet()
        val seedReportIds = PadunadaSeedData.initialReports.map { it.reportId }.toSet()
        val legacyOrders = _orders.value.any { it.buyerAccountId == null && it.orderCode !in seedOrderCodes }
        val legacyReports = _reports.value.any { it.buyerAccountId == null && it.reportId !in seedReportIds }
        if (legacyOrders) _orders.update { list ->
            list.map { if (it.buyerAccountId == null && it.orderCode !in seedOrderCodes) it.copy(buyerAccountId = account.id, buyerName = account.name) else it }
        }
        if (legacyReports) _reports.update { list ->
            list.map { if (it.buyerAccountId == null && it.reportId !in seedReportIds) it.copy(buyerAccountId = account.id, buyerName = account.name) else it }
        }
    }

    private fun signIn(account: UserAccount, isNew: Boolean): AuthResult {
        if (account.role != UserRole.ADMIN) claimLegacyItems(account)
        _currentAccount.value = account
        _currentRole.value = account.role
        _otp.value = null
        persist()
        return AuthResult.Success(account, isNew)
    }

    /** Validasi data daftar; null = valid. Tidak mengubah state. */
    fun validateRegistration(name: String, email: String, password: String): String? {
        val mail = AuthRules.normalizeEmail(email)
        return when {
            name.trim().length < 2 -> "Isi nama lengkap Anda."
            !AuthRules.isValidEmail(mail) -> "Format email belum benar."
            else -> AuthRules.passwordProblem(password)
                ?: if (_accounts.value.any { it.email == mail }) "Email ini sudah terdaftar. Silakan masuk." else null
        }
    }

    /** Buat akun email dari hash yang sudah dihitung (di thread latar), lalu masuk. Panggil di thread utama. */
    fun createEmailAccount(name: String, email: String, salt: String, hash: String): AuthResult {
        val mail = AuthRules.normalizeEmail(email)
        if (_accounts.value.any { it.email == mail }) return AuthResult.Failure("Email ini sudah terdaftar. Silakan masuk.")
        val account = UserAccount(
            id = AuthRules.newAccountId(AuthProvider.EMAIL),
            name = name.trim(),
            email = mail,
            passwordSalt = salt,
            passwordHash = hash,
            provider = AuthProvider.EMAIL,
            createdAtMillis = clock()
        )
        _accounts.update { it + account }
        return signIn(account, isNew = true)
    }

    fun registerWithEmail(name: String, email: String, password: String): AuthResult {
        validateRegistration(name, email, password)?.let { return AuthResult.Failure(it) }
        val salt = PasswordHasher.newSalt()
        return createEmailAccount(name, email, salt, PasswordHasher.hash(password, salt))
    }

    /**
     * Cek email + kata sandi TANPA mengubah state (aman di thread latar). Success berisi akun yang cocok;
     * panggil [completeSignIn] di thread utama untuk benar-benar masuk.
     */
    fun checkEmailCredentials(email: String, password: String): AuthResult {
        val mail = AuthRules.normalizeEmail(email)
        val account = _accounts.value.find { it.email == mail }
        val salt = account?.passwordSalt
        val hash = account?.passwordHash
        // Sandi salah dan email tak terdaftar memakai pesan yang sama. Pengecualian sengaja: akun Google/HP tanpa
        // sandi diberi petunjuk cara masuk (membuka bahwa email itu terdaftar; dipilih demi kemudahan pengguna).
        if (account == null || salt == null || hash == null || !PasswordHasher.verify(password, salt, hash)) {
            return AuthResult.Failure(
                if (account != null && hash == null) "Akun ini dibuat lewat ${account.provider.label}. Masuk dengan ${account.provider.label}."
                else "Email atau kata sandi salah."
            )
        }
        return AuthResult.Success(account, isNewAccount = false)
    }

    /** Masuk ke akun yang sudah diverifikasi [checkEmailCredentials]. Panggil di thread utama. */
    fun completeSignIn(account: UserAccount): AuthResult {
        val current = _accounts.value.find { it.id == account.id } ?: return AuthResult.Failure("Akun tidak ditemukan.")
        return signIn(current, isNew = false)
    }

    fun loginWithEmail(email: String, password: String): AuthResult =
        when (val r = checkEmailCredentials(email, password)) {
            is AuthResult.Success -> completeSignIn(r.account)
            is AuthResult.Failure -> r
        }

    /** Kirim (simulasi) kode OTP ke nomor HP. */
    fun requestPhoneOtp(phone: String): AuthResult? {
        val e164 = AuthRules.normalizePhone(phone) ?: return AuthResult.Failure("Nomor HP belum benar. Contoh: 0812 3456 7890.")
        val now = clock()
        val current = _otp.value
        if (current != null && current.phone == e164 && now < current.resendAvailableAtMillis) {
            val wait = (current.resendAvailableAtMillis - now + 999) / 1000
            return AuthResult.Failure("Tunggu $wait detik sebelum meminta kode baru.")
        }
        _otp.value = OtpChallenge(
            phone = e164,
            code = AuthRules.newOtp(),
            expiresAtMillis = now + AuthRules.OTP_VALID_MILLIS,
            resendAvailableAtMillis = now + AuthRules.OTP_RESEND_MILLIS,
            attemptsLeft = AuthRules.OTP_MAX_ATTEMPTS
        )
        return null
    }

    /** Apakah nomor ini sudah punya akun (untuk menanyakan nama hanya saat daftar). */
    fun hasPhoneAccount(phone: String): Boolean {
        val e164 = AuthRules.normalizePhone(phone) ?: return false
        return _accounts.value.any { it.phone == e164 }
    }

    fun verifyPhoneOtp(phone: String, code: String, nameIfNew: String): AuthResult {
        val e164 = AuthRules.normalizePhone(phone) ?: return AuthResult.Failure("Nomor HP belum benar.")
        val challenge = _otp.value
        if (challenge == null || challenge.phone != e164) return AuthResult.Failure("Minta kode verifikasi terlebih dahulu.")
        if (clock() > challenge.expiresAtMillis) {
            _otp.value = null
            return AuthResult.Failure("Kode sudah kedaluwarsa. Minta kode baru.")
        }
        if (code.trim() != challenge.code) {
            val left = challenge.attemptsLeft - 1
            _otp.value = if (left <= 0) null else challenge.copy(attemptsLeft = left)
            return AuthResult.Failure(if (left <= 0) "Terlalu banyak percobaan. Minta kode baru." else "Kode salah. Sisa $left percobaan.")
        }
        val existing = _accounts.value.find { it.phone == e164 }
        if (existing != null) {
            // Kode OTP masih simulasi (tampil di aplikasi), jadi akun Admin wajib masuk dengan email + kata sandi.
            if (existing.role == UserRole.ADMIN) {
                _otp.value = null
                return AuthResult.Failure("Akun Admin hanya bisa masuk dengan email dan kata sandi.")
            }
            return signIn(existing, isNew = false)
        }
        val cleanName = nameIfNew.trim()
        if (cleanName.length < 2) return AuthResult.Failure("Isi nama Anda untuk membuat akun baru.")
        val account = UserAccount(
            id = AuthRules.newAccountId(AuthProvider.PHONE),
            name = cleanName,
            phone = e164,
            provider = AuthProvider.PHONE,
            createdAtMillis = clock()
        )
        _accounts.update { it + account }
        return signIn(account, isNew = true)
    }

    /**
     * Masuk dengan Google. [verified] = identitas dari ID token Google (Credential Manager); false = dari
     * pemilih akun Google di perangkat. Akun email yang sama dihubungkan, bukan digandakan.
     */
    fun loginWithGoogle(email: String, displayName: String?, verified: Boolean): AuthResult {
        val mail = AuthRules.normalizeEmail(email)
        if (!AuthRules.isValidEmail(mail)) return AuthResult.Failure("Akun Google tidak memiliki email yang valid.")
        val existing = _accounts.value.find { it.email == mail }
        if (existing != null) {
            // Admin selalu masuk dengan email + kata sandi (sama seperti aturan OTP).
            if (existing.role == UserRole.ADMIN) {
                return AuthResult.Failure("Akun Admin hanya bisa masuk dengan email dan kata sandi.")
            }
            // Pemilih akun perangkat tidak membuktikan identitas (tanpa token): jangan ambil alih akun ber-kata sandi.
            if (!verified && existing.passwordHash != null) {
                return AuthResult.Failure("Email ini terdaftar dengan kata sandi. Masuk dengan email dan kata sandi.")
            }
            val linked = if (verified && !existing.googleVerified) existing.copy(googleVerified = true) else existing
            if (linked != existing) _accounts.update { list -> list.map { if (it.id == linked.id) linked else it } }
            return signIn(linked, isNew = false)
        }
        val account = UserAccount(
            id = AuthRules.newAccountId(AuthProvider.GOOGLE),
            name = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: AuthRules.nameFromEmail(mail),
            email = mail,
            provider = AuthProvider.GOOGLE,
            createdAtMillis = clock(),
            googleVerified = verified
        )
        _accounts.update { it + account }
        return signIn(account, isNew = true)
    }

    /** Masuk cepat ke akun demo (untuk uji skenario). */
    fun loginDemo(accountId: String): AuthResult {
        val account = _accounts.value.find { it.id == accountId } ?: return AuthResult.Failure("Akun demo tidak ditemukan.")
        return signIn(account, isNew = false)
    }

    fun logout() {
        _currentAccount.value = null
        _currentRole.value = UserRole.AUDIENCE
        _otp.value = null
        _activeDraft.value = null
        persist()
    }

    // ============================== Profil ==============================

    /** Akun contoh dibuat ulang setiap aplikasi dibuka, jadi tidak bisa dihapus. */
    fun isDemoAccount(accountId: String?): Boolean = PadunadaSeedData.demoAccounts.any { it.id == accountId }

    /** Ubah nama tampilan akun yang sedang masuk. Pesanan lama tetap memakai nama saat dipesan. */
    fun updateProfileName(name: String): AuthResult {
        val account = _currentAccount.value ?: return AuthResult.Failure("Anda belum masuk.")
        val trimmed = name.trim().replace(Regex("\\s+"), " ")
        if (trimmed.length < 2) return AuthResult.Failure("Isi nama lengkap Anda.")
        if (trimmed.length > MAX_NAME_LENGTH) return AuthResult.Failure("Nama maksimal $MAX_NAME_LENGTH karakter.")
        val updated = account.copy(name = trimmed)
        _accounts.update { list -> list.map { if (it.id == account.id) updated else it } }
        _currentAccount.value = updated
        persist()
        return AuthResult.Success(updated, isNewAccount = false)
    }

    /**
     * Cek kata sandi lama dan syarat sandi baru TANPA mengubah state (aman di thread latar).
     * null = boleh diganti; lanjutkan dengan [applyNewPassword] di thread utama.
     */
    fun checkPasswordChange(current: String, new: String): String? {
        val account = _currentAccount.value ?: return "Anda belum masuk."
        val salt = account.passwordSalt
        val hash = account.passwordHash
        if (salt == null || hash == null) return "Akun ini masuk lewat ${account.provider.label}, tanpa kata sandi."
        if (!PasswordHasher.verify(current, salt, hash)) return "Kata sandi saat ini salah."
        if (current == new) return "Kata sandi baru harus berbeda dari yang lama."
        return AuthRules.passwordProblem(new)
    }

    /** Simpan kata sandi baru (hash dihitung di thread latar). Panggil di thread utama. */
    fun applyNewPassword(salt: String, hash: String): AuthResult {
        val account = _currentAccount.value ?: return AuthResult.Failure("Anda belum masuk.")
        if (account.passwordHash == null) return AuthResult.Failure("Akun ini tidak memakai kata sandi.")
        val updated = account.copy(passwordSalt = salt, passwordHash = hash)
        _accounts.update { list -> list.map { if (it.id == account.id) updated else it } }
        _currentAccount.value = updated
        persist()
        return AuthResult.Success(updated, isNewAccount = false)
    }

    /**
     * Hapus akun yang sedang masuk beserta pesanan dan laporannya di perangkat ini, kembalikan kursi/kuota
     * yang masih ditahan pesanannya, lalu keluar. Akun contoh dan akun Admin tidak bisa dihapus.
     */
    fun deleteCurrentAccount(): AuthResult {
        val account = _currentAccount.value ?: return AuthResult.Failure("Anda belum masuk.")
        if (isDemoAccount(account.id)) return AuthResult.Failure("Akun contoh tidak bisa dihapus.")
        if (account.role == UserRole.ADMIN) return AuthResult.Failure("Akun Admin tidak bisa dihapus dari aplikasi.")
        val owned = _orders.value.filter { ownerOf(it) == account.id }
        owned.forEach { releaseInventory(it) }
        val ownedCodes = owned.map { it.orderCode }.toSet()
        _orders.update { list -> list.filter { it.orderCode !in ownedCodes } }
        _reports.update { list -> list.filter { ownerOf(it) != account.id } }
        _notifications.update { list ->
            list.filter { it.accountId != account.id }.map { n -> n.copy(readBy = n.readBy - account.id) }
        }
        if (_activeDraft.value != null) _activeDraft.value = null
        _accounts.update { list -> list.filter { it.id != account.id } }
        _currentAccount.value = null
        _currentRole.value = UserRole.AUDIENCE
        _otp.value = null
        persist()
        return AuthResult.Success(account, isNewAccount = false)
    }

    /** Kembalikan semua data ke data contoh awal dan hapus data tersimpan. */
    fun resetDemoData() {
        // Menghapus pesanan & laporan semua akun di perangkat: hanya Admin (atau tanpa sesi, mis. tes).
        if (!canUseAdmin()) return
        _currentRole.value = UserRole.AUDIENCE
        _concerts.value = PadunadaSeedData.concerts
        _bands.value = PadunadaSeedData.bands
        _orders.value = seedOrdersWithDeadlines()
        _reports.value = PadunadaSeedData.initialReports
        _notifications.value = emptyList()
        _activeDraft.value = null
        orderCounter = 260003
        reportCounter = 3
        modifiedConcertIds.clear()
        store?.clear()
        // Akun dan sesi bukan data demo: tetap ada setelah reset.
        _currentAccount.value?.let { _currentRole.value = it.role }
        persist()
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
        val who = if (byAdmin) adminLabel() else order.buyerName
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
        if (byAdmin) {
            notify(
                kind = NotificationKind.ORDER_CANCELLED,
                title = "Pesanan ${order.orderCode} dibatalkan",
                body = "${order.concertTitle}: pesanan Anda dibatalkan Admin Padunada. Alasan: ${reason.trim()}",
                concertId = order.concertId,
                orderCode = order.orderCode,
                accountId = ownerOf(order)
            )
        }
        persist()
        return true
    }

    // ============================== Notifikasi penonton ==============================

    private fun notify(
        kind: NotificationKind,
        title: String,
        body: String,
        concertId: String? = null,
        orderCode: String? = null,
        accountId: String? = null
    ) {
        val now = clock()
        val n = AudienceNotification(
            id = "ntf-$now-${_notifications.value.size}",
            kind = kind,
            title = title,
            body = body,
            concertId = concertId,
            orderCode = orderCode,
            accountId = accountId,
            createdAtMillis = now,
            createdAtLabel = nowFormatted()
        )
        _notifications.update { (listOf(n) + it).take(MAX_NOTIFICATIONS) }
    }

    /**
     * Notifikasi untuk akun yang sedang masuk: yang ditujukan ke semua penonton (sejak akun dibuat)
     * dan yang khusus untuk akun ini. Terbaru di atas.
     */
    fun notificationsFor(all: List<AudienceNotification>, account: UserAccount?): List<AudienceNotification> {
        if (account == null) return emptyList()
        return all.filter { n ->
            if (n.accountId != null) n.accountId == account.id
            else n.createdAtMillis >= account.createdAtMillis
        }.sortedByDescending { it.createdAtMillis }
    }

    /** Tandai semua notifikasi akun yang sedang masuk sudah dibaca. */
    fun markNotificationsRead() {
        val account = _currentAccount.value ?: return
        val mine = notificationsFor(_notifications.value, account).filter { account.id !in it.readBy }.map { it.id }.toSet()
        if (mine.isEmpty()) return
        _notifications.update { list -> list.map { if (it.id in mine) it.copy(readBy = it.readBy + account.id) else it } }
        persist()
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

    /** Nama Admin yang sedang masuk untuk catatan validasi/audit, mis. "Admin Padunada (Admin)". */
    private fun adminLabel(): String = "${_currentAccount.value?.name ?: UserRole.ADMIN.displayName} (Admin)"

    /** Akun yang boleh memakai peran Admin: akun ber-peran ADMIN (tanpa sesi = mode uji lama). */
    fun canUseAdmin(): Boolean = _currentAccount.value?.let { it.role == UserRole.ADMIN } ?: true

    fun switchRole(role: UserRole) {
        // Penonton tidak boleh menaikkan dirinya menjadi Admin.
        if (role == UserRole.ADMIN && !canUseAdmin()) return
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
                    paymentValidatedBy = adminLabel(),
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

    /**
     * Nomor kursi untuk kategori "kursi ditentukan sistem": nomor terkecil yang belum dipakai pesanan aktif
     * di kategori itu, sehingga dua pembeli tidak pernah mendapat kursi yang sama dan kursi dari pesanan
     * yang batal/kedaluwarsa bisa dipakai lagi.
     */
    fun assignSystemSeats(concertId: String, categoryId: String, quantity: Int): List<String> {
        val category = _concerts.value.find { it.id == concertId }?.categories?.find { it.id == categoryId }
            ?: return emptyList()
        val taken = takenSystemSeatNumbers(concertId, category)
        return generateSequence(1) { it + 1 }.filter { it !in taken }
            .take(quantity.coerceAtLeast(0))
            .map { "S-" + it.toString().padStart(2, '0') }
            .toList()
    }

    private fun takenSystemSeatNumbers(concertId: String, category: TicketCategory): Set<Int> =
        _orders.value.asSequence()
            .filter { it.concertId == concertId && !it.paymentStatus.isClosed }
            .filter { if (it.categoryId.isNotBlank()) it.categoryId == category.id else it.categoryName == category.name }
            .flatMap { it.selectedSeatLabels.asSequence() }
            .mapNotNull(::systemSeatNumber)
            .toSet()

    private fun systemSeatNumber(label: String): Int? = SYSTEM_SEAT.find(label)?.groupValues?.get(1)?.toIntOrNull()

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
                // Pakai nomor dari ringkasan bila masih kosong semua; selain itu tetapkan ulang.
                val taken = takenSystemSeatNumbers(concert.id, category)
                val drafted = draft.assignedSeatLabels.mapNotNull(::systemSeatNumber)
                labels = if (drafted.size == qty && drafted.distinct().size == qty && drafted.none { it in taken }) {
                    draft.assignedSeatLabels
                } else {
                    assignSystemSeats(concert.id, category.id, qty)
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

        val orderCode = "$ORDER_PREFIX${orderCounter++}"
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
            buyerName = _currentAccount.value?.name ?: UserRole.AUDIENCE.displayName,
            buyerAccountId = _currentAccount.value?.id,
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
            buyerName = _currentAccount.value?.name ?: UserRole.AUDIENCE.displayName,
            buyerAccountId = _currentAccount.value?.id,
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
        val adminName = adminLabel()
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
            notifyScheduleChanges(existing, updated)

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

    /**
     * Beri tahu penonton bila konser yang tampil untuk publik berubah jadwal/lokasinya, ditunda,
     * atau dibatalkan. Perubahan pada draf yang belum terbit tidak diumumkan.
     */
    private fun notifyScheduleChanges(old: Concert, new: Concert) {
        val public = setOf(EditorialStatus.PUBLISHED, EditorialStatus.POSTPONED, EditorialStatus.CANCELLED)
        if (old.editorialStatus !in public && new.editorialStatus !in public) return
        val title = new.title
        when {
            new.editorialStatus == EditorialStatus.CANCELLED && old.editorialStatus != EditorialStatus.CANCELLED ->
                notify(
                    NotificationKind.CONCERT_CANCELLED,
                    "$title dibatalkan",
                    new.statusNote.ifBlank { "Konser ini dibatalkan." } +
                        " Cek detail konser dan kanal resmi penyelenggara untuk informasi lebih lanjut.",
                    concertId = new.id
                )
            new.editorialStatus == EditorialStatus.POSTPONED && old.editorialStatus != EditorialStatus.POSTPONED ->
                notify(
                    NotificationKind.CONCERT_POSTPONED,
                    "$title ditunda",
                    new.statusNote.ifBlank { "Konser ini ditunda. Jadwal baru akan diumumkan." },
                    concertId = new.id
                )
            new.editorialStatus in public -> {
                val changes = buildList {
                    if (old.dateLabel.trim() != new.dateLabel.trim() || old.timeAndTimezone.trim() != new.timeAndTimezone.trim()) {
                        add("Jadwal: ${old.dateLabel} • ${old.timeAndTimezone} → ${new.dateLabel} • ${new.timeAndTimezone}")
                    }
                    if (old.venueName.trim() != new.venueName.trim() || old.city.trim() != new.city.trim()) {
                        add("Lokasi: ${old.venueName}, ${old.city} → ${new.venueName}, ${new.city}")
                    }
                }
                if (changes.isNotEmpty()) {
                    notify(
                        NotificationKind.SCHEDULE_CHANGED,
                        "Perubahan jadwal $title",
                        changes.joinToString("\n"),
                        concertId = new.id
                    )
                }
            }
        }
    }

    companion object {
        /** Teks jam pengganti dari data contoh versi lama (sebelum jam pertunjukan diisi). */
        private const val LEGACY_TIME_PLACEHOLDER = "Jam lihat sumber resmi"
        /** Nomor kursi ditentukan sistem di label pesanan, mis. "S-07" atau label lama "Baris S-21". */
        private val SYSTEM_SEAT = Regex("""\bS-(\d+)""")
        /** Notifikasi yang disimpan paling banyak (terlama dibuang). */
        const val MAX_NOTIFICATIONS = 60
        /** Lama waktu pembeli mengirim bukti bayar sebelum kursi dilepas. */
        const val PAYMENT_WINDOW_MINUTES = 15
        const val PAYMENT_WINDOW_MILLIS = PAYMENT_WINDOW_MINUTES * 60_000L
        /** Batas panjang nama profil. */
        const val MAX_NAME_LENGTH = 60
        /** Awalan kode pesanan, mis. "PN-260003". */
        private const val ORDER_PREFIX = "PN-"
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
