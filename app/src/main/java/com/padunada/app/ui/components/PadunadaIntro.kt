package com.padunada.app.ui.components

import android.app.Activity
import android.graphics.PathMeasure
import android.graphics.RectF
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import com.padunada.app.R
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.PlusJakartaSansFontFamily
import com.padunada.app.ui.theme.VibrantOrange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.withFrameNanos

/** Lama animasi pembuka (ms) sebelum boleh berpindah ke aplikasi. Ketuk layar untuk melewatinya. */
private const val INTRO_MS = 2100f
private const val LOGO_MOVE_START = 120f
private const val LOGO_MOVE_END = 620f
private const val TRACE_START = 380f
private const val TRACE_END = 1450f
private const val FILL_START = 1250f
private const val FILL_END = 1700f
private const val TAGLINE_START = 1450f
private const val TAGLINE_END = 1850f

/** true bila pengguna mematikan animasi di Opsi Pengembang / Aksesibilitas. */
fun animationsDisabled(context: android.content.Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * Animasi saat aplikasi dibuka. Mulai persis seperti layar pembuka sistem (latar teal + logo di tengah),
 * lalu logo naik dan mengecil, wordmark `padunada` digambar garis demi garis lalu diisi, dan muncul
 * tulisan "Menyiapkan konser terbaik untuk kamu…" sampai data siap.
 *
 * [onFinished] dipanggil sekali setelah animasi selesai (atau dilewati) **dan** [ready] bernilai true.
 */
@Composable
fun PadunadaIntro(
    ready: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentReady by rememberUpdatedState(ready)
    val finish by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        // Logo diam dulu (tampak seperti layar pembuka) sampai data siap dan layar aplikasi di belakangnya
        // selesai dibuat; pekerjaan berat itu tidak boleh jatuh di tengah gerakan animasi.
        withTimeoutOrNull(1500) { snapshotFlow { currentReady }.first { it } }
        repeat(3) { withFrameNanos { } }
        time.animateTo(INTRO_MS, tween((INTRO_MS - time.value).toInt().coerceAtLeast(0), easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        snapshotFlow { time.value >= INTRO_MS && currentReady }.first { it }
        finish()
    }

    // Ikon bilah status terang di atas latar teal; kembali seperti semula saat animasi selesai.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousStatus = controller?.isAppearanceLightStatusBars
        val previousNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (controller != null) {
                previousStatus?.let { controller.isAppearanceLightStatusBars = it }
                previousNav?.let { controller.isAppearanceLightNavigationBars = it }
            }
        }
    }

    val t = time.value
    val move = phase(t, LOGO_MOVE_START, LOGO_MOVE_END)
    val density = LocalDensity.current
    val lift = with(density) { 64.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepTeal)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Lewati animasi"
            ) {
                // Lewati: lompat ke akhir animasi (tetap menunggu data siap).
                if (time.value < INTRO_MS) scope.launch { time.snapTo(INTRO_MS) }
            }
            .semantics { contentDescription = "Padunada sedang dibuka" },
        contentAlignment = Alignment.Center
    ) {
        // Logo: 288dp di tengah layar, sama dengan ikon layar pembuka sistem, lalu naik dan mengecil.
        Image(
            painter = painterResource(R.drawable.ic_splash_logo),
            contentDescription = null,
            modifier = Modifier
                .size(288.dp)
                .graphicsLayer {
                    val s = 1f - 0.42f * move
                    scaleX = s
                    scaleY = s
                    translationY = -lift * move
                }
        )

        TracedWordmark(
            trace = phase(t, TRACE_START, TRACE_END, LinearEasingSoft),
            fill = phase(t, FILL_START, FILL_END),
            modifier = Modifier.offset(y = 22.dp)
        )

        // Teks di bawah wordmark: tepi atasnya tetap 70dp di bawah tengah layar, jadi teks yang
        // membesar (ukuran huruf sistem) memanjang ke bawah dan tidak menimpa wordmark.
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 70.dp, start = 32.dp, end = 32.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Tagline(visible = phase(t, TAGLINE_START, TAGLINE_END))
            }
        }
    }
}

/** Wordmark `padunada` (Comfortaa Bold) yang digambar garis demi garis lalu diisi. */
@Composable
private fun TracedWordmark(trace: Float, fill: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // Ukuran dalam dp (bukan sp): wordmark adalah gambar merek, jadi tidak ikut membesar dengan
    // ukuran huruf sistem dan tidak keluar layar.
    val textPx = with(density) { 46.dp.toPx() }
    val strokePx = with(density) { 1.6.dp.toPx() }

    // Garis huruf diambil dari font aplikasi (sama dengan logo di halaman lain).
    val glyphs = remember(textPx) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.comfortaa)
            fontVariationSettings = "'wght' 700"
            textSize = textPx
            letterSpacing = -0.3f / 46f
        }
        val path = android.graphics.Path()
        val text = "padunada"
        paint.getTextPath(text, 0, text.length, 0f, 0f, path)
        val bounds = RectF()
        path.computeBounds(bounds, true)
        path.offset(-bounds.left, -bounds.top)
        Glyphs(path, bounds.width(), bounds.height())
    }

    val widthDp = with(density) { (glyphs.width + strokePx * 2).toDp() }
    val heightDp = with(density) { (glyphs.height + strokePx * 2).toDp() }

    Canvas(modifier = modifier.size(widthDp, heightDp)) {
        translate(strokePx, strokePx) {
            if (trace > 0f && fill < 1f) {
                // Semua kontur huruf digambar bersamaan, dari awal hingga panjang × trace.
                val partial = android.graphics.Path()
                val measure = PathMeasure(glyphs.path, false)
                do {
                    val len = measure.length
                    if (len > 0f) measure.getSegment(0f, len * trace, partial, true)
                } while (measure.nextContour())
                drawPath(
                    path = partial.asComposePath(),
                    color = CreamBackground.copy(alpha = 1f - fill * 0.6f),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            if (fill > 0f) {
                drawPath(path = glyphs.composePath, color = CreamBackground.copy(alpha = fill))
            }
        }
    }
}

private class Glyphs(val path: android.graphics.Path, val width: Float, val height: Float) {
    val composePath = path.asComposePath()
}

/** "Menyiapkan konser terbaik untuk kamu" + tiga titik yang berdenyut selama menunggu. */
@Composable
private fun Tagline(visible: Float, modifier: Modifier = Modifier) {
    val dots = rememberInfiniteTransition(label = "dots")
    val beat by dots.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "beat"
    )
    val text = buildAnnotatedString {
        append("Menyiapkan konser terbaik untuk kamu")
        for (i in 0 until 3) {
            val on = beat >= i
            withStyle(SpanStyle(color = if (on) VibrantOrange else LightTeal.copy(alpha = 0.35f))) { append(".") }
        }
    }
    Text(
        text = text,
        modifier = modifier.graphicsLayer {
            alpha = visible
            translationY = (1f - visible) * 12.dp.toPx()
        },
        style = TextStyle(
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = LightTeal,
            textAlign = TextAlign.Center
        )
    )
}

private val LinearEasingSoft = androidx.compose.animation.core.CubicBezierEasing(0.35f, 0f, 0.4f, 1f)

/** Kemajuan 0..1 dari waktu [t] di antara [start] dan [end], dengan easing. */
private fun phase(
    t: Float,
    start: Float,
    end: Float,
    easing: androidx.compose.animation.core.Easing = FastOutSlowInEasing
): Float = easing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))
