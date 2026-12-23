package com.padunada.app

import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.ui.components.CoverPhotos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPhotosTest {
    /** Lisensi Creative Commons mewajibkan nama pembuat, tautan lisensi, sumber, dan keterangan perubahan. */
    @Test
    fun everyCoverPhotoCarriesItsAttribution() {
        assertTrue(CoverPhotos.all.isNotEmpty())
        CoverPhotos.all.forEach { p ->
            assertTrue(p.subject, p.author.isNotBlank() && p.license.startsWith("CC"))
            assertTrue(p.subject, p.licenseUrl.startsWith("https://creativecommons.org/licenses/"))
            assertTrue(p.subject, p.sourceUrl.startsWith("https://commons.wikimedia.org/wiki/File:"))
            assertTrue(p.notice, listOf(p.author, p.license, p.licenseUrl, p.sourceUrl, "Perubahan").all { it in p.notice })
        }
    }

    @Test
    fun shareAlikePhotosPassTheirLicenseOn() {
        CoverPhotos.all.forEach { p ->
            assertEquals(p.subject, "-SA" in p.license, "Versi ubahan ini juga berlisensi ${p.license}" in p.notice)
            val kind = if ("-SA" in p.license) "by-sa" else "by"
            assertEquals(p.subject, "https://creativecommons.org/licenses/$kind/${p.license.takeLast(3)}", p.licenseUrl)
        }
    }

    @Test
    fun eachCoverBelongsToItsOwnConcert() {
        val covers = PadunadaSeedData.concerts.filter { it.artistIds.size == 1 }
            .mapNotNull { c -> CoverPhotos.of(c)?.let { c.artistIds.single() to it } }.toMap()
        assertEquals(
            setOf("sheila-on-7", "boynextdoor", "5sos", "bts", "bigbang", "enhypen", "iu", "westlife", "maroon-5"),
            covers.keys
        )
        val names = PadunadaSeedData.bands.associate { it.id to it.name }
        covers.forEach { (id, p) -> assertTrue("$id: ${p.subject}", names.getValue(id).lowercase() in p.subject.lowercase()) }
    }

    @Test
    fun otherConcertsShowTheirHeadliner() {
        val covers = PadunadaSeedData.concerts.filter { it.artistIds.size != 1 }
            .mapNotNull { c -> CoverPhotos.of(c)?.let { c to it } }
        assertEquals(
            setOf(
                "nct-wish-face-our-wish", "the-script-jkt-2027", "m2m-two-tour-jkt",
                "sienna-spiro-jkt", "lalala-fest-2027", "savaya-nye-bali", "ruang-berpesta-sleman"
            ),
            covers.map { it.first.id }.toSet()
        )
        covers.forEach { (c, p) ->
            val headliner = c.artistNamesDisplay.substringBefore(",").trim()
            assertTrue("${c.id}: ${p.subject}", headliner in p.subject)
        }
    }

    @Test
    fun everyPhotoIsUsedAndNoneIsShared() {
        val shown = PadunadaSeedData.concerts.mapNotNull { CoverPhotos.of(it)?.image }.toSet()
        assertEquals(CoverPhotos.all.size, CoverPhotos.all.map { it.image }.toSet().size)
        assertEquals(CoverPhotos.all.map { it.image }.toSet(), shown)
    }

    @Test
    fun bandDirectoryShowsRealPhotos() {
        val bands = PadunadaSeedData.bands
        val shown = bands.filter { CoverPhotos.of(it) != null }.map { it.id }.toSet()
        // Dua band fiksi tidak punya foto; D'MASIV dan Banda Neira belum punya foto bebas yang layak.
        assertEquals(setOf("paper-coast", "langit-senja", "dmasiv", "banda-neira"), bands.map { it.id }.toSet() - shown)
        bands.forEach { b -> CoverPhotos.of(b)?.let { assertTrue("${b.id}: ${it.subject}", b.name.lowercase() in it.subject.lowercase()) } }
        // Solois tampil dari dekat, dari foto yang sama dengan sampulnya.
        assertEquals(R.drawable.band_iu, CoverPhotos.of(bands.first { it.id == "iu" })!!.bandImage)
    }

    @Test
    fun onlySingleArtistConcertsUseAnArtistPhoto() {
        val maroon = PadunadaSeedData.concerts.first { it.id == "maroon5-jis" }
        assertNotNull(CoverPhotos.of(maroon))
        assertEquals("Justin Higuchi", CoverPhotos.of(maroon)!!.author)
        assertNull(CoverPhotos.of(maroon.copy(artistIds = maroon.artistIds + "bts")))
        assertNull(CoverPhotos.of(maroon.copy(artistIds = emptyList())))
    }
}
