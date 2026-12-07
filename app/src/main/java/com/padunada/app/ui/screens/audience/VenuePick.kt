package com.padunada.app.ui.screens.audience

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.padunada.app.model.Concert
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.SeatItem
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketUnitType

/**
 * Pilihan pemesanan yang dibuat langsung di denah (mode foto maupun 3D): kursi bernomor, jumlah tiket,
 * atau meja/sesi. Disimpan di luar kedua mode agar berpindah Foto ⇄ 3D tidak menghapus pilihan.
 * Pilihan selalu milik satu zona; memilih di zona lain memulai dari kosong.
 */
@Stable
class VenuePick(
    categoryId: String? = null,
    seatIds: List<String> = emptyList(),
    quantity: Int = 1,
    unitIds: List<String> = emptyList()
) {
    var categoryId by mutableStateOf(categoryId)
        private set
    private var seatIdList by mutableStateOf(seatIds)
    private var qty by mutableIntStateOf(quantity)
    private var unitIdList by mutableStateOf(unitIds)

    private fun ownedBy(cat: TicketCategory) = categoryId == cat.id

    private fun claim(cat: TicketCategory) {
        if (ownedBy(cat)) return
        categoryId = cat.id
        seatIdList = emptyList()
        qty = 1
        unitIdList = emptyList()
    }

    /** Kursi terpilih di [cat] yang masih tersedia, berurutan sesuai saat dipilih. */
    fun seats(cat: TicketCategory): List<SeatItem> {
        if (!ownedBy(cat)) return emptyList()
        val byId = cat.seats.associateBy { it.id }
        return seatIdList.mapNotNull { byId[it] }.filter { !it.isSold }
    }

    fun seatIds(cat: TicketCategory): Set<String> = seats(cat).mapTo(LinkedHashSet()) { it.id }

    fun quantity(cat: TicketCategory): Int = if (ownedBy(cat)) qty.coerceIn(1, maxQuantity(cat).coerceAtLeast(1)) else 1

    fun unitIds(cat: TicketCategory): Set<String> {
        if (!ownedBy(cat)) return emptySet()
        val free = cat.tableUnits.filter { !it.isSold }.map { it.id }.toSet()
        return unitIdList.filterTo(LinkedHashSet()) { it in free }
    }

    /** Ketuk kursi: pilih bila tersedia dan belum penuh, batalkan bila sudah terpilih. */
    fun toggleSeat(cat: TicketCategory, seat: SeatItem): Boolean {
        if (seat.isSold || seat !in cat.seats) return false
        claim(cat)
        val current = seats(cat).map { it.id }
        seatIdList = when {
            seat.id in current -> current - seat.id
            current.size < MAX_SEATS -> current + seat.id
            else -> return false
        }
        return true
    }

    fun setQuantity(cat: TicketCategory, value: Int) {
        claim(cat)
        qty = value.coerceIn(1, maxQuantity(cat).coerceAtLeast(1))
    }

    fun toggleUnit(cat: TicketCategory, unitId: String) {
        val unit = cat.tableUnits.find { it.id == unitId } ?: return
        if (unit.isSold) return
        claim(cat)
        val current = unitIds(cat)
        unitIdList = (if (unitId in current) current - unitId else current + unitId).toList()
    }

    /** Jumlah tiket yang akan dipesan dari pilihan saat ini (0 = belum lengkap). */
    fun count(cat: TicketCategory): Int = when {
        cat.isSoldOut -> 0
        cat.unitType == TicketUnitType.SELF_SELECTED_SEAT -> seats(cat).size
        cat.unitType == TicketUnitType.TABLE_OR_SESSION -> unitIds(cat).size
        else -> quantity(cat)
    }

    fun total(cat: TicketCategory): Long = cat.price * count(cat)

    /**
     * Draf pesanan untuk Ringkasan, atau null bila pilihan belum lengkap / acara tidak bisa dipesan.
     * [assignSeats] dipanggil hanya untuk zona yang kursinya ditetapkan sistem.
     */
    fun draft(concert: Concert, cat: TicketCategory, assignSeats: (Int) -> List<String>): OrderDraft? {
        if (!concert.isOrderable || cat !in concert.categories) return null
        val n = count(cat)
        if (n <= 0) return null
        return when (cat.unitType) {
            TicketUnitType.SELF_SELECTED_SEAT ->
                OrderDraft(concert.id, cat.id, selectedSeatIds = seats(cat).map { it.id }, quantity = n)
            TicketUnitType.TABLE_OR_SESSION ->
                OrderDraft(concert.id, cat.id, selectedUnitIds = unitIds(cat).toList(), quantity = n)
            TicketUnitType.SYSTEM_ASSIGNED_SEAT ->
                OrderDraft(concert.id, cat.id, assignedSeatLabels = assignSeats(n), quantity = n)
            TicketUnitType.STANDING_OR_FREE ->
                OrderDraft(concert.id, cat.id, quantity = n)
        }
    }

    companion object {
        const val MAX_SEATS = 6
        const val MAX_QUANTITY = 8

        fun maxQuantity(cat: TicketCategory): Int = minOf(MAX_QUANTITY, cat.remainingQuota)

        val Saver: Saver<VenuePick, Any> = listSaver(
            save = { listOf(it.categoryId.orEmpty(), it.seatIdList, it.qty, it.unitIdList) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                VenuePick(
                    categoryId = (it[0] as String).ifEmpty { null },
                    seatIds = it[1] as List<String>,
                    quantity = it[2] as Int,
                    unitIds = it[3] as List<String>
                )
            }
        )
    }
}
