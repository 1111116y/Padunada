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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.Band
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.components.BandPhoto
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.ConcertFilterState
import com.padunada.app.viewmodel.PadunadaViewModel
import com.padunada.app.viewmodel.PriceRangeFilter

/**
 * KT 02 Hasil Pencarian: Pencarian real-time berdasarkan nama konser, artis, kota, atau venue.
 */
@Composable
fun SearchResultsScreen(
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onOpenBandProfile: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val bands by viewModel.bands.collectAsState()

    val q = query.trim().lowercase()
    val matchingConcerts = viewModel.visibleAudienceConcerts(concerts).filter { c ->
        q.isBlank() ||
            c.title.lowercase().contains(q) ||
            c.artistNamesDisplay.lowercase().contains(q) ||
            c.city.lowercase().contains(q) ||
            c.venueName.lowercase().contains(q)
    }
    val matchingBands = bands.filter { b ->
        q.isNotBlank() && (
            b.name.lowercase().contains(q) ||
                b.origin.lowercase().contains(q) ||
                b.genre.lowercase().contains(q)
            )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Hasil Pencarian",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.updateSearchQuery(it) },
                placeholder = { Text("Cari konser, artis, kota, venue...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = DeepTeal)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Bersihkan")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = SoftBeige,
                    focusedBorderColor = DeepTeal,
                    unfocusedBorderColor = SubtleOutline
                ),
                modifier = Modifier.weight(1f)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepTeal,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenFilter)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Filter", tint = CreamBackground)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (matchingBands.isNotEmpty()) {
                item {
                    Text(
                        text = "Artis / Band Cocok (${matchingBands.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepTeal
                    )
                }
                items(matchingBands, key = { it.id }) { band ->
                    BandSummaryCard(
                        band = band,
                        onOpenProfile = { onOpenBandProfile(band.id) },
                        onToggleFollow = { viewModel.toggleFollowBand(band.id) }
                    )
                }
            }

            item {
                Text(
                    text = "Konser & Festival (${matchingConcerts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal
                )
            }

            if (matchingConcerts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Tidak ada hasil untuk \"$query\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = DeepTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Coba kata kunci seperti Jogja, Makassar, BTS, BIGBANG, JIS, atau Prambanan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            } else {
                items(matchingConcerts, key = { it.id }) { concert ->
                    ConcertCatalogCard(
                        concert = concert,
                        onClick = { onOpenConcertDetail(concert.id) }
                    )
                }
            }
        }
    }
}

/**
 * KT 03 Filter Konser: Filter berdasarkan kota, keluarga venue (12 tipe), rentang harga,
 * ketersediaan denah, dan status acara.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterConcertsScreen(
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val currentFilter by viewModel.filterState.collectAsState()
    val allConcerts by viewModel.concerts.collectAsState()
    var draftFilter by remember(currentFilter) { mutableStateOf(currentFilter) }

    val previewConcerts = viewModel.filteredConcerts(allConcerts, draftFilter)
    val cityOptions = listOf("Semua") + viewModel.visibleAudienceConcerts(allConcerts)
        .map { it.city }
        .distinct()
        .sorted()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Filter Konser",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Kota Penyelenggaraan", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cityOptions.forEach { city ->
                        FilterOptionChip(
                            label = city,
                            selected = draftFilter.city.equals(city, ignoreCase = true),
                            onClick = { draftFilter = draftFilter.copy(city = city) }
                        )
                    }
                }
            }

            item {
                Text("Keluarga Tata Ruang (12 Tipe Venue)", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterOptionChip(
                        label = "Semua Venue",
                        selected = draftFilter.venueFamily == null,
                        onClick = { draftFilter = draftFilter.copy(venueFamily = null) }
                    )
                    VenueFamily.entries.forEach { family ->
                        FilterOptionChip(
                            label = family.label,
                            selected = draftFilter.venueFamily == family,
                            onClick = { draftFilter = draftFilter.copy(venueFamily = family) }
                        )
                    }
                }
            }

            item {
                Text("Rentang Harga Tiket", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PriceRangeFilter.entries.forEach { range ->
                        FilterOptionChip(
                            label = range.label,
                            selected = draftFilter.priceRange == range,
                            onClick = { draftFilter = draftFilter.copy(priceRange = range) }
                        )
                    }
                }
            }

            item {
                Text("Status Ketersediaan", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterOptionChip(
                        label = "Semua Status",
                        selected = draftFilter.availability == null,
                        onClick = { draftFilter = draftFilter.copy(availability = null) }
                    )
                    // "Cek kanal resmi" tampil sebagai "Tersedia" dan ikut tersaring di sana.
                    TicketAvailabilityStatus.entries
                        .filter { it != TicketAvailabilityStatus.CHECK_OFFICIAL }
                        .forEach { status ->
                        FilterOptionChip(
                            label = status.label,
                            selected = draftFilter.availability == status,
                            onClick = { draftFilter = draftFilter.copy(availability = status) }
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftBeige,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            draftFilter = draftFilter.copy(onlyWithFloorPlan = !draftFilter.onlyWithFloorPlan)
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Checkbox(
                            checked = draftFilter.onlyWithFloorPlan,
                            onCheckedChange = { draftFilter = draftFilter.copy(onlyWithFloorPlan = it) },
                            colors = CheckboxDefaults.colors(checkedColor = DeepTeal)
                        )
                        Text(
                            text = "Hanya tampilkan konser yang sudah memiliki denah spasial",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CharcoalText
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Pratinjau Hasil (${previewConcerts.size} konser)",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal
                )
            }

            items(previewConcerts, key = { it.id }) { concert ->
                ConcertCatalogCard(
                    concert = concert,
                    onClick = {
                        viewModel.updateFilterState(draftFilter)
                        onOpenConcertDetail(concert.id)
                    }
                )
            }
        }

        Surface(
            color = CardSurface,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draftFilter = ConcertFilterState()
                        viewModel.resetFilters()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset", color = DeepTeal)
                }
                Button(
                    onClick = {
                        viewModel.updateFilterState(draftFilter)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(2f)
                ) {
                    Text("Terapkan (${previewConcerts.size})", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FilterOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) DeepTeal else SoftBeige,
        border = if (selected) null else BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) CreamBackground else CharcoalText,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

/**
 * KT 04 Direktori Band: Daftar artis Indonesia & internasional, tab "Semua" & "Diikuti", tombol Ikuti.
 */
@Composable
fun BandDirectoryScreen(
    viewModel: PadunadaViewModel,
    onOpenBandProfile: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val bands by viewModel.bands.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchBand by remember { mutableStateOf("") }

    val displayedBands = bands.filter { band ->
        val tabOk = selectedTab == 0 || band.isFollowed
        val searchOk = searchBand.isBlank() ||
            band.name.contains(searchBand, ignoreCase = true) ||
            band.genre.contains(searchBand, ignoreCase = true) ||
            band.origin.contains(searchBand, ignoreCase = true)
        tabOk && searchOk
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Direktori Band",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = CreamBackground,
            contentColor = DeepTeal,
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selectedTab),
                    color = VibrantOrange
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Semua (${bands.size})", fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Diikuti (${bands.count { it.isFollowed }})", fontWeight = FontWeight.Bold) }
            )
        }

        OutlinedTextField(
            value = searchBand,
            onValueChange = { searchBand = it },
            placeholder = { Text("Cari artis Indonesia atau internasional...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = DeepTeal) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = SoftBeige,
                focusedBorderColor = DeepTeal,
                unfocusedBorderColor = SubtleOutline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(displayedBands, key = { it.id }) { band ->
                BandSummaryCard(
                    band = band,
                    onOpenProfile = { onOpenBandProfile(band.id) },
                    onToggleFollow = { viewModel.toggleFollowBand(band.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandSummaryCard(
    band: Band,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenProfile)
    ) {
        Column {
            BandPhoto(band = band, modifier = Modifier.fillMaxWidth())
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // FlowRow: badge turun ke baris berikut bila nama panjang, bukan terpotong "Intern…".
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = band.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepTeal
                        )
                        SemanticTagBadge(
                            text = if (band.isIndonesian) "Indonesia" else "Internasional",
                            fgColor = if (band.isIndonesian) DeepTeal else VibrantOrange,
                            bgColor = if (band.isIndonesian) MintTint else OrangeSoftTint
                        )
                    }
                    Text(
                        text = "${band.genre} • ${band.origin}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                    Text(
                        text = band.followersLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepTeal
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onToggleFollow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (band.isFollowed) SoftBeige else DeepTeal
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    if (band.isFollowed) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = DeepTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mengikuti", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                    } else {
                        Text("Ikuti", style = MaterialTheme.typography.labelMedium, color = CreamBackground)
                    }
                }
            }
        }
    }
}

/**
 * KT 05 Profil Band: Info artis, tombol Ikuti/Mengikuti, dan jadwal konser terkait artis tersebut.
 */
@Composable
fun BandProfileScreen(
    bandId: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val bands by viewModel.bands.collectAsState()
    val concerts by viewModel.concerts.collectAsState()

    val band = bands.find { it.id == bandId }
    val relatedConcerts = if (band == null) emptyList() else {
        viewModel.visibleAudienceConcerts(concerts).filter { c ->
            band.id in c.artistIds || c.artistNamesDisplay.contains(band.name, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Profil Band",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (band == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Profil band tidak ditemukan.", color = MutedSlate)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        BandPhoto(band = band, modifier = Modifier.fillMaxWidth())
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    SemanticTagBadge(
                                        text = if (band.isIndonesian) "Artis Indonesia" else "Tur Internasional",
                                        fgColor = DeepTeal,
                                        bgColor = CreamBackground
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = band.name,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = CreamBackground
                                    )
                                    Text(
                                        text = "${band.genre} • ${band.origin}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CreamBackground.copy(alpha = 0.85f)
                                    )
                                }

                                Button(
                                    onClick = { viewModel.toggleFollowBand(band.id) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (band.isFollowed) CreamBackground else VibrantOrange
                                    ),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = if (band.isFollowed) "Mengikuti ✓" else "Ikuti",
                                        color = if (band.isFollowed) DeepTeal else Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = band.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CreamBackground.copy(alpha = 0.92f)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = band.followersLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = VibrantOrange
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Jadwal Konser Terkait (${relatedConcerts.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
            }

            if (relatedConcerts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada jadwal terbit untuk artis ini. Aktifkan Ikuti untuk memantau pembaruan dari Admin Padunada.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(relatedConcerts, key = { it.id }) { concert ->
                    ConcertCatalogCard(
                        concert = concert,
                        onClick = { onOpenConcertDetail(concert.id) }
                    )
                }
            }
        }
    }
}
