package com.padunada.app.ui.screens.audience

import android.widget.Toast
import com.padunada.app.ui.components.venue3d.VenueAsset
import com.padunada.app.ui.components.venue3d.VenueCameras
import com.padunada.app.ui.components.venue3d.VenuePhotos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.max
import kotlin.math.min
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.padunada.app.model.Concert
import com.padunada.app.model.SeatItem
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.components.venue3d.CameraFlight
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.Palette
import com.padunada.app.ui.components.venue3d.Projector
import com.padunada.app.ui.components.venue3d.Rgb
import com.padunada.app.ui.components.venue3d.SectionKind
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueLayout
import com.padunada.app.ui.components.venue3d.VenueModel
import com.padunada.app.ui.components.venue3d.HeroTemplates
import com.padunada.app.ui.components.venue3d.PeopleAsset
import com.padunada.app.ui.components.venue3d.ShowThemes
import com.padunada.app.ui.components.venue3d.Templates
import com.padunada.app.ui.components.venue3d.gl.DynamicScene
import com.padunada.app.ui.components.venue3d.gl.LedArt
import com.padunada.app.ui.components.venue3d.gl.ShowScene
import com.padunada.app.ui.components.venue3d.gl.StaticScene
import com.padunada.app.ui.components.venue3d.gl.VenueGlView
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.PlusJakartaSansFontFamily
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.RestrictedViewBg
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SoldOutDark
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBlue
import com.padunada.app.viewmodel.PadunadaViewModel
import kotlinx.coroutines.launch

private enum class Step3D { ZONE, SEAT, VIEW }

private fun Rgb.toColor() = Color(r, g, b)

/**
 * Denah 3D interaktif (OpenGL ES 3): Pilih zona → Pilih kursi / tinjau zona → Pandangan dari kursi.
 * Kamera terbang di jalur kurva antar langkah; geser untuk memutar (atau melihat sekeliling di POV),
 * cubit untuk zoom. POV selalu berlabel perkiraan karena dibangun dari denah, bukan foto venue.
 */
@Composable
fun Venue3DScreen(
    concertId: String,
    initialCategoryId: String?,
    initialSeatId: String?,
    startInPov: Boolean,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onProceedToSummary: () -> Unit
) {
    val concerts by viewModel.concerts.collectAsState()
    val concert = concerts.find { it.id == concertId }

    if (concert == null || !concert.hasFloorPlan || concert.categories.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(DeepTealDark),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text("Denah 3D belum tersedia", color = CreamBackground, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onBack) { Text("Kembali", color = CreamBackground) }
            }
        }
        return
    }

    val context = LocalContext.current

    // Foto fotorealistis (render Blender) bila tersedia dan cocok dengan denah saat ini; selain itu 3D.
    val photoKey = remember(concert) { VenuePhotos.layoutHash(concert) }
    val photoLoad by produceState<PhotoLoad>(PhotoLoad.Loading, concert.id, photoKey) {
        value = PhotoLoad.Done(withContext(Dispatchers.IO) { VenuePhotos.load(context, concert) })
    }
    var use3D by rememberSaveable(concertId) { mutableStateOf(false) }
    // Zona/kursi/langkah terkini, dibawa saat berpindah antara mode Foto dan 3D.
    var curCat by rememberSaveable(concertId) { mutableStateOf(initialCategoryId) }
    var curPov by rememberSaveable(concertId) { mutableStateOf(startInPov) }
    val onSelection: (String?, Boolean) -> Unit = { c, pov -> curCat = c; curPov = pov }
    // Kursi/jumlah/meja yang dipilih langsung di denah; dibawa saat berpindah Foto ⇄ 3D.
    val pick = rememberSaveable(concertId, saver = VenuePick.Saver) {
        VenuePick(initialCategoryId, listOfNotNull(initialSeatId))
    }
    // "Ringkasan" langsung dari denah: draf pesanan dibuat di sini, tanpa halaman pilih kursi terpisah.
    val onOrder: (TicketCategory) -> Unit = { cat ->
        val latest = viewModel.concerts.value.find { it.id == concertId }
        val draft = latest?.categories?.find { it.id == cat.id }?.let { fresh ->
            pick.draft(latest, fresh) { n -> viewModel.assignSystemSeats(concertId, fresh.id, n) }
        }
        if (draft != null) {
            viewModel.setOrderDraft(draft)
            onProceedToSummary()
        }
    }
    val photoSet = (photoLoad as? PhotoLoad.Done)?.set
    if (photoLoad is PhotoLoad.Loading) {
        Box(Modifier.fillMaxSize().background(DeepTealDark), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = VibrantOrange)
        }
        return
    }
    if (photoSet != null && !use3D) {
        VenuePhotoContent(
            concert = concert,
            photos = photoSet,
            initialCategoryId = curCat,
            startInPov = curPov,
            pick = pick,
            onBack = onBack,
            onOrder = onOrder,
            onSwitchTo3D = { use3D = true },
            onSelectionChange = onSelection
        )
        return
    }

    // Model Blender (kota, arsitektur, tribun) diurai di latar; tampilkan layar muat sebentar.
    val family = concert.venueFamily
    val assetState by produceState<AssetLoad>(AssetLoad.Loading, family) {
        value = withContext(Dispatchers.Default) { AssetLoad.Ready(VenueAsset.load(context, family), PeopleAsset.load(context)) }
    }
    val ready = assetState as? AssetLoad.Ready
    if (ready == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(NightBackdrop),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = VibrantOrange)
        }
        return
    }

    Venue3DContent(
        concert = concert,
        asset = ready.mesh,
        spectators = ready.people,
        initialCategoryId = curCat,
        startInPov = curPov,
        pick = pick,
        onBack = onBack,
        onOrder = onOrder,
        onSwitchToPhoto = if (photoSet != null) ({ use3D = false }) else null,
        onSelectionChange = onSelection
    )
}

private sealed interface PhotoLoad {
    data object Loading : PhotoLoad
    class Done(val set: VenuePhotos.PhotoSet?) : PhotoLoad
}

private sealed interface AssetLoad {
    data object Loading : AssetLoad
    class Ready(val mesh: FloatArray?, val people: PeopleAsset.Crowd?) : AssetLoad
}

@Composable
private fun Venue3DContent(
    concert: Concert,
    asset: FloatArray?,
    spectators: PeopleAsset.Crowd?,
    initialCategoryId: String?,
    startInPov: Boolean,
    pick: VenuePick,
    onBack: () -> Unit,
    onOrder: (TicketCategory) -> Unit,
    onSwitchToPhoto: (() -> Unit)? = null,
    onSelectionChange: (categoryId: String?, inView: Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    val layout = remember(concert) { VenueLayout(concert) }
    val model = remember(layout, asset) { VenueModel(layout, asset, liveShow = true) }
    val crowd = remember(model) { model.crowd() }
    val span = model.worldSpan

    val initialCat = concert.categories.find { it.id == initialCategoryId }

    var step by remember {
        mutableStateOf(
            when {
                initialCat != null && startInPov -> Step3D.VIEW
                initialCat != null -> Step3D.SEAT
                else -> Step3D.ZONE
            }
        )
    }
    var selectedCatId by remember { mutableStateOf(initialCat?.id) }

    val selectedCat = concert.categories.find { it.id == selectedCatId }
    // Kursi terpilih (bisa beberapa); POV dan keterangan memakai kursi terakhir yang diketuk.
    val pickedSeatIds = selectedCat?.let { pick.seatIds(it) }.orEmpty()
    val selectedSeat = selectedCat?.let { pick.seats(it).lastOrNull() }
    val selectedSeatId = selectedSeat?.id
    LaunchedEffect(selectedCatId, step) {
        onSelectionChange(if (step == Step3D.ZONE) null else selectedCatId, step == Step3D.VIEW)
    }

    // ---- Pose kamera per langkah ----
    fun overviewPose(distance: Float = span * 1.45f) = VenueCameras.overview(layout, distance)
    fun focusPose(catId: String) = VenueCameras.focus(layout, catId)
    fun povPose(catId: String, seatId: String?) = VenueCameras.pov(layout, catId, seatId)

    // Selalu baca state terbaru agar kamera terbang ke zona/kursi yang baru diketuk.
    fun poseFor(s: Step3D): CameraPose {
        val catId = selectedCatId
        return when {
            s == Step3D.VIEW && catId != null -> povPose(catId, selectedSeatId)
            s == Step3D.SEAT && catId != null -> focusPose(catId)
            else -> overviewPose()
        }
    }

    var flight by remember {
        val start = when {
            initialCat != null && startInPov -> focusPose(initialCat.id)
            initialCat != null -> overviewPose()
            else -> overviewPose(distance = span * 1.9f)
        }
        mutableStateOf(CameraFlight(start, poseFor(step), lift = span * 0.12f, approach = 6f))
    }
    val progress = remember { Animatable(0f) }
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }      // orbit: pengali jarak (<1 = mendekat)
    var povZoom by remember { mutableFloatStateOf(1f) }   // POV: pengali fokus lensa (>1 = mendekat)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val minOrbitDistance = max(6f, span * 0.12f)
    val maxOrbitDistance = span * 2.4f

    fun currentPose(): CameraPose {
        val base = flight.at(progress.value)
        return if (step == Step3D.VIEW) {
            base.look(dragYaw, dragPitch).let { it.copy(fovDeg = it.fovDeg / povZoom) }
        } else {
            val p = base.orbit(dragYaw, dragPitch).zoom(zoom, minDistance = minOrbitDistance, maxDistance = maxOrbitDistance)
            // Saat pengguna memutar/zoom, jaga mata kamera di atas kursi/penonton (tidak menembus tribun).
            val minY = p.target.y + 4f
            if ((zoom == 1f && dragPitch == 0f) || p.eye.y >= minY) return p
            val off = p.eye - p.target
            val d = off.length()
            val h = minY - p.target.y
            if (h >= d) return p.copy(eye = Vec3(p.target.x + off.x * 0.05f, minY, p.target.z + off.z * 0.05f))
            val hz = kotlin.math.sqrt(off.x * off.x + off.z * off.z).coerceAtLeast(1e-3f)
            val k = kotlin.math.sqrt(d * d - h * h) / hz
            p.copy(eye = Vec3(p.target.x + off.x * k, minY, p.target.z + off.z * k))
        }
    }

    /**
     * Zoom dengan batas yang dihitung dari pose saat ini, supaya nilai tidak menumpuk melewati batas
     * (penyebab zoom terasa macet saat arah cubitan dibalik). [factor] > 1 = mendekat.
     */
    fun applyZoom(factor: Float) {
        val base = flight.at(progress.value)
        if (step == Step3D.VIEW) {
            povZoom = (povZoom * factor).coerceIn(base.fovDeg / 85f, base.fovDeg / 16f)
        } else {
            val d = (base.eye - base.target).length().coerceAtLeast(0.1f)
            val lo = (minOrbitDistance / d).coerceAtMost(1f)
            val hi = (maxOrbitDistance / d).coerceAtLeast(1f)
            zoom = (zoom / factor).coerceIn(lo, hi)
        }
    }

    /** Putar kamera; pitch dijepit terhadap pose dasar agar tidak menumpuk di luar batas. */
    fun applyRotate(dYaw: Float, dPitch: Float) {
        val base = flight.at(progress.value)
        val v = if (step == Step3D.VIEW) base.target - base.eye else base.eye - base.target
        val basePitch = kotlin.math.atan2(v.y, kotlin.math.sqrt(v.x * v.x + v.z * v.z))
        dragYaw += dYaw
        dragPitch = if (step == Step3D.VIEW) {
            (dragPitch + dPitch).coerceIn(-0.9f - basePitch, 0.9f - basePitch)
        } else {
            (dragPitch + dPitch).coerceIn(min(0.22f - basePitch, 0f), 1.45f - basePitch)
        }
    }

    fun animateZoom(factor: Float) {
        scope.launch {
            var applied = 1f
            animate(1f, factor, animationSpec = tween(260, easing = FastOutSlowInEasing)) { v, _ ->
                applyZoom(v / applied)
                applied = v
            }
        }
    }

    fun goTo(newStep: Step3D) {
        val start = currentPose()
        step = newStep
        dragYaw = 0f
        dragPitch = 0f
        zoom = 1f
        povZoom = 1f
        val target = poseFor(newStep)
        val toPov = newStep == Step3D.VIEW
        flight = CameraFlight(
            start, target,
            lift = if (toPov) span * 0.08f else span * 0.1f,
            approach = if (toPov) 7f else 0f
        )
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = if (toPov) 2600 else 1700, easing = FastOutSlowInEasing))
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 2200, easing = FastOutSlowInEasing))
    }

    fun back() {
        when (step) {
            Step3D.VIEW -> goTo(Step3D.SEAT)
            Step3D.SEAT -> goTo(Step3D.ZONE)
            Step3D.ZONE -> onBack()
        }
    }
    BackHandler { back() }

    // Lampu rumah menyala saat memilih, lalu meredup menuju suasana konser saat melihat dari kursi.
    val houseLights by animateFloatAsState(
        targetValue = when (step) {
            Step3D.ZONE -> 0.45f
            Step3D.SEAT -> 1f
            Step3D.VIEW -> 0f
        },
        animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
        label = "houseLights"
    )

    // ---- GL view dan data scene ----
    var glView by remember { mutableStateOf<VenueGlView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, glView) {
        val view = glView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(glView, model) {
        val view = glView ?: return@LaunchedEffect
        val show = withContext(Dispatchers.Default) {
            val theme = ShowThemes.of(concert.id)
            val (title, subtitle) = ShowThemes.screenText(concert.title)
            val art = LedArt(context, theme, title, subtitle, concert.id, concert.title)
            ShowScene(
                theme, model.stageGlows, art.main(), art.side(), art.ribbon(),
                tiers = if (layout.isBowl) layout.tiers else emptyList(),
                room = model.interior?.rect,
                people = spectators?.atlas
            )
        }
        view.renderer.submitStatic(
            StaticScene(
                mesh = model.staticMesh,
                beams = model.beamMesh,
                batches = model.staticBatches.values.toList(),
                fogDensity = 0.2f / span,
                shadowCenter = Vec3(layout.footprint.cx, 0f, layout.footprint.cz),
                shadowRadius = span * 0.85f,
                show = show
            )
        )
        view.requestRender()
    }
    // Di POV, zona sendiri tidak disorot oranye dan kursi yang "diduduki" tidak digambar.
    val viewState = VenueModel.ViewState(
        selectedCategoryId = if (step == Step3D.VIEW) null else selectedCatId,
        focusCategoryId = if (step != Step3D.ZONE) selectedCatId else null,
        selectedSeatId = selectedSeatId,
        hiddenSeatId = if (step == Step3D.VIEW) selectedSeatId else null,
        selectedSeatIds = pickedSeatIds,
        immersive = step == Step3D.VIEW
    )
    LaunchedEffect(glView, viewState) {
        val view = glView ?: return@LaunchedEffect
        // Kursi dan penonton di sekitar kamera memakai model rinci, yang jauh memakai model sederhana.
        val eye = poseFor(step).eye
        val inPov = step == Step3D.VIEW
        val pickingSeat = step == Step3D.SEAT
        val scene = withContext(Dispatchers.Default) {
            val seats = model.seatInstances(viewState)
            val (people, tables) = crowd
            // Saat memilih kursi pengguna bisa mendekat, jadi baris yang bisa dipilih (dan sekitarnya) tetap model biasa.
            val seatBatches = if (pickingSeat) {
                val rows = layout.seats.filter { it.categoryId == selectedCatId && it.dataSeatId != null }.map { it.pos }
                val focus = if (rows.isEmpty()) poseFor(step).target else rows.fold(Vec3(0f, 0f, 0f)) { a, p -> a + p } * (1f / rows.size)
                val reach = rows.maxOfOrNull { (it - focus).length() } ?: 0f
                seats.split(focus, 0f, emptyList(), (reach + 6f).coerceIn(12f, 45f), Templates.seatFar)
            } else {
                seats.split(eye, 7f, listOf(HeroTemplates.seat), 24f, Templates.seatFar)
            }
            val peopleBatches = if (spectators != null) people.asPeople(spectators.people, eye, 9f, if (pickingSeat) 45f else 18f)
            else if (pickingSeat) listOf(people) else people.split(eye, 9f, if (inPov) HeroTemplates.people else emptyList(), 35f, HeroTemplates.crowdFar)
            DynamicScene(model.zoneFloors(viewState), seatBatches + peopleBatches + tables)
        }
        view.renderer.submitDynamic(scene)
        view.requestRender()
    }
    LaunchedEffect(glView) {
        val view = glView ?: return@LaunchedEffect
        snapshotFlow { currentPose() to houseLights }.collect { (pose, house) ->
            view.renderer.pose = pose
            view.renderer.houseLights = house
            view.renderer.interior = model.interior?.factor(pose.eye) ?: 0f
            view.requestRender()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(NightBackdrop)) {
        AndroidView(
            factory = { ctx -> VenueGlView(ctx).also { glView = it } },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.onPause() }
        )

        // Lapisan gestur + label di atas GL.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(step) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val pinching = kotlin.math.abs(gestureZoom - 1f) > 0.004f
                        if (pinching) applyZoom(gestureZoom)
                        // Saat mencubit, geseran titik tengah jari tidak ikut memutar kamera.
                        val panScale = if (pinching) 0.25f else 1f
                        if (step == Step3D.VIEW) {
                            // Makin dekat (FOV sempit), makin pelan putarannya.
                            val s = panScale / povZoom
                            applyRotate(-pan.x * 0.0035f * s, pan.y * 0.0028f * s)
                        } else {
                            applyRotate(-pan.x * 0.005f * panScale, pan.y * 0.004f * panScale)
                        }
                    }
                }
                .pointerInput(step, selectedCatId) {
                    detectTapGestures { tap ->
                        if (step == Step3D.VIEW || canvasSize == IntSize.Zero) return@detectTapGestures
                        val projector = Projector(currentPose(), canvasSize.width.toFloat(), canvasSize.height.toFloat())
                        val origin = projector.pose.eye
                        val dir = projector.ray(tap)
                        val catId = selectedCatId
                        if (step == Step3D.SEAT && catId != null) {
                            val seatId = layout.pickDataSeat(catId, origin, dir)
                            if (seatId != null) {
                                val cat = concert.categories.find { it.id == catId }
                                val seat = cat?.seats?.find { it.id == seatId }
                                if (cat != null && seat != null && !seat.isSold &&
                                    cat.unitType == TicketUnitType.SELF_SELECTED_SEAT && concert.isOrderable &&
                                    !pick.toggleSeat(cat, seat)
                                ) {
                                    Toast.makeText(context, "Maksimal ${VenuePick.MAX_SEATS} kursi per pesanan", Toast.LENGTH_SHORT).show()
                                }
                                return@detectTapGestures
                            }
                        }
                        val zoneId = layout.pickZone(origin, dir) ?: return@detectTapGestures
                        if (step == Step3D.SEAT && zoneId == selectedCatId) return@detectTapGestures
                        selectedCatId = zoneId
                        goTo(Step3D.SEAT)
                    }
                }
        ) {
            val projector = Projector(currentPose(), size.width, size.height)
            when (step) {
                Step3D.ZONE -> drawZoneLabels(layout, projector, textMeasurer, selectedCatId)
                Step3D.SEAT -> if (selectedCat != null) {
                    drawRowLabels(layout, selectedCat.id, projector, textMeasurer)
                    val seatPos = selectedSeat?.let { layout.seatPosition(it.id) }
                    if (selectedSeat != null && seatPos != null) {
                        drawTooltip(
                            projector, seatPos + Vec3(0f, 1.6f, 0f), textMeasurer,
                            caption = selectedCat.name,
                            title = "Baris ${selectedSeat.row}, Kursi ${selectedSeat.number}",
                            detail = formatRupiah(selectedCat.price),
                            dotColor = VibrantOrange
                        )
                    } else {
                        val anchor = layout.infoAnchor(selectedCat.id)
                        if (anchor != null) {
                            drawTooltip(
                                projector, anchor, textMeasurer,
                                caption = "Mulai ${formatRupiah(selectedCat.price)}",
                                title = selectedCat.name,
                                detail = if (selectedCat.isSoldOut) "Habis" else "${selectedCat.remainingQuota} tersisa",
                                dotColor = if (selectedCat.isSoldOut) SoldOutDark else LightTeal
                            )
                        }
                    }
                }
                Step3D.VIEW -> Unit
            }
        }

        // ---- Bilah atas ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = DeepTeal.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, LightTeal.copy(alpha = 0.35f)),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { back() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (step == Step3D.VIEW) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = CreamBackground
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = DeepTeal.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, LightTeal.copy(alpha = 0.35f)),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = if (step == Step3D.VIEW && selectedCat != null) {
                        selectedSeat?.let { "${selectedCat.name} • Baris ${it.row}, Kursi ${it.number}" }
                            ?: "${selectedCat.name} • titik acuan zona"
                    } else {
                        "${concert.title} • ${concert.dateLabel}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = CreamBackground,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            if (onSwitchToPhoto != null) {
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = DeepTeal.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, LightTeal.copy(alpha = 0.35f)),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSwitchToPhoto() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = VibrantOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Foto", color = CreamBackground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (step == Step3D.VIEW) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 68.dp, end = 16.dp),
                horizontalAlignment = Alignment.End
            ) {
                Pill(text = "Geser untuk melihat sekeliling", fg = CreamBackground, bg = DeepTeal.copy(alpha = 0.85f))
                Spacer(Modifier.height(6.dp))
                Pill(text = "POV perkiraan", fg = DeepTeal, bg = CreamBackground)
                if (selectedSeat?.isRestrictedView == true || selectedCat?.isRestrictedView == true) {
                    Spacer(Modifier.height(6.dp))
                    Pill(text = "Pandangan terbatas", fg = RestrictedViewAmber, bg = RestrictedViewBg)
                }
            }
        }

        // ---- Tombol zoom (alternatif cubit; juga untuk aksesibilitas) ----
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ZoomButton(icon = Icons.Rounded.Add, description = "Perbesar") { animateZoom(1.45f) }
            ZoomButton(icon = Icons.Rounded.Remove, description = "Perkecil") { animateZoom(1f / 1.45f) }
        }

        // ---- Kartu langkah ----
        StepCard(
            concert = concert,
            step = step,
            selectedCat = selectedCat,
            selectedSeat = selectedSeat,
            pick = pick,
            onViewFromHere = { goTo(Step3D.VIEW) },
            onAnother = { goTo(Step3D.SEAT) },
            onOrder = onOrder,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun ZoomButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = DeepTeal.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, LightTeal.copy(alpha = 0.35f)),
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = description, tint = CreamBackground)
        }
    }
}

/** Tombol masuk ke Denah 3D, dipakai di Lokasi Konser dan Pilih Tiket. */
@Composable
fun Open3DButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DeepTeal,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(shape = RoundedCornerShape(10.dp), color = VibrantOrange) {
                Text(
                    "3D",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Jelajahi Denah 3D", style = MaterialTheme.typography.titleSmall, color = CreamBackground)
                Text(
                    "Pilih zona, pilih kursi, lalu lihat dari kursi",
                    style = MaterialTheme.typography.bodySmall,
                    color = CreamBackground.copy(alpha = 0.8f)
                )
            }
            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = CreamBackground)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepCard(
    concert: Concert,
    step: Step3D,
    selectedCat: TicketCategory?,
    selectedSeat: SeatItem?,
    pick: VenuePick,
    onViewFromHere: () -> Unit,
    onAnother: () -> Unit,
    onOrder: (TicketCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasSeats = selectedCat?.unitType == TicketUnitType.SELF_SELECTED_SEAT && selectedCat.seats.isNotEmpty()
    val stepIndex = when (step) {
        Step3D.ZONE -> 0
        Step3D.SEAT -> 1
        Step3D.VIEW -> 2
    }
    val labels = listOf("Zona", if (hasSeats) "Kursi" else "Posisi", "Pandangan")

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = CardSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, SubtleOutline),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (step != Step3D.VIEW) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    labels.forEachIndexed { i, label ->
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (i <= stepIndex) VibrantOrange else SubtleOutline)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (i <= stepIndex) DeepTeal else MutedSlate
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            when (step) {
                Step3D.ZONE -> {
                    Text(
                        "Langkah 1 dari 3 · Pilih zona",
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepTeal
                    )
                    Text(
                        "Ketuk zona untuk melihat harga dan sisa kuota. Geser untuk memutar, cubit untuk zoom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(Palette.SeatAvailable.toColor(), "Tersedia")
                        LegendDot(Palette.Selected.toColor(), "Terpilih")
                        LegendDot(Palette.Sold.toColor(), "Habis")
                        LegendDot(Palette.Closed.toColor(), "Ditutup")
                    }
                }

                Step3D.SEAT -> {
                    if (selectedCat == null) return@Column
                    Text(
                        when {
                            hasSeats -> "Langkah 2 dari 3 · Pilih kursi"
                            selectedCat.unitType == TicketUnitType.TABLE_OR_SESSION -> "Langkah 2 dari 3 · Pilih meja/sesi"
                            else -> "Langkah 2 dari 3 · Pilih jumlah tiket"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = VibrantOrange
                    )
                    Spacer(Modifier.height(4.dp))
                    PickControls(
                        concert = concert,
                        category = selectedCat,
                        pick = pick,
                        colors = PickColors.Light,
                        viewLabel = "POV",
                        onView = onViewFromHere,
                        onOrder = { onOrder(selectedCat) },
                        legend = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LegendDot(Palette.SeatAvailable.toColor(), "Tersedia")
                                LegendDot(Palette.Selected.toColor(), "Terpilih")
                                LegendDot(Palette.Sold.toColor(), "Terjual")
                                LegendDot(Palette.Wheelchair.toColor(), "Kursi roda")
                                LegendDot(Palette.OutsideBlock.toColor(), "Di luar blok")
                            }
                        }
                    )
                }

                Step3D.VIEW -> {
                    if (selectedCat == null) return@Column
                    val count = pick.count(selectedCat)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onAnother,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, DeepTeal),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text(
                                when {
                                    hasSeats && count == 0 -> "Pilih kursi"
                                    hasSeats -> "Ubah kursi"
                                    else -> "Ubah jumlah"
                                },
                                color = DeepTeal,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OrderButton(
                            orderable = concert.isOrderable && !selectedCat.isSoldOut,
                            count = count,
                            colors = PickColors.Light,
                            onOrder = { onOrder(selectedCat) },
                            modifier = Modifier.weight(1.3f).height(50.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = CharcoalText, fontSize = 11.sp)
    }
}

@Composable
private fun Pill(text: String, fg: Color, bg: Color) {
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

// ---- Gambar label di atas scene ----

/** Warna dasar sebelum adegan malam selesai digambar. */
private val NightBackdrop = Color(0xFF0B0A12)

private val LabelStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 10.sp,
    color = CreamBackground
)

private fun DrawScope.drawZoneLabels(
    layout: VenueLayout,
    projector: Projector,
    textMeasurer: TextMeasurer,
    selectedCatId: String?
) {
    layout.sections.values.forEach { s ->
        val p = projector.project(s.labelAnchor) ?: return@forEach
        if (p.x < -50f || p.x > size.width + 50f || p.y < 0f || p.y > size.height) return@forEach
        val selected = s.category.id == selectedCatId
        val measured = textMeasurer.measure(s.category.name, LabelStyle, maxLines = 1)
        val w = measured.size.width + 16f
        val h = measured.size.height + 8f
        val left = (p.x - w / 2f).coerceIn(8f, (size.width - w - 8f).coerceAtLeast(8f))
        drawRoundRect(
            color = if (selected) VibrantOrange else DeepTealDark.copy(alpha = 0.85f),
            topLeft = Offset(left, p.y - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f)
        )
        drawText(measured, topLeft = Offset(left + 8f, p.y - measured.size.height / 2f))
    }
}

private fun DrawScope.drawRowLabels(
    layout: VenueLayout,
    categoryId: String,
    projector: Projector,
    textMeasurer: TextMeasurer
) {
    layout.rowAnchors(categoryId).forEach { (row, anchor) ->
        val p = projector.project(anchor) ?: return@forEach
        val measured = textMeasurer.measure("Baris $row", LabelStyle.copy(color = DeepTeal), maxLines = 1)
        val w = measured.size.width + 14f
        val h = measured.size.height + 6f
        val left = (p.x - w - 6f).coerceIn(8f, size.width - w - 8f)
        drawRoundRect(
            color = CreamBackground.copy(alpha = 0.94f),
            topLeft = Offset(left, p.y - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f)
        )
        drawText(measured, topLeft = Offset(left + 7f, p.y - measured.size.height / 2f))
    }
}

/** Gelembung info: keterangan kecil, judul tebal, dan titik status. */
private fun DrawScope.drawTooltip(
    projector: Projector,
    anchor: Vec3,
    textMeasurer: TextMeasurer,
    caption: String,
    title: String,
    detail: String,
    dotColor: Color
) {
    val p = projector.project(anchor) ?: return
    val captionLayout = textMeasurer.measure(
        caption, TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = 10.sp, color = MutedSlate), maxLines = 1
    )
    val titleLayout = textMeasurer.measure(
        title,
        TextStyle(fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = DeepTeal),
        maxLines = 1
    )
    val detailLayout = textMeasurer.measure(
        detail, TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = 10.sp, color = CharcoalText), maxLines = 1
    )
    val pad = 10.dp.toPx()
    val dot = 6.dp.toPx()
    val contentW = maxOf(captionLayout.size.width, titleLayout.size.width, detailLayout.size.width + (dot + 4.dp.toPx()).toInt())
    val w = contentW + pad * 2
    val h = captionLayout.size.height + titleLayout.size.height + detailLayout.size.height + pad * 2
    val pointer = 8.dp.toPx()
    val left = (p.x - w / 2f).coerceIn(8f, size.width - w - 8f)
    val top = (p.y - h - pointer).coerceAtLeast(70.dp.toPx())

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.18f),
        topLeft = Offset(left + 2f, top + 4f),
        size = Size(w, h),
        cornerRadius = CornerRadius(12.dp.toPx())
    )
    drawRoundRect(color = CardSurface, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(12.dp.toPx()))
    val tip = androidx.compose.ui.graphics.Path().apply {
        val cx = p.x.coerceIn(left + 16f, left + w - 16f)
        moveTo(cx - pointer, top + h - 1f)
        lineTo(cx + pointer, top + h - 1f)
        lineTo(cx, top + h + pointer)
        close()
    }
    drawPath(tip, CardSurface)

    var y = top + pad
    drawText(captionLayout, topLeft = Offset(left + pad, y))
    y += captionLayout.size.height
    drawText(titleLayout, topLeft = Offset(left + pad, y))
    y += titleLayout.size.height
    drawCircle(dotColor, radius = dot / 2f, center = Offset(left + pad + dot / 2f, y + detailLayout.size.height / 2f))
    drawText(detailLayout, topLeft = Offset(left + pad + dot + 4.dp.toPx(), y))
}
