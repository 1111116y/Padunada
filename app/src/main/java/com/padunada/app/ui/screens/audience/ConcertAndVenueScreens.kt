package com.padunada.app.ui.screens.audience

import com.padunada.app.ui.components.MapsLauncher
import com.padunada.app.ui.components.VenueLocations
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Accessible
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.ui.components.EditorialStatusBadge
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.RestrictedViewBadge
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.components.SpatialFloorPlanCanvas
import com.padunada.app.ui.components.StageIllustrationBanner
import com.padunada.app.ui.components.TicketAvailabilityBadge
import com.padunada.app.ui.components.WheelchairAccessBadge
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.RestrictedViewBg
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.StatusCancelledBg
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusPostponedBg
import com.padunada.app.ui.theme.StatusPostponedFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBg
import com.padunada.app.ui.theme.WheelchairBlue
import com.padunada.app.viewmodel.PadunadaViewModel

/**
 * KT 06 Detail Konser: Info acara, penampil, tanggal/zona waktu, lokasi, riwayat perubahan
 * jadwal/venue, kategori tiket, kanal penjualan resmi, tombol ke KT 18 Lokasi Konser, dan CTA Pilih Tiket.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConcertDetailScreen(
    concertId: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenVenueLocation: () -> Unit,
    onOpenSelectTicket: (String?) -> Unit,
    onOpenBandProfile: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val bands by viewModel.bands.collectAsState()
    val concert = concerts.find { it.id == concertId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Detail Konser",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (concert == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Data konser tidak ditemukan.", color = MutedSlate)
            }
            return
        }

        val relatedBands = bands.filter { it.id in concert.artistIds }
        val isHalted = concert.editorialStatus == EditorialStatus.POSTPONED ||
            concert.editorialStatus == EditorialStatus.CANCELLED

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Stage Banner & Title Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                        ) {
                            StageIllustrationBanner(
                                stageConfig = concert.stageConfig,
                                venueFamily = concert.venueFamily,
                                modifier = Modifier.fillMaxSize()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                SemanticTagBadge(
                                    text = concert.eventType,
                                    fgColor = CreamBackground,
                                    bgColor = DeepTeal.copy(alpha = 0.88f)
                                )
                                if (concert.editorialStatus != EditorialStatus.PUBLISHED) {
                                    EditorialStatusBadge(status = concert.editorialStatus)
                                } else {
                                    TicketAvailabilityBadge(status = concert.availabilityStatus)
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = concert.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = DeepTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = concert.artistNamesDisplay,
                                style = MaterialTheme.typography.titleSmall,
                                color = VibrantOrange
                            )

                            if (relatedBands.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    relatedBands.forEach { b ->
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MintTint,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onOpenBandProfile(b.id) }
                                        ) {
                                            Text(
                                                text = "Profil ${b.name} →",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = DeepTeal,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            InfoLine(
                                icon = Icons.Rounded.CalendarMonth,
                                label = "Jadwal",
                                value = "${concert.dateLabel} • ${concert.timeAndTimezone}"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val mapsContext = LocalContext.current
                            val mapsQuery = VenueLocations.mapsQuery(concert)
                            InfoLine(
                                icon = Icons.Rounded.LocationOn,
                                label = "Lokasi",
                                value = "${concert.venueName}, ${concert.city} (${concert.venueFamily.label})",
                                actionLabel = if (mapsQuery != null) "Buka di Google Maps" else null,
                                note = if (mapsQuery == null) "Venue simulasi — tidak ada di Google Maps" else null,
                                onClick = mapsQuery?.let { q -> { MapsLauncher.open(mapsContext, q) } }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            InfoLine(
                                icon = Icons.Rounded.Storefront,
                                label = "Kanal Resmi & Promotor",
                                value = "${concert.officialChannel} • ${concert.promoter}"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Sumber rujukan: ${concert.sourceUrl}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                            Text(
                                text = "Terakhir divalidasi: ${concert.lastUpdated}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            }

            // Halted notice if Ditunda or Dibatalkan
            if (isHalted) {
                item {
                    val isCancelled = concert.editorialStatus == EditorialStatus.CANCELLED
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isCancelled) StatusCancelledBg else StatusPostponedBg,
                        border = BorderStroke(
                            1.dp,
                            (if (isCancelled) StatusCancelledFg else StatusPostponedFg).copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (isCancelled) StatusCancelledFg else StatusPostponedFg
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Acara ${concert.editorialStatus.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCancelled) StatusCancelledFg else StatusPostponedFg
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = concert.officialGuidance.ifBlank {
                                        "Pemesanan dinonaktifkan sementara mengikuti pengumuman resmi penyelenggara."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CharcoalText
                                )
                            }
                        }
                    }
                }
            }

            // Venue pindah: denah lama ditahan sampai cocok dengan lokasi baru
            if (concert.hasFloorPlan && concert.floorPlanNeedsReview) {
                item {
                    NoticeCard(
                        title = "Denah sedang ditinjau",
                        body = "Lokasi acara berubah. Denah lama ditinjau ulang oleh Admin Padunada; pemesanan " +
                            "dibuka kembali setelah denah cocok dengan venue dan data tiket yang berlaku.",
                        fg = StatusPostponedFg,
                        bg = StatusPostponedBg
                    )
                }
            }

            // Asal data tiket: simulasi vs resmi
            concert.ticketDataNotice?.let { notice ->
                item {
                    NoticeCard(
                        title = if (concert.isSimulationEvent) "Acara simulasi" else "Tentang data tiket",
                        body = notice,
                        fg = DeepTeal,
                        bg = MintTint
                    )
                }
            }

            // Status note / Denah belum tersedia banner
            if (!concert.hasFloorPlan || concert.statusNote.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (!concert.hasFloorPlan) RestrictedViewBg else SoftBeige,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = if (!concert.hasFloorPlan) RestrictedViewAmber else DeepTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (!concert.hasFloorPlan) "Denah belum tersedia" else "Catatan Kurasi & Status",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal
                                )
                            }
                            if (concert.statusNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = concert.statusNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CharcoalText
                                )
                            }
                            if (concert.officialGuidance.isNotBlank() && !isHalted) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = concert.officialGuidance,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate
                                )
                            }
                        }
                    }
                }
            }

            // Audit Change History Banner (e.g. Jaga Irama venue pindah dari Ex Arena MTQ or Admin live updates)
            if (concert.auditHistory.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = OrangeSoftTint,
                        border = BorderStroke(1.dp, VibrantOrange.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = VibrantOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Riwayat Perubahan Jadwal & Venue (${concert.auditHistory.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CharcoalText
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            concert.auditHistory.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = VibrantOrange.copy(alpha = 0.2f),
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                                Text(
                                    text = "${entry.fieldChanged}: ${entry.oldValue} → ${entry.newValue}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CharcoalText
                                )
                                Text(
                                    text = "${entry.adminName} • ${entry.timestamp}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate
                                )
                                Text(
                                    text = "Sumber: ${entry.sourceUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepTeal
                                )
                            }
                        }
                    }
                }
            }

            // Button to KT 18 Lokasi Konser
            item {
                OutlinedButton(
                    onClick = onOpenVenueLocation,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, DeepTeal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = DeepTeal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Info Teknis & Denah Lokasi",
                        style = MaterialTheme.typography.labelLarge,
                        color = DeepTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Ticket Categories List
            item {
                Text(
                    text = "Kategori Tiket & Harga",
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
            }

            if (concert.categories.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (concert.availabilityStatus == TicketAvailabilityStatus.DETAILS_COMING_SOON) {
                                "Detail kategori tiket menyusul sesuai pengumuman resmi (${concert.officialChannel})."
                            } else {
                                "Kategori tiket belum dimodelkan di Padunada. Lihat kategori dan harga resmi di ${concert.officialChannel}."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(concert.categories, key = { it.id }) { cat ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = concert.isOrderable && !cat.isSoldOut) {
                                onOpenSelectTicket(cat.id)
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DeepTeal
                                    )
                                    Text(
                                        text = cat.unitType.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlate
                                    )
                                }
                                Text(
                                    text = formatRupiah(cat.price),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = VibrantOrange,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = cat.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = CharcoalText
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (cat.isSoldOut) {
                                    SemanticTagBadge(
                                        text = "Habis ✕",
                                        fgColor = Color.White,
                                        bgColor = com.padunada.app.ui.theme.SoldOutDark
                                    )
                                } else {
                                    SemanticTagBadge(
                                        text = "Sisa ${cat.remainingQuota} unit",
                                        fgColor = DeepTeal,
                                        bgColor = MintTint
                                    )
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
                        }
                    }
                }
            }
        }

        // Bottom CTA Bar
        Surface(
            color = CardSurface,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (concert.isOrderable) "HARGA MULAI" else "STATUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                    Text(
                        text = when {
                            isHalted -> concert.editorialStatus.label
                            !concert.hasFloorPlan -> "Denah belum tersedia"
                            concert.floorPlanNeedsReview -> "Denah ditinjau"
                            concert.availabilityStatus == TicketAvailabilityStatus.SOLD_OUT -> "Tiket Habis"
                            else -> formatRupiah(concert.minPrice)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepTeal
                    )
                }

                Button(
                    onClick = { onOpenSelectTicket(null) },
                    enabled = concert.isOrderable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VibrantOrange,
                        disabledContainerColor = SoftBeige
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = when {
                            isHalted -> "Pemesanan Ditutup"
                            !concert.hasFloorPlan -> "Denah Menyusul"
                            concert.floorPlanNeedsReview -> "Ditahan"
                            concert.availabilityStatus == TicketAvailabilityStatus.SOLD_OUT -> "Habis"
                            else -> "Pilih Tiket"
                        },
                        color = if (concert.isOrderable) Color.White else MutedSlate,
                        fontWeight = FontWeight.Bold
                    )
                    if (concert.isOrderable) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    title: String,
    body: String,
    fg: Color,
    bg: Color
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = fg)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = body, style = MaterialTheme.typography.bodySmall, color = CharcoalText)
            }
        }
    }
}

@Composable
private fun InfoLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    actionLabel: String? = null,
    note: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = if (onClick != null) {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick)
        } else Modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = VibrantOrange,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = CharcoalText)
            if (note != null) {
                Text(text = note, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
            }
            if (actionLabel != null) {
                Text(
                    text = "$actionLabel ›",
                    style = MaterialTheme.typography.labelMedium,
                    color = VibrantOrange,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * KT 18 Lokasi Konser: Informasi teknis venue, tipe dari 12 keluarga tata ruang, konfigurasi
 * panggung, atribut Pandangan Terbatas & Akses Kursi Roda, dan pratinjau denah interaktif.
 */
@Composable
fun VenueLocationScreen(
    concertId: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenSelectTicket: () -> Unit,
    onOpen3D: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val concert = concerts.find { it.id == concertId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Lokasi Konser",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (concert == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Venue tidak ditemukan.", color = MutedSlate)
            }
            return
        }

        val hasRestricted = concert.categories.any { it.isRestrictedView }
        val hasWheelchair = concert.categories.any { it.isWheelchairAccessible }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        SemanticTagBadge(
                            text = "SPESIFIKASI VENUE",
                            fgColor = DeepTeal,
                            bgColor = CreamBackground
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = concert.venueName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = CreamBackground
                        )
                        Text(
                            text = "${concert.city} • ${concert.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CreamBackground.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val mapsContext = LocalContext.current
                        val mapsQuery = VenueLocations.mapsQuery(concert)
                        if (mapsQuery != null) {
                            Button(
                                onClick = { MapsLauncher.open(mapsContext, mapsQuery) },
                                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buka di Google Maps", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text(
                                "Venue simulasi — tidak ada di Google Maps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CreamBackground.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Keluarga Tata Ruang: ${concert.venueFamily.label}",
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepTeal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = concert.venueFamily.geometryDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CharcoalText
                        )

                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 12.dp))

                        Text(
                            text = if (concert.hasFloorPlan) {
                                "Konfigurasi Panggung: ${concert.stageConfig.label}"
                            } else {
                                "Konfigurasi Panggung: menunggu denah acara"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepTeal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (concert.hasFloorPlan) {
                                concert.stageConfig.behaviorNote
                            } else {
                                "Arah panggung, zona, dan penomoran ditampilkan setelah denah promotor untuk pertunjukan ini tersedia."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CharcoalText
                        )
                    }
                }
            }

            // Accessibility & Restricted View highlights
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (hasRestricted) RestrictedViewBg else SoftBeige,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = if (hasRestricted) RestrictedViewAmber else MutedSlate
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Pandangan Terbatas",
                                style = MaterialTheme.typography.labelLarge,
                                color = CharcoalText
                            )
                            Text(
                                text = if (hasRestricted) {
                                    "Terdapat kategori bertanda penghalang/sudut miring."
                                } else {
                                    "Tidak ada kategori berpenghalang tercatat."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (hasWheelchair) WheelchairBg else SoftBeige,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Accessible,
                                contentDescription = null,
                                tint = if (hasWheelchair) WheelchairBlue else MutedSlate
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Akses Kursi Roda",
                                style = MaterialTheme.typography.labelLarge,
                                color = CharcoalText
                            )
                            Text(
                                text = if (hasWheelchair) {
                                    "Tersedia area/kursi ramah kursi roda."
                                } else {
                                    "Mengikuti akses standar pengelola venue."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Pratinjau Denah Acara",
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (concert.hasFloorPlan && !concert.floorPlanNeedsReview && concert.categories.isNotEmpty()) {
                    Open3DButton(onClick = onOpen3D)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (concert.hasFloorPlan && concert.floorPlanNeedsReview) {
                    NoticeCard(
                        title = "Denah lama • sedang ditinjau",
                        body = "Venue berubah. Pratinjau di bawah adalah denah lama dan belum dapat dipakai memesan.",
                        fg = StatusPostponedFg,
                        bg = StatusPostponedBg
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (concert.hasFloorPlan && concert.categories.isNotEmpty()) {
                    SpatialFloorPlanCanvas(
                        venueFamily = concert.venueFamily,
                        stageConfig = concert.stageConfig,
                        categories = concert.categories,
                        selectedCategoryId = null,
                        onSelectCategory = { onOpenSelectTicket() },
                        heightDp = 250
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RestrictedViewBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Denah belum tersedia untuk acara ini. Informasi akan diperbarui oleh Admin Padunada setelah denah resmi dirilis.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CharcoalText,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }

        if (concert.isOrderable) {
            Surface(color = CardSurface, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onOpenSelectTicket,
                    colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(50.dp)
                ) {
                    Text("Buka Denah & Pilih Tiket", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
