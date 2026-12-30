package com.padunada.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.padunada.app.model.Concert

/**
 * Lokasi Google Maps yang spesifik untuk tiap venue. Setiap kueri sudah dicek di aplikasi Google Maps
 * agar langsung membuka SATU tempat (bukan daftar hasil pencarian yang membingungkan).
 */
object VenueLocations {
    private val exact: List<Pair<(String) -> Boolean, String>> = listOf(
        { n: String -> n.equals("Stadion Utama GBK", true) || n.contains("Gelora Bung Karno", true) } to
            "Stadion Utama Gelora Bung Karno, Jl. Pintu Satu Senayan, Jakarta Pusat",
        { n: String -> n.contains("Jakarta International Stadium", true) } to
            "Jakarta International Stadium, Jl. RE Martadinata, Papanggo, Tanjung Priok, Jakarta Utara",
        { n: String -> n.equals("Indonesia Arena", true) } to
            "Indonesia Arena, Gelora Bung Karno, Senayan, Jakarta Pusat",
        { n: String -> n.contains("Tennis Indoor Senayan", true) } to
            "Tennis Indoor Senayan, Gelora Bung Karno, Jakarta Pusat",
        { n: String -> n.startsWith("ICE BSD", true) } to
            "Indonesia Convention Exhibition ICE BSD City, Tangerang",
        { n: String -> n.contains("Prambanan", true) } to
            "Candi Prambanan, Sleman, Yogyakarta",
        { n: String -> n.equals("Savaya", true) } to
            "Savaya Bali, Pecatu, Uluwatu",
        { n: String -> n.contains("Maguwoharjo", true) } to
            "Stadion Maguwoharjo, Sleman",
        { n: String -> n.contains("Jatim Expo", true) } to
            "Jatim Expo, Jl. Ahmad Yani, Surabaya",
        { n: String -> n.contains("Plasa Telkom", true) } to
            "Badminton Sport Centre Telkom, Makassar",
        { n: String -> n.contains("Bandara Lama", true) } to
            "Lapangan Bandara Lama Jambi",
        { n: String -> n.contains("Bengkel Space", true) } to
            "Bengkel Space SCBD Jakarta",
        { n: String -> n.equals("GBK City Park", true) } to
            "GBK City Park, Jl. Gerbang Pemuda, Jakarta Pusat",
        { n: String -> n.contains("GBK Basket", true) } to
            "GBK Basket Hall, Senayan",
        { n: String -> n.contains("Istora Senayan", true) } to
            "Istora Senayan, Jakarta",
        { n: String -> n.contains("JIExpo Convention", true) } to
            "JIExpo Convention Centre & Theatre, Kemayoran, Jakarta",
        { n: String -> n.contains("JIExpo", true) } to
            "JIExpo Kemayoran, Jakarta",
        { n: String -> n.contains("JNM Bloc", true) } to
            "JNM Bloc, Yogyakarta",
        { n: String -> n.contains("Grand Mahkota", true) } to
            "Grand Mahkota Hotel Pontianak",
        { n: String -> n.contains("Lokananta", true) } to
            "Lokananta, Surakarta",
        { n: String -> n.contains("Kridosono", true) } to
            "Stadion Kridosono, Yogyakarta",
        { n: String -> n.equals("PRPP", true) } to
            "PRPP Jawa Tengah, Semarang",
        { n: String -> n.contains("Grage City", true) } to
            "Grage City Hub Cirebon",
        { n: String -> n.contains("Aula Cendrawasih", true) } to
            "Gedung Aula Cendrawasih Dobo",
        { n: String -> n.contains("Lotte Grosir", true) } to
            "Lotte Grosir Medan",
        { n: String -> n.contains("SICC", true) } to
            "Sentul International Convention Center",
        { n: String -> n.contains("Graha UNESA", true) } to
            "Graha UNESA, Surabaya",
        { n: String -> n.contains("Jawa Pos Arena", true) } to
            "Jawa Pos Arena, Surabaya",
        { n: String -> n.contains("Phinisi Point", true) } to
            "Phinisi Point Makassar",
        { n: String -> n.equals("NICE", true) } to
            "NICE PIK 2 Lobby A",
        { n: String -> n.contains("Beach City International Stadium", true) } to
            "Beach City International Stadium, Ancol, Jakarta Utara",
        { n: String -> n.contains("Stadion Madya", true) } to
            "Stadion Madya Gelora Bung Karno, Jakarta Pusat",
        { n: String -> n.contains("Kasablanka Hall", true) } to
            "The Kasablanka Hall, Jakarta Selatan",
        { n: String -> n.contains("Uptown Park", true) } to
            "Uptown Park Summarecon Mall Serpong",
        { n: String -> n.contains("Gelora Sriwijaya", true) } to
            "Stadion Gelora Sriwijaya, Jakabaring, Palembang",
        { n: String -> n.contains("Taman Mini", true) } to
            "Taman Mini Indonesia Indah, Jakarta Timur",
        { n: String -> n.contains("Transera Waterpark", true) } to
            "Transera Waterpark, Harapan Indah, Bekasi",
        { n: String -> n.contains("Lanud Wiriadinata", true) } to
            "Lanud Wiriadinata, Tasikmalaya"
    )

    /** true bila venue punya lokasi tepat yang sudah dicek (bukan pencarian "nama, kota"). */
    fun hasExactLocation(concert: Concert): Boolean {
        val name = concert.venueName.trim()
        return exact.any { (matches, _) -> matches(name) }
    }

    /**
     * Kueri Maps untuk konser ini; null bila venue tidak ada di dunia nyata (acara simulasi) atau belum
     * tercantum. Venue baru dari admin yang belum ada di daftar memakai "nama venue, kota".
     */
    fun mapsQuery(concert: Concert): String? {
        val name = concert.venueName.trim()
        if (concert.isSimulationEvent || name.isEmpty() || name.contains("belum tercantum", true) || name.contains("(Simulasi)", true)) {
            return null
        }
        return exact.firstOrNull { (matches, _) -> matches(name) }?.second
            ?: listOf(name, concert.city.trim()).filter { it.isNotEmpty() }.joinToString(", ")
    }
}

/**
 * Buka lokasi di Google Maps: aplikasi Google Maps bila terpasang, atau peramban bila tidak.
 */
object MapsLauncher {
    private const val MAPS_PACKAGE = "com.google.android.apps.maps"

    fun searchUri(query: String): Uri =
        Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query))

    fun open(context: Context, query: String) {
        val uri = searchUri(query)
        val maps = Intent(Intent.ACTION_VIEW, uri).setPackage(MAPS_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(maps)
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "Tidak ada aplikasi peta atau peramban untuk membuka lokasi.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
