package com.padunada.app

import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.ShowDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ShowDatesTest {
    @Test
    fun readsTheLastShowDayFromEveryLabelFormat() {
        assertEquals(LocalDate.of(2026, 12, 12), ShowDates.lastShowDate("12 Des 2026"))
        assertEquals(LocalDate.of(2026, 12, 12), ShowDates.lastShowDate("12 Des 2026 • 19.30 WIB"))
        assertEquals(LocalDate.of(2027, 1, 17), ShowDates.lastShowDate("16–17 Jan 2027"))
        assertEquals(LocalDate.of(2026, 12, 29), ShowDates.lastShowDate("26, 27, 29 Des 2026"))
        assertEquals(LocalDate.of(2027, 1, 5), ShowDates.lastShowDate("25 Des 2026–5 Jan 2027"))
        assertEquals(LocalDate.of(2027, 5, 9), ShowDates.lastShowDate("8–9 Mei 2027"))
        assertEquals(LocalDate.of(2024, 8, 10), ShowDates.lastShowDate("10 Agu 2024"))
        assertEquals(LocalDate.of(2026, 10, 3), ShowDates.lastShowDate("3 Oktober 2026"))
        assertNull(ShowDates.lastShowDate("Tanggal menyusul"))
    }

    @Test
    fun showDisappearsOnlyAfterItsLastDay() {
        val today = LocalDate.of(2026, 12, 4)
        assertTrue(ShowDates.isPast("3 Des 2026", today))
        assertFalse("hari pertunjukan masih tampil", ShowDates.isPast("4 Des 2026", today))
        assertFalse("jadwal beberapa hari tampil sampai hari terakhir", ShowDates.isPast("3–5 Des 2026", today))
        assertFalse("label tak terbaca tetap tampil", ShowDates.isPast("Tanggal menyusul", today))
    }

    @Test
    fun everySeedConcertDateIsReadable() {
        PadunadaSeedData.concerts.forEach { assertNotNull(it.dateLabel, ShowDates.lastShowDate(it.dateLabel)) }
    }
}
