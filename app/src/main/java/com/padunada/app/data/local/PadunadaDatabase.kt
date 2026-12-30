package com.padunada.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.padunada.app.model.TicketOrder
import kotlinx.serialization.json.Json

/**
 * Tabel `ticket_orders`: satu baris untuk satu pesanan tiket, dengan kunci utama `orderCode`.
 * Setiap properti [TicketOrder] menjadi satu kolom. Bila properti [TicketOrder] berubah, naikkan versi
 * [PadunadaDatabase] dan tulis migrasinya.
 */
@Entity(tableName = "ticket_orders", primaryKeys = ["orderCode"])
data class TicketOrderEntity(
    @Embedded val order: TicketOrder,
    /** Urutan di daftar: makin besar makin baru. Pesanan contoh tidak punya waktu pembuatan yang pasti. */
    val sortIndex: Int
)

/** Daftar terbaru-di-atas menjadi baris tabel; pesanan baru tidak mengubah [TicketOrderEntity.sortIndex] baris lama. */
fun List<TicketOrder>.toEntities(): List<TicketOrderEntity> =
    mapIndexed { i, order -> TicketOrderEntity(order, sortIndex = lastIndex - i) }

@Dao
interface TicketOrderDao {
    @Query("SELECT * FROM ticket_orders ORDER BY sortIndex DESC")
    fun getAll(): List<TicketOrderEntity>

    @Upsert
    fun upsert(orders: List<TicketOrderEntity>)

    @Delete
    fun delete(orders: List<TicketOrderEntity>)

    /** Samakan isi tabel dengan [orders] dalam satu transaksi; hanya baris yang berubah yang ditulis. */
    @Transaction
    fun sync(orders: List<TicketOrderEntity>) {
        val saved = getAll().associateBy { it.order.orderCode }
        val kept = orders.map { it.order.orderCode }.toSet()
        delete(saved.values.filter { it.order.orderCode !in kept })
        upsert(orders.filter { saved[it.order.orderCode] != it })
    }
}

/** Kolom berisi daftar (label dan ID kursi) disimpan sebagai teks JSON. */
class ListConverters {
    @TypeConverter
    fun fromList(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun toList(value: String): List<String> = Json.decodeFromString(value)
}

@Database(entities = [TicketOrderEntity::class], version = 1)
@TypeConverters(ListConverters::class)
abstract class PadunadaDatabase : RoomDatabase() {
    abstract fun ticketOrderDao(): TicketOrderDao

    companion object {
        @Volatile
        private var instance: PadunadaDatabase? = null

        fun get(context: Context): PadunadaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PadunadaDatabase::class.java, "padunada.db")
                .build()
                .also { instance = it }
        }
    }
}
