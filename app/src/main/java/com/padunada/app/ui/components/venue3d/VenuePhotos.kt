package com.padunada.app.ui.components.venue3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.padunada.app.model.Concert
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Foto fotorealistis venue hasil render Blender Cycles (`tools/blender/photo_render.py`), disimpan di
 * `assets/venue_photos/<concertId>/`: `overview.webp`, `zone_<categoryId>.webp`, `pano_<categoryId>.webp`
 * dan `meta.json`. `meta.json` menyimpan pose kamera yang benar-benar dipakai saat render, sehingga pin zona
 * dan titik kursi diproyeksikan ke atas foto dengan [Projector] yang sama persis.
 */
object VenuePhotos {
    const val PHOTO_WIDTH = 1080
    const val PHOTO_HEIGHT = 2340
    const val PANO_WIDTH = 4096
    private const val DIR = "venue_photos"

    @Serializable
    data class V(val x: Float, val y: Float, val z: Float) {
        fun toVec() = Vec3(x, y, z)
    }

    @Serializable
    data class Pose(val eye: V, val target: V, val fov: Float) {
        fun toCamera() = CameraPose(eye.toVec(), target.toVec(), fov)
    }

    @Serializable
    data class Zone(val id: String, val name: String = "", val focus: Pose, val pov: Pose, val panoEye: V? = null)

    @Serializable
    data class Meta(
        val concertId: String,
        val layoutHash: String,
        val photoWidth: Int = PHOTO_WIDTH,
        val photoHeight: Int = PHOTO_HEIGHT,
        val overview: Pose,
        val zones: List<Zone>
    )

    /** Set foto satu konser yang cocok dengan denahnya saat ini. */
    class PhotoSet(val meta: Meta) {
        val width get() = meta.photoWidth.toFloat()
        val height get() = meta.photoHeight.toFloat()
        fun zone(categoryId: String): Zone? = meta.zones.find { it.id == categoryId }
        fun overviewPath() = "$DIR/${meta.concertId}/overview.webp"
        fun zonePath(categoryId: String) = "$DIR/${meta.concertId}/zone_$categoryId.webp"
        fun panoPath(categoryId: String) = "$DIR/${meta.concertId}/pano_$categoryId.webp"
    }

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Muat meta foto bila ada, cocok sidik denahnya, dan setiap kategori punya foto zona. Null = pakai mode 3D
     * (konser baru dari admin, atau denah yang diubah setelah foto dirender).
     */
    fun load(context: Context, concert: Concert): PhotoSet? = runCatching {
        val text = context.assets.open("$DIR/${concert.id}/meta.json").bufferedReader().use { it.readText() }
        val meta = json.decodeFromString(Meta.serializer(), text)
        if (meta.layoutHash != layoutHash(concert)) return null
        if (concert.categories.any { c -> meta.zones.none { it.id == c.id } }) return null
        PhotoSet(meta)
    }.getOrNull()

    /**
     * Zona [categoryId] punya pratinjau pandangan bila set foto konsernya cocok dengan denah dan berkas
     * panorama 360° zona itu ada. Baca aset: panggil di luar thread utama.
     */
    fun hasPreview(context: Context, concert: Concert, categoryId: String): Boolean {
        val set = load(context, concert) ?: return false
        if (set.zone(categoryId) == null) return false
        return runCatching { context.assets.open(set.panoPath(categoryId)).close(); true }.getOrDefault(false)
    }

    /** Dekode foto dari aset; [maxWidth] menurunkan resolusi bila perlu (mis. batas tekstur GL). */
    fun bitmap(context: Context, path: String, maxWidth: Int = Int.MAX_VALUE): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()

    /**
     * Sidik denah yang menentukan isi foto (keluarga venue, panggung, zona, kursi). Bila admin mengubah
     * denah setelah foto dirender, sidiknya berbeda dan aplikasi kembali memakai mode 3D.
     */
    fun layoutHash(concert: Concert): String {
        val sb = StringBuilder()
        sb.append(concert.venueFamily.name).append('|').append(concert.stageConfig.name)
        concert.categories.forEach { c ->
            sb.append('|').append(c.id).append(':').append(c.unitType.name)
                .append(':').append(fmt(c.zoneNormX)).append(',').append(fmt(c.zoneNormY))
                .append(',').append(fmt(c.zoneNormW)).append(',').append(fmt(c.zoneNormH))
                .append(':').append(fmt(c.elevationMeters))
            c.seats.forEach { s -> sb.append(';').append(s.id) }
            c.tableUnits.forEach { u -> sb.append(';').append(u.id) }
        }
        // FNV-1a 64-bit: stabil di JVM dan Android, tanpa dependensi.
        var h = -0x340d631b7bdddcdbL
        for (ch in sb) {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return java.lang.Long.toHexString(h)
    }

    private fun fmt(f: Float) = String.format(java.util.Locale.ROOT, "%.4f", f)
}
