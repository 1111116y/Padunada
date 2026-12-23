package com.padunada.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.padunada.app.R
import com.padunada.app.model.StageConfig
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.VibrantOrange

/**
 * Ilustrasi hasil GPT Image (`res/drawable-nodpi`, lihat `docs/prompt-gambar-gpt-image.md`):
 * banner per jenis venue + konfigurasi panggung, dan avatar/emblem genre untuk band.
 */
object ConcertArt {

    /** Banner 8:3 untuk Pilihan Utama dan header Detail Konser. */
    @DrawableRes
    fun venueBanner(family: VenueFamily, stage: StageConfig): Int = when (family) {
        VenueFamily.STADIUM -> when (stage) {
            StageConfig.STAGE_360 -> R.drawable.banner_stadium_360
            StageConfig.CATWALK_B_STAGE -> R.drawable.banner_stadium_catwalk
            else -> R.drawable.banner_stadium_end
        }
        VenueFamily.INDOOR_ARENA -> when (stage) {
            StageConfig.STAGE_360 -> R.drawable.banner_stadium_360
            StageConfig.CATWALK_B_STAGE -> R.drawable.banner_arena_catwalk
            else -> R.drawable.banner_arena_end
        }
        VenueFamily.HALL_CONVENTION ->
            if (stage == StageConfig.CATWALK_B_STAGE) R.drawable.banner_hall_catwalk else R.drawable.banner_hall_end
        VenueFamily.THEATER_AUDITORIUM -> R.drawable.banner_theater_end
        VenueFamily.BALLROOM_HOTEL -> R.drawable.banner_ballroom
        VenueFamily.CLUB_INTIMATE -> R.drawable.banner_club
        VenueFamily.OPEN_FIELD ->
            if (stage == StageConfig.MULTI_STAGE) R.drawable.banner_multi_stage else R.drawable.banner_open_field
        VenueFamily.PLAZA_PUBLIC -> R.drawable.banner_plaza
        VenueFamily.AMPHITHEATER_SLOPE -> R.drawable.banner_amphitheater
        VenueFamily.MULTI_STAGE -> R.drawable.banner_multi_stage
        VenueFamily.COASTAL_BEACH_CLUB -> R.drawable.banner_beach_club
        VenueFamily.MALL_ATRIUM -> R.drawable.banner_mall_atrium
    }

    /**
     * Emblem band yang tidak punya foto di [CoverPhotos]. Band fiksi punya emblem sendiri; artis nyata memakai
     * emblem genre (foto dan logo tanpa lisensi bebas butuh izin). Band baru dari admin dicocokkan lewat teks genre; null = ikon cadangan.
     */
    @DrawableRes
    fun bandAvatar(bandId: String, genre: String = ""): Int? = when (bandId) {
        "paper-coast" -> R.drawable.avatar_paper_coast
        "langit-senja" -> R.drawable.avatar_langit_senja
        "sheila-on-7", "dmasiv", "5sos" -> R.drawable.genre_pop_rock
        "boynextdoor", "bts", "bigbang", "enhypen" -> R.drawable.genre_kpop
        "iu" -> R.drawable.genre_ballad
        "perunggu" -> R.drawable.genre_rock_alt
        "banda-neira" -> R.drawable.genre_indie_folk
        "maroon-5" -> R.drawable.genre_pop_funk
        "westlife" -> R.drawable.genre_vocal_pop
        else -> genreAvatar(genre)
    }

    @DrawableRes
    private fun genreAvatar(genre: String): Int? {
        val g = genre.lowercase()
        return when {
            "k-pop" in g || "kpop" in g -> R.drawable.genre_kpop
            "folk" in g || "indie" in g -> R.drawable.genre_indie_folk
            "funk" in g -> R.drawable.genre_pop_funk
            "ballad" in g -> R.drawable.genre_ballad
            "pop rock" in g || "pop-rock" in g -> R.drawable.genre_pop_rock
            "alt" in g || "rock" in g -> R.drawable.genre_rock_alt
            "vokal" in g || "vocal" in g -> R.drawable.genre_vocal_pop
            "pop" in g -> R.drawable.genre_pop_rock
            else -> null
        }
    }
}

/** Avatar bundar band; emblem digambar sedikit diperbesar agar bingkai lingkarannya pas di tepi. */
@Composable
fun BandAvatar(bandId: String, genre: String, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val res = ConcertArt.bandAvatar(bandId, genre)
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(DeepTeal),
        contentAlignment = Alignment.Center
    ) {
        if (res != null) {
            Image(
                painter = painterResource(res),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().scale(1.1f)
            )
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VibrantOrange)
        }
    }
}
