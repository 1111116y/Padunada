package com.padunada.app.ui.components

import androidx.annotation.DrawableRes
import com.padunada.app.R
import com.padunada.app.model.Band
import com.padunada.app.model.Concert

/**
 * Foto sampul artis nyata. Hanya foto berlisensi bebas yang boleh masuk ke sini, dan pembuatnya wajib dicantumkan:
 * [notice] ditampilkan di dialog "Lisensi sumber terbuka" (Akun). [bandImage] adalah potongan lebih dekat dari foto
 * yang sama untuk daftar band, supaya wajahnya terlihat.
 */
class CoverPhoto(
    @DrawableRes val image: Int,
    val subject: String,
    val author: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val year: Int,
    val changes: String = "dipotong dan diperkecil",
    @DrawableRes val bandImage: Int = image
) {
    val notice: String get() = "$subject ($year) oleh $author\n$license - $licenseUrl\nSumber: $sourceUrl\nPerubahan: $changes." +
        // ShareAlike: hasil ubahan wajib dibagikan dengan lisensi yang sama.
        if ("-SA" in license) " Versi ubahan ini juga berlisensi $license." else ""
}

object CoverPhotos {
    /**
     * Fotonya harus memuat formasi yang sekarang. Yang sengaja belum ada: N.Flying (foto bebasnya formasi lama),
     * D'MASIV dan Prambanan Jazz (gambar di Commons milik label/promotor, lisensi bebasnya diragukan),
     * Nancy Ajram (foto bebasnya memuat anak-anak penggemar), dan Banda Neira (foto bebasnya formasi 2013).
     */
    private val byArtist = mapOf(
        "sheila-on-7" to CoverPhoto(
            image = R.drawable.cover_sheila_on_7,
            subject = "Kolase Sheila on 7",
            author = "Mas Agung Wilis Yudha Baskoro, kolase oleh AnsyahF",
            license = "CC BY 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Sheila_on_7.jpg",
            year = 2020,
            changes = "dipotong, disusun ulang, dan diubah ukurannya",
            bandImage = R.drawable.band_sheila_on_7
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
        "enhypen" to CoverPhoto(
            image = R.drawable.cover_enhypen,
            subject = "ENHYPEN di Bandara Incheon",
            author = "K-POPIT",
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Enhypen,_June_2026.jpg",
            year = 2026
        ),
        "iu" to CoverPhoto(
            image = R.drawable.cover_iu,
            subject = "IU di konser The Golden Hour, Seoul",
            author = "Selfiepod",
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:IU_at_The_Golden_Hour_concert_in_Seoul,_18_September_2022_02.jpg",
            year = 2022,
            bandImage = R.drawable.band_iu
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

    /** Penampil utama, dicocokkan dengan nama pertama di daftar penampil (huruf kecil). */
    private val byHeadliner = mapOf(
        "perunggu" to CoverPhoto(
            image = R.drawable.cover_perunggu,
            subject = "Perunggu di Synchronize Fest, Jakarta",
            author = "David Wadie Fisher-Freberg",
            license = "CC BY-SA 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Perunggu_at_Synchronize_Fest,_October_2025.jpg",
            year = 2025
        ),
        "nct wish" to CoverPhoto(
            image = R.drawable.cover_nct_wish,
            subject = "NCT WISH di mini fan meeting, Seoul",
            author = "아이도루러브 (blog.naver.com/idollove89)",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:NCTWish-240316.jpg",
            year = 2024
        ),
        "the script" to CoverPhoto(
            image = R.drawable.cover_the_script,
            subject = "The Script di Sydney",
            author = "Avatar5991",
            license = "CC BY-SA 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:The_Script_in_Sydney_2025.jpg",
            year = 2025
        ),
        "m2m" to CoverPhoto(
            image = R.drawable.cover_m2m,
            subject = "Kolase M2M: Marion Raven 2007 dan Marit Larsen",
            author = "Martijn van de Streek (Marit Larsen) dan Maxker89 (Marion Raven)",
            license = "CC BY-SA 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Marit_Larsen_and_Marion_Raven.jpg",
            year = 2009
        ),
        "sienna spiro" to CoverPhoto(
            image = R.drawable.cover_sienna_spiro,
            subject = "Sienna Spiro di Bergenfest",
            author = "Løken",
            license = "CC BY-SA 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Sienna_Spiro_6.jpg",
            year = 2026
        ),
        "olivia dean" to CoverPhoto(
            image = R.drawable.cover_olivia_dean,
            subject = "Olivia Dean di BST Hyde Park, London",
            author = "Raph_PH",
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Olivia_Dean_-_Sabrina_Carpenter_at_BST_Hyde_Park_-_20250706_-_107.jpg",
            year = 2025
        ),
        "carl cox" to CoverPhoto(
            image = R.drawable.cover_carl_cox,
            subject = "Carl Cox di Amsterdam Dance Event",
            author = "Sergey Kozak",
            license = "CC BY 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by/2.0",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Carl_Cox_@_ADE_2012.jpg",
            year = 2012
        )
    )

    val all: Collection<CoverPhoto> get() = byArtist.values + byHeadliner.values

    /**
     * Foto artis untuk konser satu band, atau foto penampil utamanya. Bila belum ada foto bebas, hasilnya null dan
     * yang tampil adalah ilustrasi venue.
     */
    fun of(concert: Concert): CoverPhoto? =
        concert.artistIds.singleOrNull()?.let(byArtist::get)
            ?: byHeadliner[concert.artistNamesDisplay.substringBefore(",").trim().lowercase()]

    /** Foto untuk daftar dan profil band; null berarti yang tampil adalah emblemnya. */
    fun of(band: Band): CoverPhoto? = byArtist[band.id] ?: byHeadliner[band.name.trim().lowercase()]
}
