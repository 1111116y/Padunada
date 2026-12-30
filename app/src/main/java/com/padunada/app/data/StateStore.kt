package com.padunada.app.data

import com.padunada.app.model.Band
import com.padunada.app.model.BuyerReport
import com.padunada.app.model.Concert
import com.padunada.app.model.TicketOrder
import com.padunada.app.model.UserAccount
import com.padunada.app.model.UserRole
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** Seluruh state aplikasi yang harus bertahan saat aplikasi ditutup. */
@Serializable
data class PadunadaSnapshot(
    val schemaVersion: Int = SCHEMA_VERSION,
    val role: UserRole = UserRole.AUDIENCE,
    val concerts: List<Concert>,
    val bands: List<Band>,
    val orders: List<TicketOrder>,
    val reports: List<BuyerReport>,
    val orderCounter: Int,
    val reportCounter: Int,
    /** Versi data contoh saat snapshot ditulis; 0 = snapshot versi awal (sebelum ada pelacakan). */
    val seedVersion: Int = 0,
    /** Konser yang berubah di perangkat ini sehingga tidak diganti data contoh versi baru. */
    val modifiedConcertIds: List<String> = emptyList(),
    /** Akun di perangkat (kosong pada snapshot lama: akun demo dipakai). */
    val accounts: List<UserAccount> = emptyList(),
    /** Akun yang sedang masuk; null = tampilkan halaman masuk. */
    val sessionAccountId: String? = null,
    /** Notifikasi penonton (kosong pada snapshot lama). */
    val notifications: List<com.padunada.app.model.AudienceNotification> = emptyList(),
    /** true = pesanan ada di tabel database dan [orders] di file ini kosong; false = file dari sebelum ada database. */
    val ordersInDatabase: Boolean = false
) {
    companion object {
        /** Naikkan bila struktur berubah tidak kompatibel; snapshot lama lalu diabaikan (kembali ke seed). */
        const val SCHEMA_VERSION = 1
    }
}

/** Tempat menyimpan snapshot. Aplikasi memakai [com.padunada.app.data.local.RoomStateStore]; versi memori untuk tes. */
interface StateStore {
    fun load(): PadunadaSnapshot?
    fun save(snapshot: PadunadaSnapshot)
    fun clear()
}

internal fun logWarn(message: String) {
    runCatching { android.util.Log.w("PadunadaStateStore", message) }.onFailure { System.err.println(message) }
}

internal val snapshotJson = Json {
    ignoreUnknownKeys = true      // field yang dihapus di versi baru tidak membuat gagal baca
    encodeDefaults = false        // file lebih kecil; field baru memakai nilai default saat dibaca
    explicitNulls = false
}

/**
 * Menyimpan snapshot sebagai JSON di penyimpanan internal aplikasi. Penulisan berjalan di satu thread
 * latar belakang dan atomik (tulis ke file sementara lalu rename) agar file tidak rusak bila app mati.
 */
class FileStateStore(private val file: File) : StateStore {
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "padunada-state-writer").apply { isDaemon = true } }

    /**
     * Snapshot yang tidak bisa dibaca (rusak, versi skema lain, enum berganti nama) tidak dibuang:
     * file disalin ke `.bak-<waktu>` lalu aplikasi mulai dari data contoh, sehingga data lama masih
     * bisa dipulihkan dan tidak tertimpa oleh penyimpanan berikutnya.
     */
    override fun load(): PadunadaSnapshot? {
        if (!file.exists()) return null
        val result = runCatching { snapshotJson.decodeFromString(PadunadaSnapshot.serializer(), file.readText()) }
        val snap = result.getOrNull()
        if (snap != null && snap.schemaVersion == PadunadaSnapshot.SCHEMA_VERSION) return snap
        val backup = backupFile(file.name)
        val moved = file.renameTo(backup)
        logWarn(
            "Snapshot tidak terbaca (${result.exceptionOrNull()?.message ?: "skema ${snap?.schemaVersion}"}); " +
                if (moved) "dicadangkan ke ${backup.name}" else "gagal dicadangkan"
        )
        return null
    }

    internal fun backupFile(name: String) = File(file.parentFile, "$name.bak-${System.currentTimeMillis()}")

    override fun save(snapshot: PadunadaSnapshot) {
        writer.execute { runCatching { write(snapshot) } }
    }

    /**
     * Tulis langsung di thread pemanggil. [beforeCommit] berjalan setelah isi baru siap di file sementara dan
     * tepat sebelum menggantikan file lama; bila gagal, file lama tidak berubah.
     */
    internal fun write(snapshot: PadunadaSnapshot, beforeCommit: () -> Unit = {}) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(snapshotJson.encodeToString(PadunadaSnapshot.serializer(), snapshot))
        beforeCommit()
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    internal fun delete() {
        file.delete()
    }

    override fun clear() {
        writer.execute { delete() }
    }
}

/** Penyimpanan di memori: dipakai tes untuk mensimulasikan aplikasi ditutup lalu dibuka lagi. */
class InMemoryStateStore : StateStore {
    var stored: String? = null
        private set

    override fun load(): PadunadaSnapshot? =
        stored?.let { snapshotJson.decodeFromString(PadunadaSnapshot.serializer(), it) }

    override fun save(snapshot: PadunadaSnapshot) {
        stored = snapshotJson.encodeToString(PadunadaSnapshot.serializer(), snapshot)
    }

    override fun clear() {
        stored = null
    }
}
