package com.padunada.app.ui.screens.audience

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.OrderDraft
import com.padunada.app.model.SeatItem
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.RestrictedViewBadge
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.components.SpatialFloorPlanCanvas
import com.padunada.app.ui.components.VipSeatMapCanvas
import com.padunada.app.ui.components.WheelchairAccessBadge
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.RestrictedViewBg
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SoldOutDark
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBlue
import com.padunada.app.viewmodel.PadunadaViewModel

/**
 * KT 07 Pilih Tiket: Denah interaktif + daftar kategori tersinkron dua arah.
 * Mendukung 4 tipe unit tiket: zona berdiri/duduk bebas, kursi ditentukan sistem,
 * kursi dipilih sendiri (KT 08), dan meja/sofa/daybed/sesi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectTicketScreen(
    concertId: String,
    initialCategoryId: String?,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenVipSeatPicker: (String) -> Unit,
    onProceedToSummary: () -> Unit,
    onOpenVenueLocation: () -> Unit,
    onOpen3D: (categoryId: String?, pov: Boolean) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val concert = concerts.find { it.id == concertId }

    if (concert == null) {
        Column(modifier = Modifier.fillMaxSize().background(CreamBackground)) {
            PadunadaTopBar(title = "Pilih Tiket", showBack = true, onBack = onBack, onOpenAccount = onOpenAccount)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Konser tidak ditemukan.", color = MutedSlate)
            }
        }
        return
    }

    val defaultCat = concert.categories.find { it.id == initialCategoryId && !it.isSoldOut }
        ?: concert.categories.firstOrNull { !it.isSoldOut }
        ?: concert.categories.firstOrNull()

    // Saveable: pilihan tetap ada setelah kembali dari Denah 3D.
    var selectedCategoryId by rememberSaveable(concert.id, initialCategoryId) {
        mutableStateOf(defaultCat?.id)
    }
    var quantity by rememberSaveable(selectedCategoryId) { mutableIntStateOf(if (concert.isArchiveSimulation) 2 else 1) }
    var selectedUnitIds by remember(selectedCategoryId) { mutableStateOf(setOf<String>()) }

    val selectedCategory = concert.categories.find { it.id == selectedCategoryId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Pilih Tiket",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (!concert.isOrderable) {
            val (blockTitle, blockBody) = when {
                concert.editorialStatus == EditorialStatus.POSTPONED ||
                    concert.editorialStatus == EditorialStatus.CANCELLED ->
                    "Acara ${concert.editorialStatus.label}" to concert.officialGuidance.ifBlank {
                        "Pemesanan dihentikan mengikuti pengumuman resmi penyelenggara."
                    }
                !concert.hasFloorPlan || concert.categories.isEmpty() ->
                    "Denah belum tersedia" to concert.officialGuidance.ifBlank {
                        "Penyelenggara belum merilis denah resmi dan rincian unit tiket untuk acara ini."
                    }
                concert.floorPlanNeedsReview ->
                    "Denah sedang ditinjau" to "Lokasi acara berubah. Pemesanan dibuka kembali setelah denah " +
                        "cocok dengan venue dan data tiket yang berlaku."
                else -> "Pemesanan belum dibuka" to "Tiket untuk acara ini habis atau detailnya belum diumumkan. " +
                    "Pantau ${concert.officialChannel}."
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RestrictedViewBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(blockTitle, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = blockBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CharcoalText
                        )
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = concert.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal
                        )
                        Text(
                            text = "${concert.venueName} • ${concert.stageConfig.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenVenueLocation,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Info Venue", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                    }
                }
            }

            item {
                Open3DButton(onClick = { onOpen3D(selectedCategoryId, false) })
            }

            // Two-way synchronized interactive spatial floorplan
            item {
                SpatialFloorPlanCanvas(
                    venueFamily = concert.venueFamily,
                    stageConfig = concert.stageConfig,
                    categories = concert.categories,
                    selectedCategoryId = selectedCategoryId,
                    onSelectCategory = { catId ->
                        selectedCategoryId = catId
                    }
                )
            }

            item {
                Text(
                    text = "Daftar Zona & Kategori 2D",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal
                )
            }

            items(concert.categories, key = { it.id }) { cat ->
                val isSelected = cat.id == selectedCategoryId
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) OrangeSoftTint else CardSurface,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) VibrantOrange else SubtleOutline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { selectedCategoryId = cat.id }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = VibrantOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepTeal
                                )
                            }

                            Text(
                                text = formatRupiah(cat.price),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (cat.isSoldOut) MutedSlate else VibrantOrange,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cat.unitType.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepTeal
                        )
                        Text(
                            text = cat.unitType.helperText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (cat.isSoldOut) {
                                SemanticTagBadge("Terjual Habis ✕", Color.White, SoldOutDark)
                            } else {
                                SemanticTagBadge("Tersedia (${cat.remainingQuota})", DeepTeal, MintTint)
                            }
                            if (cat.isRestrictedView) RestrictedViewBadge()
                            if (cat.isWheelchairAccessible) WheelchairAccessBadge()
                            if (cat.subZones.isNotEmpty()) {
                                SemanticTagBadge(
                                    text = "Subzona: ${cat.subZones.joinToString(", ")}",
                                    fgColor = CharcoalText,
                                    bgColor = SoftBeige
                                )
                            }
                        }

                        // Expanded interactive control when selected
                        if (isSelected && !cat.isSoldOut) {
                            Spacer(modifier = Modifier.height(12.dp))
                            when (cat.unitType) {
                                TicketUnitType.STANDING_OR_FREE, TicketUnitType.SYSTEM_ASSIGNED_SEAT -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = SoftBeige,
                                                border = BorderStroke(1.dp, SubtleOutline),
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .clickable { if (quantity > 1) quantity-- }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.Remove, contentDescription = "Kurangi", tint = DeepTeal, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Text(
                                                text = "$quantity tiket",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = CharcoalText,
                                                modifier = Modifier.padding(horizontal = 14.dp)
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = DeepTeal,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        if (quantity < minOf(8, cat.remainingQuota)) quantity++
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Rounded.Add, contentDescription = "Tambah", tint = CreamBackground, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { onOpen3D(cat.id, true) },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, DeepTeal)
                                        ) {
                                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("POV Zona", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                                        }
                                    }
                                }

                                TicketUnitType.TABLE_OR_SESSION -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        cat.tableUnits.forEach { unit ->
                                            val chosen = unit.id in selectedUnitIds
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = when {
                                                    unit.isSold -> SoftBeige
                                                    chosen -> DeepTeal
                                                    else -> CardSurface
                                                },
                                                border = BorderStroke(1.dp, if (chosen) DeepTeal else SubtleOutline),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(enabled = !unit.isSold) {
                                                        selectedUnitIds = if (chosen) {
                                                            selectedUnitIds - unit.id
                                                        } else {
                                                            selectedUnitIds + unit.id
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "${unit.name} • ${unit.capacityLabel}",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = if (chosen) CreamBackground else CharcoalText
                                                        )
                                                        Text(
                                                            text = unit.terms,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (chosen) CreamBackground.copy(alpha = 0.85f) else MutedSlate
                                                        )
                                                    }
                                                    Text(
                                                        text = when {
                                                            unit.isSold -> "Habis ✕"
                                                            chosen -> "Terpilih ✓"
                                                            else -> "Pilih"
                                                        },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (chosen) VibrantOrange else DeepTeal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                TicketUnitType.SELF_SELECTED_SEAT -> {
                                    Text(
                                        text = "Klik tombol di bawah untuk memilih nomor kursi bernomor di denah VIP (KT 08) beserta simulasi Lihat dari Kursi.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DeepTeal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Confirmation / Navigation Bar
        if (selectedCategory != null && !selectedCategory.isSoldOut && concert.isOrderable) {
            val totalQty = when (selectedCategory.unitType) {
                TicketUnitType.TABLE_OR_SESSION -> selectedUnitIds.size
                TicketUnitType.SELF_SELECTED_SEAT -> 0
                else -> quantity
            }
            val canProceed = when (selectedCategory.unitType) {
                TicketUnitType.SELF_SELECTED_SEAT -> true
                TicketUnitType.TABLE_OR_SESSION -> selectedUnitIds.isNotEmpty()
                else -> quantity >= 1
            }

            Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedCategory.name, style = MaterialTheme.typography.labelMedium, color = MutedSlate)
                        Text(
                            text = if (selectedCategory.unitType == TicketUnitType.SELF_SELECTED_SEAT) {
                                "${formatRupiah(selectedCategory.price)} / kursi"
                            } else {
                                formatRupiah(selectedCategory.price * totalQty)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Button(
                        enabled = canProceed,
                        onClick = {
                            if (selectedCategory.unitType == TicketUnitType.SELF_SELECTED_SEAT) {
                                onOpenVipSeatPicker(selectedCategory.id)
                            } else {
                                val assigned = if (selectedCategory.unitType == TicketUnitType.SYSTEM_ASSIGNED_SEAT) {
                                    List(quantity) { idx -> "S-${14 + idx}" }
                                } else emptyList()
                                viewModel.setOrderDraft(
                                    OrderDraft(
                                        concertId = concert.id,
                                        categoryId = selectedCategory.id,
                                        selectedUnitIds = selectedUnitIds.toList(),
                                        assignedSeatLabels = assigned,
                                        quantity = if (selectedCategory.unitType == TicketUnitType.TABLE_OR_SESSION) {
                                            selectedUnitIds.size
                                        } else quantity
                                    )
                                )
                                onProceedToSummary()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = if (selectedCategory.unitType == TicketUnitType.SELF_SELECTED_SEAT) {
                                "Pilih Nomor Kursi →"
                            } else {
                                "Lanjut Ringkasan →"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * KT 08 Pilih Kursi VIP: Pemetaan kursi bernomor per tingkat/blok/baris (mis. B-12, B-13),
 * multi-select kursi, harga dinamis, dan simulasi interaktif "Lihat dari Kursi".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectVipSeatScreen(
    concertId: String,
    categoryId: String,
    initialSeatId: String?,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onProceedToSummary: () -> Unit,
    onOpenSeat3D: (seatId: String?) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val concert = concerts.find { it.id == concertId }
    val category = concert?.categories?.find { it.id == categoryId }

    // Saveable agar pilihan bertahan saat membuka Denah 3D lalu kembali; kursi dari 3D ikut terpilih.
    var selectedSeatIds by rememberSaveable(
        concertId, categoryId, initialSeatId,
        saver = listSaver(save = { it.value.toList() }, restore = { mutableStateOf(it.toSet()) })
    ) {
        val initial = category?.seats?.find { it.id == initialSeatId && !it.isSold }
        mutableStateOf(setOfNotNull(initial?.id))
    }

    if (concert == null || category == null) {
        Column(modifier = Modifier.fillMaxSize().background(CreamBackground)) {
            PadunadaTopBar(title = "Pilih Kursi VIP", showBack = true, onBack = onBack, onOpenAccount = onOpenAccount)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Kategori kursi tidak ditemukan.", color = MutedSlate)
            }
        }
        return
    }

    val toggleSeat: (SeatItem) -> Unit = { seat ->
        if (!seat.isSold) {
            selectedSeatIds = if (seat.id in selectedSeatIds) {
                selectedSeatIds - seat.id
            } else if (selectedSeatIds.size < 6) {
                selectedSeatIds + seat.id
            } else {
                selectedSeatIds
            }
        }
    }

    val selectedSeats = category.seats.filter { it.id in selectedSeatIds }
    val seatsByRow = category.seats.groupBy { it.row }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Pilih Kursi VIP",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${category.name} • ${concert.title}",
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepTeal
                        )
                        Text(
                            text = "${formatRupiah(category.price)} / kursi • Maks. 6 kursi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenSeat3D(selectedSeats.lastOrNull()?.id) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, DeepTeal)
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Lihat dari Kursi", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                    }
                }
            }

            item {
                VipSeatMapCanvas(
                    seats = category.seats,
                    selectedSeatIds = selectedSeatIds,
                    stageConfig = concert.stageConfig,
                    onToggleSeat = toggleSeat
                )
            }

            item {
                Text(
                    text = "Ketuk Nomor Kursi (Sinkron dengan Peta)",
                    style = MaterialTheme.typography.titleSmall,
                    color = DeepTeal
                )
            }

            seatsByRow.forEach { (rowLabel, rowSeats) ->
                item(key = "row-$rowLabel") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Baris $rowLabel • Elevasi ${rowSeats.firstOrNull()?.elevationMeters?.toInt() ?: 2}m",
                                style = MaterialTheme.typography.labelLarge,
                                color = DeepTeal
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowSeats.forEach { seat ->
                                    val isSel = seat.id in selectedSeatIds
                                    val bg = when {
                                        seat.isSold -> SoldOutDark
                                        isSel -> VibrantOrange
                                        seat.isWheelchairAccessible -> WheelchairBlue
                                        else -> SoftBeige
                                    }
                                    val fg = when {
                                        seat.isSold || isSel || seat.isWheelchairAccessible -> Color.White
                                        else -> CharcoalText
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = bg,
                                        border = if (isSel) BorderStroke(1.5.dp, CharcoalText) else null,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !seat.isSold) { toggleSeat(seat) }
                                    ) {
                                        Text(
                                            text = when {
                                                seat.isSold -> "${seat.id} ✕"
                                                isSel -> "${seat.id} ✓"
                                                seat.isWheelchairAccessible -> "${seat.id} ♿"
                                                else -> seat.id
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky bottom summary
        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedSeats.isEmpty()) {
                            "Belum ada kursi dipilih"
                        } else {
                            "Kursi: ${selectedSeats.joinToString(", ") { it.id }}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = DeepTeal
                    )
                    Text(
                        text = formatRupiah(category.price * selectedSeats.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = VibrantOrange,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Button(
                    enabled = selectedSeats.isNotEmpty(),
                    onClick = {
                        viewModel.setOrderDraft(
                            OrderDraft(
                                concertId = concert.id,
                                categoryId = category.id,
                                selectedSeatIds = selectedSeats.map { it.id },
                                quantity = selectedSeats.size
                            )
                        )
                        onProceedToSummary()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text("Ringkasan (${selectedSeats.size})", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
