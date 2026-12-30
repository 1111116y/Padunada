package com.padunada.app.ui.components.venue3d

/** Warna panggung satu konser: dari gelap (atas layar) sampai cahaya matahari di tengah layar. */
data class ShowTheme(val deep: Rgb, val mid: Rgb, val hot: Rgb, val sun: Rgb)

/**
 * Palet cahaya dan teks layar LED untuk mode 3D. Warnanya sama dengan `tools/blender/pov_themes.json`
 * supaya cahaya dan gambar layar LED terasa satu konser. Konser tanpa palet khusus memakai palet cadangan tetap.
 */
object ShowThemes {
    private fun t(deep: Long, mid: Long, hot: Long, sun: Long) = ShowTheme(Rgb.hex(deep), Rgb.hex(mid), Rgb.hex(hot), Rgb.hex(sun))

    private val byConcert = mapOf(
        "5sos-everyones-a-star" to t(0x1E1259, 0x7A1FA8, 0xF2438F, 0xFFC27A),
        "admin-draft-sim-lereng" to t(0x10243F, 0x3C4F86, 0xE9744F, 0xFFD08A),
        "admin-val-sim-ballroom" to t(0x1C1033, 0x5B2A5E, 0xC8663F, 0xFFD79A),
        "bigbang-xx-cosmos" to t(0x080B33, 0x3323A3, 0xB23BE0, 0x8FE3FF),
        "boynextdoor-knock-on" to t(0x0D2A6B, 0x2C6BD1, 0xFF7E54, 0xFFE08A),
        "bts-arirang-gbk" to t(0x2A0B2E, 0x8E1B4A, 0xF0503C, 0xFFC98C),
        "deliwafa-surabaya" to t(0x2B0F57, 0xA02392, 0xFF5F7A, 0xFFD37A),
        "dmasiv-asia-home-run" to t(0x0A2540, 0x146C86, 0xF27A3A, 0xFFD48C),
        "enhypen-blood-saga" to t(0x17051A, 0x6A0A2C, 0xD4152F, 0xFF9C78),
        "jaga-irama-jambi" to t(0x0B2B3B, 0x1F7A6E, 0xF0883A, 0xFFE19A),
        "maroon5-jis" to t(0x26081F, 0x8A1436, 0xF05A35, 0xFFCB85),
        "prambanan-jazz-2027" to t(0x141248, 0x4C2F93, 0xE2715A, 0xFFD992),
        "ruang-berpesta-sleman" to t(0x1B0F4F, 0xC0268A, 0xFF6B4A, 0xFFE27A),
        "savaya-nye-bali" to t(0x0E2150, 0xA5317F, 0xFF7450, 0xFFE0A0),
        "so7-makassar" to t(0x0C2C4F, 0x1D7FA0, 0xF48B3C, 0xFFE48F),
        "sore-di-jogja" to t(0x2A1A4C, 0xA33F62, 0xF58043, 0xFFD98A),
        "sudden-gig-bengkel" to t(0x120A20, 0x7A1440, 0xF2452E, 0xFFB46B),
        "westlife-25-gbk" to t(0x0B1650, 0x3148B8, 0xC763C9, 0xFFDFA0)
    )

    private val fallback = listOf(
        t(0x1E1259, 0x7A1FA8, 0xF2438F, 0xFFC27A),
        t(0x0A2540, 0x146C86, 0xF27A3A, 0xFFD48C),
        t(0x2A1A4C, 0xA33F62, 0xF58043, 0xFFD98A),
        t(0x0B1650, 0x3148B8, 0xC763C9, 0xFFDFA0)
    )

    fun of(concertId: String): ShowTheme =
        byConcert[concertId] ?: fallback[Math.floorMod(concertId.hashCode(), fallback.size)]

    /** Judul konser untuk layar: bagian sebelum " - " jadi teks besar, sisanya teks kecil. */
    fun screenText(title: String): Pair<String, String> {
        val clean = title.replace(Regex("\\s*\\(.*?\\)"), "").trim()
        val parts = clean.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        return parts[0].trim().uppercase() to parts.getOrElse(1) { "" }.trim().uppercase()
    }
}

/** Sumber cahaya panggung untuk shader: titik tengah layar dan lebar panggung (m). */
data class StageGlow(val center: Vec3, val size: Float)

/** Layar LED utama yang menghadap +z, untuk pantulannya di lantai; [crop] = u0, v0, u1, v1 pada gambar layar. */
class StageScreen(val center: Vec3, val halfWidth: Float, val halfHeight: Float, val crop: FloatArray)
