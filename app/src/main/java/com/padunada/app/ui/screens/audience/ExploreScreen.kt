package com.padunada.app.ui.screens.audience

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.Concert
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.ui.components.EditorialStatusBadge
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.components.StageIllustrationBanner
import com.padunada.app.ui.components.TicketAvailabilityBadge
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

@Composable
fun ExploreScreen(
    viewModel: PadunadaViewModel,
    onOpenSearch: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenBandDirectory: () -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onQuickSelectZone: (String, String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val allConcerts by viewModel.concerts.collectAsState()
    val selectedCity by viewModel.selectedCity.collectAsState()
    val filterState by viewModel.filterState.collectAsState()

    val visibleConcerts = viewModel.filteredConcerts(allConcerts, filterState)
    val featuredConcert = visibleConcerts.firstOrNull { it.isFeatured }
    val archiveConcert = visibleConcerts.firstOrNull { it.isArchiveSimulation }
    val catalogConcerts = visibleConcerts.filter { !it.isFeatured && !it.isArchiveSimulation }

    // Chip kota diambil dari katalog yang terbit, kota dengan acara terbanyak lebih dulu.
    val cities = listOf("Semua") + viewModel.visibleAudienceConcerts(allConcerts)
        .groupingBy { it.city }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            showLogo = true,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Section: Kurasi + Indonesia + Title
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SoftBeige,
                            border = BorderStroke(1.dp, SubtleOutline)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(VibrantOrange)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "KURASI PANGGUNG MUSIK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepTeal
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = VibrantOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Indonesia",
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepTeal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Eksplorasi Nada",
                        style = MaterialTheme.typography.displaySmall,
                        color = DeepTeal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Reservasi spasial arsitektural untuk pertunjukan panggung pilihan.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedSlate
                    )
                }
            }

            // Search & Filter Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SoftBeige,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenSearch)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Cari",
                                tint = MutedSlate,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Cari konser, artis, atau venue...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DeepTeal,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenFilter)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Filter Konser",
                                tint = CreamBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Horizontal City Filter Chips
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cities) { city ->
                        val active = selectedCity.equals(city, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) DeepTeal else SoftBeige,
                            border = if (active) null else BorderStroke(1.dp, SubtleOutline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { viewModel.selectCity(city) }
                        ) {
                            Text(
                                text = city,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) CreamBackground else CharcoalText,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            // Featured Concert Card ("PILIHAN UTAMA" — Sore di Jogja)
            if (featuredConcert != null) {
                item {
                    FeaturedConcertCard(
                        concert = featuredConcert,
                        onOpenDetail = { onOpenConcertDetail(featuredConcert.id) },
                        onSelectTicket = { onQuickSelectZone(featuredConcert.id, "") }
                    )
                }
            }

            // Archive / Simulation Card ("ARSIP • SIMULASI" — Sheila on 7 Makassar)
            if (archiveConcert != null) {
                item {
                    ArchiveSimulationCard(
                        concert = archiveConcert,
                        onOpenDetail = { onOpenConcertDetail(archiveConcert.id) },
                        onQuickZone = { catId -> onQuickSelectZone(archiveConcert.id, catId) }
                    )
                }
            }

            // Catalog Section Header + Direktori Band shortcut
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Katalog Tervalidasi",
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal
                        )
                        Text(
                            text = "${visibleConcerts.size} jadwal ditampilkan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenBandDirectory,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, DeepTeal.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Direktori Band",
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepTeal
                        )
                    }
                }
            }

            if (catalogConcerts.isEmpty() && featuredConcert == null && archiveConcert == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Belum ada konser untuk filter ini",
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepTeal
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Coba ubah kota atau atur ulang filter untuk melihat jadwal lainnya.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.resetFilters() },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Reset Filter", color = CreamBackground)
                            }
                        }
                    }
                }
            } else {
                items(catalogConcerts, key = { it.id }) { concert ->
                    ConcertCatalogCard(
                        concert = concert,
                        onClick = { onOpenConcertDetail(concert.id) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedConcertCard(
    concert: Concert,
    onOpenDetail: () -> Unit,
    onSelectTicket: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onOpenDetail)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
            ) {
                StageIllustrationBanner(
                    stageConfig = concert.stageConfig,
                    venueFamily = concert.venueFamily,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SemanticTagBadge(
                        text = "PILIHAN UTAMA",
                        fgColor = Color.White,
                        bgColor = VibrantOrange
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CreamBackground.copy(alpha = 0.94f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = DeepTeal,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = concert.dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepTeal
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DeepTealDark.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                ) {
                    Text(
                        text = concert.venueTypeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = CreamBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = concert.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = DeepTeal
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${concert.artistNamesDisplay} • ${concert.city}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftBeige,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = DeepTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Denah Ruang 360° Aktif  |  Kapasitas Terbatas",
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepTeal
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "MULAI DARI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                        Text(
                            text = formatRupiah(concert.minPrice),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Button(
                        onClick = onSelectTicket,
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Pilih Tiket",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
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
private fun ArchiveSimulationCard(
    concert: Concert,
    onOpenDetail: () -> Unit,
    onQuickZone: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onOpenDetail)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SemanticTagBadge(
                    text = "ARSIP • SIMULASI",
                    fgColor = DeepTeal,
                    bgColor = MintTint
                )
                Text(
                    text = "${concert.dateLabel} • ${concert.city}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSlate
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = concert.title,
                style = MaterialTheme.typography.titleLarge,
                color = DeepTeal
            )
            Text(
                text = "${concert.venueName} (${concert.venueTypeLabel})",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Dark DeepTeal panel: SIMULASI ZONA FESTIVAL
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepTeal,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SIMULASI ZONA FESTIVAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = LightTeal
                        )
                        SemanticTagBadge(
                            text = "Terbuka",
                            fgColor = DeepTealDark,
                            bgColor = LightTeal
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Pilih zona cepat untuk uji denah lapangan & total harga:",
                        style = MaterialTheme.typography.bodySmall,
                        color = CreamBackground.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        concert.categories.take(2).forEachIndexed { idx, cat ->
                            val isPrimary = idx == 0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isPrimary) VibrantOrange else DeepTealDark,
                                border = if (isPrimary) null else BorderStroke(1.dp, LightTeal.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onQuickZone(cat.id) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = formatRupiah(cat.price),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CreamBackground.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConcertCatalogCard(
    concert: Concert,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${concert.dateLabel} • ${concert.city}",
                    style = MaterialTheme.typography.labelMedium,
                    color = VibrantOrange,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (concert.editorialStatus != EditorialStatus.PUBLISHED) {
                        EditorialStatusBadge(status = concert.editorialStatus)
                    } else {
                        TicketAvailabilityBadge(status = concert.availabilityStatus)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = concert.title,
                style = MaterialTheme.typography.titleMedium,
                color = DeepTeal,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${concert.venueName} • ${concert.venueFamily.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )

            if (concert.statusNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (concert.auditHistory.isNotEmpty()) OrangeSoftTint else SoftBeige,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = concert.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = CharcoalText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        concert.minPrice <= 0L -> "Harga di kanal resmi"
                        concert.isTicketDataSimulated -> "Simulasi mulai ${formatRupiah(concert.minPrice)}"
                        else -> "Mulai ${formatRupiah(concert.minPrice)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = DeepTeal,
                    maxLines = 1
                )
                // Harga selalu utuh; info panggung mengisi sisa ruang dan diberi jarak.
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (concert.hasFloorPlan) {
                        "${concert.stageConfig.label} • ${concert.officialChannel}"
                    } else {
                        "Denah belum tersedia • ${concert.officialChannel}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
