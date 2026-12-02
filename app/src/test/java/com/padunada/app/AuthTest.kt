package com.padunada.app

import com.padunada.app.data.AuthResult
import com.padunada.app.data.AuthRules
import com.padunada.app.data.InMemoryStateStore
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.data.PasswordHasher
import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.AuthProvider
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthTest {
    private var now = 1_800_000_000_000L
    private fun repo(store: InMemoryStateStore? = null) = PadunadaRepository(store = store, clock = { now })

    private fun AuthResult.ok() = (this as? AuthResult.Success)?.account ?: error("Gagal: ${(this as AuthResult.Failure).message}")
    private fun AuthResult.fail() = (this as? AuthResult.Failure)?.message ?: error("Seharusnya gagal")

    @Test
    fun passwordHashVerifiesOnlyTheRightPassword() {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash("rahasia123", salt)
        assertTrue(PasswordHasher.verify("rahasia123", salt, hash))
        assertFalse(PasswordHasher.verify("rahasia124", salt, hash))
        assertNotEquals(hash, PasswordHasher.hash("rahasia123", PasswordHasher.newSalt()))
    }

    @Test
    fun demoAccountHashesMatchTheirPasswords() {
        val r = repo()
        assertEquals(PadunadaSeedData.DEMO_AUDIENCE_ID, r.loginWithEmail(PadunadaSeedData.DEMO_AUDIENCE_EMAIL, PadunadaSeedData.DEMO_AUDIENCE_PASSWORD).ok().id)
        val admin = r.loginWithEmail(PadunadaSeedData.DEMO_ADMIN_EMAIL, PadunadaSeedData.DEMO_ADMIN_PASSWORD).ok()
        assertEquals(UserRole.ADMIN, admin.role)
        assertEquals(UserRole.ADMIN, r.currentRole.value)
    }

    @Test
    fun registerThenLoginWithEmail() {
        val r = repo()
        assertNull(r.currentAccount.value)
        val acc = r.registerWithEmail("Ayu Lestari", "  Ayu@Contoh.ID ", "sandiku123").ok()
        assertEquals("ayu@contoh.id", acc.email)
        assertEquals(AuthProvider.EMAIL, acc.provider)
        assertNull("kata sandi asli tidak disimpan", acc.passwordHash?.takeIf { it.contains("sandiku") })
        r.logout()
        assertNull(r.currentAccount.value)
        assertEquals("Email atau kata sandi salah.", r.loginWithEmail("ayu@contoh.id", "salah1234").fail())
        assertEquals("Email atau kata sandi salah.", r.loginWithEmail("tidakada@contoh.id", "sandiku123").fail())
        assertEquals(acc.id, r.loginWithEmail("AYU@contoh.id", "sandiku123").ok().id)
    }

    @Test
    fun registrationValidatesInput() {
        val r = repo()
        assertTrue(r.registerWithEmail("Ayu", "bukan-email", "sandiku123").fail().contains("email"))
        assertTrue(r.registerWithEmail("Ayu", "ayu@contoh.id", "pendek1").fail().contains("minimal"))
        assertTrue(r.registerWithEmail("Ayu", "ayu@contoh.id", "tanpaangka").fail().contains("huruf dan angka"))
        assertTrue(r.registerWithEmail("Ayu", PadunadaSeedData.DEMO_AUDIENCE_EMAIL, "sandiku123").fail().contains("sudah terdaftar"))
        assertNull(r.currentAccount.value)
    }

    @Test
    fun phoneNumbersAreNormalized() {
        assertEquals("+6281234567890", AuthRules.normalizePhone("0812-3456-7890"))
        assertEquals("+6281234567890", AuthRules.normalizePhone("+62 812 3456 7890"))
        assertEquals("+6281234567890", AuthRules.normalizePhone("6281234567890"))
        assertEquals("+6281234567890", AuthRules.normalizePhone("81234567890"))
        assertNull(AuthRules.normalizePhone("021-5551234"))
        assertNull(AuthRules.normalizePhone("0812"))
        assertNull(AuthRules.normalizePhone("08a2345678"))
    }

    @Test
    fun phoneOtpCreatesAccountThenLogsBackIn() {
        val r = repo()
        assertNull(r.requestPhoneOtp("0812 3456 7890"))
        val code = r.otp.value!!.code
        assertEquals(6, code.length)
        assertFalse(r.hasPhoneAccount("081234567890"))
        assertTrue(r.verifyPhoneOtp("081234567890", code, "").fail().contains("nama"))
        val acc = r.verifyPhoneOtp("081234567890", code, "Bima").ok()
        assertEquals("+6281234567890", acc.phone)
        assertNull("kode dipakai sekali", r.otp.value)
        r.logout()
        now += 60_000
        assertNull(r.requestPhoneOtp("+6281234567890"))
        assertEquals(acc.id, r.verifyPhoneOtp("6281234567890", r.otp.value!!.code, "").ok().id)
    }

    @Test
    fun otpExpiresAndLimitsAttemptsAndResend() {
        val r = repo()
        r.requestPhoneOtp("081234567890")
        assertTrue(r.requestPhoneOtp("081234567890")!!.fail().contains("Tunggu"))
        val code = r.otp.value!!.code
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(AuthRules.OTP_MAX_ATTEMPTS - 1) { assertTrue(r.verifyPhoneOtp("081234567890", wrong, "X").fail().contains("Kode salah")) }
        assertTrue(r.verifyPhoneOtp("081234567890", wrong, "X").fail().contains("Terlalu banyak"))
        assertTrue("kode lama tidak berlaku lagi", r.verifyPhoneOtp("081234567890", code, "X").fail().contains("Minta kode"))

        now += AuthRules.OTP_RESEND_MILLIS
        r.requestPhoneOtp("081234567890")
        val fresh = r.otp.value!!.code
        now += AuthRules.OTP_VALID_MILLIS + 1
        assertTrue(r.verifyPhoneOtp("081234567890", fresh, "X").fail().contains("kedaluwarsa"))
    }

    @Test
    fun googleLoginCreatesOrLinksAccount() {
        val r = repo()
        val g = r.loginWithGoogle("Sekar.Ayu@gmail.com", null, verified = false).ok()
        assertEquals(AuthProvider.GOOGLE, g.provider)
        assertEquals("Sekar Ayu", g.name)
        assertFalse(g.googleVerified)
        r.logout()
        assertEquals("akun yang sama, bukan duplikat", g.id, r.loginWithGoogle("sekar.ayu@gmail.com", "Sekar", verified = true).ok().id)
        assertTrue(r.currentAccount.value!!.googleVerified)
        assertEquals(1, r.accounts.value.count { it.email == "sekar.ayu@gmail.com" })
        // Akun Google tidak punya kata sandi: pesan yang jelas, bukan "sandi salah".
        r.logout()
        assertTrue(r.loginWithEmail("sekar.ayu@gmail.com", "apapun123").fail().contains("Google"))
    }

    @Test
    fun ordersBelongToTheLoggedInAccount() {
        val r = repo()
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val order = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.BANK_TRANSFER)!!
        assertEquals("Ayu Lestari", order.buyerName)
        assertEquals(r.currentAccount.value!!.id, r.ownerOf(order))
        // Pesanan contoh atas nama Raka tetap milik akun demo penonton.
        val seedRaka = r.orders.value.first { it.buyerName == "Raka Pratama" && it.buyerAccountId == null }
        assertEquals(PadunadaSeedData.DEMO_AUDIENCE_ID, r.ownerOf(seedRaka))
    }

    @Test
    fun sessionAndAccountsSurviveRestart() {
        val store = InMemoryStateStore()
        val first = repo(store)
        val acc = first.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        val second = repo(store)
        assertEquals(acc.id, second.currentAccount.value?.id)
        assertNotNull(second.accounts.value.find { it.id == PadunadaSeedData.DEMO_ADMIN_ID })
        second.logout()
        val third = repo(store)
        assertNull("keluar juga bertahan setelah aplikasi dibuka ulang", third.currentAccount.value)
        assertEquals(acc.id, third.loginWithEmail("ayu@contoh.id", "sandiku123").ok().id)
    }

    @Test
    fun audienceAccountCannotSwitchToAdmin() {
        val r = repo()
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        assertFalse(r.canUseAdmin())
        r.switchRole(UserRole.ADMIN)
        assertEquals(UserRole.AUDIENCE, r.currentRole.value)
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_ADMIN_ID).ok()
        assertTrue(r.canUseAdmin())
        r.switchRole(UserRole.AUDIENCE)
        r.switchRole(UserRole.ADMIN)
        assertEquals(UserRole.ADMIN, r.currentRole.value)
    }

    @Test
    fun reportsBelongToTheirAccount() {
        val r = repo()
        val seedReport = r.reports.value.first()
        assertEquals(PadunadaSeedData.DEMO_AUDIENCE_ID, r.ownerOf(seedReport))
        val ayu = r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        r.submitBuyerReport("PN-999999", "Pembayaran", "Uji", "Deskripsi laporan uji")
        val mine = r.reports.value.filter { r.ownerOf(it) == ayu.id }
        assertEquals(1, mine.size)
        assertTrue(r.reports.value.filter { r.ownerOf(it) == ayu.id }.none { it.reportId == seedReport.reportId })
    }

    @Test
    fun checkingCredentialsDoesNotSignIn() {
        val r = repo()
        val res = r.checkEmailCredentials(PadunadaSeedData.DEMO_AUDIENCE_EMAIL, PadunadaSeedData.DEMO_AUDIENCE_PASSWORD).ok()
        assertNull("cek kredensial tidak mengubah sesi", r.currentAccount.value)
        assertEquals(res.id, r.completeSignIn(res).ok().id)
        assertEquals(res.id, r.currentAccount.value?.id)
    }

    @Test
    fun onlyAdminCanResetDemoData() {
        val r = repo()
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val order = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.BANK_TRANSFER)!!
        r.resetDemoData()
        assertTrue("penonton tidak bisa menghapus data semua akun", r.orders.value.any { it.orderCode == order.orderCode })
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_ADMIN_ID).ok()
        r.resetDemoData()
        assertTrue(r.orders.value.none { it.orderCode == order.orderCode })
    }

    @Test
    fun googleCannotEnterAdminOrTakeOverPasswordAccounts() {
        val r = repo()
        assertTrue(r.loginWithGoogle(PadunadaSeedData.DEMO_ADMIN_EMAIL, null, verified = true).fail().contains("Admin"))
        assertTrue(r.loginWithGoogle(PadunadaSeedData.DEMO_ADMIN_EMAIL, null, verified = false).fail().contains("Admin"))
        r.registerWithEmail("Ayu Lestari", "ayu@gmail.com", "sandiku123").ok()
        r.logout()
        assertTrue("pemilih akun tanpa token tidak boleh mengambil alih akun ber-sandi",
            r.loginWithGoogle("ayu@gmail.com", null, verified = false).fail().contains("kata sandi"))
        assertNull(r.currentAccount.value)
        assertEquals("token Google terverifikasi boleh menautkan", "ayu@gmail.com", r.loginWithGoogle("ayu@gmail.com", "Ayu", verified = true).ok().email)
    }

    @Test
    fun viewGuardsAllowOwnerAndActingAdminOnly() {
        val r = repo()
        val seedRaka = r.orders.value.first { it.buyerName == "Raka Pratama" && it.buyerAccountId == null }
        val seedReport = r.reports.value.first()
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        assertFalse(r.canView(seedRaka))
        assertFalse(r.canView(seedReport))
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID).ok()
        assertTrue(r.canView(seedRaka))
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_ADMIN_ID).ok()
        assertTrue("admin dalam peran Admin melihat semua", r.canView(seedRaka))
        r.switchRole(UserRole.AUDIENCE)
        assertFalse("admin dalam peran Penonton hanya melihat miliknya", r.canView(seedRaka))
    }

    @Test
    fun ordersMadeBeforeLoginGoToTheFirstAccountThatSignsIn() {
        val r = repo()
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val legacy = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.BANK_TRANSFER)!!
        assertNull(legacy.buyerAccountId)
        val ayu = r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        val claimed = r.orders.value.first { it.orderCode == legacy.orderCode }
        assertEquals(ayu.id, claimed.buyerAccountId)
        assertTrue(r.canView(claimed))
        // Pesanan contoh (seed) tidak ikut diambil.
        assertTrue(r.orders.value.filter { it.buyerName == "Raka Pratama" }.all { it.buyerAccountId == null })
    }

    @Test
    fun profileNameCanBeEditedAndSurvivesRestart() {
        val store = InMemoryStateStore()
        val r = repo(store)
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        assertEquals("Isi nama lengkap Anda.", r.updateProfileName(" A ").fail())
        assertEquals("Ayu Putri Lestari", r.updateProfileName("  Ayu   Putri Lestari ").ok().name)
        assertEquals("Ayu Putri Lestari", r.currentAccount.value!!.name)
        val again = repo(store)
        assertEquals("Ayu Putri Lestari", again.currentAccount.value!!.name)
        assertEquals("Ayu Putri Lestari", again.accounts.value.first { it.email == "ayu@contoh.id" }.name)
    }

    @Test
    fun passwordChangeNeedsTheCurrentPassword() {
        val r = repo()
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        assertEquals("Kata sandi saat ini salah.", r.checkPasswordChange("salah1234", "baru12345"))
        assertEquals("Kata sandi baru harus berbeda dari yang lama.", r.checkPasswordChange("sandiku123", "sandiku123"))
        assertNotNull(r.checkPasswordChange("sandiku123", "pendek1"))
        assertNull(r.checkPasswordChange("sandiku123", "baru12345"))
        val salt = PasswordHasher.newSalt()
        r.applyNewPassword(salt, PasswordHasher.hash("baru12345", salt)).ok()
        r.logout()
        assertEquals("Email atau kata sandi salah.", r.loginWithEmail("ayu@contoh.id", "sandiku123").fail())
        r.loginWithEmail("ayu@contoh.id", "baru12345").ok()
        // Akun tanpa kata sandi (Google) tidak bisa "ganti sandi".
        r.logout()
        r.loginWithGoogle("sekar.ayu@gmail.com", "Sekar Ayu", verified = true).ok()
        assertTrue(r.checkPasswordChange("apa1234567", "baru12345")!!.contains("Google"))
    }

    @Test
    fun deletingAccountRemovesItsDataAndReturnsSeats() {
        val store = InMemoryStateStore()
        val r = repo(store)
        val ayu = r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        val concert = r.concerts.value.first { it.isOrderable && it.categories.any { c -> c.seats.isEmpty() && !c.isSoldOut } }
        val cat = concert.categories.first { it.seats.isEmpty() && !it.isSoldOut }
        val quotaBefore = cat.remainingQuota
        val order = r.confirmSimulatedOrder(OrderDraft(concert.id, cat.id, quantity = 1), PaymentMethod.BANK_TRANSFER)!!
        r.submitBuyerReport(order.orderCode, "Pembayaran", "Uji", "Deskripsi laporan uji")
        val otherOrders = r.orders.value.count { r.ownerOf(it) != ayu.id }

        r.deleteCurrentAccount().ok()

        assertNull(r.currentAccount.value)
        assertTrue(r.accounts.value.none { it.id == ayu.id })
        assertTrue(r.orders.value.none { r.ownerOf(it) == ayu.id })
        assertTrue(r.reports.value.none { r.ownerOf(it) == ayu.id })
        assertEquals("pesanan akun lain tidak ikut terhapus", otherOrders, r.orders.value.size)
        val catAfter = r.concerts.value.first { it.id == concert.id }.categories.first { it.id == cat.id }
        assertEquals(quotaBefore, catAfter.remainingQuota)
        // Tetap terhapus setelah aplikasi dibuka ulang, dan email bisa dipakai mendaftar lagi.
        val again = repo(store)
        assertTrue(again.accounts.value.none { it.id == ayu.id })
        assertNotEquals(ayu.id, again.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok().id)
    }

    @Test
    fun demoAndAdminAccountsCannotBeDeleted() {
        val r = repo()
        r.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID).ok()
        assertTrue(r.deleteCurrentAccount().fail().contains("contoh"))
        assertNotNull(r.currentAccount.value)
        r.logout()
        r.loginDemo(PadunadaSeedData.DEMO_ADMIN_ID).ok()
        assertNotNull(r.deleteCurrentAccount().fail())
        assertEquals(PadunadaSeedData.DEMO_ADMIN_ID, r.currentAccount.value!!.id)
    }

    @Test
    fun builtInAdminAccountIsAvailableAndProtected() {
        val store = InMemoryStateStore()
        val r = repo(store)
        val admin = r.accounts.value.single { it.id == PadunadaSeedData.ADMIN_ID }
        assertEquals(PadunadaSeedData.ADMIN_EMAIL, admin.email)
        assertEquals(UserRole.ADMIN, admin.role)
        assertNotNull("hanya hash yang disimpan", admin.passwordHash)
        // Tidak bisa diambil alih lewat Google atau didaftarkan ulang.
        assertTrue(r.loginWithGoogle(PadunadaSeedData.ADMIN_EMAIL, "Siapa Saja", verified = true).fail().contains("Admin"))
        assertTrue(r.registerWithEmail("Siapa Saja", PadunadaSeedData.ADMIN_EMAIL, "sandiku123").fail().contains("terdaftar"))
        assertEquals("Email atau kata sandi salah.", r.loginWithEmail(PadunadaSeedData.ADMIN_EMAIL, "tebakan123").fail())
        // Perangkat dengan data tersimpan lama juga mendapat akun Admin ini.
        r.registerWithEmail("Ayu Lestari", "ayu@contoh.id", "sandiku123").ok()
        assertEquals(1, repo(store).accounts.value.count { it.id == PadunadaSeedData.ADMIN_ID })
    }
}
