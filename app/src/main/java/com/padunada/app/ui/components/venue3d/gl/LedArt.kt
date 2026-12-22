package com.padunada.app.ui.components.venue3d.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.padunada.app.R
import com.padunada.app.ui.components.venue3d.Rgb
import com.padunada.app.ui.components.venue3d.ShowTheme
import java.util.zip.CRC32
import kotlin.math.min
import kotlin.math.sin

/**
 * Gambar layar LED mode 3D: senja, matahari, dan nama konser. Hanya teks polos dan bentuk abstrak - tanpa
 * logo, foto, atau wajah artis. Konser bawaan memakai gambar dari `tools/blender/pov_art.py --app` di
 * `assets/led/`; konser lain (atau yang judulnya diubah) digambar langsung di sini.
 */
class LedArt(
    private val context: Context,
    private val theme: ShowTheme,
    private val title: String,
    private val subtitle: String,
    concertId: String = "",
    concertTitle: String = ""
) {
    /** Nama berkas memuat sidik judul, jadi judul yang diubah admin tidak memakai gambar lama. */
    private val assetName = "led/${concertId}_%08x".format(CRC32().apply { update(concertTitle.toByteArray()) }.value)

    private fun asset(kind: String): Bitmap? = runCatching {
        context.assets.open("${assetName}_$kind.webp").use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    /** Font variabel: ketebalan diatur lewat [Paint.setFontVariationSettings] saat menggambar. */
    private val face: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.montserrat) }.getOrNull() ?: Typeface.DEFAULT_BOLD

    /** Layar utama 16:9. */
    fun main(): Bitmap = asset("main") ?: backdrop(1024, 576, 0.52f, 0.24f) { c, w, h ->
        fitText(c, title, BOLD, w * 0.5f, h * 0.51f, w * 0.86f, h * (if (title.length > 12) 0.42f else 0.30f))
        if (subtitle.isNotEmpty()) fitText(c, subtitle, MEDIUM, w * 0.5f, h * 0.765f, w * 0.6f, h * 0.05f, spacing = 0.2f, maxLines = 1)
    }

    /** Layar samping potret 2:3. */
    fun side(): Bitmap = asset("side") ?: backdrop(384, 576, 0.56f, 0.2f) { c, w, h ->
        fitText(c, title, BOLD, w * 0.5f, h * 0.15f, w * 0.82f, h * 0.2f)
    }

    /** Satu ubin pita LED tribun, diulang mengelilingi mangkuk. */
    fun ribbon(): Bitmap {
        asset("ribbon")?.let { return it }
        val w = 2048
        val h = 64
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(argb(theme.deep), argb(theme.mid * 0.8f), argb(theme.deep)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = argb(theme.hot)
        c.drawRect(0f, 0f, w.toFloat(), 3f, p)
        c.drawRect(0f, h - 3f, w.toFloat(), h.toFloat(), p)
        fitText(c, title, BOLD, w * 0.19f, h * 0.5f, w * 0.34f, h * 0.62f, spacing = 0.06f, maxLines = 1)
        fitText(c, subtitle.ifEmpty { title }, MEDIUM, w * 0.55f, h * 0.5f, w * 0.30f, h * 0.5f, spacing = 0.12f, maxLines = 1)
        fitText(c, "PADUNADA", BOLD, w * 0.86f, h * 0.5f, w * 0.2f, h * 0.55f, color = argb(theme.sun), spacing = 0.1f, maxLines = 1)
        return bmp
    }

    private fun backdrop(w: Int, h: Int, sunY: Float, sunR: Float, text: (Canvas, Float, Float) -> Unit): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(argb(theme.deep), argb(theme.mid), argb(theme.hot), argb(theme.sun)), floatArrayOf(0f, 0.45f, 0.78f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        val cx = w / 2f
        val cy = h * sunY
        p.shader = RadialGradient(cx, cy, h * sunR * 2.6f, argb(theme.sun, 0.6f), argb(theme.sun, 0f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = argb(theme.sun.mix(Rgb.TINT, 0.35f))
        c.drawCircle(cx, cy, h * sunR, p)
        val seed = title.sumOf { it.code } * 0.37f
        listOf(Triple(0.79f, 0.022f, 0.62f), Triple(0.87f, 0.030f, 0.38f), Triple(0.95f, 0.026f, 0.20f)).forEachIndexed { i, (base, amp, k) ->
            val path = Path()
            path.moveTo(0f, h.toFloat())
            var x = 0
            while (x <= w) {
                val u = x / h.toFloat() * 2.2f
                var y = base
                for (j in 1..5) y += amp / j * sin(u * j * (1.7f + 0.31f * ((i * 3 + j) % 4)) + seed + i * 2.1f + j)
                path.lineTo(x.toFloat(), y * h)
                x += 4
            }
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()
            p.color = argb((theme.mid + theme.deep) * k)
            c.drawPath(path, p)
        }
        text(c, w.toFloat(), h.toFloat())
        return bmp
    }

    /** Teks rata tengah yang mengisi kotak; dipecah dua baris bila itu membuat hurufnya lebih besar. */
    private fun fitText(
        c: Canvas, text: String, weight: Int, cx: Float, cy: Float, maxW: Float, maxH: Float,
        color: Int = Color.WHITE, spacing: Float = 0.03f, maxLines: Int = 2
    ) {
        if (text.isBlank()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = face
        p.fontVariationSettings = "'wght' $weight"
        p.color = color
        p.textAlign = Paint.Align.CENTER
        p.letterSpacing = spacing
        p.textSize = 100f
        fun sizeFor(lines: List<String>) = min(maxW / lines.maxOf { p.measureText(it) } * 100f, maxH / lines.size / 0.98f)
        val one = listOf(text)
        val two = if (maxLines > 1) splitInTwo(text) else null
        val lines = if (two != null && sizeFor(two) > sizeFor(one)) two else one
        val size = sizeFor(lines)
        p.textSize = size
        p.setShadowLayer(size * 0.16f, 0f, 0f, argb(theme.deep, 0.7f))
        val lh = size * 1.02f
        lines.forEachIndexed { i, s ->
            c.drawText(s, cx, cy + (i - (lines.size - 1) / 2f) * lh + size * 0.35f, p)
        }
    }

    /** Pecah pada spasi yang paling dekat tengah. */
    private fun splitInTwo(text: String): List<String>? {
        val at = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - text.length / 2) } ?: return null
        return listOf(text.substring(0, at).trim(), text.substring(at + 1).trim()).takeIf { l -> l.all { it.isNotEmpty() } }
    }

    private companion object {
        const val BOLD = 800
        const val MEDIUM = 600
    }

    private operator fun Rgb.plus(o: Rgb) = Rgb(r + o.r, g + o.g, b + o.b)

    private fun argb(c: Rgb, a: Float = 1f): Int = Color.argb(
        (a * 255).toInt(), (c.r.coerceIn(0f, 1f) * 255).toInt(), (c.g.coerceIn(0f, 1f) * 255).toInt(), (c.b.coerceIn(0f, 1f) * 255).toInt()
    )
}
