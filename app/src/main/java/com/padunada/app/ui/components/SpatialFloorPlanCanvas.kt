package com.padunada.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.SeatItem
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.PlusJakartaSansFontFamily
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.SoldOutDark
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBlue

/**
 * Denah spasial interaktif berbasis Canvas dengan pinch-to-zoom, pan, dan tap-to-select
 * yang tersinkronisasi dua arah dengan daftar kategori 2D.
 */
@Composable
fun SpatialFloorPlanCanvas(
    venueFamily: VenueFamily,
    stageConfig: StageConfig,
    categories: List<TicketCategory>,
    selectedCategoryId: String?,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 280
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = DeepTealDark,
            border = BorderStroke(1.5.dp, DeepTeal),
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(categories, scale, offset) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 2.6f)
                                val maxPanX = (size.width * (newScale - 1f)) / 2f + 40f
                                val maxPanY = (size.height * (newScale - 1f)) / 2f + 40f
                                val newOffset = if (newScale <= 1.02f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                        y = (offset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                    )
                                }
                                scale = newScale
                                offset = newOffset
                            }
                        }
                        .pointerInput(categories, scale, offset, canvasSize) {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val cx = w / 2f
                                val cy = h / 2f
                                val localX = (tap.x - cx - offset.x) / scale + cx
                                val localY = (tap.y - cy - offset.y) / scale + cy
                                val normX = localX / w
                                val normY = localY / h

                                val hit = categories.lastOrNull { cat ->
                                    normX >= cat.zoneNormX &&
                                        normX <= cat.zoneNormX + cat.zoneNormW &&
                                        normY >= cat.zoneNormY &&
                                        normY <= cat.zoneNormY + cat.zoneNormH
                                }
                                if (hit != null) {
                                    onSelectCategory(hit.id)
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    withTransform({
                        translate(left = offset.x, top = offset.y)
                        scale(scaleX = scale, scaleY = scale, pivot = Offset(w / 2f, h / 2f))
                    }) {
                        drawVenueShell(venueFamily = venueFamily, w = w, h = h)

                        val stageRects = stageBounds(stageConfig, w, h)
                        categories.forEach { cat ->
                            val isSelected = cat.id == selectedCategoryId
                            drawZoneBlock(
                                cat = cat,
                                isSelected = isSelected,
                                w = w,
                                h = h,
                                textMeasurer = textMeasurer,
                                avoidRects = stageRects
                            )
                        }
                        // Panggung digambar terakhir: titik acuan arah pandang selalu terlihat.
                        drawStageShape(stageConfig = stageConfig, w = w, h = h, textMeasurer = textMeasurer)
                    }
                }

                // Top-right reset zoom button
                if (scale > 1.05f || offset != Offset.Zero) {
                    Surface(
                        shape = CircleShape,
                        color = VibrantOrange,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(32.dp)
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Reset Zoom",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        FloorPlanLegendRow()
    }
}

@Composable
fun FloorPlanLegendRow(
    showSeatItems: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendChip(color = LightTeal, label = if (showSeatItems) "Tersedia" else "Zona Tersedia")
        LegendChip(color = VibrantOrange, label = "Terpilih")
        LegendChip(color = SoldOutDark, label = "Terjual ✕")
        LegendChip(color = RestrictedViewAmber, label = "Terbatas")
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CharcoalText,
            fontSize = 11.sp
        )
    }
}

private fun DrawScope.drawVenueShell(venueFamily: VenueFamily, w: Float, h: Float) {
    val margin = 12.dp.toPx()
    val shellRectSize = Size(w - margin * 2, h - margin * 2)
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

    when (venueFamily) {
        VenueFamily.STADIUM, VenueFamily.INDOOR_ARENA -> {
            drawRoundRect(
                color = DeepTeal,
                topLeft = Offset(margin, margin),
                size = shellRectSize,
                cornerRadius = CornerRadius(h * 0.28f, h * 0.28f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawRoundRect(
                color = LightTeal.copy(alpha = 0.22f),
                topLeft = Offset(margin + 10.dp.toPx(), margin + 10.dp.toPx()),
                size = Size(shellRectSize.width - 20.dp.toPx(), shellRectSize.height - 20.dp.toPx()),
                cornerRadius = CornerRadius(h * 0.22f, h * 0.22f),
                style = Stroke(width = 1.dp.toPx(), pathEffect = dash)
            )
        }
        VenueFamily.THEATER_AUDITORIUM, VenueFamily.AMPHITHEATER_SLOPE -> {
            val arch = Path().apply {
                moveTo(w * 0.14f, margin)
                lineTo(w * 0.86f, margin)
                lineTo(w * 0.94f, h - margin)
                quadraticTo(w * 0.5f, h + margin * 0.3f, w * 0.06f, h - margin)
                close()
            }
            drawPath(path = arch, color = LightTeal.copy(alpha = 0.35f), style = Stroke(width = 2.dp.toPx()))
        }
        VenueFamily.OPEN_FIELD, VenueFamily.PLAZA_PUBLIC, VenueFamily.MULTI_STAGE -> {
            drawRoundRect(
                color = LightTeal.copy(alpha = 0.45f),
                topLeft = Offset(margin, margin),
                size = shellRectSize,
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 1.8.dp.toPx(), pathEffect = dash)
            )
        }
        else -> {
            drawRoundRect(
                color = LightTeal.copy(alpha = 0.4f),
                topLeft = Offset(margin, margin),
                size = shellRectSize,
                cornerRadius = CornerRadius(18.dp.toPx()),
                style = Stroke(width = 1.8.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawStageShape(
    stageConfig: StageConfig,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer
) {
    val labelStyle = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 10.sp,
        color = CreamBackground
    )
    // Garis tepi gelap (setengahnya di luar bentuk) memisahkan panggung dari zona terpilih yang juga oranye.
    val outline = Stroke(width = 4.dp.toPx())

    when (stageConfig) {
        StageConfig.STAGE_360 -> {
            val center = Offset(w * 0.5f, h * 0.5f)
            val r = minOf(w, h) * 0.13f
            drawCircle(color = StageOutline, radius = r, center = center, style = outline)
            drawCircle(color = VibrantOrange, radius = r, center = center)
            drawCircle(
                color = CreamBackground.copy(alpha = 0.7f),
                radius = r * 1.24f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            val measured = textMeasurer.measure("360°", style = labelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(center.x - measured.size.width / 2f, center.y - measured.size.height / 2f)
            )
        }
        StageConfig.CATWALK_B_STAGE -> {
            // Garis gelap dulu untuk semua bagian, lalu isinya: garis hanya tampak di tepi luar gabungan
            // panggung + catwalk + B-stage, jadi tetap terlihat di atas zona terpilih yang juga oranye.
            for (style in listOf(outline, Fill)) {
                val color = if (style === outline) StageOutline else VibrantOrange
                // Main stage
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.30f, h * 0.08f),
                    size = Size(w * 0.40f, h * 0.11f),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = style
                )
                // Catwalk stem
                drawRect(
                    color = color,
                    topLeft = Offset(w * 0.46f, h * 0.18f),
                    size = Size(w * 0.08f, h * 0.22f),
                    style = style
                )
                // B-Stage
                drawCircle(
                    color = color,
                    radius = minOf(w, h) * 0.06f,
                    center = Offset(w * 0.5f, h * 0.42f),
                    style = style
                )
            }
            val measured = textMeasurer.measure("PANGGUNG + CATWALK", style = labelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(w * 0.5f - measured.size.width / 2f, h * 0.105f)
            )
        }
        StageConfig.MULTI_STAGE -> {
            drawRoundRect(StageOutline, Offset(w * 0.14f, h * 0.10f), Size(w * 0.30f, h * 0.11f), CornerRadius(8.dp.toPx()), style = outline)
            drawRoundRect(StageOutline, Offset(w * 0.56f, h * 0.10f), Size(w * 0.30f, h * 0.11f), CornerRadius(8.dp.toPx()), style = outline)
            drawRoundRect(
                color = VibrantOrange,
                topLeft = Offset(w * 0.14f, h * 0.10f),
                size = Size(w * 0.30f, h * 0.11f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawRoundRect(
                color = VibrantOrange.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.56f, h * 0.10f),
                size = Size(w * 0.30f, h * 0.11f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            val m1 = textMeasurer.measure("STAGE A", style = labelStyle)
            val m2 = textMeasurer.measure("STAGE B", style = labelStyle)
            drawText(m1, topLeft = Offset(w * 0.29f - m1.size.width / 2f, h * 0.125f))
            drawText(m2, topLeft = Offset(w * 0.71f - m2.size.width / 2f, h * 0.125f))
        }
        else -> {
            drawRoundRect(StageOutline, Offset(w * 0.28f, h * 0.08f), Size(w * 0.44f, h * 0.12f), CornerRadius(10.dp.toPx()), style = outline)
            drawRoundRect(
                color = VibrantOrange,
                topLeft = Offset(w * 0.28f, h * 0.08f),
                size = Size(w * 0.44f, h * 0.12f),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            val measured = textMeasurer.measure("PANGGUNG", style = labelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(w * 0.5f - measured.size.width / 2f, h * 0.115f)
            )
        }
    }
}

/** Warna garis tepi panggung, sama dengan latar kanvas denah. */
private val StageOutline = DeepTealDark

/** Bidang panggung per konfigurasi; harus sama dengan geometri di [drawStageShape]. */
private fun stageBounds(stageConfig: StageConfig, w: Float, h: Float): List<Rect> = when (stageConfig) {
    StageConfig.STAGE_360 -> {
        val r = minOf(w, h) * 0.13f * 1.24f
        listOf(Rect(center = Offset(w * 0.5f, h * 0.5f), radius = r))
    }
    StageConfig.CATWALK_B_STAGE -> listOf(
        Rect(Offset(w * 0.30f, h * 0.08f), Size(w * 0.40f, h * 0.11f)),
        Rect(Offset(w * 0.46f, h * 0.18f), Size(w * 0.08f, h * 0.22f)),
        Rect(center = Offset(w * 0.5f, h * 0.42f), radius = minOf(w, h) * 0.06f)
    )
    StageConfig.MULTI_STAGE -> listOf(
        Rect(Offset(w * 0.14f, h * 0.10f), Size(w * 0.30f, h * 0.11f)),
        Rect(Offset(w * 0.56f, h * 0.10f), Size(w * 0.30f, h * 0.11f))
    )
    else -> listOf(Rect(Offset(w * 0.28f, h * 0.08f), Size(w * 0.44f, h * 0.12f)))
}

private fun DrawScope.drawZoneBlock(
    cat: TicketCategory,
    isSelected: Boolean,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer,
    avoidRects: List<Rect>
) {
    val left = cat.zoneNormX * w
    val top = cat.zoneNormY * h
    val zw = cat.zoneNormW * w
    val zh = cat.zoneNormH * h

    val fillColor = when {
        cat.isSoldOut -> SoldOutDark.copy(alpha = 0.88f)
        isSelected -> VibrantOrange
        else -> LightTeal.copy(alpha = 0.86f)
    }
    val borderColor = when {
        isSelected -> CreamBackground
        cat.isRestrictedView -> RestrictedViewAmber
        cat.isWheelchairAccessible -> WheelchairBlue
        else -> DeepTeal
    }

    drawRoundRect(
        color = fillColor,
        topLeft = Offset(left, top),
        size = Size(zw, zh),
        cornerRadius = CornerRadius(12.dp.toPx())
    )
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(left, top),
        size = Size(zw, zh),
        cornerRadius = CornerRadius(12.dp.toPx()),
        style = Stroke(width = if (isSelected) 2.5.dp.toPx() else 1.5.dp.toPx())
    )

    // Zona terpilih cukup ditandai warna oranye dan garis putih; zona habis tetap diberi tanda ✕.
    val prefix = if (cat.isSoldOut) "✕ " else ""
    // Zona sempit: buang keterangan dalam kurung (status terbatas/kursi roda sudah tampak dari warna garis)
    // supaya kata tidak terpotong di tengah.
    val isNarrow = zw < 120.dp.toPx()
    val baseName = if (isNarrow) cat.name.replace(Regex("\\s*\\(.*?\\)"), "").trim() else cat.name
    val label = "$prefix$baseName"
    val labelColor = if (cat.isSoldOut || isSelected) Color.White else CharcoalText
    val pad = if (isNarrow) 2.dp.toPx() else 4.dp.toPx()

    // Panggung yang menembus zona (mis. catwalk di tengah pit) memotong ruang label. Label ditaruh di
    // rentang horizontal yang tidak tertutup panggung. Bila zona terbelah dua bagian yang sama lebar
    // (pit kiri & kanan catwalk) dan zonanya memang punya dua subzona, label tampil di kedua sisi supaya
    // seimbang, masing-masing dengan nama subzonanya.
    val zoneRect = Rect(Offset(left, top), Size(zw, zh))
    val blockers = avoidRects.filter { it.overlaps(zoneRect) }.sortedBy { it.left }
    val minSpan = 40.dp.toPx()
    val spans = mutableListOf<Pair<Float, Float>>()
    var cursor = left + pad
    blockers.forEach { b ->
        if (b.left - pad - cursor >= minSpan) spans += cursor to (b.left - pad)
        cursor = maxOf(cursor, b.right + pad)
    }
    if (left + zw - pad - cursor >= minSpan) spans += cursor to (left + zw - pad)

    val widest = spans.sortedByDescending { it.second - it.first }
    val placements: List<Pair<Pair<Float, Float>, String>> = when {
        blockers.isEmpty() || spans.isEmpty() -> listOf((left + pad to left + zw - pad) to label)
        // Hanya zona yang memang dua bagian (dua subzona, mis. Pit Kiri & Pit Kanan) yang diberi dua label.
        cat.subZones.size == 2 && widest.size >= 2 && run {
            val ratio = (widest[1].second - widest[1].first) / (widest[0].second - widest[0].first)
            ratio >= 0.5f
        } -> {
            val pair = widest.take(2).sortedBy { it.first }
            pair.mapIndexed { i, span ->
                val sub = cat.subZones[i]
                // "VIP Soundcheck Pit" + "Pit Kiri" → "VIP Soundcheck" / "Pit Kiri" (tanpa kata dobel).
                val head = if (label.substringAfterLast(' ').equals(sub.substringBefore(' '), ignoreCase = true)) {
                    label.substringBeforeLast(' ')
                } else label
                span to "$head\n$sub"
            }
        }
        else -> listOf(widest.first() to label)
    }

    val maxTextHeight = (zh - pad * 2).coerceAtLeast(1f)
    val lineHeightPx = 13.sp.toPx()
    // Label dibungkus di dalam ruang yang tersedia; zona sempit (mis. balkon samping) mendapat lebih banyak baris.
    val maxLines = (maxTextHeight / lineHeightPx).toInt().coerceIn(1, 4)
    placements.forEach { (span, text) ->
        val (labelLeft, labelRight) = span
        val measured = textMeasurer.measure(
            text = text,
            style = TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (isNarrow) 8.sp else 10.sp,
                color = labelColor,
                textAlign = TextAlign.Center
            ),
            overflow = TextOverflow.Ellipsis,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = (labelRight - labelLeft).toInt().coerceAtLeast(1))
        )
        val textW = measured.size.width.toFloat()
        val textH = measured.size.height.toFloat()
        val textX = labelLeft + (labelRight - labelLeft - textW) / 2f
        val centeredY = top + (zh - textH) / 2f
        // Masih tertimpa (mis. panggung 360° di tengah ring): turunkan ke bawah zona.
        val textY = if (avoidRects.any { it.overlaps(Rect(Offset(textX, centeredY), Size(textW, textH))) }) {
            top + zh - textH - pad
        } else {
            centeredY
        }
        clipRect(left = left, top = top, right = left + zw, bottom = top + zh) {
            drawText(measured, topLeft = Offset(textX, textY))
        }
    }
}

/**
 * Peta kursi bernomor interaktif untuk KT 08 Pilih Kursi VIP (contoh: B-12, B-13).
 */
@Composable
fun VipSeatMapCanvas(
    seats: List<SeatItem>,
    selectedSeatIds: Set<String>,
    stageConfig: StageConfig,
    onToggleSeat: (SeatItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = DeepTealDark,
            border = BorderStroke(1.5.dp, DeepTeal),
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .pointerInput(seats, scale, offset) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 2.8f)
                                val maxPanX = (size.width * (newScale - 1f)) / 2f + 40f
                                val maxPanY = (size.height * (newScale - 1f)) / 2f + 40f
                                val newOffset = if (newScale <= 1.02f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                        y = (offset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                    )
                                }
                                scale = newScale
                                offset = newOffset
                            }
                        }
                        .pointerInput(seats, scale, offset) {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val cx = w / 2f
                                val cy = h / 2f
                                val localX = (tap.x - cx - offset.x) / scale + cx
                                val localY = (tap.y - cy - offset.y) / scale + cy
                                val normX = localX / w
                                val normY = localY / h

                                val hitSeat = seats.minByOrNull { s ->
                                    val dx = s.normalizedX - normX
                                    val dy = s.normalizedY - normY
                                    dx * dx + dy * dy
                                }
                                if (hitSeat != null) {
                                    val dx = (hitSeat.normalizedX - normX) * w
                                    val dy = (hitSeat.normalizedY - normY) * h
                                    if (dx * dx + dy * dy <= 24.dp.toPx() * 24.dp.toPx()) {
                                        onToggleSeat(hitSeat)
                                    }
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    withTransform({
                        translate(left = offset.x, top = offset.y)
                        scale(scaleX = scale, scaleY = scale, pivot = Offset(w / 2f, h / 2f))
                    }) {
                        // Stage orientation banner at top
                        drawRoundRect(
                            color = VibrantOrange,
                            topLeft = Offset(w * 0.25f, h * 0.06f),
                            size = Size(w * 0.50f, h * 0.09f),
                            cornerRadius = CornerRadius(8.dp.toPx())
                        )
                        val stageTitle = if (stageConfig == StageConfig.STAGE_360) "ARAH PANGGUNG 360°" else "ARAH PANGGUNG"
                        val measuredStage = textMeasurer.measure(
                            stageTitle,
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.sp,
                                color = Color.White
                            )
                        )
                        drawText(
                            measuredStage,
                            topLeft = Offset(w * 0.5f - measuredStage.size.width / 2f, h * 0.075f)
                        )

                        // Row labels
                        val distinctRows = seats.groupBy { it.row }
                        distinctRows.forEach { (rowLabel, rowSeats) ->
                            val y = (rowSeats.firstOrNull()?.normalizedY ?: 0.5f) * h
                            val rm = textMeasurer.measure(
                                rowLabel,
                                style = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = LightTeal
                                )
                            )
                            drawText(rm, topLeft = Offset(w * 0.02f, y - rm.size.height / 2f))
                        }

                        // Individual seats
                        val seatRadius = 9.dp.toPx()
                        seats.forEach { seat ->
                            val center = Offset(seat.normalizedX * w, seat.normalizedY * h)
                            val isSelected = seat.id in selectedSeatIds
                            val fill = when {
                                seat.isSold -> SoldOutDark
                                isSelected -> VibrantOrange
                                seat.isWheelchairAccessible -> WheelchairBlue
                                else -> LightTeal
                            }
                            drawCircle(color = fill, radius = seatRadius, center = center)
                            if (isSelected) {
                                drawCircle(
                                    color = CreamBackground,
                                    radius = seatRadius + 2.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            } else if (seat.isRestrictedView) {
                                drawCircle(
                                    color = RestrictedViewAmber,
                                    radius = seatRadius + 1.5.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }

                            val symbol = when {
                                seat.isSold -> "✕"
                                isSelected -> "✓"
                                seat.isWheelchairAccessible -> "♿"
                                else -> seat.number.toString()
                            }
                            val sm = textMeasurer.measure(
                                symbol,
                                style = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 8.sp,
                                    color = if (seat.isSold || isSelected || seat.isWheelchairAccessible) Color.White else CharcoalText
                                )
                            )
                            drawText(sm, topLeft = Offset(center.x - sm.size.width / 2f, center.y - sm.size.height / 2f))
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = DeepTeal.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Zoom & ketuk kursi • Tersinkron dengan daftar di bawah",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreamBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (scale > 1.05f || offset != Offset.Zero) {
                    Surface(
                        shape = CircleShape,
                        color = VibrantOrange,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(30.dp)
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Reset Zoom",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FloorPlanLegendRow(showSeatItems = true)
    }
}
