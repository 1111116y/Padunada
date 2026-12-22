package com.padunada.app.ui.components

import androidx.annotation.DrawableRes
import com.padunada.app.R
import com.padunada.app.model.Concert

/**
 * Foto sampul artis nyata. Hanya foto berlisensi bebas yang boleh masuk ke sini, dan pembuatnya wajib dicantumkan:
 * [notice] ditampilkan di dialog "Lisensi sumber terbuka" (Akun).
 */
class CoverPhoto(
    @DrawableRes val image: Int,
    val subject: String,
    val author: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val year: Int,
    val changes: String = "dipotong dan diperkecil"
) {
    val notice: String get() = "$subject ($year) oleh $author\n$license - $licenseUrl\nSumber: $sourceUrl\nPerubahan: $changes." +
        // ShareAlike: hasil ubahan wajib dibagikan dengan lisensi yang sama.
        if ("-SA" in license) " Versi ubahan ini juga berlisensi $license." else ""
}

object CoverPhotos {
    /**
     * Fotonya harus memuat formasi yang sekarang. ENHYPEN dan D'MASIV sengaja belum ada: foto bebas ENHYPEN masih
     * bertujuh, dan gambar D'MASIV di Commons adalah sampul album label, jadi lisensi bebasnya diragukan.
     */
    private val byArtist = mapOf(
        "sheila-on-7" to CoverPhoto(
            image = R.drawable.cover_sheila_on_7,
            subject = "Kolase Sheila on 7",
            author = "Mas Agung Wilis Yudha Baskoro, kolase oleh AnsyahF",
            license = "CC BY 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Sheila_on_7.jpg",
            year = 2020
        ),
        "boynextdoor" to CoverPhoto(
            image = R.drawable.cover_boynextdoor,
            subject = "BOYNEXTDOOR di Golden Disc Awards",
            author = "티비텐 TV10",
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:2026-01-16_BOYNEXTDOOR_at_Golden_Disc_Awards_04.png",
            year = 2026
        ),
        "5sos" to CoverPhoto(
            image = R.drawable.cover_5sos,
            subject = "5 Seconds of Summer di B96 Summer Bash",
            author = "Alex Goykhman",
            license = "CC BY-SA 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:GOYK9566-5SOS.jpg",
            year = 2018
        ),
        "bts" to CoverPhoto(
            image = R.drawable.cover_bts,
            subject = "BTS di Las Vegas",
            author = "Dispatch",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:BTS_during_a_photoshoot_for_Korea_Dispatch_in_Las_Vegas,_May_2019_02.jpg",
            year = 2019
        ),
        "bigbang" to CoverPhoto(
            image = R.drawable.cover_bigbang,
            subject = "BIGBANG",
            author = "Korea.net / Korean Culture and Information Service",
            license = "CC BY-SA 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:BIGBANG_2011_(current_members_since_2023).jpg",
            year = 2011,
            changes = "dipotong, diperbesar, dan latar putihnya diperlebar"
        ),
        "iu" to CoverPhoto(
            image = R.drawable.cover_iu,
            subject = "IU di konser The Golden Hour, Seoul",
            author = "Selfiepod",
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:IU_at_The_Golden_Hour_concert_in_Seoul,_18_September_2022_02.jpg",
            year = 2022
        ),
        "westlife" to CoverPhoto(
            image = R.drawable.cover_westlife,
            subject = "Westlife",
            author = "Warner Music New Zealand",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Westlife_2021_Warner_Music_New_Zealand.png",
            year = 2021
        ),
        "maroon-5" to CoverPhoto(
            image = R.drawable.cover_maroon_5,
            subject = "Maroon 5 di Airbnb Open Spotlight",
            author = "Justin Higuchi",
            license = "CC BY 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Maroon_5_2016.jpg",
            year = 2016
        )
    )

    val all: Collection<CoverPhoto> get() = byArtist.values

    /** Foto untuk konser satu artis; festival dan artis tanpa foto bebas memakai ilustrasi venue (null). */
    fun of(concert: Concert): CoverPhoto? = concert.artistIds.singleOrNull()?.let(byArtist::get)
}
