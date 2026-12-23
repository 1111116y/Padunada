package com.padunada.app

import com.padunada.app.data.seed.PadunadaSeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Teks untuk pembeli tidak boleh menyebut penjual tiket lain; nama kanal hanya catatan internal admin. */
class SellerNamesTest {
    private val sellers = PadunadaSeedData.concerts
        .flatMap { it.officialChannel.split("/") }
        .map { it.trim().lowercase() }
        // "Situs ..." dan "Pengumuman ..." menunjuk penyelenggara/promotor, bukan penjual tiket.
        .filter { it.isNotBlank() && !it.startsWith("situs") && !it.startsWith("pengumuman") && it != "jkt48" }
        .toSet() + setOf("tiket.com", "traveloka", "loket", "infokonser", "ticketmaster")

    @Test
    fun buyerTextsNeverNameAnotherSeller() {
        assertTrue(sellers.toString(), sellers.containsAll(listOf("megatix", "artatix", "kiostix", "goers")))
        val hits = PadunadaSeedData.concerts.filter { !it.id.startsWith("admin-") }.flatMap { c ->
            listOfNotNull(c.statusNote, c.officialGuidance, c.ticketDataNotice).flatMap { text ->
                sellers.filter { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(text.lowercase()) }
                    .map { "${c.id}: $it <- $text" }
            }
        }
        assertEquals(emptyList<String>(), hits)
    }
}
