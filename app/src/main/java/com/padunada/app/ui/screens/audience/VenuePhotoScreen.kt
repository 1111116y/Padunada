package com.padunada.app.ui.screens.audience

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.padunada.app.model.Concert
import com.padunada.app.model.SeatItem
import com.padunada.app.model.TicketCategory
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.Projector
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenuePhotos
import com.padunada.app.ui.components.venue3d.gl.PanoramaGlView
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.MontserratFontFamily
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.PlusJakartaSansFontFamily
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBlue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

private enum class PhotoStep { ZONE, SEAT, VIEW }

/** Kaca buram gelap untuk panel di atas foto (backdrop blur tidak tersedia merata di Android lama). */
private val Glass = Color(0xFF0B2B2A).copy(alpha = 0.72f)
private val GlassBorder = Color.White.copy(alpha = 0.18f)
private val SeatFree = Color(0xFF5FE0C8)
private val SeatSoldColor = Color(0xFF3A3F44)

/** Transformasi seragam (skala + geser) dari piksel foto ke layar. */
private data class Xf(val k: Float, val tx: Float, val ty: Float) {
    fun apply(p: Offset) = Offset(p.x * k + tx, p.y * k + ty)
    /** Terapkan [this] lalu [then]. */
    fun then(then: Xf) = Xf(k * then.k, tx * then.k + then.tx, ty * then.k + then.ty)
}

/**
 * Mode foto denah: foto fotorealistis hasil render Blender (sore keemasan / konser malam) dengan pin zona
 * bernomor, transisi sinematik zoom + crossfade + kartu judul, titik kursi berstatus langsung di foto zona,
 * panorama 360° dari zona, dan kartu pratinjau tiket bergaya boarding pass. Mode 3D tetap tersedia.
 */
@Composable
fun VenuePhotoContent(
    concert: Concert,
    photos: VenuePhotos.PhotoSet,
    initialCategoryId: String?,
    initialSeatId: String?,
    startInPov: Boolean,
    onBack: () -> Unit,
    onChooseTicket: (String) -> Unit,
    onChooseSeat: (String, String) -> Unit,
    onSwitchTo3D: () -> Unit,
    onSelectionChange: (categoryId: String?, seatId: String?, inView: Boolean) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    val layout = remember(concert) { VenueLayout(concert) }

    val initialCat = concert.categories.find { it.id == initialCategoryId }
    var step by remember {
        mutableStateOf(
            when {
                initialCat != null && startInPov -> PhotoStep.VIEW
                initialCat != null -> PhotoStep.SEAT
                else -> PhotoStep.ZONE
            }
        )
    }
    var selectedCatId by remember { mutableStateOf(initialCat?.id) }
    var selectedSeatId by remember { mutableStateOf(initialCat?.seats?.find { it.id == initialSeatId }?.id) }
    val selectedCat = concert.categories.find { it.id == selectedCatId }
    val selectedSeat = selectedCat?.seats?.find { it.id == selectedSeatId }
    // Pilihan dilaporkan ke atas agar pindah ke mode 3D (atau sebaliknya) melanjutkan zona/kursi yang sama.
    LaunchedEffect(selectedCatId, selectedSeatId, step) {
        onSelectionChange(if (step == PhotoStep.ZONE) null else selectedCatId, selectedSeatId, step == PhotoStep.VIEW)
    }

    // ---- Foto ----
    val overview by produceState<ImageBitmap?>(null, photos) {
        value = withContext(Dispatchers.IO) { VenuePhotos.bitmap(context, photos.overviewPath())?.asImageBitmap() }
    }
    // Foto zona ditandai id zonanya, agar transisi menunggu foto zona yang BARU (bukan foto zona sebelumnya).
    val zoneLoad by produceState<Pair<String, ImageBitmap?>?>(null, photos, selectedCatId) {
        val id = selectedCatId ?: return@produceState
        value = id to withContext(Dispatchers.IO) { VenuePhotos.bitmap(context, photos.zonePath(id))?.asImageBitmap() }
    }
    val zonePhoto = zoneLoad?.takeIf { it.first == selectedCatId }?.second
    val zoneReady = zoneLoad?.first == selectedCatId

    // ---- Animasi sinematik ----
    val dive = remember { Animatable(if (step == PhotoStep.ZONE) 0f else 1f) }        // zoom ke pin zona
    val zoneAlpha = remember { Animatable(if (step == PhotoStep.ZONE) 0f else 1f) }   // crossfade ke foto zona
    val settle = remember { Animatable(1f) }                                           // Ken Burns foto zona
    val titleAlpha = remember { Animatable(0f) }
    val viewAlpha = remember { Animatable(if (step == PhotoStep.VIEW) 1f else 0f) }
    var userZoom by remember { mutableFloatStateOf(1f) }
    var userPan by remember { mutableStateOf(Offset.Zero) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var diveAnchor by remember { mutableStateOf<Offset?>(null) }
    // Animasi masuk zona yang sedang berjalan; dibatalkan saat kembali agar foto/judul tidak muncul belakangan.
    var zoneTransition by remember { mutableStateOf<Job?>(null) }

    val pw = photos.width
    val ph = photos.height
    val overviewPose = remember(photos) { photos.meta.overview.toCamera() }
    fun zonePose(catId: String): CameraPose? = photos.zone(catId)?.focus?.toCamera()

    fun baseXf(): Xf {
        val vw = viewSize.width.toFloat()
        val vh = viewSize.height.toFloat()
        if (vw <= 0f || vh <= 0f) return Xf(1f, 0f, 0f)
        val s = max(vw / pw, vh / ph)
        return Xf(s, (vw - pw * s) / 2f, (vh - ph * s) / 2f)
    }

    fun center() = Offset(viewSize.width / 2f, viewSize.height / 2f)

    /** Zoom pengguna (cubit) di sekitar tengah layar + geser, dijepit agar foto tetap menutupi layar. */
    fun userXf(): Xf {
        val c = center()
        return Xf(userZoom, c.x * (1 - userZoom) + userPan.x, c.y * (1 - userZoom) + userPan.y)
    }

    fun overviewXf(): Xf {
        val base = baseXf()
        val t = dive.value
        val anchor = diveAnchor ?: return base.then(userXf())
        // Menyelam ke pin: titik pin bergerak ke tengah sambil membesar.
        val z = 1f + 1.6f * t
        val c = center()
        val target = anchor + (c - anchor) * t
        return base.then(Xf(z, target.x - anchor.x * z, target.y - anchor.y * z)).then(userXf())
    }

    fun zoneXf(): Xf {
        val base = baseXf()
        val c = center()
        val z = settle.value
        return base.then(Xf(z, c.x * (1 - z), c.y * (1 - z))).then(userXf())
    }

    fun clampPan() {
        val vw = viewSize.width.toFloat()
        val vh = viewSize.height.toFloat()
        val base = baseXf()
        val maxX = max(0f, (pw * base.k * userZoom - vw) / 2f)
        val maxY = max(0f, (ph * base.k * userZoom - vh) / 2f)
        userPan = Offset(userPan.x.coerceIn(-maxX, maxX), userPan.y.coerceIn(-maxY, maxY))
    }

    fun project(pose: CameraPose, world: Vec3): Offset? = Projector(pose, pw, ph).project(world)

    fun enterZone(catId: String) {
        val pin = layout.sections[catId]?.labelAnchor?.let { project(overviewPose, it) }
        // Titik selam dihitung di layar saat ini, lalu zoom pengguna dilebur ke dalam animasi selam.
        diveAnchor = pin?.let { baseXf().apply(it) }
        userZoom = 1f
        userPan = Offset.Zero
        selectedCatId = catId
        selectedSeatId = null
        step = PhotoStep.SEAT
        zoneTransition?.cancel()
        zoneTransition = scope.launch {
            launch { dive.snapTo(0f); dive.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
            launch {
                zoneAlpha.snapTo(0f)
                settle.snapTo(1.14f)
                delay(520)
                // Crossfade baru dimulai setelah foto zona selesai didekode (ponsel lambat / berkas hilang).
                withTimeoutOrNull(5000) { snapshotFlow { zoneLoad?.first == catId }.first { it } }
                launch { settle.animateTo(1f, tween(2200, easing = FastOutSlowInEasing)) }
                zoneAlpha.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
            }
            launch {
                titleAlpha.snapTo(0f)
                delay(700)
                titleAlpha.animateTo(1f, tween(350))
                delay(1500)
                titleAlpha.animateTo(0f, tween(450))
            }
        }
    }

    fun backToZones() {
        zoneTransition?.cancel()
        zoneTransition = null
        step = PhotoStep.ZONE
        selectedSeatId = null
        scope.launch {
            launch { titleAlpha.snapTo(0f) }
            launch { zoneAlpha.animateTo(0f, tween(450)) }
            launch { dive.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) }
        }
        userZoom = 1f; userPan = Offset.Zero
    }

    fun enterView() {
        step = PhotoStep.VIEW
        scope.launch { viewAlpha.snapTo(0f); viewAlpha.animateTo(1f, tween(700)) }
    }

    fun leaveView(toZones: Boolean) {
        scope.launch {
            viewAlpha.animateTo(0f, tween(350))
            step = PhotoStep.SEAT
            if (toZones) backToZones()
        }
    }

    fun back() {
        when (step) {
            PhotoStep.VIEW -> leaveView(toZones = false)
            PhotoStep.SEAT -> backToZones()
            PhotoStep.ZONE -> onBack()
        }
    }
    BackHandler { back() }

    LaunchedEffect(Unit) {
        if (step == PhotoStep.SEAT && selectedCatId != null) {
            titleAlpha.animateTo(1f, tween(400)); delay(1400); titleAlpha.animateTo(0f, tween(450))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepTealDark)
            .onSizeChanged { viewSize = it }
    ) {
        if (overview == null) {
            CircularProgressIndicator(color = VibrantOrange, modifier = Modifier.align(Alignment.Center))
        }

        // ---- Foto + lapisan pin/kursi ----
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(step) {
                    if (step == PhotoStep.VIEW) return@pointerInput
                    detectTransformGestures { _, pan, zoom, _ ->
                        userZoom = (userZoom * zoom).coerceIn(1f, 3f)
                        userPan += pan
                        clampPan()
                    }
                }
                .pointerInput(step, selectedCatId, concert) {
                    if (step == PhotoStep.VIEW) return@pointerInput
                    detectTapGestures { tap ->
                        val slop = 30.dp.toPx()
                        if (step == PhotoStep.ZONE) {
                            val xf = overviewXf()
                            val hit = layout.sections.values.mapNotNull { s ->
                                val p = project(overviewPose, s.labelAnchor) ?: return@mapNotNull null
                                s.category.id to (xf.apply(p) - tap).getDistance()
                            }.filter { it.second < slop * 1.6f }.minByOrNull { it.second }
                            if (hit != null) enterZone(hit.first)
                            return@detectTapGestures
                        }
                        val cat = selectedCat ?: return@detectTapGestures
                        val pose = zonePose(cat.id) ?: return@detectTapGestures
                        val xf = zoneXf()
                        val seat = cat.seats.filter { !it.isSold }.mapNotNull { s ->
                            val w = layout.seatPosition(s.id) ?: return@mapNotNull null
                            val p = project(pose, w + Vec3(0f, 0.55f, 0f)) ?: return@mapNotNull null
                            s to (xf.apply(p) - tap).getDistance()
                        }.filter { it.second < slop }.minByOrNull { it.second }
                        if (seat != null) selectedSeatId = seat.first.id
                    }
                }
        ) {
            if (viewSize == IntSize.Zero) return@Canvas
            val ov = overview
            val ovAlpha = 1f - zoneAlpha.value
            if (ov != null && ovAlpha > 0.001f) {
                val xf = overviewXf()
                drawPhoto(ov, xf, pw, ph, ovAlpha)
                if (step == PhotoStep.ZONE || dive.value < 0.35f) {
                    drawZonePins(concert, layout, overviewPose, pw, ph, xf, textMeasurer, selectedCatId, alpha = (1f - dive.value * 3f).coerceIn(0f, 1f))
                }
            }
            val zp = zonePhoto
            val cat = selectedCat
            if (zp != null && cat != null && zoneAlpha.value > 0.001f) {
                val xf = zoneXf()
                drawPhoto(zp, xf, pw, ph, zoneAlpha.value)
                val pose = zonePose(cat.id)
                if (pose != null && zoneAlpha.value > 0.9f && step != PhotoStep.VIEW) {
                    drawZoneDetail(cat, layout, pose, pw, ph, xf, selectedSeatId, textMeasurer)
                }
            }
        }

        if (step == PhotoStep.SEAT && !zoneReady) {
            CircularProgressIndicator(color = VibrantOrange, modifier = Modifier.align(Alignment.Center))
        }
        // Foto zona gagal dimuat (berkas rusak / memori habis): beri tahu dan tawarkan mode 3D, bukan layar kosong.
        if (step == PhotoStep.SEAT && zoneReady && zonePhoto == null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Glass,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                    Text("Foto zona tidak dapat dimuat", color = CreamBackground, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Lihat zona ini lewat denah 3D.",
                        color = CreamBackground.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onSwitchTo3D,
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Buka denah 3D", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }

        // ---- Kartu judul sinematik ----
        if (selectedCat != null && titleAlpha.value > 0.01f) {
            val idx = concert.categories.indexOfFirst { it.id == selectedCat.id } + 1
            TitleCard(
                index = idx,
                category = selectedCat,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        alpha = titleAlpha.value
                        translationY = (1f - titleAlpha.value) * 24.dp.toPx()
                    }
            )
        }

        // ---- Panorama 360° ----
        if (step == PhotoStep.VIEW || viewAlpha.value > 0.01f) {
            val catId = selectedCatId
            if (catId != null) {
                PanoramaLayer(path = photos.panoPath(catId), modifier = Modifier.fillMaxSize())
                // SurfaceView tidak mengikuti alpha graphicsLayer: pudar dibuat dengan selubung gelap di atasnya.
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - viewAlpha.value }
                        .background(DeepTealDark)
                )
            }
        }

        // ---- Bilah atas ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleButton(
                onClick = { back() },
                content = {
                    Icon(
                        if (step == PhotoStep.VIEW) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = CreamBackground
                    )
                }
            )
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Glass,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = when {
                        step == PhotoStep.VIEW && selectedCat != null ->
                            selectedSeat?.let { "${selectedCat.name} • Baris ${it.row}, Kursi ${it.number}" } ?: selectedCat.name
                        else -> "${concert.title} • ${concert.dateLabel}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = CreamBackground,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Glass,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSwitchTo3D() }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = VibrantOrange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("3D", color = CreamBackground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (step == PhotoStep.VIEW) {
            Column(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 68.dp, end = 16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassPill("Geser untuk melihat 360°")
                GlassPill(if (selectedSeat != null) "Foto dari titik acuan zona" else "Foto 360° dari zona")
                if (selectedSeat?.isRestrictedView == true || selectedCat?.isRestrictedView == true) {
                    GlassPill("Pandangan terbatas", fg = RestrictedViewAmber)
                }
            }
        }

        // ---- Panel bawah ----
        Box(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
            when (step) {
                PhotoStep.ZONE -> ZonePickerPanel(concert, selectedCatId) { enterZone(it) }
                PhotoStep.SEAT -> if (selectedCat != null) {
                    ZoneInfoPanel(selectedCat, selectedSeat, onView = { enterView() })
                }
                PhotoStep.VIEW -> if (selectedCat != null) {
                    BoardingPassCard(
                        concert = concert,
                        category = selectedCat,
                        seat = selectedSeat,
                        // "Kursi lain" kembali ke foto zona; "Zona lain" kembali ke daftar zona.
                        onAnother = { leaveView(toZones = selectedSeat == null) },
                        onChoose = {
                            if (selectedSeat != null) onChooseSeat(selectedCat.id, selectedSeat.id)
                            else onChooseTicket(selectedCat.id)
                        }
                    )
                }
            }
        }
    }
}

// ============================== Panorama ==============================

@Composable
private fun PanoramaLayer(path: String, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var glView by remember { mutableStateOf<PanoramaGlView?>(null) }
    var intro by remember { mutableStateOf<Job?>(null) }
    var yaw by remember(path) { mutableFloatStateOf(-0.9f) }
    var pitch by remember(path) { mutableFloatStateOf(0.05f) }
    var fov by remember(path) { mutableFloatStateOf(105f) }
    val bitmap by produceState<android.graphics.Bitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { VenuePhotos.bitmap(context, path, maxWidth = 4096) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val view = glView
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(glView, bitmap) {
        val v = glView ?: return@LaunchedEffect
        val b = bitmap ?: return@LaunchedEffect
        v.setPanorama(b)
        // Pembuka sinematik: berputar pelan ke arah panggung sambil "mendekat".
        intro = scope.launch {
            val a = Animatable(0f)
            val y0 = yaw
            val f0 = fov
            a.animateTo(1f, tween(2400, easing = FastOutSlowInEasing)) {
                yaw = y0 * (1f - value)
                fov = f0 + (82f - f0) * value
                v.setView(yaw, pitch, fov)
            }
        }
    }
    LaunchedEffect(glView, yaw, pitch, fov) { glView?.setView(yaw, pitch, fov) }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { PanoramaGlView(it).also { v -> glView = v } },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.onPause() }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        // Sentuhan pengguna menghentikan putaran pembuka, agar geseran tidak "ditarik balik".
                        intro?.cancel()
                        fov = (fov / zoom).coerceIn(40f, 110f)
                        val k = fov / 82f
                        yaw -= pan.x * 0.0032f * k
                        pitch = (pitch + pan.y * 0.0028f * k).coerceIn(-1.2f, 1.2f)
                    }
                }
        )
        if (bitmap == null) CircularProgressIndicator(color = VibrantOrange, modifier = Modifier.align(Alignment.Center))
    }
}

// ============================== Gambar di kanvas ==============================

private fun DrawScope.drawPhoto(img: ImageBitmap, xf: Xf, pw: Float, ph: Float, alpha: Float) {
    drawImage(
        image = img,
        dstOffset = IntOffset(xf.tx.toInt(), xf.ty.toInt()),
        dstSize = IntSize((pw * xf.k).toInt(), (ph * xf.k).toInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium
    )
}

private val PinNumberStyle = TextStyle(fontFamily = MontserratFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
private val PinNameStyle = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = CreamBackground)
private val PinPriceStyle = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = Color(0xFFFFC48A))

/** Pin zona bernomor bergaya kaca + label nama dan harga. */
private fun DrawScope.drawZonePins(
    concert: Concert,
    layout: VenueLayout,
    pose: CameraPose,
    pw: Float,
    ph: Float,
    xf: Xf,
    tm: TextMeasurer,
    selectedCatId: String?,
    alpha: Float
) {
    if (alpha <= 0f) return
    val projector = Projector(pose, pw, ph)
    concert.categories.forEachIndexed { i, cat ->
        val anchor = layout.sections[cat.id]?.labelAnchor ?: return@forEachIndexed
        val p = projector.project(anchor)?.let { xf.apply(it) } ?: return@forEachIndexed
        if (p.x < -40f || p.x > size.width + 40f || p.y < 40f || p.y > size.height) return@forEachIndexed
        val r = 15.dp.toPx()
        val sold = cat.isSoldOut
        val accent = when {
            sold -> Color(0xFF8A8F94)
            cat.id == selectedCatId -> VibrantOrange
            else -> VibrantOrange
        }
        // Tiang tipis ke lantai zona.
        drawLine(Color.White.copy(alpha = 0.55f * alpha), p, p + Offset(0f, r * 1.8f), strokeWidth = 2.dp.toPx())
        drawCircle(Color.White.copy(alpha = 0.7f * alpha), radius = 3.dp.toPx(), center = p + Offset(0f, r * 1.8f))
        drawCircle(Color.Black.copy(alpha = 0.25f * alpha), radius = r + 3.dp.toPx(), center = p + Offset(0f, 2.dp.toPx()))
        drawCircle(accent.copy(alpha = alpha), radius = r, center = p)
        drawCircle(Color.White.copy(alpha = 0.85f * alpha), radius = r, center = p, style = Stroke(1.5.dp.toPx()))
        val num = tm.measure("%02d".format(i + 1), PinNumberStyle)
        drawText(num, topLeft = p - Offset(num.size.width / 2f, num.size.height / 2f), alpha = alpha)

        val name = tm.measure(cat.name, PinNameStyle, maxLines = 1)
        val price = tm.measure(if (sold) "Habis" else "Mulai ${formatRupiah(cat.price)}", PinPriceStyle, maxLines = 1)
        val pad = 8.dp.toPx()
        val w = max(name.size.width, price.size.width) + pad * 2
        val h = name.size.height + price.size.height + pad
        val left = (p.x + r + 6.dp.toPx()).let { if (it + w > size.width - 8f) p.x - r - 6.dp.toPx() - w else it }
        val top = p.y - h / 2f
        drawRoundRect(Glass.copy(alpha = 0.78f * alpha), Offset(left, top), Size(w, h), CornerRadius(10.dp.toPx()))
        drawRoundRect(GlassBorder.copy(alpha = 0.3f * alpha), Offset(left, top), Size(w, h), CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
        drawText(name, topLeft = Offset(left + pad, top + pad / 2f), alpha = alpha)
        drawText(price, topLeft = Offset(left + pad, top + pad / 2f + name.size.height), alpha = alpha)
    }
}

/** Foto zona: sorot lantai zona (berdiri/meja) atau titik kursi berstatus langsung (kursi bernomor). */
private fun DrawScope.drawZoneDetail(
    cat: TicketCategory,
    layout: VenueLayout,
    pose: CameraPose,
    pw: Float,
    ph: Float,
    xf: Xf,
    selectedSeatId: String?,
    tm: TextMeasurer
) {
    val projector = Projector(pose, pw, ph)
    fun scr(v: Vec3) = projector.project(v)?.let { xf.apply(it) }
    val section = layout.sections[cat.id] ?: return

    if (cat.seats.isEmpty()) {
        val f = section.floor
        if (f != null) {
            val y = section.topHeight + 0.05f
            val pts = listOf(Vec3(f.x0, y, f.z0), Vec3(f.x1, y, f.z0), Vec3(f.x1, y, f.z1), Vec3(f.x0, y, f.z1)).map { scr(it) }
            if (pts.all { it != null }) {
                val path = Path().apply {
                    moveTo(pts[0]!!.x, pts[0]!!.y)
                    pts.drop(1).forEach { lineTo(it!!.x, it.y) }
                    close()
                }
                drawPath(path, VibrantOrange.copy(alpha = 0.24f))
                drawPath(path, VibrantOrange, style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f))))
            }
        }
        return
    }

    val r = 4.5.dp.toPx()
    var selectedAt: Offset? = null
    cat.seats.forEach { s ->
        val w = layout.seatPosition(s.id) ?: return@forEach
        val p = scr(w + Vec3(0f, 0.55f, 0f)) ?: return@forEach
        if (p.x < -r || p.x > size.width + r || p.y < -r || p.y > size.height + r) return@forEach
        val c = when {
            s.id == selectedSeatId -> VibrantOrange
            s.isSold -> SeatSoldColor
            s.isWheelchairAccessible -> WheelchairBlue
            else -> SeatFree
        }
        drawCircle(Color.Black.copy(alpha = 0.35f), radius = r + 1.5.dp.toPx(), center = p)
        drawCircle(c, radius = if (s.id == selectedSeatId) r * 1.6f else r, center = p)
        if (s.id == selectedSeatId) {
            drawCircle(Color.White, radius = r * 1.6f, center = p, style = Stroke(2.dp.toPx()))
            selectedAt = p
        }
    }
    val sel = selectedAt ?: return
    val seat = cat.seats.find { it.id == selectedSeatId } ?: return
    val title = tm.measure("Baris ${seat.row} · Kursi ${seat.number}", PinNameStyle.copy(fontSize = 13.sp), maxLines = 1)
    val price = tm.measure(formatRupiah(cat.price), PinPriceStyle.copy(fontSize = 11.sp), maxLines = 1)
    val pad = 10.dp.toPx()
    val w = max(title.size.width, price.size.width) + pad * 2
    val h = title.size.height + price.size.height + pad * 1.6f
    val left = (sel.x - w / 2f).coerceIn(8f, size.width - w - 8f)
    val top = (sel.y - h - 16.dp.toPx()).coerceAtLeast(70.dp.toPx())
    drawRoundRect(Glass.copy(alpha = 0.9f), Offset(left, top), Size(w, h), CornerRadius(12.dp.toPx()))
    drawRoundRect(VibrantOrange.copy(alpha = 0.6f), Offset(left, top), Size(w, h), CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx()))
    drawText(title, topLeft = Offset(left + pad, top + pad * 0.8f))
    drawText(price, topLeft = Offset(left + pad, top + pad * 0.8f + title.size.height))
}

// ============================== Panel ==============================

@Composable
private fun GlassCircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        shape = CircleShape,
        color = Glass,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick)
    ) { Box(contentAlignment = Alignment.Center) { content() } }
}

@Composable
private fun GlassPill(text: String, fg: Color = CreamBackground) {
    Surface(shape = RoundedCornerShape(50), color = Glass, border = BorderStroke(1.dp, GlassBorder)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Glass,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = modifier.fillMaxWidth()
    ) { Box(Modifier.padding(16.dp)) { content() } }
}

@Composable
private fun TitleCard(index: Int, category: TicketCategory, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Glass,
        border = BorderStroke(1.dp, VibrantOrange.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 18.dp)
        ) {
            Text(
                "ZONA %02d".format(index),
                color = VibrantOrange,
                fontFamily = MontserratFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                category.name,
                color = CreamBackground,
                fontFamily = MontserratFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                lineHeight = 28.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (category.isSoldOut) "Habis" else "Mulai ${formatRupiah(category.price)} · ${category.remainingQuota} tersisa",
                color = CreamBackground.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun ZonePickerPanel(concert: Concert, selectedCatId: String?, onPick: (String) -> Unit) {
    GlassPanel {
        Column {
            Text("Langkah 1 dari 3 · Pilih zona", style = MaterialTheme.typography.titleMedium, color = CreamBackground)
            Text(
                "Ketuk pin bernomor di foto atau pilih di bawah. Cubit untuk zoom.",
                style = MaterialTheme.typography.bodySmall,
                color = CreamBackground.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                concert.categories.forEachIndexed { i, c ->
                    val sel = c.id == selectedCatId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (sel) VibrantOrange else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, if (sel) VibrantOrange else GlassBorder),
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onPick(c.id) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                "%02d".format(i + 1),
                                color = if (sel) Color.White else VibrantOrange,
                                fontFamily = MontserratFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(c.name, color = CreamBackground, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                Text(
                                    if (c.isSoldOut) "Habis" else formatRupiah(c.price),
                                    color = CreamBackground.copy(alpha = 0.75f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneInfoPanel(category: TicketCategory, seat: SeatItem?, onView: () -> Unit) {
    val hasSeats = category.seats.isNotEmpty()
    GlassPanel {
        Column {
            Text(
                if (hasSeats) "Langkah 2 dari 3 · Pilih kursi" else "Langkah 2 dari 3 · Tinjau zona",
                style = MaterialTheme.typography.labelLarge,
                color = VibrantOrange
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        seat?.let { "${category.name} · Baris ${it.row}, Kursi ${it.number}" } ?: category.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = CreamBackground
                    )
                    Text(
                        if (category.isSoldOut) "Habis" else "${category.unitType.label} · ${category.remainingQuota} tersisa",
                        style = MaterialTheme.typography.bodySmall,
                        color = CreamBackground.copy(alpha = 0.75f)
                    )
                }
                Text(formatRupiah(category.price), color = VibrantOrange, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
            }
            if (hasSeats && seat == null) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Legend(SeatFree, "Tersedia")
                    Legend(VibrantOrange, "Terpilih")
                    Legend(SeatSoldColor, "Terjual")
                    Legend(WheelchairBlue, "Kursi roda")
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onView,
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(if (seat != null) "Lihat 360° dari kursi" else "Lihat 360° dari zona", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, color = CreamBackground.copy(alpha = 0.85f), fontSize = 11.sp)
    }
}

/** Pratinjau tiket bergaya boarding pass: data utama di atas, sobekan berlubang, lalu tombol aksi. */
@Composable
private fun BoardingPassCard(
    concert: Concert,
    category: TicketCategory,
    seat: SeatItem?,
    onAnother: () -> Unit,
    onChoose: () -> Unit
) {
    val available = concert.isOrderable && !category.isSoldOut && seat?.isSold != true
    Surface(shape = RoundedCornerShape(24.dp), color = CreamBackground, shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth()) {
        Column {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "PRATINJAU TIKET",
                        color = VibrantOrange,
                        fontFamily = MontserratFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(concert.dateLabel, color = MutedSlate, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(concert.title, style = MaterialTheme.typography.titleMedium, color = DeepTeal, maxLines = 1)
                Text(concert.venueName, style = MaterialTheme.typography.bodySmall, color = MutedSlate, maxLines = 1)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PassField("ZONA", category.name, Modifier.weight(1.4f))
                    PassField(if (seat != null) "BARIS" else "TIPE", seat?.row ?: category.unitType.label, Modifier.weight(1f))
                    PassField(if (seat != null) "KURSI" else "WAKTU", seat?.number?.toString() ?: concert.timeAndTimezone, Modifier.weight(1f))
                }
            }
            // Sobekan: garis putus-putus dengan dua lubang setengah lingkaran.
            Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                val y = size.height / 2f
                drawLine(
                    MutedSlate.copy(alpha = 0.45f),
                    Offset(14.dp.toPx(), y), Offset(size.width - 14.dp.toPx(), y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
                drawCircle(Color.Black.copy(alpha = 0.55f), radius = 9.dp.toPx(), center = Offset(0f, y))
                drawCircle(Color.Black.copy(alpha = 0.55f), radius = 9.dp.toPx(), center = Offset(size.width, y))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp)
            ) {
                OutlinedButton(
                    onClick = onAnother,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, DeepTeal),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) { Text(if (seat != null) "Kursi lain" else "Zona lain", color = DeepTeal, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onChoose,
                    enabled = available,
                    colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange, disabledContainerColor = SoftBeige),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.4f).height(50.dp)
                ) {
                    Text(
                        if (available) "Pilih · ${formatRupiah(category.price)}" else "Tidak tersedia",
                        color = if (available) Color.White else MutedSlate,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PassField(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = MutedSlate, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(value, color = CharcoalText, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}
