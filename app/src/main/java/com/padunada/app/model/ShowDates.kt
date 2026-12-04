package com.padunada.app.model

import java.time.LocalDate
import java.time.ZoneId

/**
 * Membaca tanggal pertunjukan dari label jadwal konser, mis. "12 Des 2026", "16–17 Jan 2027",
 * "26, 27, 29 Des 2026", atau "25 Des 2026–5 Jan 2027". Yang dipakai adalah hari pertunjukan terakhir.
 */
object ShowDates {
    /** Zona waktu jadwal konser Padunada. */
    val ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "may" to 5, "jun" to 6, "jul" to 7,
        "agu" to 8, "agt" to 8, "aug" to 8, "sep" to 9, "okt" to 10, "oct" to 10, "nov" to 11, "des" to 12, "dec" to 12
    )
    private val DATE = Regex("""(\d{1,2})\s+([A-Za-z]{3})[A-Za-z]*\.?\s+(\d{4})""")

    /** Hari pertunjukan terakhir, atau null bila label tidak bisa dibaca (konser tetap ditampilkan). */
    fun lastShowDate(dateLabel: String): LocalDate? {
        val m = DATE.findAll(dateLabel).lastOrNull() ?: return null
        val (day, mon, year) = m.destructured
        val month = MONTHS[mon.lowercase()] ?: return null
        return runCatching { LocalDate.of(year.toInt(), month, day.toInt()) }.getOrNull()
    }

    /** true bila seluruh jadwal pertunjukan sudah lewat (hari terakhirnya sebelum [today]). */
    fun isPast(dateLabel: String, today: LocalDate = LocalDate.now(ZONE)): Boolean =
        lastShowDate(dateLabel)?.isBefore(today) == true
}
