package com.padunada.app

import com.padunada.app.model.StageConfig
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.components.ConcertArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConcertArtTest {

    @Test
    fun newBandsGetTheEmblemOfTheirGenre() {
        assertEquals(R.drawable.genre_pop_rock, ConcertArt.bandAvatar("band-baru", "Pop Rock"))
        assertEquals(R.drawable.genre_rock_alt, ConcertArt.bandAvatar("band-baru", "Rock Alternatif"))
        assertEquals(R.drawable.genre_kpop, ConcertArt.bandAvatar("band-baru", "K-Pop"))
        assertEquals(R.drawable.genre_indie_folk, ConcertArt.bandAvatar("band-baru", "Folk Alternatif"))
        assertNull(ConcertArt.bandAvatar("band-baru", "Gamelan"))
    }

    @Test
    fun seedBandsKeepTheirOwnEmblem() {
        assertEquals(R.drawable.avatar_langit_senja, ConcertArt.bandAvatar("langit-senja", "Folk Alternatif"))
        assertEquals(R.drawable.genre_pop_rock, ConcertArt.bandAvatar("sheila-on-7", "Pop Rock"))
    }

    @Test
    fun bannerMatchesVenueAndStage() {
        fun b(f: VenueFamily, s: StageConfig) = ConcertArt.venueBanner(f, s)
        // Panggung khusus memakai gambar khususnya.
        assertEquals(R.drawable.banner_stadium_360, b(VenueFamily.STADIUM, StageConfig.STAGE_360))
        assertEquals(R.drawable.banner_stadium_catwalk, b(VenueFamily.STADIUM, StageConfig.CATWALK_B_STAGE))
        assertEquals(R.drawable.banner_stadium_end, b(VenueFamily.STADIUM, StageConfig.END_STAGE))
        assertEquals(R.drawable.banner_arena_catwalk, b(VenueFamily.INDOOR_ARENA, StageConfig.CATWALK_B_STAGE))
        assertEquals(R.drawable.banner_arena_end, b(VenueFamily.INDOOR_ARENA, StageConfig.END_STAGE))
        assertEquals(R.drawable.banner_hall_catwalk, b(VenueFamily.HALL_CONVENTION, StageConfig.CATWALK_B_STAGE))
        assertEquals(R.drawable.banner_hall_end, b(VenueFamily.HALL_CONVENTION, StageConfig.END_STAGE))
        assertEquals(R.drawable.banner_multi_stage, b(VenueFamily.OPEN_FIELD, StageConfig.MULTI_STAGE))
        assertEquals(R.drawable.banner_open_field, b(VenueFamily.OPEN_FIELD, StageConfig.END_STAGE))
        // Keluarga venue lain: satu gambar per keluarga, apa pun panggungnya, dan semuanya berbeda.
        val perFamily = mapOf(
            VenueFamily.THEATER_AUDITORIUM to R.drawable.banner_theater_end,
            VenueFamily.BALLROOM_HOTEL to R.drawable.banner_ballroom,
            VenueFamily.CLUB_INTIMATE to R.drawable.banner_club,
            VenueFamily.PLAZA_PUBLIC to R.drawable.banner_plaza,
            VenueFamily.AMPHITHEATER_SLOPE to R.drawable.banner_amphitheater,
            VenueFamily.MULTI_STAGE to R.drawable.banner_multi_stage,
            VenueFamily.COASTAL_BEACH_CLUB to R.drawable.banner_beach_club,
            VenueFamily.MALL_ATRIUM to R.drawable.banner_mall_atrium
        )
        perFamily.forEach { (f, res) -> StageConfig.entries.forEach { s -> assertEquals("$f/$s", res, b(f, s)) } }
        // Setiap kombinasi seed memakai gambar yang ada (16 banner, tidak ada yang tak terpakai).
        val used = VenueFamily.entries.flatMap { f -> StageConfig.entries.map { s -> b(f, s) } }.toSet()
        assertEquals(16, used.size)
    }
}
