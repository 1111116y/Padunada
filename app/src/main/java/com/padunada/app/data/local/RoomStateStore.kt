package com.padunada.app.data.local

import com.padunada.app.data.FileStateStore
import com.padunada.app.data.PadunadaSnapshot
import com.padunada.app.data.StateStore
import com.padunada.app.data.logWarn
import com.padunada.app.data.snapshotJson
import com.padunada.app.model.TicketOrder
import kotlinx.serialization.builtins.ListSerializer
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Penyimpanan aplikasi: pesanan di tabel Room lewat [dao], state lain (akun, konser, laporan) di [file] JSON.
 * Semua baca/tulis berurutan di satu thread latar, sehingga [load] selalu melihat hasil [save] sebelumnya.
 */
class RoomStateStore(
    private val dao: TicketOrderDao,
    private val file: FileStateStore
) : StateStore {
    /** Tabel gagal dibaca: jangan menulis apa pun selama sesi ini agar isinya tidak tertimpa data contoh. */
    private var unreadable = false

    override fun load(): PadunadaSnapshot? = storage.submit(Callable {
        runCatching { read() }.getOrElse {
            unreadable = true
            logWarn("Database pesanan tidak terbaca (${it.message}); memakai data contoh tanpa menyimpan")
            null
        }
    }).get()

    override fun save(snapshot: PadunadaSnapshot) = inBackground { write(snapshot) }

    override fun clear() = inBackground {
        dao.sync(emptyList())
        file.delete()
    }

    private fun read(): PadunadaSnapshot? {
        val orders = dao.getAll().map { it.order }
        val snapshot = file.load()
        return when {
            snapshot == null -> {
                // File state hilang atau rusak: aplikasi mulai dari data contoh, pesanan lama dicadangkan dulu.
                if (orders.isNotEmpty()) backUp(orders)
                null
            }
            snapshot.ordersInDatabase -> snapshot.copy(orders = orders)
            // Data dari versi sebelum ada database: pindahkan pesanannya dari file ke tabel, sekali saja.
            // Bila gagal (mis. memori penuh), pesanan tetap tampil dan dipindahkan pada simpanan berikutnya.
            else -> snapshot.also { old ->
                runCatching { write(old) }.onFailure { logWarn("Pesanan belum dipindahkan ke database (${it.message})") }
            }
        }
    }

    /** Tabel ditulis tepat sebelum file diganti, supaya pesanan dan sisa kursi di file tetap sejalan. */
    private fun write(snapshot: PadunadaSnapshot) =
        file.write(snapshot.copy(orders = emptyList(), ordersInDatabase = true)) {
            dao.sync(snapshot.orders.toEntities())
        }

    private fun backUp(orders: List<TicketOrder>) {
        file.backupFile("padunada-orders.json").writeText(snapshotJson.encodeToString(ListSerializer(TicketOrder.serializer()), orders))
    }

    private fun inBackground(block: () -> Unit) {
        storage.execute {
            if (!unreadable) runCatching(block).onFailure { logWarn("Gagal menyimpan data (${it.message})") }
        }
    }

    private companion object {
        /** Satu thread untuk semua instance: ViewModel baru menunggu simpanan dari ViewModel sebelumnya selesai. */
        val storage = Executors.newSingleThreadExecutor { r -> Thread(r, "padunada-storage").apply { isDaemon = true } }
    }
}
