package com.padunada.app.data

import com.padunada.app.model.AuthProvider
import com.padunada.app.model.UserAccount
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Hasil percobaan masuk/daftar; [message] siap ditampilkan ke pengguna. */
sealed interface AuthResult {
    data class Success(val account: UserAccount, val isNewAccount: Boolean) : AuthResult
    data class Failure(val message: String) : AuthResult
}

/**
 * Kode OTP nomor HP. Padunada belum punya server SMS, jadi kode ditampilkan di aplikasi sebagai
 * "SMS simulasi"; di produksi kode ini dikirim lewat penyedia SMS dan tidak pernah sampai ke klien.
 */
data class OtpChallenge(
    val phone: String,
    val code: String,
    val expiresAtMillis: Long,
    val resendAvailableAtMillis: Long,
    val attemptsLeft: Int
)

/** Aturan dan utilitas autentikasi lokal (tanpa server). */
object AuthRules {
    const val MIN_PASSWORD_LENGTH = 8
    const val OTP_LENGTH = 6
    const val OTP_VALID_MILLIS = 5 * 60_000L
    const val OTP_RESEND_MILLIS = 30_000L
    const val OTP_MAX_ATTEMPTS = 5

    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun isValidEmail(email: String): Boolean = EMAIL.matches(email)

    /**
     * Nomor HP Indonesia ke format E.164 (+62...). Menerima 08xx, 628xx, +628xx, 8xx; spasi/tanda hubung
     * diabaikan. Null bila bukan nomor seluler Indonesia yang wajar (9–13 digit setelah 62).
     */
    fun normalizePhone(raw: String): String? {
        val digits = raw.filter { it.isDigit() || it == '+' }.removePrefix("+")
        if (digits.any { !it.isDigit() }) return null
        val national = when {
            digits.startsWith("62") -> digits.drop(2)
            digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
        if (!national.startsWith("8") || national.length !in 9..12) return null
        return "+62$national"
    }

    /** Tampilan ramah: +62 812-3456-7890. */
    fun formatPhone(e164: String): String {
        val n = e164.removePrefix("+62")
        return "+62 " + n.chunked(4).joinToString("-")
    }

    fun passwordProblem(password: String): String? = when {
        password.length < MIN_PASSWORD_LENGTH -> "Kata sandi minimal $MIN_PASSWORD_LENGTH karakter."
        password.none { it.isLetter() } || password.none { it.isDigit() } -> "Kata sandi harus memuat huruf dan angka."
        else -> null
    }

    fun nameFromEmail(email: String): String =
        email.substringBefore('@').split('.', '_', '-').filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { "Pengguna Padunada" }

    fun newOtp(random: SecureRandom = SecureRandom()): String =
        (0 until OTP_LENGTH).map { random.nextInt(10) }.joinToString("")

    fun newAccountId(provider: AuthProvider, random: SecureRandom = SecureRandom()): String =
        "acc-${provider.name.lowercase()}-" + (1..10).map { "abcdefghijkmnpqrstuvwxyz23456789"[random.nextInt(32)] }.joinToString("")
}

/** Hash kata sandi PBKDF2-HMAC-SHA256 dengan salt acak; perbandingan waktu-konstan. */
object PasswordHasher {
    private const val ITERATIONS = 60_000
    private const val KEY_BITS = 256

    fun newSalt(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(16).also { random.nextBytes(it) }
        return bytes.toHex()
    }

    fun hash(password: String, salt: String): String {
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), salt.hexToBytes(), ITERATIONS, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return key.toHex()
    }

    fun verify(password: String, salt: String, expectedHash: String): Boolean {
        val actual = hash(password, salt)
        if (actual.length != expectedHash.length) return false
        var diff = 0
        for (i in actual.indices) diff = diff or (actual[i].code xor expectedHash[i].code)
        return diff == 0
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray = ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
