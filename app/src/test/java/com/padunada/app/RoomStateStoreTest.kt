package com.padunada.app

import com.padunada.app.data.FileStateStore
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.data.PadunadaSnapshot
import com.padunada.app.data.local.ListConverters
import com.padunada.app.data.local.RoomStateStore
import com.padunada.app.data.local.TicketOrderDao
import com.padunada.app.data.local.TicketOrderEntity
import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.data.snapshotJson
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.PaymentStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Aturan penyimpanan pesanan di tabel. SQL-nya sendiri diperiksa Room saat kompilasi. */
class RoomStateStoreTest {
    private class FakeDao : TicketOrderDao {
        val rows = linkedMapOf<String, TicketOrderEntity>()
        var written = emptyList<String>()
        var broken = false

        override fun getAll(): List<TicketOrderEntity> {
            check(!broken) { "database rusak" }
            return rows.values.sortedByDescending { it.sortIndex }
        }

        override fun upsert(orders: List<TicketOrderEntity>) {
            written = orders.map { it.order.orderCode }
            orders.forEach { rows[it.order.orderCode] = it }
        }

        override fun delete(orders: List<TicketOrderEntity>) = orders.forEach { rows.remove(it.order.orderCode) }
    }

    private val dir: File = Files.createTempDirectory("padunada").toFile()
    private val file = File(dir, "padunada-state.json")
    private val dao = FakeDao()
    private val store = RoomStateStore(dao, FileStateStore(file))
    private val draft = OrderDraft(concertId = "sore-di-jogja", categoryId = "sdj-vip-tribun", selectedSeatIds = listOf("B-08"))

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun fileContent(): PadunadaSnapshot = snapshotJson.decodeFromString(PadunadaSnapshot.serializer(), file.readText())

    @Test
    fun ordersLiveInTheTableAndSurviveRestart() {
        val first = PadunadaRepository(store)
        val order = first.confirmSimulatedOrder(draft)!!
        assertTrue(first.submitPaymentProof(order.orderCode, "Raka Pratama", 250_000L, "TRF-1"))

        val second = PadunadaRepository(store)
        assertEquals(first.orders.value, second.orders.value)
        assertEquals(PaymentStatus.AWAITING_VALIDATION, dao.rows.getValue(order.orderCode).order.paymentStatus)
        assertTrue(fileContent().orders.isEmpty())
        assertTrue(fileContent().ordersInDatabase)
    }

    @Test
    fun onlyChangedRowsAreWritten() {
        val repo = PadunadaRepository(store)
        val order = repo.confirmSimulatedOrder(draft)!!
        store.load()    // menunggu simpanan di thread latar selesai
        repo.submitPaymentProof(order.orderCode, "Raka Pratama", 250_000L, "TRF-1")
        store.load()
        assertEquals(listOf(order.orderCode), dao.written)
        val next = repo.confirmSimulatedOrder(draft.copy(selectedSeatIds = listOf("B-09")))!!
        store.load()
        assertEquals(listOf(next.orderCode), dao.written)
        assertEquals(next.orderCode, dao.getAll().first().order.orderCode)
    }

    @Test
    fun ordersFromTheOldFileMoveIntoTheTable() {
        val orders = PadunadaSeedData.initialOrders.map { it.copy(buyerName = "Pembeli Lama") }
        val old = PadunadaSnapshot(
            concerts = PadunadaSeedData.concerts, bands = PadunadaSeedData.bands, orders = orders,
            reports = emptyList(), orderCounter = 260003, reportCounter = 3, seedVersion = PadunadaSeedData.SEED_VERSION
        )
        file.writeText(snapshotJson.encodeToString(PadunadaSnapshot.serializer(), old))

        assertEquals(orders, store.load()!!.orders)
        assertEquals(orders, dao.getAll().map { it.order })
        assertTrue(fileContent().ordersInDatabase)
        // Pembacaan berikutnya memakai tabel, bukan file.
        assertEquals(orders, store.load()!!.orders)
    }

    @Test
    fun deletedOrdersLeaveTheTable() {
        val repo = PadunadaRepository(store)
        val order = repo.confirmSimulatedOrder(draft)!!
        store.load()
        assertNotNull(dao.rows[order.orderCode])
        repo.resetDemoData()
        store.load()
        assertNull(dao.rows[order.orderCode])
        assertEquals(PadunadaSeedData.initialOrders.map { it.orderCode }, dao.getAll().map { it.order.orderCode })
    }

    @Test
    fun ordersAreBackedUpWhenTheStateFileIsBroken() {
        val order = PadunadaRepository(store).confirmSimulatedOrder(draft)!!
        store.load()
        file.writeText("{ rusak")
        assertNull(store.load())
        val backup = dir.listFiles()!!.single { it.name.startsWith("padunada-orders.json.bak-") }
        assertTrue(backup.readText().contains(order.orderCode))
    }

    @Test
    fun nothingIsOverwrittenWhenTheTableCannotBeRead() {
        PadunadaRepository(store).confirmSimulatedOrder(draft)!!
        store.load()
        val rows = dao.rows.toMap()
        val content = file.readText()

        dao.broken = true
        val reopened = RoomStateStore(dao, FileStateStore(file))
        val repo = PadunadaRepository(reopened)
        dao.broken = false
        repo.resetDemoData()
        store.load()    // antrean thread latar sama untuk semua instance
        assertEquals(rows, dao.rows.toMap())
        assertEquals(content, file.readText())
    }

    @Test
    fun orderCodesNeverRepeatACodeAlreadyInTheTable() {
        val order = PadunadaRepository(store).confirmSimulatedOrder(draft)!!
        val stale = store.load()!!.copy(orderCounter = 260003)
        store.save(stale)
        val next = PadunadaRepository(store).confirmSimulatedOrder(draft.copy(selectedSeatIds = listOf("B-09")))!!
        assertFalse(next.orderCode == order.orderCode)
    }

    @Test
    fun listColumnsKeepSpecialCharacters() {
        val labels = listOf("Festival • Subzona A (2 tiket)", "koma, \"kutip\" [siku]", "")
        val converters = ListConverters()
        assertEquals(labels, converters.toList(converters.fromList(labels)))
        assertEquals(emptyList<String>(), converters.toList(converters.fromList(emptyList())))
    }
}
